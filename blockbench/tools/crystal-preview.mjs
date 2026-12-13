import {image, mix} from './crystal-atlas.mjs';
import {subtract} from './model-math.mjs';

export const dot = (a, b) => a.reduce((sum, value, index) => sum + value * b[index], 0);
export const cross = ([x,y,z], [a,b,c]) => [y*c-z*b, z*a-x*c, x*b-y*a];
export const normalized = vector => {
    const length = Math.hypot(...vector);
    if (length < 1e-8) throw new Error('Degenerate vector');
    return vector.map(value => value / length);
};
export const faceNormal = ([a,b,c]) => normalized(cross(subtract(b,a), subtract(c,a)));

export const views = {
    reference_angle: [[0.54, 0.58, 1.6], [0, 1, 0]],
    isometric: [[1, 1, 1], [0, 1, 0]],
    front: [[0, 0, 1], [0, 1, 0]],
    side: [[1, 0, 0], [0, 1, 0]],
    top: [[0, 1, 0], [0, 0, -1]]
};

const light = normalized([-0.62, 1, 0.72]);
const clamp = value => Math.max(0, Math.min(1, value));
const edge = (a,b,x,y) => (b[0]-a[0])*(y-a[1]) - (b[1]-a[1])*(x-a[0]);

export function preview(faces, atlases, view, emissive = false, fixed = false) {
    const size = 640;
    const canvas = image(size, size);
    const depth = new Float32Array(size * size).fill(-Infinity);
    const direction = normalized(view[0]);
    const right = normalized(cross(view[1], direction));
    const up = cross(direction, right);
    const project = point => [dot(right, point), -dot(up, point), dot(direction, point)];
    const points = faces.flatMap(face => face.points.map(project));
    const low = [0,1].map(axis => Math.min(...points.map(point => point[axis])));
    const high = [0,1].map(axis => Math.max(...points.map(point => point[axis])));
    const center = low.map((value, i) => (value+high[i])/2);
    if (fixed) center.splice(0, 2, ...project([8,7,8]).slice(0,2));
    const zoom = fixed ? 30 : (size - 90) / Math.max(high[0]-low[0], high[1]-low[1]);
    for (let y = 0; y < size; y++) {
        for (let x = 0; x < size; x++) {
            const tint = clamp(0.8 - Math.hypot(x/size-0.48, y/size-0.45));
            const color = mix([13,11,22], [37,27,50], tint);
            canvas.pixels.set([...color, 255], 4*(y*size+x));
        }
    }

    function triangle(screen, uv, texture, mask, shade) {
        const [a,b,c] = screen;
        const area = edge(a,b,c[0],c[1]);
        if (Math.abs(area) < 1e-8) return;
        const limits = axis => [Math.max(0, Math.floor(Math.min(a[axis],b[axis],c[axis]))),
            Math.min(size-1, Math.ceil(Math.max(a[axis],b[axis],c[axis])))];
        const [left,right] = limits(0);
        const [top,bottom] = limits(1);
        for (let y = top; y <= bottom; y++) {
            for (let x = left; x <= right; x++) {
                const w0 = edge(b,c,x+0.5,y+0.5)/area;
                const w1 = edge(c,a,x+0.5,y+0.5)/area;
                const w2 = 1-w0-w1;
                if (Math.min(w0,w1,w2) < -1e-6) continue;
                const z = a[2]*w0+b[2]*w1+c[2]*w2;
                const index = y*size+x;
                if (z <= depth[index]) continue;
                depth[index] = z;
                const sample = axis => Math.floor(uv[0][axis]*w0+uv[1][axis]*w1+uv[2][axis]*w2);
                const texel = (sample(1)*texture.width+sample(0))*4;
                const strength = mask.pixels[texel+3]/255;
                for (let channel = 0; channel < 3; channel++) {
                    const albedo = texture.pixels[texel+channel];
                    const lit = emissive ? albedo * 0.27 : albedo*shade;
                    const glow = emissive ? mask.pixels[texel+channel] : Math.max(lit, mask.pixels[texel+channel]);
                    canvas.pixels[index*4+channel] = Math.round(lit+(glow-lit)*strength*(emissive ? 1 : 0.43));
                }
            }
        }
    }

    for (const face of faces) {
        const normal = faceNormal(face.points);
        if (dot(normal, direction) <= 1e-6) continue;
        const shade = 0.63 + 0.37 * clamp(dot(normal, light));
        const screen = face.points.map(project).map(([x,y,z]) =>
            [(x-center[0])*zoom+size/2,(y-center[1])*zoom+size/2,z]);
        const {base, mask} = atlases[face.material];
        const uv = face.uv;
        for (let i = 1; i < screen.length-1; i++) {
            triangle([screen[0],screen[i],screen[i+1]], [uv[0],uv[i],uv[i+1]], base, mask, shade);
        }
    }
    return canvas;
}

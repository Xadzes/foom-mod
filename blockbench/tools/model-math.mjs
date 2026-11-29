export const zero = [0, 0, 0];
export const unit = [1, 1, 1];
export const subtract = (a, b) => a.map((value, axis) => value - b[axis]);
export const radians = degrees => degrees.map(value => value * Math.PI / 180);

export const corners = {
    down: ['001','000','100','101'], up: ['010','011','111','110'],
    west: ['010','000','001','011'], north: ['110','100','000','010'],
    east: ['111','101','100','110'], south: ['011','001','101','111']
};
export const normals = {
    down: [0,-1,0], up: [0,1,0], west: [-1,0,0],
    north: [0,0,-1], east: [1,0,0], south: [0,0,1]
};

export function boxCorners(from, to, face) {
    return corners[face].map(corner => [...corner].map((bit, axis) => bit === '0' ? from[axis] : to[axis]));
}

export function uvCorners([u, v, s, t], rotation = 0) {
    const ordered = [[u,v],[u,t],[s,t],[s,v]];
    return ordered.map((_, index) => ordered[(index + rotation / 90) % 4]);
}

const dot = (a, b) => a.reduce((sum, value, axis) => sum + value * b[axis], 0);
const cross = ([x,y,z], [a,b,c]) => [y*c-z*b, z*a-x*c, x*b-y*a];

// Row-major affine matrices acting on column vectors. Compose parent * local.
export function localTransform(pivot, [x, y, z], [sx, sy, sz] = unit) {
    const [a, b, c] = [Math.cos(x), Math.cos(y), Math.cos(z)];
    const [d, e, f] = [Math.sin(x), Math.sin(y), Math.sin(z)];
    return [
        [c*b*sx, (c*e*d-f*a)*sy, (c*e*a+f*d)*sz, pivot[0]],
        [f*b*sx, (f*e*d+c*a)*sy, (f*e*a-c*d)*sz, pivot[1]],
        [-e*sx, b*d*sy, b*a*sz, pivot[2]],
        [0, 0, 0, 1]
    ];
}

export function compose(parent, local) {
    const columns = local[0].map((_, index) => local.map(row => row[index]));
    return parent.map(row => columns.map(column => dot(row, column)));
}

export function transformPoint(matrix, point) {
    return matrix.slice(0, 3).map(row => dot(row, [...point, 1]));
}

export function faceTransform(matrix, normal) {
    const [a,b,c] = [0,1,2].map(column => matrix.slice(0, 3).map(row => row[column]));
    const cofactors = [cross(b,c), cross(c,a), cross(a,b)];
    const determinant = dot(a, cofactors[0]);
    if (!Number.isFinite(determinant) || determinant === 0) throw new Error('singular transform');
    const reflected = determinant < 0;
    const direction = a.map((_, axis) => dot(normal, cofactors.map(column => column[axis])));
    const length = Math.hypot(...direction);
    if (!Number.isFinite(length) || length === 0) throw new Error('invalid transformed normal');
    return {normal: direction.map(value => value / length * Math.sign(determinant)), reflected};
}

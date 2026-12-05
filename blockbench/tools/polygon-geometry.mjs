import {subtract} from './model-math.mjs';

export const cross = ([x, y, z], [a, b, c]) => [y * c - z * b, z * a - x * c, x * b - y * a];
export const dot = (a, b) => a.reduce((sum, value, i) => sum + value * b[i], 0);

function turn(a, b, c) {
    return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
}

export function triangulate(points, context) {
    const relative = points.map(point => subtract(point, points[0]));
    const normal = relative.reduce((sum, point, i) =>
        cross(point, relative[(i + 1) % points.length]).map((value, axis) => value + sum[axis]), [0, 0, 0]);
    const axis = [0, 1, 2].reduce((best, i) => Math.abs(normal[i]) > Math.abs(normal[best]) ? i : best);
    const flat = relative.map(point => point.filter((_, i) => i !== axis));
    const area = flat.reduce((sum, point, i) => sum + turn([0, 0], point, flat[(i + 1) % flat.length]), 0);
    const extent = Math.max(...flat.map(point => Math.hypot(...point)));
    const epsilon = 1e-10 * extent ** 2;
    const invalid = () => { throw new Error(context + ': degenerate or self-intersecting polygon'); };
    if (!Number.isFinite(area) || Math.abs(area) <= epsilon) invalid();
    const winding = Math.sign(area);
    const orientation = (a, b, c) => winding * turn(flat[a], flat[b], flat[c]);
    const between = (a, b, p) => dot(subtract(p, a), subtract(p, b)) <= epsilon;
    for (let a = 0; a < flat.length; a++) {
        const b = (a + 1) % flat.length;
        if (between(flat[a], flat[a], flat[b])) invalid();
        for (let c = a + 2; c < flat.length; c++) {
            const d = (c + 1) % flat.length;
            if (d === a) continue;
            const sides = [orientation(a, b, c), orientation(a, b, d),
                orientation(c, d, a), orientation(c, d, b)];
            const signs = sides.map(side => Math.abs(side) <= epsilon ? 0 : Math.sign(side));
            if (signs[0] * signs[1] < 0 && signs[2] * signs[3] < 0
                    || !signs[0] && between(flat[a], flat[b], flat[c])
                    || !signs[1] && between(flat[a], flat[b], flat[d])
                    || !signs[2] && between(flat[c], flat[d], flat[a])
                    || !signs[3] && between(flat[c], flat[d], flat[b])) invalid();
        }
    }

    // Keep Blockbench's 0–2 diagonal whenever it lies inside the quad.
    if (flat.length === 4 && orientation(0, 1, 2) > epsilon && orientation(0, 2, 3) > epsilon) {
        return [[0, 1, 2], [0, 2, 3]];
    }
    const ring = flat.map((_, i) => i);
    const triangles = [];
    while (ring.length > 3) {
        const ear = ring.findIndex((b, i) => {
            const a = ring.at(i - 1), c = ring[(i + 1) % ring.length];
            return orientation(a, b, c) > epsilon && !ring.some(p => p !== a && p !== b && p !== c
                && orientation(a, b, p) >= -epsilon && orientation(b, c, p) >= -epsilon
                && orientation(c, a, p) >= -epsilon);
        });
        if (ear < 0) invalid();
        triangles.push([ring.at(ear - 1), ring[ear], ring[(ear + 1) % ring.length]]);
        ring.splice(ear, 1);
    }
    if (orientation(...ring) <= epsilon) invalid();
    return [...triangles, ring];
}

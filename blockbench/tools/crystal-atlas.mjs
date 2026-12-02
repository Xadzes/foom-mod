import {deflateSync, crc32} from 'node:zlib';

const clamp = (value, min, max) => Math.min(max, Math.max(min, value));
export const mix = (a, b, t) => a.map((value, i) => Math.round(value + (b[i] - value) * t));
export const rgb = hex => [1, 3, 5].map(i => Number.parseInt(hex.slice(i, i + 2), 16));

export function image(width, height) {
    return {width, height, pixels: Buffer.alloc(width * height * 4)};
}

export function png({width, height, pixels}) {
    function chunk(type, bytes) {
        const body = Buffer.concat([Buffer.from(type), bytes]);
        const result = Buffer.alloc(body.length + 8);
        result.writeUInt32BE(bytes.length);
        body.copy(result, 4);
        result.writeUInt32BE(crc32(body), result.length - 4);
        return result;
    }
    const header = Buffer.alloc(13);
    header.writeUInt32BE(width);
    header.writeUInt32BE(height, 4);
    header.set([8, 6], 8);
    const stride = width * 4;
    const scanlines = Buffer.alloc((stride + 1) * height);
    for (let y = 0; y < height; y++) {
        pixels.copy(scanlines, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
    }
    return Buffer.concat([Buffer.from('89504e470d0a1a0a', 'hex'), chunk('IHDR', header),
        chunk('IDAT', deflateSync(scanlines)), chunk('IEND', Buffer.alloc(0))]);
}

export function noise(seed, x, y, z = 0) {
    let hash = seed ^ Math.imul(x, 0x632be59b) ^ Math.imul(y, 0x85157af5) ^ Math.imul(z, 0x9e3779b1);
    hash = Math.imul(hash ^ (hash >>> 15), 0x85ebca77);
    return ((hash ^ (hash >>> 13)) >>> 0) / 2 ** 32;
}

function samplePalette(colors, value) {
    const level = clamp(value, 0, colors.length - 1);
    const index = Math.floor(level);
    return mix(colors[index], colors[Math.min(index + 1, colors.length - 1)], level - index);
}

export function crystalPaint(face, x, y, seed, palette, settings) {
    const {width, height, style, shade, grain} = face;
    const u = (x + 0.5) / width;
    const v = (y + 0.5) / height;
    const detail = noise(seed + grain, x, y);
    const streak = noise(seed + grain, x, Math.floor(y / 3));
    if (style === 'oval_belly' || style === 'oval_bevel') {
        return ovalPaint(face, u, v, detail, streak, seed, palette, settings);
    }
    if (settings.fireGradient) {
        const variations = shade * 0.62 + (streak - 0.5) * 0.72 + (detail - 0.5) * 0.42;
        const rim = x === 0 ? 0.48 : 0;
        const level = style === 'tip' ? 5.2 + (1 - v) * 0.85 + variations * 0.58 + rim
            : style === 'side' ? 0.68 + (1 - v) ** 1.18 * 3.8 + variations + rim : 0.45;
        const glow = style === 'tip' ? settings.crystalEdges * (0.25 + 0.38 * (1 - v))
            : style === 'side' ? settings.crystalCore * clamp((0.42 - v) * 0.7, 0, 1) : 0;
        const color = samplePalette(palette, level);
        return [color, [...color, Math.round(255 * glow)]];
    }
    let level = 1 + shade;
    let light = 0;
    if (style === 'side') {
        const base = v ** 5;
        const ridge = x === 0 ? 1 : x === width - 1 ? 0.5 : 0;
        const veinCenter = 0.42 + 0.18 * Math.sin(4.4 * v + grain);
        const core = clamp(1 - Math.abs(u - veinCenter) * 2.15,0,1);
        const fleck = detail > 0.92 && streak > 0.47 ? 0.72 : 0;
        level += 3.3 * base + 1.65 * base * core + ridge * (0.42 + 0.73 * v)
            + (streak - 0.5) * 0.62 + fleck + (detail - 0.5) * 0.44;
        if (v > 0.65 && (base > 0.59 || ridge === 1 || core > 0.73)) {
            light = settings.crystalCore * clamp((v - 0.64) * (1.1 + core*1.78), 0, 0.94);
        } else if (ridge === 1 && (v < 0.11 || detail > 0.95)) {
            light = settings.crystalEdges * (v < 0.11 ? 0.4 : 0.19);
        }
    } else if (style === 'tip') {
        const highlight = (1 - v) * 1.32;
        const ridge = Math.min(u, 1 - u) < 0.2;
        const shoulder = v > 0.87 && shade > 0.43 ? 0.56 : 0;
        level += 1.87 + shade * 0.23 + highlight + shoulder + (ridge ? 0.54 : 0)
            + (streak - 0.47) * 0.71 + (detail - 0.5)*0.31;
        if (v < 0.18 || ridge && detail > 0.72) {
            light = settings.crystalEdges * (v < 0.18 ? 0.54 : 0.19);
        }
    }
    const color = samplePalette(palette, level);
    return [color, [...mix(palette[3], palette[6], clamp((level - 2) / 4, 0, 1)), Math.round(255 * light)]];
}

function ovalPaint(face, u, v, detail, streak, seed, palette, settings) {
    const belly = face.style === 'oval_belly';
    const edge = Math.min(u,1-u,v,1-v);
    const facet = face.shade * (belly ? 0.6 : 1.15);
    const rim = edge < 0.15 ? (0.15-edge)*6 : 0;
    const reflection = Math.max(0, 0.57 - Math.abs(u+v*0.42-0.68)*2.5);
    const level = (belly ? 1.7 : 3.75) + facet + rim + reflection
        + (detail-0.5)*0.65 + (streak-0.5)*0.4;
    let color = samplePalette(palette, level);
    let glow = settings.crystalEdges * (belly ? rim*0.46 : 0.36+rim*0.62);
    if (belly) {
        // Paint refracted bubble rims in the darker faces beneath the bright bevels.
        const phase = noise(seed+face.grain,2,7);
        const cx = 0.24+phase*0.49;
        const cy = 0.27+noise(seed+face.grain,3,2)*0.46;
        const radius = 1.2+phase*0.95;
        const dx = (u-cx)*face.width, dy = (v-cy)*face.height;
        const distance = Math.hypot(dx,dy);
        const outline = Math.max(0,1-Math.abs(distance-radius)/0.82);
        const highlight = dx < 0 && dy < 0 ? 1 : 0.56;
        color = mix(color, palette[5], outline*highlight);
        if (distance < radius) color = mix(color, palette[6], outline*highlight*0.46);
        glow = Math.max(glow, outline*highlight*0.75);
    }
    const alpha = Math.round(255 * clamp((belly ? 0.47 : 0.60) + rim * 0.30 + reflection * 0.14, 0, 0.95));
    return [[...color, alpha], [...mix(palette[4],palette[6],0.5),Math.round(alpha*clamp(glow,0,1))]];
}

function closestCrack(point, cracks) {
    let best = Infinity;
    for (const line of cracks) {
        for (let i = 1; i < line.length; i++) {
            const [ax, az] = line[i - 1];
            const [bx, bz] = line[i];
            const [dx, dz] = [bx - ax, bz - az];
            const t = clamp(((point[0] - ax) * dx + (point[2] - az) * dz) / (dx * dx + dz * dz), 0, 1);
            best = Math.min(best, Math.hypot(point[0] - ax - t * dx, point[2] - az - t * dz));
        }
    }
    return best;
}

export function rockPaint(face, x, y, seed, palette, settings, cracks) {
    // A world-space pattern continues from one stone or face onto the next.
    const [a, b, , d] = face.points;
    const u = (x + 0.5) / face.width;
    const v = (y + 0.5) / face.height;
    const point = a.map((value, i) => value + (b[i] - value) * v + (d[i] - value) * u);
    const block = point.map(value => Math.floor(value * 1.8));
    const strata = noise(seed, Math.floor(block[0] / 2), Math.floor(block[1] / 2), Math.floor(block[2] / 2));
    const speck = noise(seed + 915, ...block);
    const rim = face.style !== 'up' && y === 0 ? 0.46 + speck * 0.38 : 0;
    const chip = strata > 0.75 && speck > 0.57 ? 0.58 : 0;
    const level = face.shade + (strata - 0.45) * 1.72 + (speck - 0.5) * 0.94 + rim + chip;
    let color = samplePalette(palette.slice(0, 5), level);
    let light = 0;
    if (face.style !== 'down') {
        const shift = face.style === 'up' ? 0 : 0.13 * Math.round(Math.sin(point[1] * 3.1) * 1.5);
        const distance = closestCrack([point[0]+shift,point[1],point[2]-shift], cracks);
        const near = distance < settings.crackWidth * (0.82 + 0.38 * speck);
        if (near) {
            const hot = distance < settings.crackWidth * 0.45;
            light = settings.rockCracks * (hot ? 0.94 : 0.62);
            color = mix(color, palette[hot ? 6 : 5], hot ? 0.87 : 0.7);
        } else if (distance < settings.crackWidth * 2.05) {
            color = mix(color, palette[5], 0.27);
        } else if (speck > 0.992) {
            color = mix(color, palette[5], 0.35);
        }
    }
    return [color, [...mix(palette[5], palette[6], light), Math.round(255 * light)]];
}

export function packAtlas(faces, size, paint, label) {
    const base = image(size, size);
    const mask = image(size, size);
    const occupied = new Uint8Array(size * size);
    const order = [...faces].sort((a, b) =>
        Math.max(b.width, b.height) - Math.max(a.width, a.height) || b.width * b.height - a.width * a.height);
    for (const face of order) {
        const {width, height} = face;
        let slot;
        // Each island gets a one-texel gutter on all sides, including triangle islands.
        hunt: for (let v = 0; v <= size - height - 2; v++) {
            candidate: for (let u = 0; u <= size - width - 2; u++) {
                for (let y = 0; y < height + 2; y++) {
                    const start = (v + y) * size + u;
                    if (occupied.subarray(start,start+width+2).includes(1)) continue candidate;
                }
                slot = [u + 1, v + 1];
                break hunt;
            }
        }
        if (!slot) throw new Error(label + ': UV atlas full; increase size or reduce pixelsPerUnit');
        const [u, v] = slot;
        face.rect = [u, v, u + width, v + height];
        for (let y = -1; y <= height; y++) {
            for (let x = -1; x <= width; x++) {
                const index = (v + y) * size + u + x;
                occupied[index] = 1;
                const [color, glow] = paint(face, clamp(x, 0, width - 1), clamp(y, 0, height - 1));
                base.pixels.set([color[0], color[1], color[2], color[3] ?? 255], index * 4);
                mask.pixels.set(glow[3] ? glow : [0, 0, 0, 0], index * 4);
            }
        }
    }
    return {base, mask};
}

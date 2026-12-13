import {inflateSync} from 'node:zlib';
import {image, png} from './crystal-atlas.mjs';

const pulses = {
    ice_cluster: {brightness:[0.88,1], frames:[0,1], frametime:42},
    lightning_cluster: {brightness:[0.38,1,0.64], frames:[{index:0,time:31},1,2,1,{index:0,time:56},2], frametime:2},
    darkness_cluster: {brightness:[0.42,0.75,0.95], frames:[{index:0,time:70},1,2,1], frametime:13},
    ether_crystal_cluster: {
        brightness: [0.78, 0.87, 0.98],
        frames: [0, 1, 2, 1],
        frametime: 26
    },
    fire_cluster: {
        brightness: [0.83, 0.92, 1],
        frames: [{index: 1, time: 12}, {index: 0, time: 5}, {index: 2, time: 7},
            {index: 1, time: 10}, {index: 2, time: 4}, {index: 0, time: 7}],
        frametime: 8
    },
    water_cluster: {
        brightness: [0.85, 0.93, 1],
        frames: [{index: 0, time: 23}, {index: 1, time: 17}, {index: 2, time: 26}, {index: 1, time: 24}],
        frametime: 20
    }
};

function paeth(left, above, diagonal) {
    const prediction = left + above - diagonal;
    const a = Math.abs(prediction - left), b = Math.abs(prediction - above), c = Math.abs(prediction - diagonal);
    if (a <= b && a <= c) return left;
    return b <= c ? above : diagonal;
}

export function decodeMask(bytes, width, height) {
    if (bytes[24] !== 8 || bytes[25] !== 6 || bytes[28] !== 0) {
        throw new Error('Crystal glow needs a non-interlaced RGBA8 mask');
    }
    const idat = [];
    for (let offset = 8; offset < bytes.length;) {
        const length = bytes.readUInt32BE(offset);
        if (bytes.toString('ascii', offset + 4, offset + 8) === 'IDAT') {
            idat.push(bytes.subarray(offset + 8, offset + 8 + length));
        }
        offset += length + 12;
    }
    const rows = inflateSync(Buffer.concat(idat));
    const stride = width * 4;
    const pixels = Buffer.alloc(stride * height);
    for (let y = 0; y < height; y++) {
        const row = y * (stride + 1);
        const filter = rows[row];
        for (let x = 0; x < stride; x++) {
            const output = y * stride + x;
            const left = x >= 4 ? pixels[output - 4] : 0;
            const above = y > 0 ? pixels[output - stride] : 0;
            const diagonal = y > 0 && x >= 4 ? pixels[output - stride - 4] : 0;
            const predictor = [0, left, above, (left + above) >> 1];
            pixels[output] = rows[row + x + 1] + (filter === 4 ? paeth(left, above, diagonal) : predictor[filter]);
        }
    }
    return pixels;
}

export function pulseTexture(id, bytes, width, height) {
    const pulse = pulses[id];
    if (!pulse) return null;
    const original = decodeMask(bytes, width, height);
    const output = image(width, height * pulse.brightness.length);
    for (const [frame, brightness] of pulse.brightness.entries()) {
        const start = frame * original.length;
        original.copy(output.pixels, start);
        for (let pixel = 0; pixel < original.length; pixel += 4) {
            for (let channel = 0; channel < 3; channel++) {
                output.pixels[start + pixel + channel] = Math.round(original[pixel + channel] * brightness);
            }
        }
    }
    return {
        png: png(output),
        metadata: {animation: {width, height, frametime: pulse.frametime, frames: pulse.frames, interpolate: true}}
    };
}

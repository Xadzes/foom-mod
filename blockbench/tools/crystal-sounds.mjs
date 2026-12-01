import fs from 'node:fs';
import path from 'node:path';

// Offline masters. Convert these mono WAV files to Vorbis before packaging the mod.
const output = process.argv[2];
if (output === '--fix-vlc') {
    for (const file of process.argv.slice(3)) removeEmptyEndPacket(file);
    process.exit(0);
}
if (!output) throw new Error('Usage: node blockbench/tools/crystal-sounds.mjs <wav-output-directory> | --fix-vlc <ogg files>');

function removeEmptyEndPacket(file) {
    const bytes = fs.readFileSync(file);
    let previous, last;
    for (let offset = 0; offset < bytes.length;) {
        if (bytes.toString('ascii', offset, offset + 4) !== 'OggS') throw new Error('Invalid Ogg page in ' + file);
        previous = last;
        last = offset;
        const segmentCount = bytes[offset + 26];
        const sizes = bytes.subarray(offset + 27, offset + 27 + segmentCount);
        offset += 27 + segmentCount + sizes.reduce((sum, size) => sum + size, 0);
    }
    // VLC writes a zero-byte Vorbis packet in a separate EOS page. Minecraft's JOrbis decoder rejects it.
    if (previous === undefined || bytes.length - last !== 28 || bytes[last + 5] !== 4
            || bytes[last + 26] !== 1 || bytes[last + 27] !== 0
            || bytes.readBigInt64LE(last + 6) !== bytes.readBigInt64LE(previous + 6)
            || bytes.readUInt32LE(last + 14) !== bytes.readUInt32LE(previous + 14)) return;
    const audio = bytes.subarray(0, last);
    audio[previous + 5] |= 4;
    audio.writeUInt32LE(0, previous + 22);
    let crc = 0;
    for (const byte of audio.subarray(previous)) {
        crc ^= byte << 24;
        for (let bit = 0; bit < 8; bit++) crc = (crc << 1) ^ ((crc >>> 31) ? 0x04c11db7 : 0);
    }
    audio.writeUInt32LE(crc >>> 0, previous + 22);
    fs.writeFileSync(file, audio);
}
const frequency = 44100;
const tau = 2 * Math.PI;
const tone = (t, hz) => Math.sin(tau * t * hz);
const clamp = (x, min, max) => Math.min(max, Math.max(min, x));
const endToEnd = (t, length, attack, release) => Math.min(1, t / attack, Math.max(0, length - t) / release);
const ring = (t, hz, decay) => t < 0 ? 0 : tone(t, hz) * Math.exp(-t * decay) * Math.min(1, t * 850);

function noiseSource(seed) {
    let low = 0, last = 0;
    return () => {
        seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0;
        const white = seed / 0x80000000 - 1;
        low += (white - low) * 0.055;
        const high = (white - last) * 0.5;
        last = white;
        return {white, low, high};
    };
}

function crackles(t, events, {white, high}) {
    let sample = 0;
    for (const [start, strength, pitch] of events) {
        const age = t - start;
        if (age < 0 || age > 0.11) continue;
        sample += strength * (0.68 * high + 0.22 * white + ring(age, pitch, 72)) * Math.exp(-age * 80);
    }
    return sample;
}

const etherAmbient = t => {
    const hum = 0.60 * tone(t, 138.6) + 0.27 * tone(t, 207.8) + 0.18 * tone(t, 140.3);
    const overtone = ring(t - 0.28, 823, 2.6) * 0.24 + ring(t - 0.72, 1109, 3.9) * 0.17
        + ring(t - 1.24, 1395, 4.5) * 0.13;
    return hum * (0.45 + 0.16 * tone(t, 1.2)) + overtone;
};
const etherHit = (t, {high}) => 0.45 * ring(t, 874, 15) + 0.23 * ring(t, 1426, 12)
    + 0.14 * ring(t, 2073, 26) + 0.23 * high * Math.exp(-t * 210);
const etherBreak = (t, noise) => crackles(t, [[0, 0.57, 1780], [0.034, 0.4, 2250],
        [0.077, 0.22, 2800], [0.12, 0.12, 3100]], noise)
    + 0.46 * ring(t, 390, 5.2) + 0.18 * ring(t - 0.015, 592, 4.8)
    + 0.20 * ring(t - 0.055, 938, 4.8) + 0.12 * ring(t - 0.12, 1675, 7.6);
const fireAmbient = (t, noise) => (0.33 * tone(t, 91) + 0.19 * tone(t, 124) + 0.36 * noise.low)
    * (0.51 + 0.13 * tone(t, 1.6)) + crackles(t,
    [[0.15, 0.34, 660], [0.48, 0.42, 965], [0.58, 0.21, 437], [1.01, 0.31, 543],
        [1.37, 0.5, 810], [1.56, 0.2, 517], [1.83, 0.35, 930]], noise);
const fireHit = (t, noise) => crackles(t, [[0, 0.64, 734], [0.027, 0.2, 1170]], noise)
    + 0.36 * ring(t, 255, 31) + 0.22 * ring(t, 1040, 46)
    + (noise.white * 0.36 + noise.low * 0.23) * Math.exp(-t * 17);
const fireBreak = (t, noise) => crackles(t, [[0, 0.63, 795], [0.042, 0.45, 1220],
        [0.103, 0.26, 620], [0.174, 0.14, 515]], noise)
    + 0.34 * ring(t, 192, 7.5) + 0.27 * ring(t, 1225, 14)
    + (noise.white * 0.19 + noise.low * 0.67) * Math.exp(-t * 5.2);

const clips = [
    ['ether/ambient', 2.45, 0.28, 0.15, 0.61, etherAmbient],
    ['ether/hit', 0.38, 0.55, 0.002, 0.07, etherHit],
    ['ether/break', 1.05, 0.72, 0.003, 0.14, etherBreak],
    ['fire/ambient', 2.22, 0.32, 0.13, 0.44, fireAmbient],
    ['fire/hit', 0.33, 0.58, 0.002, 0.07, fireHit],
    ['fire/break', 0.96, 0.74, 0.002, 0.12, fireBreak]
];
for (const [index, [name, length, ceiling, attack, release, shape]] of clips.entries()) {
    const samples = new Float32Array(Math.round(length * frequency));
    const noise = noiseSource(713 + 151 * index);
    let max = 0;
    for (let frame = 0; frame < samples.length; frame++) {
        const t = frame / frequency;
        const value = shape(t, noise()) * endToEnd(t, length, attack, release);
        samples[frame] = value;
        max = Math.max(max, Math.abs(value));
    }
    const wav = Buffer.alloc(44 + samples.length * 2);
    wav.write('RIFF', 0); wav.writeUInt32LE(wav.length - 8, 4); wav.write('WAVEfmt ', 8);
    wav.writeUInt32LE(16, 16); wav.writeUInt16LE(1, 20); wav.writeUInt16LE(1, 22);
    wav.writeUInt32LE(frequency, 24); wav.writeUInt32LE(frequency * 2, 28);
    wav.writeUInt16LE(2, 32); wav.writeUInt16LE(16, 34);
    wav.write('data', 36); wav.writeUInt32LE(samples.length * 2, 40);
    samples.forEach((value, frame) => wav.writeInt16LE(Math.round(clamp(value / max * ceiling, -1, 1) * 32767), 44 + frame * 2));
    const file = path.join(output, name + '.wav');
    fs.mkdirSync(path.dirname(file), {recursive: true});
    fs.writeFileSync(file, wav);
}

import fs from 'node:fs';
import path from 'node:path';
import {randomUUID} from 'node:crypto';
import {pathToFileURL} from 'node:url';
import {visitProject} from './model-import.mjs';

const channels = new Set(['position','rotation','scale']);
const modes = new Set(['linear','step','catmullrom']);
const loops = new Set(['once','hold','loop']);
const numeric = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i;

function requireThat(condition, context, message) {
    if (!condition) throw new Error(context + ': ' + message);
}

export function compileAnimations(project, file, prefix = '') {
    const groups = new Map();
    const roots = new Set();
    visitProject(project, file, {
        group(group, node, parent) {
            const binding = parent === undefined ? '' : parent ? parent+'/'+group.name : group.name;
            if (parent === undefined) roots.add(group.name);
            groups.set(group.uuid,binding);
            return binding;
        }
    }, true);
    requireThat(roots.size === 1, file, 'use one project root for animation bindings');
    requireThat(Array.isArray(project.animations ?? []), file, 'invalid animations list');
    const identifiers = new Set(), uuids = new Set();
    const clips = (project.animations ?? []).map(animation => {
        const {name,uuid,length} = animation;
        const context = file + '/' + name;
        requireThat(typeof name === 'string' && /^[a-zA-Z0-9_.-]+$/.test(name) && !identifiers.has(name),
            context, 'invalid or duplicate clip name');
        requireThat(!uuid || !uuids.has(uuid), context, 'duplicate clip UUID');
        identifiers.add(name);
        if (uuid) uuids.add(uuid);
        requireThat(Number.isFinite(length) && Number.isFinite(Math.fround(length)) && Math.fround(length) > 0,
            context, 'expected a positive clip length in seconds');
        const loop = animation.loop ?? 'once';
        requireThat(loops.has(loop),context,'unsupported playback mode '+loop);
        requireThat(!animation.override && !['anim_time_update','blend_weight','start_delay','loop_delay']
            .some(key => String(animation[key] ?? '').trim()), context, 'unsupported Blockbench timing or override expression');
        const tracks = [];
        for (const [uuid,animator] of Object.entries(animation.animators ?? {})) {
            const binding = groups.get(uuid);
            const location = context + '/' + (binding || animator.name || uuid);
            requireThat(binding !== undefined && animator.type === 'bone',location,'unknown group or unsupported animator');
            requireThat(!animator.rotation_global && !animator.quaternion_interpolation,location,'expected local Euler rotation');
            requireThat(Array.isArray(animator.keyframes ?? []),location,'invalid keyframes list');
            if (!animator.keyframes?.length) continue;
            if (prefix && !binding.startsWith(prefix+'/')) continue;
            const target = prefix ? binding.slice(prefix.length+1) : binding;
            requireThat(target.length,location,'the project wrapper has no in-game pose');
            const byChannel = new Map();
            for (const frame of animator.keyframes) {
                const key = location+'/'+frame.channel+'@'+frame.time;
                requireThat(channels.has(frame.channel),key,'unsupported channel');
                const interpolation = frame.interpolation ?? 'linear';
                requireThat(modes.has(interpolation),key,'unsupported interpolation '+interpolation);
                requireThat(Number.isFinite(frame.time) && frame.time >= 0 && frame.time <= length,key,'invalid keyframe time');
                requireThat(frame.data_points?.length === 1,key,'expected exactly one XYZ value; pre/post is unsupported');
                const point = frame.data_points[0];
                const value = ['x','y','z'].map(axis => {
                    const source = point[axis];
                    requireThat(typeof source === 'number' || typeof source === 'string' && numeric.test(source.trim()),
                        key,'expected a numeric '+axis+' without expressions');
                    const number = Number(source);
                    requireThat(Number.isFinite(Math.fround(number)) && Math.abs(number) <= 1e6
                        && (frame.channel !== 'scale' || number >= 1e-5),key,'invalid '+axis+' value');
                    return frame.channel === 'rotation' ? number*Math.PI/180 : number;
                });
                if (!byChannel.has(frame.channel)) byChannel.set(frame.channel,[]);
                byChannel.get(frame.channel).push({time:Math.fround(frame.time),value,interpolation});
            }
            for (const [channel,keys] of byChannel) {
                keys.sort((a,b)=>a.time-b.time);
                requireThat(keys.every((key,i)=>!i || key.time > keys[i-1].time),location+'/'+channel,'duplicate keyframe time');
                tracks.push({target,channel,keys});
            }
        }
        requireThat(prefix || tracks.length, context, 'clip has no tracks');
        return {name,length:Math.fround(length),loop,tracks};
    }).filter(clip=>clip.tracks.length);
    if (prefix && !clips.length) throw new Error(file+': no animation tracks under '+prefix);
    return {format:'foom:visual_clips/1',clips};
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) {
    const [, , input, output, prefix] = process.argv;
    if (!input || !output?.endsWith('.json')) throw new Error('Usage: node blockbench/tools/animations.mjs input.bbmodel output.json [group-prefix]');
    const baked = compileAnimations(JSON.parse(fs.readFileSync(input,'utf8')),input,prefix);
    if (!baked.clips.length) throw new Error(input+': project has no clips');
    fs.mkdirSync(path.dirname(output),{recursive:true});
    const temporary = output+'.'+randomUUID()+'.tmp';
    try {
        fs.writeFileSync(temporary,JSON.stringify(baked)+'\n',{flag:'wx'});
        fs.renameSync(temporary,output);
    } finally {
        fs.rmSync(temporary,{force:true});
    }
}

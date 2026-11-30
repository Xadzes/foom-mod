import assert from 'node:assert/strict';
import {test} from 'node:test';
import {compileAnimations} from './animations.mjs';

function project() {
    return {
        meta:{format_version:'5.0',model_format:'free'},
        groups:[{uuid:'root',name:'root'},{uuid:'head',name:'head'},{uuid:'jaw',name:'left_jaw'}],
        elements:[],
        outliner:[{uuid:'root',children:[{uuid:'head',children:[{uuid:'jaw',children:[]}]}]}],
        animations:[{name:'bite',uuid:'bite-id',loop:'loop',length:1,animators:{
            head:{type:'bone',name:'head'},
            jaw:{type:'bone',name:'left_jaw',keyframes:[
                {time:1,channel:'position',data_points:[{x:'-2.5',y:'0',z:'3e-1'}],interpolation:'step'},
                {time:0,channel:'position',data_points:[{x:0,y:0,z:0}],interpolation:'catmullrom'},
                {time:0.5,channel:'rotation',data_points:[{x:90,y:-180,z:270}]},
                {time:0,channel:'scale',data_points:[{x:1.2,y:0.7,z:1}]}
            ]}
        }}]
    };
}

test('Blockbench animation UUIDs resolve nested paths and sorted channels with correct units', () => {
    const source = project();
    const snapshot = JSON.stringify(source);
    const {clips:[clip]} = compileAnimations(source,'foom.bbmodel','head');
    assert.equal(clip.loop,'loop');
    assert.deepEqual(clip.tracks.map(track=>track.target),['left_jaw','left_jaw','left_jaw']);
    assert.deepEqual(clip.tracks[0].keys,[
        {time:0,value:[0,0,0],interpolation:'catmullrom'},
        {time:1,value:[-2.5,0,0.3],interpolation:'step'}
    ]);
    assert.deepEqual(clip.tracks[1].keys[0].value,[Math.PI/2,-Math.PI,1.5*Math.PI]);
    assert.deepEqual(clip.tracks[2].keys[0].value,[1.2,0.7,1]);
    assert.equal(JSON.stringify(source),snapshot);
    assert.throws(()=>compileAnimations(source,'foom.bbmodel','segment'),/no animation tracks under segment/);
});

test('unsupported animation data fails with a location', () => {
    const cases = [
        [(a,k)=>k[0].interpolation='bezier',/left_jaw\/position@1: unsupported interpolation bezier/],
        [(a,k)=>k[0].data_points[0].x='query.anim_time',/expected a numeric x/],
        [(a,k)=>k[0].time=-1,/invalid keyframe time/],
        [(a,k)=>k[0].time=0,/duplicate keyframe time/],
        [(a,k)=>k[0].data_points.push({x:0,y:0,z:0}),/pre\/post is unsupported/],
        [(a,k)=>k[3].data_points[0].x=0,/invalid x value/],
        [(a,k)=>a.animators.jaw.rotation_global=true,/expected local Euler rotation/],
        [a=>a.animators.jaw.quaternion_interpolation=true,/expected local Euler rotation/],
        [a=>a.animators.missing=a.animators.jaw,/unknown group or unsupported animator/],
        [a=>a.start_delay='1',/unsupported Blockbench timing/],
        [a=>a.length='1',/positive clip length/],
        [a=>a.loop='reverse',/unsupported playback mode reverse/]
    ];
    for (const [edit, expected] of cases) {
        const p = project();
        const [a] = p.animations;
        edit(a,a.animators.jaw.keyframes);
        assert.throws(()=>compileAnimations(p,'foom.bbmodel'),expected);
    }
});

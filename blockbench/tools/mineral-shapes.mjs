import {createHash} from 'node:crypto';
import {noise} from './crystal-atlas.mjs';

// Each section is [x,y,z, radius X, radius Z]. A zero radius closes a tip.
// Order around Y is clockwise from above. Keep the same phase across each loft.
export function shape(element, variant) {
    const meshes = [];
    let seed = 113 + 317 * variant;
    const random = () => noise(129, seed++, 31);
    const delta = variant === 1 ? -1 : variant === 2 ? 1 : 0;
    function loft(name, sides, rings, texture = 0, angle = random()*1.7) {
        const vertices = {}, faces = {};
        const uuid = createHash('sha256').update(element+variant+name+meshes.length).digest('hex')
            .replace(/^(.{8})(.{4})(.{4})(.{4})(.{12}).*$/, '$1-$2-$3-$4-$5');
        const vertex = point => {
            const id = 'v'+Object.keys(vertices).length;
            vertices[id] = point.map(v => +v.toFixed(5));
            return id;
        };
        function face(keys) {
            const x = 16*(name==='olivine'||name==='vent'?3:Math.floor(random()*3)), y = 16*Math.floor(random()*4);
            const coords = keys.length === 4 ? [[1,15],[1,1],[15,1],[15,15]] : [[1,15],[8,1],[15,15]];
            const uv = Object.fromEntries(keys.map((k,i)=>[k,[x+coords[i][0],y+coords[i][1]]]));
            faces['f'+Object.keys(faces).length] = {vertices:keys,texture,uv};
        }
        let prev;
        const weights = Array.from({length:sides},()=>0.83+0.17*random());
        for (const [x,y,z,r,d=r] of rings) {
            const ring = !r ? [vertex([x,y,z])] : weights.map((w,i)=>{
                const a = angle+i*Math.PI*2/sides;
                return vertex([x+w*r*Math.cos(a),y,z+w*d*Math.sin(a)]);
            });
            if (prev) for (let i=0;i<sides;i++) {
                const j=(i+1)%sides;
                if (prev.length===1) face([prev[0],ring[i],ring[j]]);
                else if (ring.length===1) face([prev[i],ring[0],prev[j]]);
                else face([prev[i],ring[i],ring[j],prev[j]]);
            }
            if (r && (!prev || y===rings.at(-1)[1])) {
                const middle=vertex([x,y,z]);
                for(let i=0;i<sides;i++){
                    const tri=[middle,ring[i],ring[(i+1)%sides]];
                    face(prev ? tri.reverse() : tri);
                }
            }
            prev=ring;
        }
        meshes.push({type:'mesh',name:name+'_'+meshes.length,uuid,origin:[0,0,0],vertices,faces});
    }
    const rock=(x,z,r,h,d=r)=>loft('matrix',6,[[x,0,z,r,d],[x+.22,h,z,r*.72,d*.72]],1);
    const base = {ether:[4,1.6],fire:[7.6,3],water:[5.5,2],earth:[7.8,3.8],ice:[6,1.5],lightning:[5,2.4],darkness:[6.8,2]}[element];
    rock(8,8,...base,base[0]*.85);
    for(let i=0;i<5+delta;i++){
        const a=i*2.4+variant*.87;
        rock(8+4.9*Math.cos(a),8+4.8*Math.sin(a),1.4+random()*1.35,.8+random()*base[1]*.83);
    }
    const gem=(x,y,z,r)=>loft('lattice',4,[[x,y-r*1.6,z,0],[x,y,z,r],[x,y+1.6*r,z,0]]);
    switch(element){
    case 'ether':
        gem(8+delta*.6,8.6,8,4);
        for(let i=0;i<5+delta;i++){
            const a=i*2.4+variant*.7;
            gem(8+5.6*Math.cos(a),4+(i*3.7)%9,8+5.4*Math.sin(a),.85+random()*.91);
        }
        break;
    case 'fire':
        for(const [x,z,r,h,dx,dz] of [[6,7,3.65,13.8+delta,-2,-1],[10,8,3.4,10.8-delta,2.7,1],
            [6,11,2.2,8,1,2],[4,8,2,9+delta,-2,1],[10,5,2.2,8,2,-2]].slice(0,4+delta)){
            loft('fracture',5,[[x,1,z,r],[x+dx*.7,h-2,z+dz*.7,r*.91],[x+dx+delta*.45,h+random()*.7,z+dz,r*.22]]);
        }
        loft('vent',4,[[8,2,10,1.65],[8,10,9,1.1],[8.6,13,9,0]]);
        loft('crust',5,[[9,1,11,3.5],[10.5,4,11.8,3.1],[11.3,6,12,1.5]],1);
        loft('crust',4,[[4,1,9,3],[3,5,10,2.5],[2,7,10,.5]],1);
        break;
    case 'water':
        for(let i=0;i<3+Math.max(0,delta);i++){
            const x=[7-delta,4.7,10,8][i], z=[7,9,10,12][i],h=[13.5+delta,9-3*delta,10+delta,7][i],s=i===1||i===0&&delta<0?-1:1;
            loft('current',6,[[x,1,z,1.9],[x-s*1.3,h*.45,z,1.55],[x+s*1.1,h*.72,z-.6,1.24],
                [x+s*2.35,h-1.1,z,1.63],[x+s*2.4,h,z,.66]]);
            if(i!==3) loft('bud',5,[[x-s,h*.31,z,.91],[x+s*1.9,h*.44,z+1,1.14],
                [x+s*3,h*.69,z+1,1.25],[x+s*2.8,h*.74,z+1,.53]]);
        }
        break;
    case 'earth':
        loft('stratum',7,[[7.5,2,8,7.2,5.3],[7,5.5,8,6.7,5.3],[6.7,6,8,5.1,4]],1);
        loft('geode',5,[[6,4,7,4.3],[5.3,7,7,4.6],[6.5,9+delta,7,2.8]]);
        for(let i=0;i<4;i++){
            const x=6+1.6*i,z=10.4-0.18*i;
            loft('olivine',4,[[x,4,z,1.39],[x+.43,6+random()*1.7,z,1.1],[x+.83,7.9+random()*1.8,z,0]]);
        }
        for(let i=0;i<4+delta;i++){
            const a=i*1.7+.3,h=4+random()*3;
            const x=8+4.4*Math.cos(a),z=8+4.4*Math.sin(a);
            loft('inclusion',5,[[x,1,z,2.1],[x,h-1,z,2.6],[x+.6,h,z,1.52]]);
        }
        break;
    case 'ice':
        for(let i=0;i<7+delta;i++){
            let a=i*2.4+.2, spread=i===0?1:6+random()*1.5;
            let x=Math.cos(a)*spread,z=Math.sin(a)*spread,h=i===0?15.7:8+random()*6;
            loft('blade',4,[[8+x*.27,1,8+z*.27,1.8,.56],[8+x*.65,h*.66,8+z*.65,2.05,.48],
                [8+x,h,8+z,0]],0,a+Math.PI*.5);
        }
        break;
    case 'lightning':
        loft('bolt',4,[[8,1,8,2.3],[10,6,8,1.6],[6.7,8,8,1.3],[10+delta,13,8,1],[11+delta,15.9,8,0]]);
        for(let i=0;i<4+delta;i++){
            let a=3.1+i*1.51+.16*delta,x=Math.cos(a),z=Math.sin(a),h=i===0?13.5+delta:9.5+random()*2.9;
            loft('fork',4,[[8,2,8,1.24],[8+5*x,4.5+i*.38,8+5*z,1.26],[8+(2.6+i*.28)*x,7,8+3*z,.94],
                [8+6*x,h-2,8+6*z,.71],[8+7*x,h,8+7*z,0]]);
        }
        break;
    case 'darkness':
        gem(8,6,8,2.2);
        for(let i=0;i<5+delta;i++){
            const a=i*2*Math.PI/(5+delta)+variant*.35+.27,x=Math.cos(a),z=Math.sin(a),h=10.4-3.8*z+random();
            const p=(r,y,w)=>[8+x*r,y,8+z*r,w,w*.69];
            loft('talon',5,[p(3,1,2.3),p(5.3,h*.49,2.3),p(4.8,h*.82,1.42),p(1.1+random()*1.4,h,0)],0,a);
        }
    }
    return meshes;
}

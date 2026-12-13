import {createHash} from 'node:crypto';
import {cross,normalized} from './crystal-preview.mjs';
import {noise} from './crystal-atlas.mjs';

export const uuid=s=>createHash('sha256').update(s).digest('hex').replace(/^(.{8})(.{4})(.{4})(.{4})(.{12}).*$/,'$1-$2-$3-$4-$5');
const TAU=Math.PI*2,C=Math.cos,S=Math.sin;
const lerp=(a,b,t)=>a.map((x,i)=>x+t*(b[i]-x));
const offset=(p,d,r)=>p.map((x,i)=>x+r*d[i]);

export function shape(e,v){
    const asc=e==='ascended_ether', kind=asc?'ether':e;
    let seed=110+v*197;
    const rnd=()=>noise(711,seed++,3);
    const elements=[],d=[0,-1,1][v];
    // Loft closed sections in a frame perpendicular to the growth vector.
    // The local Z axis points toward the viewer in the reference view.
    function loft(group,name,n,sections,tex=0,tile=0,axis=[0,1,0],phase=rnd()*2){
        const u=normalized(cross(axis,Math.abs(axis[2])>.94?[1,0,0]:[0,0,1])),w=cross(u,axis);
        const vertices={},faces={},weights=Array.from({length:n},()=>1-rnd()*(tex?.14:.05));
        const point=p=>{
            const key='v'+Object.keys(vertices).length;
            vertices[key]=p.map(x=>+x.toFixed(5));
            return key;
        };
        function face(ids,coords,i,cap=false){
            const panel=typeof tile==='function'?tile(i,cap):tile;
            const x=32*(panel%4), y=64*Math.floor(panel/4);
            const uv=Object.fromEntries(ids.map((id,j)=>[id,[x+1+coords[j][0]*30,y+1+coords[j][1]*62]]));
            faces['f'+Object.keys(faces).length]={vertices:ids,texture:tex,uv};
        }
        let last,oldY;
        for(const [k,[p,r,t,depth=r]] of sections.entries()){
            const ring=r?weights.map((m,i)=>{
                const a=phase+TAU*i/n;
                return point(offset(offset(p,u,C(a)*r*m),w,S(a)*depth*m));
            }):[point(p)];
            const y=1-t;
            for(let i=0;i<n;i++){
                const j=(i+1)%n;
                if(last){
                    if(last.length===1)face([last[0],ring[i],ring[j]],[[.5,oldY],[0,y],[1,y]],i);
                    else if(!r)face([last[i],ring[0],last[j]],[[0,oldY],[.5,y],[1,oldY]],i);
                    else face([last[i],ring[i],ring[j],last[j]],[[0,oldY],[0,y],[1,y],[1,oldY]],i);
                }
                if(r&&(k===0||k===sections.length-1)&&i>0&&i<n-1){
                    const order=k?[0,j,i]:[0,i,j];
                    face(order.map(l=>ring[l]),order.map(l=>[.5+.47*C(TAU*l/n),.5+.46*S(TAU*l/n)]),i,true);
                }
            }
            last=ring;oldY=y;
        }
        const id=name+'_'+elements.length;
        elements.push({type:'mesh',name:id,uuid:uuid(e+v+id),group,origin:[0,0,0],vertices,faces});
    }
    function spike(a,b,r,group='Crown',tile=0,n=5,tip=.27,name='prism'){
        const dir=normalized(b.map((x,i)=>x-a[i]));
        const q=Math.floor(rnd()*3);
        loft(group,name,n,[[a,r*.89,0],[lerp(a,b,1-tip),r,1-tip],[b,0,1]],0,
            tile||((i)=>((i+q)%4)),dir);
    }
    function stone(x,z,y,h,r,depth,group='Matrix',tile=0,n=6,dx=0){
        const q=Math.floor(rnd()*3);
        loft(group,'stratum',n,[[[x,y,z],r,0,depth],[[x+dx,y+h,z],r*(group==='Matrix'?.67:.84),1,depth*.79]],1,
            tile||((i,cap)=>cap?3:(i+q)%3),undefined,.31+rnd()*.54);
    }
    function shard(x,y,z,r){
        loft('Suspended','shard',4,[[[x-.32*r,y-1.6*r,z],0,0],[[x,y,z],r,.48],[[x+.32*r,y+1.6*r,z],0,1]],0,1);
    }
    const bowl=['earth','water','darkness'].includes(kind),ice=e==='ice';
    const h=bowl?3:ice?1.55:2.55;
    stone(8,8,0,h,6.8,6.35,'Matrix',0,10);
    for(let i=0;i<10+v;i++){
        const a=TAU*(i+.22*v)/(10+v), x=8+5.25*C(a),z=8+5.1*S(a);
        const height=Math.min(e==="water" && z>11?3.72:16,h*(.48+.85*rnd())+(bowl?.91:0));
        stone(x,z,0,height,2.1+rnd()*.85,2.37,'Matrix',0,5);
        if(ice){
            stone(x,z,height-.33,.55,2,1.84,'Details',4,5);
            if(i%2===0)spike([x+1.84*C(a),height,z+1.84*S(a)],[x+2.1*C(a),.12,z+2.1*S(a)],.31,'Details',5,4,.72,'icicle');
        }
        if((e==='earth'||e==='water')&&i%3===0){
            stone(x,z,height-.3,.5,1.8,1.55,'Details',4,5);
            for(let j=0;j<2;j++)stone(x+1.32*C(a+j*.42),z+1.32*S(a+j*.42),height-1.35+j*.42,1.48-j*.42,.36,.33,'Details',4,4);
        }
    }
    const root=(x,z)=>[x,h-.85,z];
    const main=(x,z,X,Y,Z,r,t=0,n=6,f=.26)=>spike(root(x,z),[X,Y,Z],r,'Crown',t,n,f);
    switch(kind){
    case 'ether':
        main(7.5,6.9,12.25+d,15.55,6.1+d,2.85-.24*d,0,6,.22);
        main(9.55,9.25,2.2,11.1+1.6*d,10.15-d,2.22,0,6,.23);
        if(v)main(7,6,4.7,9+d,3.8,1.52);
        if(v===2)main(9,8,13.55,8.5,11,1.1);
        for(let i=0;i<4+(asc?4:0);i++){
            const a=[3.4,3.8,.33,.79,2,4.7,1.3,5.6][i]+v*.14;
            shard(8+6*C(a),[12,13,7.8,6,10,8,7,10][i]+v*.16+(asc?1:0),8+5*S(a),i%2?.43:.84);
        }
        for(let i=0;i<5;i++){
            const a=i*1.25+v;
            stone(8+4*C(a),8+4*S(a),1.6,2+rnd()*1.7,1.54,1.46,'Shell',0,5);
        }
        loft('Details','seal',4,[[[8,1.8,14],0,0],[[8,1.8,15.2],1.27,.5],[[8,1.8,15.88],0,1]],0,1,[0,0,1],0);
        break;
    case 'fire':
        main(5.8,7,3.75+d,15.45,5.9,2.73,0,6,.16);
        main(8.35,8,8.6-d,13.65+d,8.5,1.65,4,5,.24);
        main(10.3,8.4,14.05,10.45-d,9.4,2.05,0,5,.18);
        main(7.4,10.7,6+d,7.75,13.5,1.98,5,5,.17);
        main(9.1,5.6,10.8,11.7+d,3.6,1.81);
        for(const [x,z,r] of [[3,11,1.6],[10,12,1.91],[13,6,1.55]])stone(x,z,0,4.32,r,1.95,'Shell',0,5,-.4);
        if(v!==1)main(5.9,9.1,4.7,9.1,10.65,1.4);
        if(v===2)main(11,7,13,8,4,1.3,4);
        break;
    case 'lightning': {
        function branch(points,r){
            for(let k=1;k<points.length;k++){
                const a=points[k-1],b=points[k],dir=normalized(b.map((x,i)=>x-a[i]));
                if(k===points.length-1)spike(a,b,r,'Crown',0,5,.61,'fork');
                else loft('Crown','conductor',5,[[offset(a,dir,-.38),r,0],[offset(b,dir,.44),r*.9,1]],0,1,dir);
            }
        }
        main(7.45,7.4,10.85+d,15.8,6.55,2.04,0,5,.36);
        branch([root(6,8),[4,6+d,9],[3,9,8],[4,11.6+d,8]],.94);
        branch([[3,8.7,8],[1.3,10,7],[1.86,12.33,6]],.72);
        branch([root(9,9),[11.8,5,10],[12.3,7+d,10],[15.42,8.9+d,9]],.9);
        if(v)branch([root(8,6),[6,6,4],[7,10+d,2]],.84);
        if(v===2)branch([root(7,10),[8,5,12],[6,7,14]],.68);
        break;
    }
    case 'water':
        for(let i=0;i<5;i++)stone(3.2+i*2.23,4.45-Math.sin(i*.8)*1.46,1.6,5.25+4.3*S(i*.91+v*.21),2.24,2.15,'Shell',0,6,.45);
        stone(8,8,2.58,1.32,5.7,5.52,'Effects',5,10);
        for(const x of [6+d,10.1+d*.5]){
            stone(x,14.01,.14,3.88,1.36,1.88,'Effects',6,6);
            stone(x,14.15,.03,.35,1.7,1.52,'Effects',5,6);
        }
        main(8,7.25,10.45+d,15.21,6.3,2.63);
        main(6.7,8.2,4.35,9.3+d,9.6,1.58);
        main(10,8.3,12.5,8.76-d,9,1.24);
        if(v)main(7,7,6.1,11,5,1.48);
        if(v===2)main(8,9,8.3,7,11,1);
        for(let i=0;i<5;i++)shard(8+(i%2?1:-1)*(5+rnd()),6+rnd()*7,4+rnd()*7,.21+rnd()*.28);
        break;
    case 'darkness':
        for(const [x,z,y,H,r,dx] of [[4,5,2,4,2,0],[8,3,1,5,2,1],[11,4,2,8,2.7,1],[13,6,2,7,2.4,.4],[13,5,8,4,2.38,-1],[12,4,11,2.7,2.24,-2],[10,4,13,1.65,2,-2.46]]){
            stone(x,z,y,H,r,2.4,'Shell',0,6,dx+d*.36);
        }
        main(8,8,10+d,12.9,7.65,1.94,0,5,.39);
        main(6,7,5.48,10.45+d,6,1.58,0,5,.41);
        main(6,9,3,7.53,10,1.28);
        if(v!==1)main(10,9,12,8.1,9.7,1.12);
        if(v===2)main(7,10,6.8,7,12,1.25);
        shard(2.7,10+d,7,.6);shard(5.4,12.55,6,.8);shard(2.1,7,11,.38);
        break;
    case 'earth':
        for(const [x,z,H] of [[3,6,8],[5,4,11],[8,3,12],[11,4,7],[13,7,6],[12,11,4],[3,10,4]]){
            stone(x,z,1,H*.57,2.69,2.36,'Shell');
            stone(x,z,H*.49,H*.54+1,2.42,2.46,'Shell',0,5,.95);
            stone(x+.3,z,H*1.03+.63,.59,2.05,1.96,'Details',4,4);
        }
        main(9.45,7.3,12+d,14.64,6.35,1.95);
        main(7.22,9,5.73-d,11.35+d,10.23,1.95,4);
        main(7,6,7.9,13.6-d,5.46,1.47,5);
        main(10,9,12.7,8.5,11,1.21);
        if(v!==1)main(5,8,3.64,9.25,7,1.16);
        if(v===2)main(9,9,9,9.75,12,1.25,4);
        break;
    case 'ice':
        main(8,7.7,10.67+d,15.77,6.34,1.86,0,5,.42);
        main(7,7,5.24,12.6+d,4.46,1.51,0,5,.38);
        main(7.6,9,3.24,10.52-d,11.64,1.28,0,5,.49);
        if(v)main(9,8,13,12,10,1.3,0,5,.5);
        if(v===2)main(8,8,7,13,11.3,1.15);
        for(let i=0;i<14+v;i++){
            const a=i*2.399+v*.68,r=5.85+rnd()*1.86;
            spike(root(8+2.55*C(a),8+2.55*S(a)),[8+r*C(a),4.3+rnd()*5.4,8+r*S(a)],.67+rnd()*.52,'Splinters',0,4,.52);
        }
    }
    for(let i=0;i<4+v;i++){
        const a=i*2.39+v*.53+.4;
        spike(root(8+3.46*C(a),8+3.46*S(a)),[8+5.6*C(a),h+2.16+rnd()*2.45,8+5.6*S(a)],.63+rnd()*.5,'Splinters',e==='earth'?4:0,4,.39);
    }
    // Fit the whole sculpture uniformly in XZ, retaining a margin for glow.
    const all=elements.flatMap(m=>Object.values(m.vertices));
    const scale=Math.min(1,7.94/Math.max(...all.flatMap(([x,,z])=>[Math.abs(x-8),Math.abs(z-8)])));
    for(const p of all)for(const k of [0,2])p[k]=+(8+(p[k]-8)*scale).toFixed(5);
    return elements;
}

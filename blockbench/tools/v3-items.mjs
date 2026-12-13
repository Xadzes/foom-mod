import {image,png,rgb,mix} from './crystal-atlas.mjs';
import {palettes} from './v3-paint.mjs';
import fs from 'node:fs';

const outlines={
    ether:[[21,1],[25,10],[14,27],[6,30],[7,20]],
    ascended_ether:[[16,1],[24,14],[16,29],[8,14]],
    lightning:[[25,1],[21,12],[26,12],[6,31],[12,18],[6,19]],
    water:[[20,1],[26,16],[23,25],[14,30],[6,24],[5,18],[12,13]],
    fire:[[15,2],[24,7],[28,19],[22,27],[10,30],[4,21],[6,10],[11,14]],
    ice:[[28,1],[22,20],[13,26],[4,30],[6,14],[10,19]],
    darkness:[[12,1],[24,9],[26,21],[18,30],[6,24],[10,15]],
    earth:[[7,6],[19,3],[28,10],[24,23],[16,29],[4,24],[3,15]]
};
function icon(e,core){
    const out=image(32,32),[gem,rock,g]=palettes[e];
    const colors=s=>s.split(' ').map(c=>rgb('#'+c));
    const p=colors(gem),q=colors(rock),glow=rgb('#'+g);
    const put=(x,y,c)=>out.pixels.set([...c,255],4*(y*32+x));
    const phase=Object.keys(outlines).indexOf(e);
    const sides=[4,8,3,7,5,6,5,6][phase];
    for(let y=0;y<32;y++)for(let x=0;x<32;x++){
        const a=Math.atan2(y-15.5,x-15.5),r=Math.hypot(x-15.5,y-15.5);
        const turn=(a+Math.PI*2+phase*.47)*sides/(2*Math.PI);
        const edge=r*Math.cos((turn%1-.5)*Math.PI*2/sides);
        if(core&&edge<12.5&&r<15.7){
            const band=edge<7?p[0]:edge<8.4?glow:edge>11.5?q[0]:q[1+(Math.floor(turn)%3)];
            put(x,y,turn%1<.12&&edge>8?p[2]:band);
        }
        const points=outlines[e].map(([u,v])=>core?[16+(u-16)*.59,16+(v-16)*.59]:[u,v]);
        const X=x-15.5,Y=y-15.5;
        for(let i=0;i<points.length;i++){
            const [u,v]=points[i], [b,c]=points[(i+1)%points.length];
            const det=(u-16)*(c-16)-(v-16)*(b-16);
            const l=(X*(c-16)-Y*(b-16))/det,m=(Y*(u-16)-X*(v-16))/det;
            if(l<0||m<0||l+m>1||!Number.isFinite(l+m))continue;
            let col=mix(p[(i+1)%3],p[3],Math.max(0,.62-.5*(l+m)-Y/46));
            if(l+m>.88)col=Y<0?p[3]:p[0];
            if(m<.08&&i%2===0||core&&r<1.6)col=glow;
            if(e==='earth'&&i>=4)col=mix([54,85,25],[225,254,144],1-l*.8);
            if(e==='lightning'&&Math.abs(X+Y*.64+(y<15?1:-1))<1.3)col=glow;
            if(e==='fire'&&Math.abs(X)<3&&Math.abs(Y)<7)col=glow;
            if(e==='water'&&Math.abs(y-18-2*Math.sin(x*.45))<1.2)col=glow;
            if(e.includes('ether')&&Math.abs(Math.abs(X)+Math.abs(Y)*.67-4)<.8)col=glow;
            put(x,y,col);
        }
        if(e==='ascended_ether'&&!core&&Math.abs(Math.abs(X)-12)+Math.abs(Y)*.5<2.2)put(x,y,glow);
    }
    return png(out);
}
for(const e in outlines)for(const type of ['core','crystal']){
    const name=e+'_'+type+'.png',bytes=icon(e,type==='core');
    fs.writeFileSync('src/main/resources/assets/foom/textures/item/'+name,bytes);
    fs.writeFileSync('blockbench/blocks/crystals/v3/'+e+'/'+name,bytes);
}

import {image,noise,rgb,mix} from './crystal-atlas.mjs';

export const colors = {
    ether:'211934 473574 7756ba b489fa ffe2ff 6afdf4',
    fire:'1b141f 372030 722339 c53e20 ff8127 fff287',
    water:'0b1c3c 0a4768 16649e 189ec1 47e3cb c1fff5',
    earth:'261f26 493734 895535 c38649 f5c57a 9ee076',
    ice:'20355c 3269a0 529ddb 8ac8e2 d3f7ff f5ffff',
    lightning:'221933 35274a 774457 e19934 ffcb18 94ffff',
    darkness:'100e21 211c38 393161 534184 9470c6 daabff'
};
const palette = e=>colors[e].split(' ').map(v=>rgb('#'+v));
function vein(e,x,y,k){
    switch(e){
        case 'ether':return Math.abs(x-8)+Math.abs(y-8)===4+k%4;
        case 'fire':return x===3+(k*7+Math.floor(y/3)*3)%9 || (y===x+3 && x<6);
        case 'water':return (y+Math.round(2*Math.sin((x+k)*.43)))%7===2;
        case 'earth':return y===6+k%6+Math.floor(x/5);
        case 'ice':return x===1+Math.floor(y*.5) || x===11-Math.floor(y*.75);
        case 'lightning':return x===Math.floor(10-y*.48)+(y>=8?3:0);
        case 'darkness':return Math.abs(x-8)+2*Math.abs(y-7)===5 && x>6;
    }
}
export function paint(e,kind){
    const block=kind!=='matrix'&&kind!=='gem',rock=kind==='matrix';
    const size=block?16:64, p=palette(e),base=image(size,size),mask=image(size,size);
    for(let i=0;i<size*size;i++){
        const X=i%size,Y=Math.floor(i/size),x=X%16,y=Y%16,k=(X>>4)+4*(Y>>4);
        const n=noise(12,X,Y);
        let t=rock?.65:2.45+(k%4)*.26;
        t+=(7-y)*.074+(n-.5)*.51;
        if(e==='earth')t+=.42*Math.sin(Math.floor((y+x*.21)/2)*2.1);
        if(e==='fire')t-=rock?.42:1.28;
        if(e==='lightning')t-=.46;
        if(e==='ice')t+=.52;
        if(e==='darkness')t-=.68;
        if(!block && (x===1 || y===1 && e!=='fire'))t+=rock?.28:.89;
        if(!block && x>=13)t-=.61;
        let active=vein(e,x,y,k) && (!rock||k%3===0);
        if(kind==='bricks'||kind==='bricks_top'){
            const h=kind==='bricks'?8:4;
            if(y%h===0||(x+Math.floor(y/h)*4)%8===0){t=.43;active=false}
            else if(y%h===1)t+=.6;
        }
        const edge=Math.min(x,y,15-x,15-y);
        if(kind==='cut'||kind==='pillar_top'){
            if(edge===0||kind==='pillar_top'&&edge===4){t=1;active=false}
            if(edge===1)t+=.66;
        }
        if(kind==='pillar_side'){
            if([0,4,11,15].includes(x)){t=1;active=false}
            if([1,5,12].includes(x))t+=.77;
        }
        t=Math.min(3.99,Math.max(0,t));
        const lit=active && (e!=='earth'||n>.68) && (!block||n>.57);
        let c=active ? mix(p[4],p[5],n>.72?.85:.13) : mix(p[Math.floor(t)],p[Math.ceil(t)],t%1);
        if(!block&&!rock&&k%4===3){
            if(e==='earth')c=mix(rgb('#345637'),p[5],t/4);
            if(e==='fire')c=mix(rgb('#ff3a09'),p[5],t/3);
        }
        if(e==='lightning' && !rock && active)c=n<.12?p[5]:rgb('#ffd535');
        if(e==='fire' && !rock && active)c=n<.38?p[5]:rgb('#ff601b');
        base.pixels.set([...c,255],4*i);
        if(lit)mask.pixels.set([...c,255],4*i);
    }
    return {base,mask};
}

// Distinct silhouettes on a transparent 32 px inventory canvas.
export function icon(e,core){
    const p=palette(e), out=image(32,32);
    const points={
        ether:[[16,1],[26,15],[16,31],[6,15]],
        fire:[[3,22],[6,7],[13,13],[15,2],[25,7],[23,14],[29,11],[26,24],[13,30]],
        water:[[4,20],[9,13],[19,9],[23,3],[27,7],[22,15],[13,19],[15,24],[22,23],[16,29],[8,28]],
        earth:[[3,13],[10,6],[24,7],[30,18],[23,26],[8,25],[2,20]],
        ice:[[3,28],[10,11],[29,1],[19,22]],
        lightning:[[4,29],[11,17],[7,10],[14,14],[19,2],[25,2],[19,13],[29,10],[23,17],[15,19]],
        darkness:[[22,2],[14,12],[15,18],[20,21],[29,15],[25,25],[15,30],[5,23],[3,15],[9,7]]
    }[e];
    function inside(x,y){
        let hit=false;
        for(let i=0;i<points.length;i++){
            const [a,b]=points[i],[c,d]=points[(i+1)%points.length];
            if((b>y)!==(d>y)&&x<a+(c-a)*(y-b)/(d-b))hit=!hit;
        }
        return hit;
    }
    for(let i=0;i<1024;i++){
        const X=i%32-16,Y=(i>>5)-16,a=Math.abs(X),b=Math.abs(Y);
        const x=Math.round(16+X*(core?1.55:1)),y=Math.round(16+Y*(core?1.55:1));
        let c;
        if(core&&a<=14&&b<=14&&a+b<=21){
            const rim=Math.max(a,b,a+b-7);
            c=rgb(['#161522','#4e4353','#b7a593','#ffe0ac','#292437'][14-rim]??'#161421');
            if((a<=2||b<=2)&&rim>=9)c=p[rim===13?5:3];
            if(a===9&&b===9)c=p[5];
        }
        if(inside(x,y)){
            c=p[x<16+(y-16)*.28 ? (y<14?4:3) : (y<17?2:1)];
            if(e==='lightning')c=p[y>13?3:4];
            if(vein(e,x>>1,y>>1,2)||!inside(x-2,y-2))c=p[5];
            if(!inside(x+1,y+1))c=p[0];
        }
        if(c)out.pixels.set([...c,255],i*4);
    }
    return out;
}

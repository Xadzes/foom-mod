import {image,noise,mix,rgb} from './crystal-atlas.mjs';
export const palettes={
 ether:['311250 8338bd cd79ff ffeaff','170e2c 382054 644088 ab78cc','fff0ff'],
 ascended_ether:['382695 8564ed 93eaff ffffff','192044 464683 747ec1 cabeff','d1ffff'],
 fire:['230d19 631319 ad2422 ff6827','130e19 281922 492933 854338','ffb326'],
 lightning:['44252a 98561c ffb519 fff798','100f21 242131 3c3449 69586b','45fcff'],
 water:['032656 035199 06dbe2 e3ffff','0b1c34 253953 50637c adc3d8','85ffff'],
 darkness:['170e24 30104c 8121ae f09bff','0d0816 211526 39243f 714d70','e74bff'],
 ice:['052158 1464bc 73c6ff f6ffff','101d3c 283e68 6883a6 bedbff','ccfaff'],
 earth:['6a310e b56613 f6ae22 fff0ab','351809 713316 a15e2d e3a05c','ffdf65']
};
const ramp=s=>s.split(' ').map(x=>rgb('#'+x)),green=ramp('233221 4b6c23 98ae3e ebffb7'),
 lava=ramp('a32805 f46100 ffb910 fff67b'),snow=ramp('5076ab 97b8e4 d2ebff ffffff');
function color(p,f){
    const t=Math.max(0,Math.min(2.999,f*3)),i=Math.floor(t);
    return mix(p[i],p[i+1],t-i);
}
export function paint(e,rock){
    const base=image(128,128),mask=image(128,128);
    const [gem,matrix,glow]=palettes[e],light=rgb('#'+glow);
    const primary=ramp(rock?matrix:gem);
    for(let Y=0;Y<128;Y++)for(let X=0;X<128;X++){
        const k=(Y>>6)*4+(X>>5),x=X%32,y=Y%64,u=x/31,t=1-y/63;
        const block=(a,b)=>noise(77+k,Math.floor(x/a),Math.floor(y/b))-.5;
        const step=Math.round(3*Math.sin(y*.19+k)+1.4*Math.sin(y*.41));
        const edge=x<3||x>28, vein=Math.abs(x-15-step),line=Math.abs(y-27-((x-14)>>1));
        let p=primary,lit=false,f;
        if(rock){
            f=.23+.37*t+.21*block(7,5)+.13*block(3,3)+.07*block(2,1)+(y<4||x<3?.15:0);
            if(k===3)f+=.12;
            if(k===4){
                p=e==='ice'?snow:green;
                f=.31+.44*t+.31*block(4,8)+.22*block(2,4);
            }else if(e==='water'&&k>=5){
                p=ramp('003c66 0086b3 22e4ef daffff');
                f=.55+.47*block(3,23)+.15*block(2,4)+(y>55?.3:0);
                lit=x%11===2||y>58;
            }else if(e==='earth'){
                f+=.14*Math.sin((y+Math.floor(x/5))*.46);
                lit=k===0&&y<20&&block(5,2)>.41;
            }else if(e==='ice') {
                if(y<8+block(4,8)*8||k===3){p=snow;f=.73+block(6,5)*.24}
            }else if(e==='water'){
                if(y<6+block(5,20)*9&&k!==3)p=green;
            }else if(k===0){
                lit=e.includes('ether')?Math.abs(Math.abs(x-16)+Math.abs(y-31)*.63-10)<1.55||Math.abs(y-31)<2&&Math.abs(x-16)>9:
                    e==='lightning'?Math.abs(y-29)<3&&x>6&&x<20:vein<2.1||y>31&&Math.abs(x+y-51)<1.6;
                if(e==='lightning'&&lit){p=lava;f=.84;lit=false}
            }else if(k===1&&e==='lightning')lit=vein<2.8;
        }else{
            f=.21+.44*t+.17*block(5,12)+.056*block(3,4)+.09*(k%3-1)
                +.18*(x<3)+.08*(x>28)+.15*(u+t>1.43)+.13*(t>.77);
            if(e.includes('ether')){
                const diamond=Math.abs(x-15)+Math.abs(y-32)*.75;
                lit=k<2&&(Math.abs(diamond-10)<1.45||Math.abs(x-15)<1.5&&diamond>10&&(y<26||k===1));
                if(diamond<9)f-=.21;
            }else if(e==='fire'){
                if(k===4){p=lava;f=.27+.56*t+.25*block(5,13);lit=x>13&&x<17||y<8}
                else{
                    f-=k===5?.37:.17;
                    lit=(x+5*k)%14<3&&block(14,9)>.06||k===2&&x<3;
                }
            }else if(e==='lightning'){
                if(!edge&&t<.69&&k<2)f*=.29;
                lit=k<2&&y>11&&(vein<2.2||y<32&&Math.abs(x+y-46)<2);
            }else if(e==='water'){
                const wave=Math.abs((y+Math.round(4*Math.sin(x*.17+k)))%21-10);
                f+=.17*(wave<5)+.09*Math.sin(x*.36+y*.11);
                lit=wave<1.6&&k===1||y>58&&k===0;
            }else if(e==='ice'){
                const stem=15+Math.floor(y/10);
                lit=k===1&&y>14&&y<52&&(x===stem||Math.abs((y-Math.abs(x-stem))%9)===0&&Math.abs(x-stem)<(y-10)*.33)
                    ||k===0&&line<1.3;
                if(y<12)f+=.23; f+=.14*(x<4)+.11*(line<3);
            }else if(e==='darkness'){
                f-=.08;
                f+=.32*(y>47)+.15*(x<3);
                lit=y>47&&vein<6||k===1&&x<3&&t>.49;
            }else if(e==='earth'){
                if(k>=4)p=green;
                lit=k===1&&y>56&&block(6,8)>.12||k===4&&x<3&&t>.76;
            }
        }
        let c=color(p,f);
        if(lit){
            c=e==='fire'?color(lava,.52+.27*t+.24*block(4,4)):light;
            mask.pixels.set([...c,255],4*(Y*128+X));
        }
        base.pixels.set([...c,255],4*(Y*128+X));
    }
    return {base,mask};
}

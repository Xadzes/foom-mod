// FOOM vocal gestures. Mono PCM, run from project root, encode as Vorbis with the crystal pipeline.
import fs from 'node:fs';
const creatures=process.argv.includes('--creatures');
const dir=creatures?'build/dev-runs/creature-wav':'build/dev-runs/habit-wav',rate=44100,tau=2*Math.PI;
fs.mkdirSync(dir,{recursive:true});
const clips={
 yawn:[1.65,({t,voice,low})=>voice(115,255,.52,0)+voice(224,90,1.05,.42)+low*.4*Math.sin(t*1.9)],
 curious:[.72,({voice})=>voice(270,390,.15,0)+voice(287,630,.35,.23)],
 rejoice:[.91,({voice})=>voice(260,445,.21,0)+voice(350,620,.21,.23)+voice(420,720,.32,.46)],
 sneeze:[.83,({voice,air,low,t})=>voice(370,490,.19,0)+air(.11,.23)+voice(310,88,.31,.23)+low*Math.exp(-Math.abs(t-.28)*14)],
 shy:[.68,({voice})=>voice(530,328,.2,0)+.7*voice(360,209,.33,.23)],
 grumble:[.77,({voice,hit})=>hit(0)+hit(.31)+voice(125,75,.39,.02)+voice(99,68,.32,.37)],
 sniff:[.78,({air,voice})=>air(.055,0)+air(.06,.21)+voice(220,320,.1,.02)+voice(205,300,.12,.23)+voice(170,134,.22,.46)],
 curl:[1.7,({voice,t,low})=>(voice(108,70,1.61,0)+low*.24)*(.67+.33*Math.sin(tau*t*19))],
 beg:[.93,({voice})=>voice(306,540,.26,0)+voice(320,501,.22,.33)+voice(312,465,.24,.59)]
};

if(creatures){
 for(const id of Object.keys(clips))delete clips[id];
 // Each row has its own resonator, rhythm and release.
 const rows={
   builder:[205,1.5,2.01,({hit,voice,air})=>hit(0)+hit(.17)+voice(450,90,.24,0)+air(.08,.15)],
   trader:[154,1.24,2.01,({voice})=>voice(144,209,.21,0)+voice(182,140,.18,.24)+voice(161,247,.28,.41)],
   bandit:[104,1.08,1.51,({voice,air})=>voice(96,177,.29,0)+voice(186,102,.32,.28)+.75*air(.12,.27)],
   guardian:[76,1.51,2.64,({voice,hit,air})=>hit(0)+hit(.075)+air(.15,.08)+voice(298,59,.33,.06)],
   melee:[244,1.73,2.7,({hit,voice})=>hit(0)+hit(.08)+voice(680,140,.14,0)+voice(140,67,.18,.08)],
   ranged:[388,1.33,2.09,({voice,air})=>voice(389,1430,.16,0)+air(.09,.1)+voice(1120,440,.22,.11)],
   flying:[498,1.5,2.5,({voice})=>voice(510,1450,.28,0)+voice(513,1480,.28,0)+voice(1200,211,.3,.2)]
 };
 for(const [name,[f,a,b,action]] of Object.entries(rows)){
   const tone=({voice,t,low},x,y,l,d)=>voice(f*x,f*y,l,d)+.41*voice(f*x*a,f*y*a,l,d)+.23*voice(f*x*b,f*y*b,l,d);
   clips[name+'_ambient']=[1.05,o=>tone(o,.9,a,.38,0)+tone(o,a,.91,.53,.42)+.12*o.low];
   clips[name+'_hurt']=[.41,o=>tone(o,1.8,.72,.34,0)+.5*o.air(.08,0)];
   clips[name+'_death']=[1.13,o=>tone(o,1.37,.43,1,0)+.4*o.air(.24,.09)+.26*o.hit(.57)];
   clips[name+'_action']=[.74,action];
 }
 clips.foom_purr=[1.21,({voice,t})=>voice(121,98,1.19,0)*(.63+.36*Math.sin(tau*23*t))];
 clips.foom_sleep=[1.4,({voice,air})=>voice(94,149,.53,0)+air(.27,.58)+voice(124,76,.76,.58)];
}
for(const [id,[seconds,shape]] of Object.entries(clips)){
 const samples=new Float32Array(Math.round(rate*seconds));
 let seed=127,low=0,peak=0;
 for(let i=0;i<samples.length;i++){
    const t=i/rate;
    seed=(Math.imul(seed,1664525)+1013904223)>>>0;
    const noise=seed/2147483648-1;
    low+=.12*(noise-low);
    const voice=(a,b,len,d)=>{
      const u=(t-d)/len;
      if(u<0||u>=1)return 0;
      const p=tau*len*u*(a+(b-a)*u*.5)+.37*Math.sin(43*t)+low*.13;
      return Math.sin(Math.PI*u)**.65*(.57*Math.sin(p)+.21*Math.sin(p*2)+.1*Math.sin(p*3)+.09*low);
    };
    const air=(len,d)=>t<d?0:Math.min(1,(t-d)*140)*Math.exp((d-t)/len)*(low*3+noise*.22);
    const hit=d=>t<d?0:air(.015,d)+Math.sin(430*(t-d))*Math.exp((d-t)*29);
    const v=shape({t,low,voice,air,hit})*Math.min(1,t*120,(seconds-t)*15);
    samples[i]=Math.tanh(v);peak=Math.max(peak,Math.abs(samples[i]));
 }
  // Leave headroom for the encoder's startup window and final audio packet.
  const lead=Math.round(rate*.105);
  const wav=Buffer.alloc(44+2*(lead+samples.length+Math.round(rate*.045)));
  wav.write('RIFF');wav.writeUInt32LE(wav.length-8,4);wav.write('WAVEfmt ',8);
  wav.writeUInt32LE(16,16);wav.writeUInt16LE(1,20);wav.writeUInt16LE(1,22);
  wav.writeUInt32LE(rate,24);wav.writeUInt32LE(2*rate,28);wav.writeUInt16LE(2,32);wav.writeUInt16LE(16,34);
  wav.write('data',36);wav.writeUInt32LE(wav.length-44,40);
  samples.forEach((v,i)=>wav.writeInt16LE(Math.round(v*21500/peak),44+(lead+i)*2));
  fs.writeFileSync(dir+'/'+id+'.wav',wav);
}

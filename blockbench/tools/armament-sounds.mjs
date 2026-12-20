// Generate mono PCM masters, then encode to Ogg Vorbis (see crystal-sounds.mjs --fix-vlc).
import fs from 'node:fs';
const dir=process.argv[2] || 'build/diagnostics/armament-wav';
fs.mkdirSync(dir,{recursive:true});
const rate=44100, tau=Math.PI*2;
const clips={
  sputnik:[.37,({sweep,ring})=>sweep(1450,270,.075)+.4*ring(1680,.09,.04)],
  turret:[.86,({ring,sweep})=>ring(330,.26)+ring(495,.31,.035)+ring(660,.33,.07)+sweep(110,880,.19)],
  spear:[.86,({sweep,roar,ring})=>sweep(2500,100,.12)+roar(.15,85)+ring(990,.21,.08)],
  spark:[.23,({roar,hiss})=>roar(.044,240)+.7*hiss(.033,.016)],
  fire_turret:[.59,({roar,hiss,t})=>(roar(.45,75)+hiss(.33)*.5)*(.8+.2*Math.sin(61*t))],
  volcano:[1.12,({roar,sweep,hiss})=>roar(.23,49)+.45*sweep(800,200,.22,.04)+.35*hiss(.47,.08)],
  hammer:[.41,({roar,ring})=>roar(.06,100)+.45*ring(380,.056,.06)+.36*ring(205,.04,.16)],
  earth_turret:[.19,({roar,hiss,ring})=>roar(.06,73)+hiss(.022)+.4*ring(660,.04,.035)],
  cataclysm:[1.4,({roar,ring})=>ring(170,.045)+roar(.33,44,.12)+.65*roar(.28,61,.27)+.3*roar(.13,141,.51)],
  drop:[.26,({sweep,hiss})=>sweep(340,1320,.048)+.4*hiss(.025)+.45*sweep(520,1580,.04,.07)],
  water_turret:[.54,({sweep,roar})=>roar(.09,130)+sweep(110,640,.089)+.45*sweep(370,970,.066,.12)],
  whirlpool:[1.92,({low,t,sweep})=>low*(.62+.26*Math.sin(18*t))+ .21*sweep(340,840,.19,t-t%.22)],
  icicle:[.39,({ring,hiss})=>hiss(.024)+ring(1720,.066)+.55*ring(2730,.092,.03)],
  cryostasis:[.67,({roar,ring,sweep})=>roar(.046,188)+sweep(550,115,.04)+.38*ring(1260,.15,.035)+.26*ring(2380,.12,.068)],
  absolute_zero:[1.25,({ring,hiss})=>hiss(.23)+[440,660,880,1320,1760,2640].reduce((a,f,i)=>a+.47*ring(f,.36,i*.031),0)],
  discharge:[.24,({sweep,hiss})=>hiss(.024)+sweep(2600,150,.029)+.38*hiss(.021,.055)],
  cascade:[.51,({sweep,hiss})=>[0,.067,.135,.21].reduce((a,d,i)=>a+sweep(1460+i*440,300,.035,d)+hiss(.032,d),0)],
  thunderer:[1.42,({roar,hiss,sweep})=>hiss(.066)+sweep(1800,90,.037)+roar(.32,53,.067)+.7*roar(.31,75,.29)],
  parasite:[.56,({ring,sweep,hiss})=>sweep(670,84,.058)+ring(124,.13,.05)+.37*hiss(.11,.06)],
  vampire:[1.96,({t,low})=>(.62+.34*Math.sin(17*t))*(Math.sin(tau*98*t+3*Math.sin(17*t))+.48*Math.sin(tau*146*t)+low*.4)],
  devourer:[1.98,({t,low,roar})=>roar(.16,64)+(.42+.35*Math.cos(12*t))*(low+Math.sin(tau*63*t+6*Math.sin(t*9)))+.4*roar(.17,92,1.52)]
};
for(const [id,[seconds,shape]] of Object.entries(clips)){
  const samples=new Float32Array(Math.round(rate*seconds));
  let seed=127,low=0,peak=0;
  for(let i=0;i<samples.length;i++){
    const t=i/rate;
    seed=(Math.imul(seed,1664525)+1013904223)>>>0;
    const noise=seed/2147483648-1;
    low+=.066*(noise-low);
    const env=(d,k)=>t<d?0:Math.min(1,(t-d)*800)*Math.exp((d-t)/k);
    const ring=(f,k,d=0)=>env(d,k)*Math.sin(tau*f*(t-d));
    const sweep=(a,b,k,d=0)=>env(d,k)*Math.sin(tau*(b*(t-d)+(a-b)*k*(1-Math.exp((d-t)/k))));
    const hiss=(k,d=0)=>noise*env(d,k);
    const roar=(k,f,d=0)=>low*env(d,k)*3+sweep(2.6*f,f,k*.62,d);
    let v=shape({t,ring,sweep,hiss,roar,low:low*3})*Math.min(1,t*400,(seconds-t)/(.09*seconds));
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

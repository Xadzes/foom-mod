import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {shape} from './mineral-shapes.mjs';
import {colors,paint,icon} from './mineral-paint.mjs';
import {png,image} from './crystal-atlas.mjs';
import {decodeMask} from './crystal-pulse.mjs';
import {preview,views,faceNormal} from './crystal-preview.mjs';

const root='blockbench/blocks/crystals/', art=root+'v2/', dest='src/main/resources/assets/foom/';
const temp='build/dev-runs/crystal-art/', gallery=art+'previews/';
const write=(file,data)=>{fs.mkdirSync(path.dirname(file),{recursive:true});fs.writeFileSync(file,data)};
const json=value=>JSON.stringify(value,null,2)+'\n';
const read=file=>JSON.parse(fs.readFileSync(file));
const stats=[];
const exportObj=(source,id,target,flags=[])=>execFileSync(process.execPath,
    ['blockbench/tools/crystal-block-export.mjs',source,id,target,...flags],{stdio:'inherit'});

function oldModel(e,id){
    const src=root+e+'/'+(e==='ether'?'ether_cluster_base':id)+'.bbmodel';
    if(!fs.existsSync(src))return;
    const project=read(src);
    exportObj(src,id,temp);
    const textures=project.textures.map(t=>{
        const bytes=fs.readFileSync(path.join(root,e,t.relative_path));
        const width=bytes.readUInt32BE(16),height=bytes.readUInt32BE(20);
        return {width,height,pixels:decodeMask(bytes,width,height)};
    });
    const atlases=[0,1].map(i=>({base:textures[i],mask:textures[i+2]}));
    const faces=[];
    for(const suffix of e==='water'?['','_crown']:['']){
        let material=0,points=[],uv=[];
        for(const line of fs.readFileSync(temp+'models/block/'+id+suffix+'.obj','utf8').split('\n')){
            if(line.includes('emissive'))break;
            if(line.startsWith('usemtl'))material=Number(line.includes('rock'));
            if(line.startsWith('v '))points.push(line.split(' ').slice(1).map(v=>16*v));
            if(line.startsWith('vt ')){
                const [,u,v]=line.split(' '),t=textures[material];
                uv.push([u*t.width,(1-v)*t.height]);
            }
            if(line.startsWith('f ')){faces.push({material,points,uv});points=[];uv=[]}
        }
    }
    write(temp+e+'_old.png',png(preview(faces,atlases,views.reference_angle,false,true)));
}

for(const e of Object.keys(colors)){
    const family=e==='ether'?'ether_crystal_cluster':e+'_cluster';
    const dir=art+e+'/';
    oldModel(e,family);
    const atlases=['gem','matrix'].map(t=>paint(e,t));
    const textures=['crystal_base','rock_base','crystal_emissive','rock_emissive'].map((name,i)=>{
        const bytes=png(atlases[i%2][i<2?'base':'mask']);
        write(dir+name+'.png',bytes);
        return {id:String(i),name:name+'.png',relative_path:name+'.png',width:64,height:64,uv_width:64,uv_height:64,
            source:'data:image/png;base64,'+bytes.toString('base64'),internal:false,mode:'link',saved:true,visible:i<2};
    });
    const ids=[];
    for(let v=0;v<3;v++){
        const id=family+(v?'_'+(v+1):'');
        ids.push(id);
        const elements=shape(e,v);
        const model={meta:{format_version:'5.0',model_format:'free',box_uv:false},name:id,
            resolution:{width:64,height:64},elements,groups:[],outliner:elements.map(m=>m.uuid),textures};
        const faces=elements.flatMap(m=>{
            const edges=new Set();
            const result=Object.values(m.faces).map(f=>{
                const points=f.vertices.map(k=>m.vertices[k]);
                faceNormal(points);
                for(let i=0;i<f.vertices.length;i++){
                    const a=f.vertices[i],b=f.vertices[(i+1)%f.vertices.length];
                    if(!edges.delete(b+'-'+a))edges.add(a+'-'+b);
                }
                return {material:f.texture,points,uv:f.vertices.map(k=>f.uv[k])};
            });
            if(edges.size)throw Error('Open mesh '+m.name);
            return result;
        });
        stats.push([id,elements.length,faces.length,faces.reduce((n,f)=>n+f.points.length-2,0)]);
        write(dir+id+'.bbmodel',JSON.stringify(model));
        exportObj(dir+id+'.bbmodel',id,dest,[...(['water','fire'].includes(e)?['--facing']:[]),...(v?['--variant']:[])]);
        const draw=(name,night=false,view=views.reference_angle)=>write(temp+e+'_'+name+'.png',png(preview(faces,atlases,view,night,true)));
        draw(v);
        if(!v){
            draw('night',true);draw('side',false,views.side);
            const flat=image(64,64);flat.pixels.fill(255);
            const plain=preview(faces,[0,1].map(()=>({base:flat,mask:image(64,64)})),views.reference_angle,false,true);
            for(let i=0;i<plain.pixels.length;i+=4)if(plain.pixels[i]>95)plain.pixels.fill(235,i,i+3);
            write(temp+e+'_flat.png',png(plain));
        }
    }
    const file=dest+'blockstates/'+family+'.json', state=read(file);
    for(const [key,value] of Object.entries(state.variants)){
        state.variants[key]=ids.map(id=>({...value,model:'foom:block/'+id}));
    }
    write(file,json(state));
    for(const type of ['crystal','core'])write(dest+'textures/item/'+e+'_'+type+'.png',png(icon(e,type==='core')));
    for(const type of ['raw','cut','bricks','bricks_top','pillar_side','pillar_top']){
        const {base,mask}=paint(e,type),file=dest+'textures/block/crystal_building/'+e+'/'+type;
        write(file+'.png',png(base));
        write(file+'_emissive.png',png(mask));
    }
}
write(art+'geometry.csv','id,meshes,faces,triangles\n'+stats.map(r=>r.join(',')).join('\n')+'\n');
fs.mkdirSync(gallery,{recursive:true});

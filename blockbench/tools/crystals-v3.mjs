import fs from 'node:fs';
import path from 'node:path';
import {execFileSync} from 'node:child_process';
import {shape,uuid} from './v3-shapes.mjs';
import {paint,palettes} from './v3-paint.mjs';
import {png} from './crystal-atlas.mjs';
import {decodeMask} from './crystal-pulse.mjs';
import {preview,views,faceNormal,dot} from './crystal-preview.mjs';

const root='blockbench/blocks/crystals/',dest='src/main/resources/assets/foom/',art=root+'v3/';
const write=(file,data)=>{fs.mkdirSync(path.dirname(file),{recursive:true});fs.writeFileSync(file,data)};
const read=file=>JSON.parse(fs.readFileSync(file));
const stats=['id,meshes,base_triangles,including_glow'];
const materials=['crystal_base','rock_base','crystal_emissive','rock_emissive'];
function geometry(elements){
    return elements.flatMap(m=>{
        const edges=new Set();
        let volume=0;
        const faces=Object.values(m.faces).map(f=>{
            const points=f.vertices.map(k=>m.vertices[k]),uv=f.vertices.map(k=>f.uv[k]);
            faceNormal(points);
            for(let i=1;i<points.length-1;i++){
                const [a,b,c]=[points[0],points[i],points[i+1]];
                volume+=dot(a,[b[1]*c[2]-b[2]*c[1],b[2]*c[0]-b[0]*c[2],b[0]*c[1]-b[1]*c[0]]);
                faceNormal([uv[0],uv[i],uv[i+1]].map(p=>[...p,0]));
            }
            f.vertices.forEach((a,i)=>{
                const b=f.vertices[(i+1)%f.vertices.length];
                if(!edges.delete(b+'-'+a))edges.add(a+'-'+b);
            });
            return {points,uv,material:f.texture};
        });
        if(edges.size||!(volume>0))throw Error('Open or inverted mesh '+m.name);
        return faces;
    });
}
for(const e of Object.keys(palettes)){
    if(process.env.V3_ELEMENT && process.env.V3_ELEMENT!==e)continue;
    const family=e==='ether'?'ether_crystal_cluster':e+'_cluster',dir=art+e+'/',asc=e==='ascended_ether';
    const atlases=[false,true].map(r=>paint(e,r));
    const textures=materials.map((m,i)=>{
        const bytes=png(atlases[i%2][i<2?'base':'mask']),name=m+'.png';
        write(dir+name,bytes);
        return {id:String(i),name,relative_path:name,width:128,height:128,uv_width:128,uv_height:128,
            source:'data:image/png;base64,'+bytes.toString('base64'),internal:false,mode:'link',saved:true,visible:i<2};
    });
    const counts=new Set();
    for(let v=0;v<(asc?1:3);v++){
        const id=family+(v?'_'+(v+1):''),elements=shape(e,v);
        const groups=[...new Set(elements.map(m=>m.group))].map(name=>({name,uuid:uuid(id+name),origin:[0,0,0],rotation:[0,0,0],export:true,visibility:true}));
        const outliner=groups.map(g=>({uuid:g.uuid,children:elements.filter(m=>m.group===g.name).map(m=>m.uuid)}));
        elements.forEach(m=>delete m.group);
        const model={meta:{format_version:'5.0',model_format:'free',box_uv:false},name:id,foom_v3:true,
            resolution:{width:128,height:128},elements,groups,outliner,textures};
        const faces=geometry(elements);
        const source=dir+id+'.bbmodel';
        write(source,JSON.stringify(model));
        execFileSync(process.execPath,['blockbench/tools/crystal-block-export.mjs',source,id,dest,'--variant'],{stdio:'inherit'});
        const obj=fs.readFileSync(dest+'models/block/'+id+'.obj','utf8').split('\n').filter(l=>l.startsWith('f '));
        counts.add(obj.length);
        stats.push([id,elements.length,faces.reduce((s,f)=>s+f.points.length-2,0),obj.reduce((s,f)=>s+f.split(' ').length-3,0)].join(','));
        if(process.argv.includes('--fast'))continue;
        const draw=(name,view,night=false)=>write(dir+'previews/'+name+'.png',png(preview(faces,atlases,view,night)));
        draw('variant'+(v+1),[[.21,.34,1],[0,1,0]]);
        if(!v){
            draw('night',views.reference_angle,true);
            if(!asc){
                const old=root+'v2/'+e+'/',previous=read(old+family+'.bbmodel');
                const maps=previous.textures.map(t=>({width:t.width,height:t.height,pixels:decodeMask(fs.readFileSync(old+t.relative_path),t.width,t.height)}));
                write(dir+'previews/v2.png',png(preview(geometry(previous.elements),[0,1].map(i=>({base:maps[i],mask:maps[i+2]})),[[.21,.34,1],[0,1,0]])));
            }
        }
        for(let i=0;i<8;i+=e==='ice'?1:2){
            const a=i*Math.PI/4;
            draw(v+'-'+i,[[Math.sin(a),0,Math.cos(a)],[0,1,0]]);
        }
        draw(v+'-top',views.top);draw(v+'-bottom',[[0,-1,0],[0,0,1]]);
    }
    if(!asc&&counts.size!==3)console.warn('Equal face counts',e);
}
if(!process.env.V3_ELEMENT)write(art+'geometry.csv',stats.join('\n')+'\n');

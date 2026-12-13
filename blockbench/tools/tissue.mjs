import {createHash} from 'node:crypto';
const add=(a,b)=>a.map((v,i)=>v+b[i]), sub=(a,b)=>a.map((v,i)=>v-b[i]), mul=(a,n)=>a.map(x=>x*n);
const cross=([a,b,c],[d,e,f])=>[b*f-c*e,c*d-a*f,a*e-b*d], unit=a=>mul(a,1/Math.hypot(...a));
const uuid=s=>createHash('sha256').update(s).digest('hex').slice(0,32).replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/,'$1-$2-$3-$4-$5');

// Build one editable hierarchy, sharing pivots and face winding across both sides.
export function tissue(id, png, row, {texture='organ_tissue', furBand=false}={}) {
    const project={meta:{format_version:'5.0',model_format:'free',box_uv:false},name:id,
        resolution:{width:64,height:64},textures:[{name:texture+'.png',id:'0',uuid:uuid('tissue'),width:64,height:64,uv_width:64,uv_height:64,mode:'bitmap',visible:true,source:'data:image/png;base64,'+png.toString('base64')}],
        groups:[],outliner:[],elements:[]};
    function group(name,p,parent){
        const g={name,origin:p,rotation:[0,0,0],uuid:uuid(id+name),export:true,visibility:true};
        project.groups.push(g);
        const node={uuid:g.uuid,children:[],isOpen:true};
        (parent?.children??project.outliner).push(node);
        return node;
    }
    const root=group('root',[0,0,0]),parts={};
    function limb(origin, side, name=side<0?'left':'right'){
        const mirror=([x,y,z])=>[side*x,y,z], pivot=mirror(origin);
        let parent=group(name,pivot,root);
        parts[name]={motion:name,splitElements:true};
        let meshes={}, hinge=pivot, branch=name;
        function joint(label,point,nested=false){
            hinge=add(pivot,mirror(point));
            const suffix=label+'_'+name;
            const prev=nested?parent:root.children.find(c=>c.uuid===uuid(id+name));
            parent=group(suffix,hinge,prev);
            branch=(nested?branch:name)+'/'+suffix;
            parts[branch]={motion:suffix,splitElements:true};
            meshes={};
        }
        function tube(mat,path,n=6,flat=1){
            const key=['root_skin','cortex','tissue','vein'][mat]+'_'+branch.split('/').at(-1);
            if(!meshes[key]){
                const mesh={name:key,uuid:uuid(id+key),origin:hinge,type:'mesh',rotation:[0,0,0],
                    shading:'flat',render_sides:'front',export:true,visibility:true,vertices:{},faces:{}};
                meshes[key]=mesh;project.elements.push(mesh);parent.children.push(mesh.uuid);
            }
            const e=meshes[key], points=path.map(p=>p.slice(0,3));
            let u;
            const rings=points.map((p,i)=>{
                const t=unit(sub(points[Math.min(i+1,path.length-1)],points[Math.max(0,i-1)]));
                if(!u)u=Math.abs(t[1])>.9?[1,0,0]:[0,1,0];
                const v=unit(cross(t,u));u=cross(v,t);
                const r=path[i][3];
                return Array.from({length:n},(_,j)=>{
                    const a=2*Math.PI*j/n, k='v'+Object.keys(e.vertices).length.toString(36).padStart(6,'0');
                    e.vertices[k]=add(sub(pivot,hinge),mirror(add(p,add(mul(u,r*Math.cos(a)),mul(v,r*flat*Math.sin(a)))))).map(x=>+x.toFixed(5));
                    return k;
                });
            });
            function tri(a,b,c){
                if(side<0)[b,c]=[c,b];
                const x=mat*16+1,y=row*6+.5;
                const fur=furBand && mat===0;
                e.faces['f'+Object.keys(e.faces).length.toString(36).padStart(6,'0')]={vertices:[a,b,c],uv:fur?{[a]:[1,60.2],[b]:[14,60.9],[c]:[8,63.8]}:{[a]:[x,y],[b]:[x+14,y+2],[c]:[x+5,y+5]},texture:0};
            }
            for(let i=1;i<rings.length;i++)for(let j=0;j<n;j++){
                const k=(j+1)%n,a=rings[i-1],b=rings[i];
                tri(a[j],a[k],b[j]);tri(a[k],b[k],b[j]);
            }
            for(let j=1;j<n-1;j++){
                const a=rings[0],b=rings.at(-1);
                tri(a[0],a[j+1],a[j]);tri(b[0],b[j],b[j+1]);
            }
        }
        const bud=(m,x,y,z,r,h=r,w=1)=>tube(m,[[x,y-h,z,r*.32],[x,y-h*.32,z,r*.94],[x,y+h*.32,z,r],[x,y+h,z,r*.32]],6,w);
        const shard=(x,y,z,h,r,lean=.4)=>tube(2,[[x,y,z,r*.6],[x+lean*.35,y+h*.35,z,r],[x+lean,y+h*.83,z,r*.56],[x+lean*1.1,y+h,z,.055]],5);
        const fan=(m,a,b,r,w)=>tube(m,[[...a,r*.43],[...add(mul(a,.55),mul(b,.45)),r],[...b,.085]],6,w);
        return {tube,bud,fan,shard,joint};
    }
    return {project,parts,limb};
}

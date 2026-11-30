// Generated viewing assembly. Copies in this file never feed the game importer.
export function forestPreview(project, manifest, id, tintAtlas) {
    const groups = new Map(project.groups.map(g => [g.uuid,g]));
    const cubes = new Map(project.elements.map(c => [c.uuid,c]));
    const {animations, animation_controllers, ...view} = project;
    const result = {...view,name:'foom_base_forest',groups:[],elements:[],outliner:[],textures:[]};
    const colors = new Map();
    // Forest palette and neutral expression from CaterpillarModel / CaterpillarFaceModel.
    const tints = {
        head_shell:'895ab0', segment_shell:'779248', head_spots:'46f4ff', front_spots:'baca54',
        rear_spots:'baca54', antenna_tips:'46f4ff', head_fur:'ab85d0', segment_fur:'afc967',
        belly:'ebd5a4', left_feet:'775b36',right_feet:'775b36', antennae:'936837',
        mouth:'312731', labrum:'895ab0', left_jaw:'e7baa8', right_jaw:'e7baa8', temple:'895ab0',
        inner_wall:'412b54', bevel:'62407e', well:'332a36', iris:'34f5ff', pupil:'201823',
        glint:'ffe5cf',lid:'895ab0',hood:'895ab0',chitin:'662f43',eclipse_large:'08060b',eclipse_small:'08060b'
    };
    function copy(node,key,position,tint,index,visible=true) {
        const original=groups.get(node.uuid);
        const name=original.name;
        let show=visible && original.visibility!==false;
        if(index!==null && name==='front_spots') show=index%2===0;
        if(index!==null && name==='rear_spots') show=index%2===1;
        tint=(name==='segment_shell' && index>0 ? '63833d' : tints[name]) ?? tint;
        if (name === 'belly' && index === null) tint = 'e7baa8';
        const uuid=id(key);
        result.groups.push({...original,uuid,name:name==='segment'?'segment_0'+(index+1):name,origin:position(original.origin),visibility:show});
        const children=node.children.map((child,i)=>{
            if(typeof child!=='string') return copy(child,key+'/'+i,position,tint,index,show);
            const c=cubes.get(child), uuid=id(key+'/cube/'+i);
            if(!colors.has(tint)) colors.set(tint,colors.size);
            const faces=Object.fromEntries(Object.entries(c.faces).map(([f,uv])=>[f,{...uv,texture:colors.get(tint)}]));
            result.elements.push({...c,uuid,from:position(c.from),to:position(c.to),
                origin:position(c.origin??[0,0,0]),faces,visibility:show});
            return uuid;
        });
        return {uuid,isOpen:false,children};
    }
    const root=project.outliner[0];
    result.groups.push({...groups.get(root.uuid)});
    const children=[];
    for(const section of root.children) {
        const g=groups.get(section.uuid);
        if(g.name==='head') children.push(copy(section,'preview/head',p=>p,'8dab51',null));
        else manifest.previewSegments.forEach(({offset,scale},i)=>{
            const position=p=>p.map((n,axis)=>(n-g.origin[axis])*scale+(axis===2?offset:0));
            children.push(copy(section,'preview/segment/'+i,position,'779248',i));
        });
    }
    result.outliner.push({...root,children});
    const png=tintAtlas([...colors.keys()]).split(/\r?\n/);
    for(const [color,i] of colors) result.textures.push({uuid:id('preview/texture/'+color),name:color+'.png',
        id:String(i),uv_width:128,uv_height:64,internal:true,source:'data:image/png;base64,'+png[i]});
    return result;
}

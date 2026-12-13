import fs from 'node:fs';
import path from 'node:path';
// Optional source patch. Requires the B2 resourcepack enabled in the patched client.
// Exact match guards; no automatic commit/push/build; backups outside sources.
const project=path.resolve(process.argv[2]||process.cwd());
const dir=path.join(project,'src','main','java','com','foom','client');
const files=['PolygonModel.java','CaterpillarRenderer.java'];
const originals=files.map(f=>fs.readFileSync(path.join(dir,f),'utf8'));
const crlf=originals.map(s=>s.includes('\r\n'));
let [model,renderer]=originals.map(s=>s.replaceAll('\r\n','\n'));
const replace=(s,a,b)=>{if(s.split(a).length!==2)throw new Error('Source differs from v0.9.0.1 or patch already applied: '+a.slice(0,100));return s.replace(a,b)};
model=replace(model,'    static final Motion REST = (channel, poses) -> true;',`    // FOOM B2: transform external head organs with the active head resource.
    // The V2 author origin is (0,-9,0), and its root pivot is (0,9/16,0).
    org.joml.Matrix4f externalHeadFit() {
        return new org.joml.Matrix4f().translation(root.pivot.x, root.pivot.y, root.pivot.z)
                .scale(root.scale.x, root.scale.y, root.scale.z).translate(0, -9F / 16F, 0);
    }

    void applyExternalHeadFit(PoseStack poses) {
        poses.translate(root.pivot.x, root.pivot.y, root.pivot.z);
        poses.scale(root.scale.x, root.scale.y, root.scale.z);
        poses.translate(0, -9F / 16F, 0);
    }

    static final Motion REST = (channel, poses) -> true;`);
renderer=replace(renderer,`                        polygonParts.head(poses, detailVertex, light, overlay, genome, variant, traits,
                                caterpillar.areHornsCharged(), tipGlow, antennaPitch, antennaSway, motion);`,`                        poses.pushPose();
                        polygonAnatomy.head().applyExternalHeadFit(poses);
                        polygonParts.head(poses, detailVertex, light, overlay, genome, variant, traits,
                                caterpillar.areHornsCharged(), tipGlow, antennaPitch, antennaSway, motion);
                        poses.popPose();`);
renderer=replace(renderer,`                        danceAccessories.polygonHat(poses, caterpillar.isSaddled(), hat, light, overlay);
                        danceAccessories.polygonGlasses(poses, glasses, light, overlay);`,`                        poses.pushPose();
                        polygonAnatomy.head().applyExternalHeadFit(poses);
                        danceAccessories.polygonHat(poses, caterpillar.isSaddled(), hat, light, overlay);
                        danceAccessories.polygonGlasses(poses, glasses, light, overlay);
                        poses.popPose();`);
renderer=replace(renderer,`                    if (polygon) danceAccessories.polygonCigarette(poses, bombardier, cigarette, light, overlay, smoke);
                    else danceAccessories.cigarette(poses, land.head(), false, bombardier, cigarette, light, overlay, smoke);`,`                    if (polygon) {
                        poses.pushPose();
                        polygonAnatomy.head().applyExternalHeadFit(poses);
                        danceAccessories.polygonCigarette(poses, bombardier, cigarette, light, overlay, smoke);
                        poses.popPose();
                    } else danceAccessories.cigarette(poses, land.head(), false, bombardier, cigarette, light, overlay, smoke);`);
renderer=replace(renderer,`                    poses.mulPose(PolygonEquipmentFit.saddle(anteriorFrame, PolygonEquipmentFit.displayedRiderOffset(caterpillar, partialTick)));`,`                    var fittedHeadFrame = new Matrix4f(anteriorFrame).mul(polygonAnatomy.head().externalHeadFit());
                    polygonAnatomy.head().applyExternalHeadFit(poses);
                    poses.mulPose(PolygonEquipmentFit.saddle(fittedHeadFrame, PolygonEquipmentFit.displayedRiderOffset(caterpillar, partialTick)));`);
const backup=path.join(project,'build','foom-opt-b2-fit-backup');
if(fs.existsSync(backup))throw new Error('Backup already exists; preserve or restore it before retrying.');
fs.mkdirSync(backup,{recursive:true});
for(let i=0;i<files.length;i++)fs.writeFileSync(path.join(backup,files[i]),originals[i]);
for(const [i,s] of [model,renderer].entries())fs.writeFileSync(path.join(dir,files[i]),crlf[i]?s.replaceAll('\n','\r\n'):s);
console.log('B2 external head fit applied. Original Java files backed up: '+backup);
console.log('Build separately. B2 resourcepack must be enabled for the B2 scale.');

import fs from 'node:fs';
import path from 'node:path';

// FOOM 0.9.0.1 + Opt B2 external head fit. Visual-only saddle correction.
const project = path.resolve(process.argv[2] || process.cwd());
const dir = path.join(project, 'src/main/java/com/foom/client');
const file = path.join(dir, 'PolygonEquipmentFit.java');
const renderer = fs.readFileSync(path.join(dir, 'CaterpillarRenderer.java'), 'utf8');
if (!renderer.includes('PolygonEquipmentFit.saddle(fittedHeadFrame, PolygonEquipmentFit.displayedRiderOffset(caterpillar, partialTick))') || !renderer.includes('polygonAnatomy.head().applyExternalHeadFit(poses)')) {
    throw new Error('Expected the previous Opt B2 fit patch in CaterpillarRenderer.java. No files changed.');
}
const original = fs.readFileSync(file, 'utf8');
const crlf = original.includes('\r\n');
const source = original.replaceAll('\r\n', '\n');
const old = `        // The pad follows the rider while the strap and buckle height remains fixed on the skull.
        float rise = Math.max(-0.75F, correction.y);
        return new Matrix4f().m10(correction.x).m11(1 + rise).m12(correction.z)
                .m30(-correction.x * STRAP_HINGE_Y).m31(-rise * STRAP_HINGE_Y).m32(-correction.z * STRAP_HINGE_Y).mul(fit);`;
const replacement = `        // Opt B2 saddle fix: keep the saddle centred on the head, not sheared towards
        // the independently positioned passenger during turns. Only allow limited vertical fit.
        float rise = Mth.clamp(correction.y, -0.35F, 0.50F);
        return new Matrix4f().m11(1 + rise).m31(-rise * STRAP_HINGE_Y).mul(fit);`;
if (source.includes(replacement)) { console.log('Opt B2 saddle fix already applied. Nothing changed.'); process.exit(0); }
if (source.split(old).length !== 2) throw new Error('Saddle method differs from expected 0.9.0.1 source. No files changed.');
const updated = source.replace(old, replacement);
const backup = path.join(project, 'build/foom-opt-b2-saddle-fix-backup');
fs.mkdirSync(backup, {recursive:true});
fs.writeFileSync(path.join(backup, 'PolygonEquipmentFit.java'), original, {flag:'wx'});
fs.writeFileSync(file, crlf ? updated.replaceAll('\n', '\r\n') : updated);
console.log('Opt B2 saddle fix applied: X/Z shear removed; limited Y correction retained.');
console.log('Backup: ' + backup);
console.log('Rebuild JAR separately. Keep the B2 resourcepack enabled.');

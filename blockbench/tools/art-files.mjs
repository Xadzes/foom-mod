import fs from 'node:fs';
import path from 'node:path';
import {randomUUID} from 'node:crypto';

const renameDelay = new Int32Array(new SharedArrayBuffer(4));

export function renameWithRetry(source, target) {
    for (let attempt = 0; ; attempt++) {
        try {
            fs.renameSync(source,target);
            return;
        } catch (error) {
            // Windows can briefly hold a path open after a read, copy or directory rename.
            if (process.platform !== 'win32' || attempt === 5 || !['EACCES','EBUSY','EPERM'].includes(error.code)) {
                throw error;
            }
            Atomics.wait(renameDelay,0,0,25 * 2 ** attempt);
        }
    }
}

export function atomicWrite(file, data) {
    const wanted = Buffer.isBuffer(data) ? data : Buffer.from(data);
    if (fs.existsSync(file) && fs.readFileSync(file).equals(wanted)) return false;
    fs.mkdirSync(path.dirname(file),{recursive:true});
    const temporary = file+'.'+randomUUID()+'.tmp';
    try {
        fs.writeFileSync(temporary,wanted,{flag:'wx'});
        renameWithRetry(temporary,file);
    } finally {
        fs.rmSync(temporary,{force:true});
    }
    return true;
}

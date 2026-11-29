// Runtime binaries are first-party static assets. The file:// edition uses adjacent
// classic scripts because browsers restrict fetch and module imports from disk.
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

module.exports = function packageRuntime(source, output) {
  const root=path.join(source,'public','runtime');
  const manifest=JSON.parse(fs.readFileSync(path.join(root,'SOURCES.json'),'utf8'));
  const dest=path.join(output,'runtime');
  fs.mkdirSync(dest,{recursive:true});
  for(const [name,{sha256}] of Object.entries(manifest)){
    const data=fs.readFileSync(path.join(root,name));
    if(crypto.createHash('sha256').update(data).digest('hex')!==sha256)throw Error('Повреждён файл '+name);
    const target=path.join(dest,name)+'.pack.js';
    fs.mkdirSync(path.dirname(target),{recursive:true});
    fs.writeFileSync(target,'window.proInsultRuntimeFiles['+JSON.stringify(name)+']="'+data.toString('base64')+'";');
  }
  fs.cpSync(path.join(root,'licenses'),path.join(dest,'licenses'),{recursive:true});
  fs.copyFileSync(path.join(root,'SOURCES.json'),path.join(dest,'SOURCES.json'));
};

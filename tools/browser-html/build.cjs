const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(process.argv[2] || 'dist');
const chunks = path.join(root,'_expo/static/js/web');
const out = path.resolve(process.argv[3] || 'browser-release');
const models = path.join(out,'PRO-Insult-models');
fs.mkdirSync(models,{recursive:true});
const basename = 'PRO Инсульт — приложение.html';
const types = {'.png':'image/png','.ttf':'font/ttf','.webp':'image/webp','.mp4':'video/mp4'};
const assets = {};
for (const item of fs.readdirSync(path.join(root,'assets'),{recursive:true,withFileTypes:true})) {
  if(!item.isFile()) continue;
  const file=path.join(item.parentPath,item.name);
  const key='/'+path.relative(root,file).split(path.sep).join('/');
  assets[key] = [types[path.extname(file)],fs.readFileSync(file).toString('base64')];
}
const assetRuntime= `const phoneAssets=${JSON.stringify(assets)};const phoneAssetCache=new Map();
window.phoneAsset=function(key){if(phoneAssetCache.has(key))return phoneAssetCache.get(key);const [mime,data]=phoneAssets[key];const binary=Uint8Array.fromBase64?Uint8Array.fromBase64(data):Uint8Array.from(atob(data),c=>c.charCodeAt(0));const url=URL.createObjectURL(new Blob([binary],{type:mime}));phoneAssetCache.set(key,url);delete phoneAssets[key];return url;};`;
const used=new Set();
function processModule(line) {
  if(!line.startsWith('__d(')) return line;
  const id=Number(line.match(/},(\d+),\[/)?.[1]);
  if([14,321,652,670,368].includes(id)) {
    line=line.replaceAll('window.location','window.phoneDemo.routing.location')
             .replaceAll('window.history','window.phoneDemo.routing.history');
  }
  if(id===559) {
    // All split chunks are registered before Expo starts the first route.
    return '__d(function(){const load=()=>Promise.resolve();load.isReady=()=>true;globalThis.__loadBundleAsync=load},559,[]);';
  }
  // Local binary weights use script transport, which works on file:// in Edge, Firefox and Chrome.
  if(line.includes("'/models/ru_RU-ruslan-medium.onnx'")) line=line.replace('const t=await fetch(e);','const t=await (e.startsWith("/models/")?window.phoneDemo.modelResponse(e):fetch(e));');
  if(line.includes("'/models/rtmpose-m-wholebody.onnx'")) line=line.replace('await fetch(n)','await window.phoneDemo.modelResponse(n)');
  line=line.replace(/(["'])(\/assets\/[^"'\n]+)\1/g,(all,quote,key)=>{
    if(!assets[key])return all;
    used.add(key);
    return 'window.phoneAsset('+JSON.stringify(key)+')';
  });
  return line;
}
const files=fs.readdirSync(chunks);
const entry=files.find(f=>f.startsWith('entry-'));
const runtime=files.find(f=>f.startsWith('__expo-metro-runtime-'));
const content=[fs.readFileSync(path.join(chunks,runtime),'utf8')];
for(const name of [...files.filter(f=>f!==runtime&&f!==entry),entry]) {
  content.push(fs.readFileSync(path.join(chunks,name),'utf8').split('\n').map(processModule).join('\n'));
}
const modelDir=path.join(root,'models');
for(const [original,destination] of [['rtmpose-m-wholebody.onnx','pose.js'],['ru_RU-ruslan-medium.onnx','voice.js']]) {
  const dest=path.join(models,destination);
  const file=path.join(modelDir,original);
  if(!fs.existsSync(dest))fs.writeFileSync(dest,'window.phoneModelData["/models/'+original+'"]="'+fs.readFileSync(file).toString('base64')+'";');
}
fs.copyFileSync(path.join(modelDir,'README.md'),path.join(models,'README.md'));
const license=fs.readFileSync(path.join(modelDir,'README.md'),'utf8');
const source=path.resolve(__dirname,'../..');
const notices = ['LICENSE','node_modules/react/LICENSE','node_modules/react-dom/LICENSE','node_modules/@expo-google-fonts/manrope/LICENSE_FONT','node_modules/@expo-google-fonts/golos-text/LICENSE_FONT']
  .map(name=>name+'\n'+fs.readFileSync(path.join(source,name),'utf8')).join('\n\n');
const voiceConfig=fs.readFileSync(path.join(modelDir,'ru_RU-ruslan-medium.onnx.json'),'utf8');
const js=[fs.readFileSync(path.join(__dirname,'browser.js'),'utf8'),assetRuntime,'window.phoneVoiceConfig='+voiceConfig+';',...content];
const scripts=js.map(s=>'<script>'+s.replace(/<\/script/gi,'<\\/script')+'</script>').join('\n');
const template=fs.readFileSync(path.join(__dirname,'template.html'),'utf8');
fs.writeFileSync(path.join(out,basename),template.replace('<!--APP-->',()=>scripts+'\n<script type="text/plain" id="credits">'+license+'\n'+notices+'</script>'));
console.log('HTML',fs.statSync(path.join(out,basename)).size,'asset references',used.size,'of',Object.keys(assets).length);

const practice = path.join(out,'practice');
fs.cpSync(path.join(source,'public','practice'),practice,{recursive:true});
const speech = path.join(practice,'mobile-asr');
fs.writeFileSync(path.join(speech,'model-file.js'),'window.proInsultAsrData="'+fs.readFileSync(path.join(speech,'ru-small-0.22.tar.gz')).toString('base64')+'";');
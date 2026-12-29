// Сборка листа предпросмотра из готовых стикеров Android. Исходные PNG не изменяются.
const fs=require('node:fs')
const path=require('node:path')
const sharp=require('sharp')
const app=path.resolve(__dirname,'../app/src/main')
const rules=fs.readFileSync(path.join(app,'java/ru/brainy/assistant/Stickers.java'),'utf8')
const faces=Array.from(rules.matchAll(/new Face\("([a-z]+)","([^"]+)"/g),m=>({id:m[1],label:m[2]}))
const output=process.argv[2]||'preview.png'
async function main(){
  if(faces.length!==30||new Set(faces.map(f=>f.id)).size!==30)throw Error('Проверьте список стикеров')
  const tiles=[]
  for(const [i,{id,label}] of faces.entries()){
    const src=path.join(app,'assets/stickers',id+'.png')
    const info=await sharp(src).metadata()
    if(info.width!==512||info.height!==512||!info.hasAlpha)throw Error(id)
    const x=22+(i%5)*218,y=24+Math.floor(i/5)*236
    tiles.push({input:await sharp(src).resize(196).png().toBuffer(),left:x+11,top:y})
    const caption=label.replaceAll('&','&amp;').replaceAll('<','&lt;')
    const svg='<svg xmlns="http://www.w3.org/2000/svg" width="218" height="32"><text x="109" y="21" font-family="Arial" font-weight="bold" font-size="19" fill="#382554" text-anchor="middle">'+caption+'</text></svg>'
    tiles.push({input:Buffer.from(svg),left:x,top:y+193})
  }
  await sharp({create:{width:1134,height:1450,channels:4,background:'#eee9fc'}}).composite(tiles).png().toFile(output)
}
main().catch(e=>{console.error(e);process.exit(1)})

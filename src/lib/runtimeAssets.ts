// Файлы моделей и движков поставляются на одном сервере с приложением.
// Для HTML, открытого с диска, сборщик кладёт рядом классические скрипты с теми же байтами.
type RuntimeWindow = Window & {
  phoneDemo?: {modelResponse:(path:string)=>Promise<Response>};
  proInsultRuntimeFiles?: Record<string,string>;
};
const pending=new Map<string,Promise<string>>();

function loadFile(path:string):Promise<string>{
  const w=window as RuntimeWindow;
  const files=w.proInsultRuntimeFiles??={};
  return new Promise((resolve,reject)=>{
    const script=document.createElement('script');
    script.src=new URL('runtime/'+path+'.pack.js',document.baseURI).href;
    script.onerror=()=>{script.remove();reject(new Error('Не удалось открыть runtime/'+path));};
    script.onload=()=>{
      script.remove();
      try{
        const raw=atob(files[path]);delete files[path];
        const bytes=Uint8Array.from(raw,c=>c.charCodeAt(0));
        const mime=/\.m?js$/.test(path)?'text/javascript':path.endsWith('.wasm')?'application/wasm':'application/octet-stream';
        resolve(URL.createObjectURL(new Blob([bytes],{type:mime})));
      }catch(e){reject(e);}
    };
    document.head.appendChild(script);
  });
}

export function runtimeUrl(path:string):Promise<string>{
  if(location.protocol!=='file:' && !(window as RuntimeWindow).phoneDemo){
    const base=location.origin+'/';
    return Promise.resolve(new URL('runtime/'+path,base).href);
  }
  let task=pending.get(path);
  if(!task){
    task=loadFile(path).catch(e=>{pending.delete(path);throw e;});
    pending.set(path,task);
  }
  return task;
}
export function modelResponse(path:string){
  const demo=(window as RuntimeWindow).phoneDemo;
  return demo?demo.modelResponse(path):fetch(path);
}

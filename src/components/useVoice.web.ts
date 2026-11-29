import { useEffect, useRef, useState } from 'react';
import type { VoiceState } from './useVoice';

type Result = { result: { text?:string; partial?:string } };
type Decoder = {
  on:(event:string,cb:(event:Result)=>void)=>void;
  acceptWaveform:(buffer:AudioBuffer)=>void;
  remove:()=>void;
};
type Model = { KaldiRecognizer:new(sampleRate:number)=>Decoder; terminate:()=>void };
type Engine = { createModel:(url:string)=>Promise<Model> };
type VoiceWindow = Window & { Vosk?:Engine; proInsultAsrData?:string };
type Listener = { text:(key:number,text:string,final:boolean)=>void; status:(ready:boolean,error:string)=>void };
const listeners=new Set<Listener>();
const supported=typeof window!=='undefined' && typeof navigator.mediaDevices?.getUserMedia==='function' && typeof window.AudioContext==='function';
let generation=0, phrase=0, muted=false, ready=false, error='';
let stopCapture:(()=>void)|undefined;
let loading:Promise<Model>|undefined;
let modelUrl:string|undefined;
function publish(active:boolean,reason='') {
  ready=active;error=reason;listeners.forEach(l=>l.status(active,reason));
}
function script(url:string) {
  return new Promise<void>((resolve,reject)=>{
    const tag=document.createElement('script');tag.src=url;tag.onload=()=>{tag.remove();resolve();};
    tag.onerror=()=>{tag.remove();reject(Error('Не удалось загрузить ресурсы распознавания.'));};
    document.head.append(tag);
  });
}
async function loadModel() {
  const w=window as VoiceWindow;
  const base=new URL(location.protocol==='file:'?'practice/mobile-asr/':'/practice/mobile-asr/',document.baseURI);
  if(!w.Vosk)await script(new URL('vosk-0.0.8.js',base).href);
  const url=new URL('ru-small-0.22.tar.gz',base).href;
  if(location.protocol==='file:'){
    await script(new URL('model-file.js',base).href);
    const encoded=w.proInsultAsrData;
    if(!encoded)throw Error('Рядом с приложением отсутствует файл модели.');
    modelUrl=URL.createObjectURL(new Blob([Uint8Array.from(atob(encoded),c=>c.charCodeAt(0))]));
    delete w.proInsultAsrData;
  }else{
    const response=await fetch(url);
    if(response.ok && !response.headers.get('content-type')?.includes('text/html'))modelUrl=URL.createObjectURL(await response.blob());
    else{
      const chunks:Blob[]=[];
      for(let i=0;i<6;i++){const r=await fetch(url+'.'+i);if(!r.ok)throw Error('Модель речи недоступна.');chunks.push(await r.blob());}
      modelUrl=URL.createObjectURL(new Blob(chunks));
    }
  }
  try{return await w.Vosk!.createModel(modelUrl);}
  finally{URL.revokeObjectURL(modelUrl);modelUrl=undefined;}
}
async function start(ticket:number) {
  let stream:MediaStream|undefined, audio:AudioContext|undefined, recognizer:Decoder|undefined;
  let source:MediaStreamAudioSourceNode|undefined,node:ScriptProcessorNode|undefined;
  const release=()=>{if(node){node.onaudioprocess=null;node.disconnect();}source?.disconnect();recognizer?.remove();
    stream?.getTracks().forEach(t=>t.stop());if(audio && audio.state!=='closed')void audio.close().catch(()=>{});};
  try{
    stream=await navigator.mediaDevices.getUserMedia({audio:{channelCount:1,echoCancellation:true}});
    if(ticket!==generation){release();return;}
    audio=new AudioContext(); if(audio.state==='suspended')void audio.resume().catch(()=>{});
    stopCapture=()=>{stream?.getTracks().forEach(t=>t.stop());};
    loading??=loadModel().catch(e=>{loading=undefined;throw e;});
    const model=await loading;
    if(ticket!==generation){release();return;}
    recognizer=new model.KaldiRecognizer(audio.sampleRate);
    const emit=(event:Result,final:boolean)=>{
      if(ticket!==generation||muted)return;
      const text=(event.result.text||event.result.partial||'').trim();
      if(text)listeners.forEach(l=>l.text(phrase,text,final));if(final)phrase++;
    };
    recognizer.on('result',v=>emit(v,true));recognizer.on('partialresult',v=>emit(v,false));
    source=audio.createMediaStreamSource(stream);node=audio.createScriptProcessor(4096,1,1);
    node.onaudioprocess=e=>{if(!muted)recognizer?.acceptWaveform(e.inputBuffer);};source.connect(node);node.connect(audio.destination);
    const state=()=>{if(ticket===generation)publish(audio?.state==='running');};
    audio.onstatechange=state;
    const wake=()=>{if(audio?.state==='suspended')void audio.resume().catch(()=>{});};
    document.addEventListener('pointerdown',wake);
    stopCapture=()=>{document.removeEventListener('pointerdown',wake);release();};state();
  }catch(e){release();if(ticket===generation){stopCapture=undefined;publish(false,e instanceof DOMException && e.name==='NotAllowedError'?'Доступ к микрофону запрещён':'Не удалось запустить распознавание. Проверьте микрофон и файлы модели.');}}
}
function visibilityChanged(){
  if(document.hidden){
    generation++;stopCapture?.();stopCapture=undefined;publish(false);
  }else if(listeners.size){void start(++generation);}
}
export function setVoiceMuted(on:boolean){muted=on;}
export function useVoice(enabled:boolean,onText:(text:string,final:boolean)=>boolean):VoiceState {
  const latest=useRef(onText);
  useEffect(()=>{latest.current=onText;});
  const [state,setState]=useState({ready:false,error:''}),[heard,setHeard]=useState('');
  useEffect(()=>{
    if(!enabled||!supported)return;
    let used=-1;
    const listener:Listener={text:(key,text,final)=>{setHeard(text);if(key!==used && latest.current(text,final))used=key;},
      status:(active,reason)=>setState({ready:active,error:reason})};
    listeners.add(listener);listener.status(ready,error);
    if(listeners.size===1){
      document.addEventListener('visibilitychange',visibilityChanged);
      if(!document.hidden)void start(++generation);
    }
    return ()=>{listeners.delete(listener);if(!listeners.size){
      document.removeEventListener('visibilitychange',visibilityChanged);
      generation++;stopCapture?.();stopCapture=undefined;publish(false);
    }};
  },[enabled]);
  return {supported,denied:Boolean(state.error),error:state.error,ready:enabled&&state.ready,heard:enabled?heard:''};
}


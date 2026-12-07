import {useEffect,useRef,useState} from 'react';
import {Text,View} from 'react-native';
import jsQR from 'jsqr';
export function QrScanner({found}:{found:(code:string)=>void}){
 const video=useRef<HTMLVideoElement>(null);const callback=useRef(found);useEffect(()=>{callback.current=found;},[found]);const [error,setError]=useState('');
 useEffect(()=>{let stopped=false;let stream:MediaStream|undefined;let raf=0;let last=0;
  void(async()=>{try{stream=await navigator.mediaDevices.getUserMedia({video:{facingMode:'environment',width:640,height:480}});if(stopped){stream.getTracks().forEach(t=>t.stop());return;}const v=video.current;if(!v)return;v.srcObject=stream;await v.play();const canvas=document.createElement('canvas'),ctx=canvas.getContext('2d',{willReadFrequently:true})!;
   const loop=(now:number)=>{if(stopped)return;if(v.readyState>=2&&now-last>180){last=now;canvas.width=v.videoWidth;canvas.height=v.videoHeight;ctx.drawImage(v,0,0);const data=ctx.getImageData(0,0,canvas.width,canvas.height);const qr=jsQR(data.data,data.width,data.height,{inversionAttempts:'dontInvert'});if(qr){callback.current(qr.data);return;}}raf=requestAnimationFrame(loop);};raf=requestAnimationFrame(loop);
  }catch{setError('Разрешите камеру или введите код вручную.');}})();return()=>{stopped=true;cancelAnimationFrame(raf);stream?.getTracks().forEach(t=>t.stop());};},[]);
 return <View style={{height:230,backgroundColor:'#17131d',borderRadius:18,overflow:'hidden'}}><video ref={video} muted playsInline style={{width:'100%',height:'100%',objectFit:'cover'}}/>{error?<Text style={{position:'absolute',bottom:10,color:'#fff',padding:12}}>{error}</Text>:null}</View>;
}

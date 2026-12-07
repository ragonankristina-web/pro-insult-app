import {useEffect,useState} from 'react';
import Svg,{Circle,G,Line,Polyline} from 'react-native-svg';
import {View,Text} from 'react-native';
import {movementNames,sideNames,type Prescription} from '../lib/prescription';
export function MotorExample({plan,paused=false}:{plan:Prescription;paused?:boolean}){
 const [t,setT]=useState(0);
 useEffect(()=>{if(paused)return;const id=setInterval(()=>setT(v=>(v+2*.065/plan.secondsPerRep)%2),65);return()=>clearInterval(id);},[paused,plan.secondsPerRep]);
 const progress=(1-Math.cos(t*Math.PI))/2,a=plan.amplitude*progress*Math.PI/180;
 const sides:('left'|'right')[]=plan.side==='both'?['left','right']:[plan.side];
 return <View style={{flex:1,backgroundColor:'#221b2c',alignItems:'center',justifyContent:'center'}}><Svg width="100%" height="85%" viewBox="0 0 300 260">
  <Circle cx={150} cy={48} r={22} fill="none" stroke="#e9d9f1" strokeWidth={4}/><Polyline points="125,100 150,85 175,100 170,185 130,185 125,100" fill="none" stroke="#bca5d0" strokeWidth={4}/><Line x1={138} y1={185} x2={128} y2={248} stroke="#bca5d0" strokeWidth={4}/><Line x1={162} y1={185} x2={172} y2={248} stroke="#bca5d0" strokeWidth={4}/>
  {sides.map(side=>{const sign=side==='left'?1:-1,S={x:150+sign*25,y:100},E={x:S.x,y:155};
   const elbow=plan.movement==='raise'?{x:S.x+sign*Math.sin(a)*58,y:S.y+Math.cos(a)*58}:E;
   const wrist=plan.movement==='elbow'?{x:E.x+sign*Math.sin(a)*53,y:E.y+Math.cos(a)*53}:{x:elbow.x+(elbow.x-S.x)*.9,y:elbow.y+(elbow.y-S.y)*.9};
   return <G key={side}><Polyline points={[S.x+','+S.y,elbow.x+','+elbow.y,wrist.x+','+wrist.y].join(' ')} fill="none" stroke="#d7b5ee" strokeWidth={6} strokeLinecap="round"/>
    {plan.movement==='hand'?Array.from({length:5},(_,i)=>{const angle=-Math.PI/2+(i-2)*(.12+progress*plan.amplitude/100*.4);return <Line key={i} x1={wrist.x} y1={wrist.y} x2={wrist.x+Math.cos(angle)*24} y2={wrist.y+Math.sin(angle)*24} stroke="#d7b5ee" strokeWidth={3}/>;}):null}
   </G>;
  })}
 </Svg><Text style={{position:'absolute',bottom:8,color:'#eee',fontSize:12}}>{movementNames[plan.movement]} · {sideNames[plan.side]} · цель {plan.amplitude}{plan.movement==='hand'?'%':'°'}</Text></View>;
}

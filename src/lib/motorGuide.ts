import {angle,KP,SCORE,type PoseFrame} from './rtmpose';
import type {Prescription} from './prescription';
export function motorValue(f:PoseFrame,p:Prescription):number|null{
 if(p.side==='both'){const left=motorValue(f,{...p,side:'left'}),right=motorValue(f,{...p,side:'right'});if(left===null||right===null)return null;return p.movement==='elbow'?Math.max(left,right):Math.min(left,right);}
 const L=p.side==='left',points=f.points,sh=points[L?KP.leftShoulder:KP.rightShoulder],el=points[L?KP.leftElbow:KP.rightElbow],wr=points[L?KP.leftWrist:KP.rightWrist];
 if(!sh||!el||!wr||Math.min(sh.score,el.score,wr.score)<SCORE)return null;
 if(p.movement==='raise')return Math.acos(Math.max(-1,Math.min(1,(el.y-sh.y)/(Math.hypot(el.x-sh.x,el.y-sh.y)||1))))*180/Math.PI;
 if(p.movement==='elbow')return angle(sh,el,wr);
 const h=L?KP.leftHand:KP.rightHand,base=points[h],middle=points[h+9];const tips=[8,12,16,20].map(i=>points[h+i]).filter(x=>x?.score>SCORE);
 if(!base||!middle||base.score<SCORE||middle.score<SCORE||tips.length<3)return null;
 const dist=(a:typeof base,b:typeof base)=>Math.hypot(a.x-b.x,a.y-b.y);
 return Math.max(0,Math.min(1,(tips.reduce((s,t)=>s+dist(base,t),0)/tips.length/(dist(base,middle)||1)-1.05)/.75))*100;
}
export function drawMotorGuide(ctx:CanvasRenderingContext2D,f:PoseFrame,target:Prescription,body=true){
 if(target.side==='both'){drawMotorGuide(ctx,f,{...target,side:'left'});drawMotorGuide(ctx,f,{...target,side:'right'},false);return;}
 const points=f.points,L=target.side==='left';const s=points[L?5:6],e=points[L?7:8],w=points[L?9:10];if(!s||!e||!w||Math.min(s.score,e.score,w.score)<SCORE)return;
 const scale=f.width/640,sign=points[5].x>points[6].x?(L?1:-1):(L?-1:1);ctx.save();ctx.strokeStyle='rgba(230,255,255,0.5)';ctx.lineWidth=2.5*scale;ctx.setLineDash([8*scale,9*scale]);ctx.lineCap='round';
 const line=(a:{x:number;y:number},b:{x:number;y:number})=>{ctx.beginPath();ctx.moveTo(a.x,a.y);ctx.lineTo(b.x,b.y);ctx.stroke();};
 if(body)for(const [a,b] of [[5,6],[5,11],[6,12],[11,12]])if(points[a]?.score>SCORE&&points[b]?.score>SCORE)line(points[a],points[b]);
 if(target.movement==='hand'){
  const spread=.25+target.amplitude/100*.9;for(let i=0;i<5;i++){const a=-Math.PI/2+(i-2)*spread*.35;line(w,{x:w.x+Math.cos(a)*60*scale,y:w.y+Math.sin(a)*60*scale});}
 }else if(target.movement==='raise'){
  const r=target.amplitude*Math.PI/180,len=Math.hypot(e.x-s.x,e.y-s.y)+Math.hypot(w.x-e.x,w.y-e.y);line(s,{x:s.x+sign*Math.sin(r)*len,y:s.y+Math.cos(r)*len});
 }else{
  line(s,e);const shoulderAngle=Math.atan2(s.y-e.y,s.x-e.x);const a=shoulderAngle+sign*(180-target.amplitude)*Math.PI/180;const len=Math.hypot(w.x-e.x,w.y-e.y);line(e,{x:e.x+Math.cos(a)*len,y:e.y+Math.sin(a)*len});
 }ctx.restore();
}

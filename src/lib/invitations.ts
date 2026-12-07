import {validPrescription,type Prescription} from './prescription';
import type { Metric, Message } from './demo';
import { exerciseLibrary, type PlanExercise } from './exerciseLibrary';
import { callLabel, meetingUrl, readCall } from './calls';

export const packetPrefix = 'PRO/занятие/1 ';
export type Invitation = {
  type:'invite'; id:string; at:string; minutes:number; title:string; kind:'group'|'individual'; metric:Metric; prescriptions?:Record<string,Prescription>; metrics?:Metric[]; exerciseIds?:string[]; exercises?:PlanExercise[]; allDay?:boolean; room?:string;
};
type Answer = {type:'answer'; id:string; accept:boolean; title:string; at:string};
type Packet = Invitation | Answer;

export const pack = (p:Packet) => packetPrefix + JSON.stringify(p);

export function unpack(text:string):Packet|null {
  if(!text.startsWith(packetPrefix))return null;
  try {
    const p=JSON.parse(text.slice(packetPrefix.length));
    if(!p || typeof p.id!=='string' || !/^n[\w-]{6,80}$/.test(p.id) || typeof p.title!=='string' ||
      !p.title.trim() || p.title.length>120 || typeof p.at!=='string' || !Number.isFinite(Date.parse(p.at)))return null;
    if(p.type==='answer' && typeof p.accept==='boolean')return p;
    if(p.type==='invite' && Number.isInteger(p.minutes) && p.minutes>=1 && p.minutes<=1440 &&
      ['group','individual'].includes(p.kind) && ['moto','speech','think'].includes(p.metric)){
      if(p.allDay!==undefined && typeof p.allDay!=='boolean')return null;
      if(p.metrics!==undefined && (!Array.isArray(p.metrics) || !p.metrics.length || p.metrics.some((m:unknown)=>!['moto','speech','think'].includes(String(m)))))return null;
      if(p.exercises!==undefined && (!Array.isArray(p.exercises) || p.exercises.length>100 || p.exercises.some((e:unknown)=>{
        if(!e || typeof e!=='object')return true;
        const x=e as Record<string,unknown>;
        return typeof x.id!=='string' || typeof x.title!=='string' || typeof x.about!=='string' || !['moto','speech','think'].includes(String(x.metric));
      })))return null;
      if(p.exerciseIds!==undefined){
        if(!Array.isArray(p.exerciseIds) || p.exerciseIds.length>100 || p.exerciseIds.some((id:unknown)=>typeof id!=='string' || !exerciseLibrary.some(e=>e.id===id)))return null;
        p.exercises=p.exerciseIds.map((id:string)=>exerciseLibrary.find(e=>e.id===id)!);
      }
      if(p.prescriptions!==undefined&&(!p.prescriptions||typeof p.prescriptions!=='object'||Array.isArray(p.prescriptions)||Object.values(p.prescriptions).some(v=>!validPrescription(v))))return null;
      const room=typeof p.room==='string'?meetingUrl(p.room):null;
      return {...p,room:room??undefined};
    }
  } catch { /* Обычный текст в переписке. */ }
  return null;
}
export function describe(p:Packet) {
  const allDay=p.type==='invite' && p.allDay;
  const start=new Date(p.at).toLocaleString('ru-RU',allDay?{day:'numeric',month:'long'}:{day:'numeric',month:'long',hour:'2-digit',minute:'2-digit'})+(allDay?' · в течение дня':'');
  if(p.type==='answer')return (p.accept?'Участие подтверждено':'Участие отклонено')+' · '+p.title+' · '+start;
  return (p.kind==='group'?'Групповое занятие':'Индивидуальное занятие')+' «'+p.title+'», '+start+', '+p.minutes+' мин.'+(p.exercises?.length?' Упражнения: '+p.exercises.map(e=>e.title).join(', ')+'.':'');
}
export function displayMessage(text:string) {
  const call=readCall(text);
  if(call)return callLabel(call.kind)+' · Яндекс Телемост';
  const p=unpack(text);
  return p?describe(p):text;
}
export function invitationEndsAt(p:Invitation){
  const end=new Date(p.at);if(p.allDay)end.setDate(end.getDate()+1);return +end;
}
export function pendingInvitations(messages:Message[],now:number) {
  const invites=new Map<string,Invitation>(), answered=new Set<string>();
  for(const m of messages) {
    const p=unpack(m.text);
    if(p?.type==='invite' && !m.mine){
      if(invitationEndsAt(p)>now)invites.set(p.id,p);
    }
    if(p?.type==='answer' && m.mine)answered.add(p.id);
  }
  return [...invites.values()].filter(p=>!answered.has(p.id)).sort((a,b)=>Date.parse(a.at)-Date.parse(b.at));
}

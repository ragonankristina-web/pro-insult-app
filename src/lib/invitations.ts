import type { Metric, Message } from './demo';
import { callLabel, meetingUrl, readCall } from './calls';

export const packetPrefix = 'PRO/занятие/1 ';
export type Invitation = {
  type:'invite'; id:string; at:string; minutes:number; title:string; kind:'group'|'individual'; metric:Metric; room?:string;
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
      const room=typeof p.room==='string'?meetingUrl(p.room):null;
      return {...p,room:room??undefined};
    }
  } catch { /* Обычный текст в переписке. */ }
  return null;
}
export function describe(p:Packet) {
  const start=new Date(p.at).toLocaleString('ru-RU',{day:'numeric',month:'long',hour:'2-digit',minute:'2-digit'});
  if(p.type==='answer')return (p.accept?'Участие подтверждено':'Участие отклонено')+' · '+p.title+' · '+start;
  return (p.kind==='group'?'Групповое занятие':'Индивидуальное занятие')+' «'+p.title+'», '+start+', '+p.minutes+' мин.';
}
export function displayMessage(text:string) {
  const call=readCall(text);
  if(call)return callLabel(call.kind)+' · Яндекс Телемост';
  const p=unpack(text);
  return p?describe(p):text;
}
export function pendingInvitations(messages:Message[],now:number) {
  const invites=new Map<string,Invitation>(), answered=new Set<string>();
  for(const m of messages) {
    const p=unpack(m.text);
    if(p?.type==='invite' && !m.mine && Date.parse(p.at)>now)invites.set(p.id,p);
    if(p?.type==='answer' && m.mine)answered.add(p.id);
  }
  return [...invites.values()].filter(p=>!answered.has(p.id)).sort((a,b)=>Date.parse(a.at)-Date.parse(b.at));
}

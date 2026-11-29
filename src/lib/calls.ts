// Участники получают ссылку через личные сообщения с подтверждённой связью.
const prefix='PRO/звонок/1 ';
export type CallInvite = {kind:'individual'|'group'; url:string};

export function meetingUrl(raw:string):string|null {
  try {
    const url=new URL(raw.trim());
    if(url.protocol!=='https:' || url.username || url.password || url.port ||
      !['telemost.yandex.ru','telemost.360.yandex.ru'].includes(url.hostname) ||
      !/^\/j\/\d{6,32}\/?$/.test(url.pathname))return null;
    return 'https://'+url.hostname+url.pathname.replace(/\/$/,'');
  }catch{return null;}
}
export function packCall(call:CallInvite){return prefix+JSON.stringify(call);}
export function readCall(text:string):CallInvite|null {
  if(!text.startsWith(prefix))return null;
  try{
    const value=JSON.parse(text.slice(prefix.length));
    if(!value || !['individual','group'].includes(value.kind) || typeof value.url!=='string')return null;
    const url=meetingUrl(value.url);
    return url?{kind:value.kind,url}:null;
  }catch{return null;}
}
export const callLabel=(kind:CallInvite['kind'])=>kind==='group'?'Групповой звонок':'Индивидуальный звонок';

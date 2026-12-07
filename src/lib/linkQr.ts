import makeQr from 'qrcode-generator';
export const makeLinkCode=(number:string)=>'PRO_INSULT_LINK:1:'+encodeURIComponent(number.trim());
export function readLinkCode(text:string){const s=text.trim();if(!s.startsWith('PRO_INSULT_LINK:1:'))return null;let code:string;try{code=decodeURIComponent(s.slice(18));}catch{return null;}return /^#(?:пац|врач|ухаж)-[\p{L}\p{N}-]{1,40}$/u.test(code)?code:null;}
export function qrMatrix(number:string){const q=makeQr(0,'M');q.addData(makeLinkCode(number),'Byte');q.make();return Array.from({length:q.getModuleCount()},(_,r)=>Array.from({length:q.getModuleCount()},(_,c)=>q.isDark(r,c)));}

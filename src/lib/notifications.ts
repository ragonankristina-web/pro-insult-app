import { useChat } from './chat';
import { useLinks } from './links';

export function useChatNotifications(){
  const {links}=useLinks(true);const chat=useChat();
  const requests=links.filter(l=>l.status==='pending'&&l.incoming).length;
  const threads=new Set(links.filter(l=>l.status==='accepted').map(l=>l.other_id));
  const messages=[...threads].reduce((sum,id)=>sum+chat.unread(id),0);
  return {requests,messages,total:requests+messages};
}

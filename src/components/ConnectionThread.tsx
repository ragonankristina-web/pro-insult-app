import {useState} from 'react';
import {router} from 'expo-router';
import {Text,View} from 'react-native';
import {useLinks} from '../lib/links';
import type {Link} from '../lib/supabase';
import {useTheme} from '../theme/ThemeContext';
import {BackHeader,TabScreen} from './Shell';
import {Button,Field,Notice} from './ui';
export function ConnectionThread({link}:{link:Link}){
 const {c}=useTheme();const api=useLinks(true);const [decline,setDecline]=useState(false),[reason,setReason]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState('');
 const answer=async(accept:boolean)=>{setBusy(true);setError('');try{const failure=await api.respond(link.id,accept,reason);if(failure)setError(failure);}catch{setError('Не удалось обработать заявку. Проверьте интернет.');}finally{setBusy(false);}};
 return <TabScreen header={<BackHeader title={link.other_name}/>}>
  <Button title="Все чаты" variant="text" onPress={()=>router.setParams({with:undefined})}/>
  <View style={{padding:18,borderRadius:18,backgroundColor:c.pink,gap:12}}>
   <Text style={{color:c.ink,fontSize:18,fontWeight:'700'}}>Связывание аккаунтов</Text>
   <Text style={{color:c.inkSoft}}>{link.other_name} · {link.other_number}</Text>
   {link.status==='declined'?<Notice tone="info">Запрос отклонён{link.rejection_reason?'. Причина: '+link.rejection_reason:'.'}</Notice>:link.incoming?<>
    <Text style={{color:c.ink}}>Этот человек хочет связать с вами аккаунт. Проверьте имя и код. Только ваше подтверждение откроет доступ к переписке и назначениям.</Text>
    <Button title="Подтвердить связь в чате" disabled={busy} onPress={()=>{void answer(true);}}/>
    <Button title="Отклонить заявку" variant="soft" disabled={busy} onPress={()=>setDecline(true)}/>
    {decline?<><Field label="Причина отказа (необязательно)" value={reason} onChangeText={setReason} maxLength={300} multiline placeholder="Например: указан неверный врач"/><Button title="Отклонить и отправить причину" loading={busy} onPress={()=>{void answer(false);}}/></>:null}
   </>:<Text style={{color:c.inkSoft}}>Заявка отправлена. Ждём подтверждения получателя в этом чате.</Text>}
   {error?<Notice tone="error">{error}</Notice>:null}
  </View>
 </TabScreen>;
}
export function PendingConnections(){const {links}=useLinks(true);const {c}=useTheme();return <>{links.filter(l=>l.status!=='accepted').map(l=><Button key={l.id} variant="soft" title={l.other_name+' · '+(l.status==='declined'?'Запрос отклонён':l.incoming?'Входящая заявка':'Ожидает подтверждения')} onPress={()=>router.setParams({with:l.other_id})}/>)}<Text style={{color:c.inkMute,fontSize:12}}>Связь по коду или QR подтверждается только в чате.</Text></>;}

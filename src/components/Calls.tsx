import { useEffect, useRef, useState } from 'react';
import { Linking, Modal, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { useChat } from '../lib/chat';
import { callLabel, meetingUrl, packCall, readCall, type CallInvite } from '../lib/calls';
import { usePeople } from '../lib/people';
import { useTheme } from '../theme/ThemeContext';
import { Button, Notice } from './ui';

type Contact={id:string;name:string};
const service='https://telemost.yandex.ru/';

export function RoomField({value,change}:{value:string;change:(url:string)=>void}){
  const {c}=useTheme();
  const [error,setError]=useState('');
  return <View style={{gap:8,width:'100%'}}>
    <Text style={{color:c.inkSoft}}>Создайте встречу в Яндекс Телемосте и вставьте её ссылку. Можно использовать уже созданную встречу.</Text>
    <Button variant="soft" title="Открыть Яндекс Телемост" onPress={()=>{void Linking.openURL(service).catch(()=>setError('Не удалось открыть Телемост.'));}}/>
    <TextInput accessibilityLabel="Ссылка на встречу" placeholder="https://telemost.yandex.ru/j/…" value={value} onChangeText={change}
      autoCapitalize="none" autoCorrect={false} keyboardType="url" placeholderTextColor={c.inkMute}
      style={{minHeight:50,borderRadius:14,borderWidth:1,borderColor:c.line,color:c.ink,paddingHorizontal:12}}/>
    {!!value.trim() && !meetingUrl(value) && <Notice tone="error">Вставьте ссылку на конкретную встречу Телемоста с числовым кодом.</Notice>}
    {!!error && <Notice tone="error">{error}</Notice>}
  </View>;
}

export function JoinCall({url,label='Подключиться к звонку',onOpen}:{url:string;label?:string;onOpen?:()=>void}){
  const [error,setError]=useState('');
  const join=()=>{
    const target=meetingUrl(url);
    if(!target){setError('Некорректная ссылка на встречу.');return;}
    void Linking.openURL(target).then(onOpen).catch(()=>setError('Не удалось открыть звонок. Попробуйте ещё раз.'));
  };
  return <View style={{gap:4}}><Button title={label} onPress={join}/>{!!error&&<Notice tone="error">{error}</Notice>}</View>;
}

export function StartCall({contacts,group=false,preselect=false}:{contacts:Contact[];group?:boolean;preselect?:boolean}){
  const {c}=useTheme();
  const chat=useChat();
  const [shown,setShown]=useState(false),[url,setUrl]=useState('');
  const [chosen,setChosen]=useState<string[]>([]),[sent,setSent]=useState<string|null>(null);
  const [error,setError]=useState(''),[busy,setBusy]=useState(false);
  const lock=useRef(false);
  const kind=group?'group':'individual';
  const close=()=>{if(!lock.current)setShown(false);};
  const available=contacts.filter(p=>chat.isReal(p.id));
  const ids=available.filter(p=>chosen.includes(p.id)).map(p=>p.id);
  const room=meetingUrl(url);
  const enough=group?ids.length>=2:ids.length===1;
  const start=()=>{
    setChosen(!group||preselect?available.map(p=>p.id):[]);
    setUrl('');setSent(null);setError('');setShown(true);
  };
  const invite=async()=>{
    if(!room || !enough || lock.current || sent)return;
    lock.current=true;setBusy(true);setError('');
    try{
      const failure=await chat.broadcast(ids,packCall({kind,url:room}));
      if(failure)setError(failure);else setSent(room);
    }catch{setError('Не удалось отправить приглашение. Проверьте связь.');}
    finally{lock.current=false;setBusy(false);}
  };
  return <>
    <Button title={group?'Групповой звонок':'Позвонить'} variant="soft" disabled={available.length<(group?2:1)} onPress={start}/>
    <Modal visible={shown} transparent animationType="fade" onRequestClose={close}>
      <View style={styles.back}><View style={[styles.panel,{backgroundColor:c.surface}]}>
        <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{gap:12}}>
          <Text accessibilityRole="header" style={{color:c.ink,fontSize:20,fontWeight:'700'}}>{callLabel(kind)}</Text>
          {sent?<>
            <Notice tone="ok">Приглашение отправлено в чат.</Notice>
            <JoinCall url={sent}/>
          </>:<>
            {group?<><Text style={{color:c.ink}}>Участники · выбрано {ids.length}</Text>
              {available.map(p=><Button key={p.id} variant={chosen.includes(p.id)?'grad':'soft'} title={(chosen.includes(p.id)?'✓ ':'')+p.name}
                disabled={busy} onPress={()=>setChosen(prev=>prev.includes(p.id)?prev.filter(id=>id!==p.id):[...prev,p.id])}/>)}</>:
              <Text style={{color:c.ink}}>{available[0]?.name}</Text>}
            <RoomField value={url} change={setUrl}/>
            <Button title="Пригласить на звонок" disabled={!room||!enough} loading={busy} onPress={invite}/>
          </>}
          {!!error && <Notice tone="error">{error}</Notice>}
          <Button variant="text" title="Закрыть" onPress={close} disabled={busy}/>
        </ScrollView>
      </View></View>
    </Modal>
  </>;
}

// Приглашение также остаётся в чате, если человек открыл приложение позже.
export function IncomingCall(){
  const people=usePeople(),chat=useChat();
  const {c}=useTheme();
  const [seen,setSeen]=useState<string[]>([]);
  const [now,setNow]=useState(Date.now);
  useEffect(()=>{const timer=setInterval(()=>setNow(Date.now()),15000);return ()=>clearInterval(timer);},[]);
  let latest:{key:string;name:string;call:CallInvite;at:number}|null=null;
  for(const contact of [...people.doctors,...people.patients,...people.caregivers]){
    for(const m of chat.messages(contact.other_id)){
      if(m.mine || !m.at || m.at<now-90000 || !m.id)continue;
      const call=readCall(m.text),key=contact.other_id+'/'+m.id;
      if(call && !seen.includes(key) && (!latest||m.at>latest.at))latest={key,name:contact.other_name,call,at:m.at};
    }
  }
  if(!latest)return null;
  const {key,name,call}=latest;
  const dismiss=()=>setSeen(prev=>[...prev,key]);
  return <Modal visible transparent animationType="fade" onRequestClose={dismiss}>
    <View style={styles.back}><View style={[styles.panel,{backgroundColor:c.surface}]}>
      <Text accessibilityLiveRegion="polite" style={{color:c.ink,fontSize:20,fontWeight:'700'}}>{callLabel(call.kind)}</Text>
      <Text style={{color:c.inkSoft}}>{name} приглашает вас в Яндекс Телемост.</Text>
      <JoinCall url={call.url} label="Ответить на звонок" onOpen={dismiss}/>
      <Button title="Сейчас не могу" variant="soft" onPress={dismiss}/>
    </View></View>
  </Modal>;
}
const styles=StyleSheet.create({
  back:{flex:1,backgroundColor:'rgba(31,19,39,0.55)',padding:20,justifyContent:'center',alignItems:'center'},
  panel:{width:'100%',maxWidth:470,maxHeight:'85%',padding:18,borderRadius:22,gap:12},
});

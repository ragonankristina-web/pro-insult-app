import { useLocalSearchParams, usePathname, router } from 'expo-router';
import { useEffect, useState, type ReactNode } from 'react';
import { Animated, Modal, Platform, Pressable, ScrollView, Text, View } from 'react-native';
import { useAuth } from '../lib/Auth';
import { useLinks } from '../lib/links';
import { useChatNotifications } from '../lib/notifications';
import { useTheme } from '../theme/ThemeContext';
import {QrScanner} from './QrScanner';
import {readLinkCode} from '../lib/linkQr';
import { Icon } from './Icon';
import { Button, Field, Notice } from './ui';

export function ChatRequests({children}:{children:(blocked:boolean)=>ReactNode}){
  const {c}=useTheme();const path=usePathname();const params=useLocalSearchParams<{requests?:string;add?:string}>();
  const [open,setOpen]=useState(params.requests==='1');const [lift]=useState(()=>new Animated.Value(0));
  const {requests}=useChatNotifications();
  const envelopeColor=requests?'#8050AD':'#83818A';
  useEffect(()=>{void Promise.resolve().then(()=>setOpen(params.requests==='1'));},[params.requests]);
  useEffect(()=>{const animation=Animated.loop(Animated.sequence([
    Animated.timing(lift,{toValue:-5,duration:1500,useNativeDriver:Platform.OS!=='web'}),
    Animated.timing(lift,{toValue:0,duration:1500,useNativeDriver:Platform.OS!=='web'}),
  ]));animation.start();return()=>animation.stop();},[lift]);
  const close=()=>{setOpen(false);if(params.requests)router.setParams({requests:undefined,add:undefined});};
  return <View style={{flex:1}}>
    {children(open&&path==='/chat')}
    {path==='/chat'?<>
      <Animated.View style={{position:'absolute',left:14,bottom:112,transform:[{translateY:lift}],zIndex:20}}>
        <Pressable onPress={()=>{router.setParams({requests:'1',add:undefined});setOpen(true);}} accessibilityRole="button" accessibilityLabel={requests?`Входящие заявки: ${requests}`:'Входящие заявки — новых нет'}
          style={{width:56,height:56,borderRadius:28,alignItems:'center',justifyContent:'center',backgroundColor:envelopeColor,shadowColor:envelopeColor,shadowOpacity:requests?0.3:0.12,shadowRadius:8,shadowOffset:{width:0,height:4},elevation:7}}>
          <Icon name="mail" color="#fff" size={27}/>
          {requests?<View style={{position:'absolute',right:-4,top:-4,minWidth:22,height:22,borderRadius:11,backgroundColor:c.surface,borderWidth:2,borderColor:'#8050AD',alignItems:'center',justifyContent:'center'}}><Text style={{color:'#8050AD',fontSize:12,fontWeight:'700'}}>{requests>99?'99+':requests}</Text></View>:null}
        </Pressable>
      </Animated.View>
      <Modal visible={open} transparent animationType="slide" onRequestClose={close}>
        <View style={{flex:1,backgroundColor:'#0007',justifyContent:'flex-end'}}>
          <Pressable accessibilityRole="button" accessibilityLabel="Закрыть запросы" onPress={close} style={{flex:1,minHeight:36}}/>
          <View accessibilityViewIsModal style={{maxHeight:'85%',backgroundColor:c.bg,borderTopLeftRadius:24,borderTopRightRadius:24,width:'100%',maxWidth:540,alignSelf:'center'}}>
            <View style={{padding:18,flexDirection:'row',alignItems:'center',justifyContent:'space-between'}}>
              <Text accessibilityRole="header" style={{color:c.ink,fontSize:21,fontWeight:'700'}}>{params.add==='1'?'Добавить собеседника':'Входящие заявки'}</Text>
              <Pressable accessibilityRole="button" accessibilityLabel="Закрыть окно запросов" onPress={close} style={{padding:10}}><Icon name="close" color={c.ink} size={22}/></Pressable>
            </View>
            <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{paddingHorizontal:18,paddingBottom:36,gap:14}}><RequestsContent/></ScrollView>
          </View>
        </View>
      </Modal>
    </>:null}
  </View>;
}

function RequestsContent(){
  const {c}=useTheme();const {profile}=useAuth();const api=useLinks(true);
  const params=useLocalSearchParams<{add?:string}>();
  const [scan,setScan]=useState(false);
  const [number,setNumber]=useState('');const [busy,setBusy]=useState(false);
  const [message,setMessage]=useState<{error:boolean;text:string}|null>(null);
  const run=async(action:()=>Promise<string|null>,success:string)=>{
    if(busy)return;setBusy(true);setMessage(null);
    try{const error=await action();setMessage({error:Boolean(error),text:error||success});}
    catch{setMessage({error:true,text:'Не удалось выполнить действие. Проверьте интернет.'});}
    finally{setBusy(false);}
  };
  const send=()=>run(async()=>{const result=await api.request(number.trim());if(result.error)return result.error;setNumber('');return null;},'Запрос отправлен. Получатель должен подтвердить связь в чате.');
  const incoming=api.links.filter(l=>l.status==='pending'&&l.incoming);
  if(params.add==='1')return <>
    <Text style={{color:c.inkSoft}}>Введите код человека, которого хотите добавить в чаты.</Text>
    <Button title={scan?'Закрыть сканер':'Сканировать QR-код'} variant="soft" onPress={()=>setScan(v=>!v)}/>
    {scan?<QrScanner found={code=>{setScan(false);const number=readLinkCode(code);if(number)setNumber(number);else setMessage({error:true,text:'Это не QR-код аккаунта PRO Инсульт.'});}}/>:null}
    <Field autoFocus={params.add==='1'} label="Код врача или пациента" icon="link" value={number} onChangeText={setNumber} placeholder={profile?.role==='doctor'?'#пац-0001':'#врач-0001'} autoCapitalize="none" autoCorrect={false} onSubmitEditing={send}/>
    <Button title="Отправить запрос" disabled={!number.trim()||busy} loading={busy} onPress={send}/>
    {message?<Notice tone={message.error?'error':'ok'}>{message.text}</Notice>:null}
    {api.error?<Notice tone="error">{api.error}</Notice>:null}
  </>;
  return <>
    {message?<Notice tone={message.error?'error':'ok'}>{message.text}</Notice>:null}
    {api.error?<Notice tone="error">{api.error}</Notice>:null}
    {!incoming.length?<Text style={{color:c.inkSoft}}>Нет входящих заявок, ожидающих вашего подтверждения.</Text>:null}
    {incoming.map(l=><View key={l.id} style={{padding:14,borderRadius:16,backgroundColor:c.pink,gap:8}}>
      <Text style={{color:c.ink,fontWeight:'700'}}>{l.other_name} · {l.other_number}</Text>
      <Text style={{color:c.inkSoft}}>Ждёт вашего подтверждения</Text>
      <Button title="Открыть заявку в чате" onPress={()=>{router.setParams({with:l.other_id,requests:undefined,add:undefined});}}/>
    </View>)}
  </>;
}

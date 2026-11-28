import AsyncStorage from '@react-native-async-storage/async-storage';
import { AppState, Platform } from 'react-native';
import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import { backendConfigured, supabase } from './supabase';
import { validWorkout, type Workout } from './workout';

const Context = createContext<{records:Workout[];ready:boolean;notice:string;save:(w:Workout)=>Promise<void>}|null>(null);
export function useJournal(){const ctx=useContext(Context);if(!ctx)throw Error('Workout journal missing');return ctx;}
export function WorkoutJournal({owner,cloud,children}:{owner:string|null;cloud:boolean;children:ReactNode}) {
  const [records,setRecords]=useState<Workout[]>([]);
  const [ready,setReady]=useState(false);
  const [notice,setNotice]=useState('');
  const prefix='pro-insult:workouts:v1:'+owner+':';
  const dirty=prefix+'pending:';
  const alive=useRef(true);
  const merge=useCallback((items:Workout[])=>{
    if(!alive.current)return;
    setRecords(old=>Array.from(new Map([...old,...items].map(w=>[w.id,w])).values()).sort((a,b)=>b.ended-a.ended||b.id.localeCompare(a.id)));
  },[]);
  const busy=useRef(false);
  const sync=useCallback(async()=>{
    if(!owner||!cloud||!backendConfigured||busy.current)return;
    busy.current=true;
    try{
      const keys=(await AsyncStorage.getAllKeys()).filter(k=>k.startsWith(dirty));
      for(const key of keys){
        const raw=await AsyncStorage.getItem(key);if(!raw)continue;
        const w=JSON.parse(raw);
        if(!validWorkout(w))throw Error('Данные записи повреждены.');
        const {error}=await supabase.from('workout_sessions').upsert({patient_id:owner,id:w.id,ended_at:new Date(w.ended).toISOString(),payload:w},{onConflict:'patient_id,id',ignoreDuplicates:true});
        if(error)throw error;
        await AsyncStorage.setItem(prefix+w.id,raw);
        await AsyncStorage.removeItem(key);
      }
      for(let offset=0;alive.current;offset+=500){
        const {data,error}=await supabase.from('workout_sessions').select('payload').eq('patient_id',owner).order('id').range(offset,offset+499);
        if(error)throw error;
        const rows=(data||[]).map(x=>x.payload).filter(validWorkout);
        if(rows.length){await AsyncStorage.multiSet(rows.map(w=>[prefix+w.id,JSON.stringify(w)]));merge(rows);}
        if((data?.length||0)<500)break;
      }
      if(alive.current)setNotice('');
    }catch{if(alive.current)setNotice('Сервер недоступен. Доступна история на этом устройстве.');}
    finally{busy.current=false;}
  },[owner,cloud,prefix,dirty,merge]);
  const reload=useCallback(async()=>{
    if(!owner){setReady(true);return;}
    try{
      const keys=(await AsyncStorage.getAllKeys()).filter(k=>k.startsWith(prefix));
      const pairs=await AsyncStorage.multiGet(keys);
      merge(pairs.flatMap(([,v])=>{try{const w=JSON.parse(v||'null');return validWorkout(w)?[w]:[];}catch{return [];}}));
    }catch{if(alive.current)setNotice('Не удалось прочитать историю на устройстве.');}
    finally{if(alive.current)setReady(true);}
  },[owner,prefix,merge]);
  useEffect(()=>{
    alive.current=true;void Promise.resolve().then(reload).then(sync);
    const refresh=()=>{void reload().then(sync);};
    const sub=AppState.addEventListener('change',s=>{if(s==='active')refresh();});
    const storage=(e:StorageEvent)=>{if(e.key?.includes(prefix))void reload();};
    if(Platform.OS==='web'){window.addEventListener('storage',storage);window.addEventListener('online',refresh);}
    const retry=cloud&&backendConfigured&&owner?setInterval(()=>{if(AppState.currentState==='active')void sync();},60000):null;
    return ()=>{alive.current=false;if(retry)clearInterval(retry);sub.remove();if(Platform.OS==='web'){window.removeEventListener('storage',storage);window.removeEventListener('online',refresh);}};
  },[reload,sync,prefix,owner,cloud]);
  const save=async(w:Workout)=>{
    if(!owner||!validWorkout(w))throw Error('Проверьте профиль и результат тренировки.');
    await AsyncStorage.setItem((cloud&&backendConfigured?dirty:prefix)+w.id,JSON.stringify(w));
    merge([w]);void sync();
  };
  return <Context.Provider value={{records,ready,notice,save}}>{children}</Context.Provider>;
}

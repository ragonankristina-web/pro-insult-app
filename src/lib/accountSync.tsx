import AsyncStorage from '@react-native-async-storage/async-storage';
import {AppState} from 'react-native';
import {createContext,useContext,useEffect,useRef,useState,type ReactNode} from 'react';
import {useAuth} from './Auth';
import {supabase,backendConfigured} from './supabase';
import {mergeAccountItems,type CloudItem} from './syncMerge';
export type {CloudItem} from './syncMerge';
type Sync={items:CloudItem[];ready:boolean;status:string;put:(scope:string,id:string,value:unknown)=>Promise<void>;sync:()=>Promise<void>};
const Context=createContext<Sync|null>(null);
export const useAccountSync=()=>{const v=useContext(Context);if(!v)throw Error('AccountSyncProvider missing');return v;};
export function AccountSyncProvider({children}:{children:ReactNode}){
 const {profile,preview}=useAuth();const owner=profile?.id;const prefix='pro-insult:sync:'+owner+':';
 const [items,setItems]=useState<CloudItem[]>([]),[ready,setReady]=useState(false),[status,setStatus]=useState('На устройстве');
 const working=useRef(false);const current=useRef<CloudItem[]>([]);
 const merge=(rows:CloudItem[])=>{current.current=mergeAccountItems(current.current,rows);setItems(current.current);};
 const sync=async()=>{
  if(working.current||!owner||preview||!backendConfigured)return;working.current=true;setStatus('Синхронизация…');
  try{
   const pending=(await AsyncStorage.getAllKeys()).filter(k=>k.startsWith(prefix+'pending:'));
   for(const key of pending){const raw=await AsyncStorage.getItem(key);if(!raw)continue;const row=JSON.parse(raw) as CloudItem;const {error}=await supabase.rpc('write_account_item',{p_scope:row.scope,p_id:row.item_id,p_value:row.value,p_version:row.version});if(error)throw error;if(await AsyncStorage.getItem(key)===raw)await AsyncStorage.removeItem(key);}
   const all:CloudItem[]=[];for(let offset=0;;offset+=200){const {data,error}=await supabase.from('account_items').select('scope,item_id,value,version').eq('owner_id',owner).order('scope').order('item_id').range(offset,offset+199);if(error)throw error;all.push(...data as CloudItem[]);if(data.length<200)break;}
   for(const row of all)await AsyncStorage.setItem(prefix+'item:'+row.scope+':'+row.item_id,JSON.stringify(row));merge(all);setStatus('Данные синхронизированы');
  }catch{setStatus('Сохранено на устройстве · синхронизация недоступна');}finally{working.current=false;}
 };
 useEffect(()=>{let alive=true;AsyncStorage.getAllKeys().then(keys=>AsyncStorage.multiGet(keys.filter(k=>k.startsWith(prefix)))).then(pairs=>{if(alive)merge(pairs.flatMap(([,raw])=>{try{return raw?[JSON.parse(raw)]:[];}catch{return [];}}));}).catch(()=>{if(alive)setStatus('Не удалось прочитать данные на устройстве');}).finally(async()=>{if(alive){await sync();if(alive)setReady(true);}});const interval=setInterval(()=>{if(AppState.currentState==='active')void sync();},30000);const listener=AppState.addEventListener('change',s=>{if(s==='active')void sync();});return()=>{alive=false;clearInterval(interval);listener.remove();};
 // This provider is keyed by account in the root layout.
 // eslint-disable-next-line react-hooks/exhaustive-deps
 },[owner,preview]);
 const put=async(scope:string,id:string,value:unknown)=>{const row:CloudItem={scope,item_id:id,value,version:Math.max(Date.now(),(current.current.find(x=>x.scope===scope&&x.item_id===id)?.version??0)+1)};const raw=JSON.stringify(row);await AsyncStorage.setItem(prefix+'item:'+scope+':'+id,raw);if(!preview)await AsyncStorage.setItem(prefix+'pending:'+scope+':'+id,raw);merge([row]);void sync();};
 return <Context.Provider value={{items,ready,status,put,sync}}>{children}</Context.Provider>;
}

import AsyncStorage from '@react-native-async-storage/async-storage';
import { createContext, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import {mergeProgress} from './syncMerge';
import {useAccountSync} from './accountSync';
import { useAuth } from './Auth';
import { exerciseLibrary } from './exerciseLibrary';
import type { Prescription } from './prescription';
import type { Metric } from './demo';
import { quality, type Workout } from './workout';

export type TrainingTemplate={prescriptions?:Record<string,Prescription>;id:string;name:string;title:string;metrics:Metric[];exerciseIds:string[];minutes:number;allDay:boolean;time:number;kind:'individual'|'group'};
export type Run={done:string[];started:number;results?:Record<string,{quality:number;count:number;ended:number}>};
type Active={plan:string;exercise:string;since:number};
type State={runs:Record<string,Run>;templates:TrainingTemplate[];active:Active|null;returnTo:string|null;seenPlans:string[]};
const empty=():State=>({runs:{},templates:[],active:null,returnTo:null,seenPlans:[]});
type Flow=State&{ready:boolean;error:string;markPlansSeen:(keys:string[])=>Promise<void>;launch:(plan:string,exercise:string)=>Promise<void>;complete:(plan:string,exercise:string)=>Promise<void>;record:(w:Workout)=>Promise<void>;saveTemplate:(t:TrainingTemplate)=>Promise<void>;deleteTemplate:(id:string)=>Promise<void>};
const Context=createContext<Flow|null>(null);
export function usePlanFlow(){const c=useContext(Context);if(!c)throw Error('PlanFlowProvider missing');return c;}

export function matchesExercise(exerciseId:string,w:Pick<Workout,'area'|'key'>){
  if(exerciseLibrary.find(e=>e.id===exerciseId)?.metric==='moto')return w.area==='moto';
  if(exerciseId==='think-fruit')return w.area==='think'&&w.key.startsWith('fruit-');
  const ex=exerciseLibrary.find(e=>e.id===exerciseId);
  return ex?.metric==='speech'&&w.area==='speech'&&w.key.startsWith(ex.id.replace(/^speech-/, '')+'-');
}

export function PlanFlowProvider({children}:{children:ReactNode}){
  const {profile}=useAuth();
  const cloud=useAccountSync();
  const key='pro-insult:plans:v1:'+profile?.id;
  const [state,setState]=useState<State>(empty);
  const latest=useRef(state);
  const [ready,setReady]=useState(false);
  const [error,setError]=useState('');
  const queue=useRef(Promise.resolve());
  const migrated=useRef(new Set<string>());
  useEffect(()=>{
    let alive=true;
    AsyncStorage.getItem(key).then(raw=>{
      if(!alive)return;
      const saved=raw?JSON.parse(raw):empty();
      if(!saved||!saved.runs||!Array.isArray(saved.templates))throw Error('Invalid plan data');
      latest.current={...empty(),...saved};setState(latest.current);
    }).catch(()=>{if(alive)setError('Не удалось прочитать планы на устройстве.');}).finally(()=>{if(alive)setReady(true);});
    return ()=>{alive=false;};
  },[key]);
  useEffect(()=>{
    if(!ready||!cloud.ready)return;
    const next={...latest.current,runs:{...latest.current.runs},templates:[...latest.current.templates],seenPlans:[...latest.current.seenPlans]};
    const seed=(scope:string,id:string,value:unknown)=>{const k=scope+':'+id;if(!cloud.status.includes('недоступна')&&!cloud.items.some(x=>x.scope===scope&&x.item_id===id)&&!migrated.current.has(k)){migrated.current.add(k);void cloud.put(scope,id,value).catch(()=>migrated.current.delete(k));}};
    for(const [id,run] of Object.entries(next.runs))seed('run',id,run);
    for(const t of next.templates)seed('template',t.id,t);
    for(const id of next.seenPlans)seed('seen-plan',id,true);
    for(const item of cloud.items){
      if(item.scope==='run'&&item.value){const remote=item.value as Run,local=next.runs[item.item_id];next.runs[item.item_id]=local?mergeProgress(local,remote):remote;}
      if(item.scope==='template'){next.templates=next.templates.filter(t=>t.id!==item.item_id);if(item.value)next.templates.push(item.value as TrainingTemplate);}
      if(item.scope==='seen-plan'&&item.value&&!next.seenPlans.includes(item.item_id))next.seenPlans.push(item.item_id);
    }
    if(JSON.stringify(next)!==JSON.stringify(latest.current)){latest.current=next;setState(next);void AsyncStorage.setItem(key,JSON.stringify(next));}
  // cloud.put changes identity on context updates; seed is guarded per item.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  },[cloud.items,cloud.ready,cloud.status,ready,key]);
  const update=(fn:(s:State)=>State)=>{
    const next=queue.current.catch(()=>{}).then(async()=>{
      if(!ready)throw Error('Дождитесь загрузки планов.');
      const value=fn(latest.current);
      for(const [id,run] of Object.entries(value.runs))if(JSON.stringify(run)!==JSON.stringify(latest.current.runs[id]))await cloud.put('run',id,run);
      for(const t of value.templates)if(JSON.stringify(t)!==JSON.stringify(latest.current.templates.find(x=>x.id===t.id)))await cloud.put('template',t.id,t);
      for(const t of latest.current.templates)if(!value.templates.some(x=>x.id===t.id))await cloud.put('template',t.id,null);
      for(const id of value.seenPlans)if(!latest.current.seenPlans.includes(id))await cloud.put('seen-plan',id,true);
      await AsyncStorage.setItem(key,JSON.stringify(value));latest.current=value;setState(value);setError('');
    });
    queue.current=next;
    return next;
  };
  const complete=(plan:string,exercise:string,w?:Workout)=>update(s=>{
    const run=s.runs[plan]??{done:[],started:Date.now()};
    return {...s,active:s.active?.plan===plan&&s.active.exercise===exercise?null:s.active,returnTo:plan,
      runs:{...s.runs,[plan]:{...run,done:[...new Set([...run.done,exercise])],results:w?{...run.results,[exercise]:{quality:quality(w),count:w.count,ended:w.ended}}:run.results}}};
  });
  return <Context.Provider value={{...state,ready,error,
    markPlansSeen:keys=>update(s=>({...s,seenPlans:[...new Set([...(s.seenPlans??[]),...keys])]})),
    launch:(plan,exercise)=>update(s=>({...s,active:{plan,exercise,since:Date.now()},returnTo:plan,runs:{...s.runs,[plan]:s.runs[plan]??{done:[],started:Date.now()}}})),
    complete,
    record:async w=>{const a=latest.current.active;if(a&&w.ended>=a.since&&matchesExercise(a.exercise,w))await complete(a.plan,a.exercise,w);},
    saveTemplate:t=>update(s=>({...s,templates:[...s.templates.filter(x=>x.id!==t.id),t]})),
    deleteTemplate:id=>update(s=>({...s,templates:s.templates.filter(t=>t.id!==id)})),
  }}>{children}</Context.Provider>;
}

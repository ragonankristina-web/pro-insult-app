import { useCallback, useEffect, useRef, useState } from 'react';
import { AppState, Pressable, Text, View } from 'react-native';
import { say, stopSaying, warmUpVoice } from '../lib/voice';
import { setVoiceMuted } from './useVoice';
import { Button, Field } from './ui';
import { router } from 'expo-router';
import { usePlanFlow } from '../lib/planFlow';
import { useJournal } from '../lib/workoutJournal';
import { dayKey, feelings, quality, type Facts, type Plan, type Workout } from '../lib/workout';
import { useTheme } from '../theme/ThemeContext';

type Phase='briefing'|'countdown'|'idle'|'active'|'rest'|'review'|'saved';
const clock=()=>performance.now();
export function useRecorder(instruction:string) {
  const [phase,setPhase]=useState<Phase>('idle');
  const current=useRef<Phase>('idle');
  const times=useRef({active:0,rest:0,since:0,ended:0,id:''});
  const [count,setCount]=useState(0);
  const totals=useRef({n:0,good:0,techN:0,amp:0,ampN:0});
  const [feeling,setFeeling]=useState('');
  const [message,setMessage]=useState('');
  const [saving,setSaving]=useState(false);
  const lock=useRef(false);
  const {save}=useJournal();
  const flow=usePlanFlow();
  const go=useCallback((next:Phase)=>{
    const t=clock(), old=current.current;
    if(old===next)return;
    if(old==='active'||old==='rest')times.current[old]+=Math.max(0,t-times.current.since)/1000;
    times.current.since=t;current.current=next;setPhase(next);
    if(next==='review')times.current.ended=Date.now();
  },[]);
  const [seconds,setSeconds]=useState(30);
  const [lead,setLead]=useState(5);
  const briefing=useRef(0);
  const start=()=>{
    if(lock.current||!['idle','saved'].includes(current.current))return;
    times.current={active:0,rest:0,since:clock(),ended:0,id:Date.now().toString(36)+'-'+Math.random().toString(36).slice(2)+'-'+Math.random().toString(36).slice(2)};
    totals.current={n:0,good:0,techN:0,amp:0,ampN:0};setCount(0);setFeeling('');setMessage('');setSeconds(30);setLead(5);go('briefing');
    const ticket=++briefing.current;
    warmUpVoice();setVoiceMuted(true);
    say(instruction,()=>{if(ticket===briefing.current && current.current==='briefing'){setVoiceMuted(false);go('countdown');}});

  };
  const cancelStart=useCallback(()=>{
    if(current.current==='briefing'||current.current==='countdown'){
      briefing.current++;go('idle');stopSaying();setVoiceMuted(false);
    }
  },[go]);
  const beginCountdown=()=>{
    if(current.current!=='briefing')return;
    briefing.current++;go('countdown');stopSaying();setVoiceMuted(false);
  };
  useEffect(()=>()=>{briefing.current++;if(current.current==='briefing'){stopSaying();setVoiceMuted(false);}},[]);
  useEffect(()=>{
    if(phase!=='countdown' && phase!=='active')return;
    const tick=()=>{
      const elapsed=(clock()-times.current.since)/1000;
      if(current.current==='countdown'){
        setLead(Math.max(1,Math.ceil(5-elapsed)));if(elapsed>=5)go('active');
      }else if(current.current==='active'){
        const left=Math.max(0,Math.ceil(30-times.current.active-elapsed));
        setSeconds(left);if(left===0)go('review');
      }
    };
    const timer=setInterval(tick,90);
    return ()=>clearInterval(timer);
  },[phase,go]);
  const pause=useCallback(()=>{if(current.current==='active')go('rest');},[go]);
  const resume=()=>{if(current.current==='rest')go('active');};
  const finish=useCallback(()=>{if(current.current==='rest'||current.current==='active')go('review');},[go]);
  useEffect(()=>{
    const a=AppState.addEventListener('change',s=>{if(s!=='active'){cancelStart();pause();}});
    const hidden=()=>{if(document.hidden){cancelStart();pause();}};
    if(typeof document!=='undefined')document.addEventListener('visibilitychange',hidden);
    return ()=>{a.remove();if(typeof document!=='undefined')document.removeEventListener('visibilitychange',hidden);};
  },[pause,cancelStart]);
  const rep=useCallback((tech:number|null=null,amp:number|null=null)=>{
    if(current.current!=='active')return;
    const v=totals.current;v.n++;if(tech!==null){v.good+=tech;v.techN++;}if(amp!==null){v.amp+=amp;v.ampN++;}
    setCount(v.n);
  },[]);
  function facts():Facts {
    const t=times.current, v=totals.current, elapsed=(clock()-t.since)/1000;
    return {count:v.n,active:t.active+(current.current==='active'?elapsed:0),rest:t.rest+(current.current==='rest'?elapsed:0),
      technique:v.techN?v.good/v.techN:null, amplitude:v.ampN?v.amp/v.ampN:null};
  }
  async function commit(plan:Plan,override:Partial<Facts>={}) {
    if(current.current!=='review'||!feeling||lock.current)return;
    lock.current=true;setSaving(true);setMessage('');
    const t=times.current;
    const row:Workout={...plan,...facts(),...override,version:1,id:t.id,ended:t.ended,day:dayKey(t.ended),feeling};
    try{await save(row);await flow.record(row);go('saved');setMessage('Тренировка сохранена · '+quality(row)+'%');}
    catch{setMessage('Запись не сохранена. Повторите сохранение.');}
    finally{lock.current=false;setSaving(false);}
  }
  const reset=()=>{if(!lock.current && (current.current==='saved'||current.current==='idle'||current.current==='review')){go('idle');setSeconds(30);setCount(0);setMessage('');}};
  return {phase,seconds,lead,cancelStart,beginCountdown,current,count,rep,start,pause,resume,finish,reset,facts,feeling,setFeeling,message,saving,commit};
}
export type Recorder=ReturnType<typeof useRecorder>;
export function Options({labels,selected,onSelect,disabled=false}:{labels:string[];selected:string;onSelect:(label:string)=>void;disabled?:boolean}) {
  const {c}=useTheme();
  return <View style={{flexDirection:'row',flexWrap:'wrap',gap:6}}>{labels.map(label=>
    <Pressable key={label} accessibilityRole="button" accessibilityState={{selected:selected===label,disabled}} disabled={disabled}
      onPress={()=>onSelect(label)} style={{paddingHorizontal:12,paddingVertical:10,borderRadius:14,backgroundColor:selected===label?c.plum:c.pink2}}>
      <Text style={{color:selected===label?'white':c.ink,fontWeight:'600'}}>{label}</Text></Pressable>)}</View>;
}
export function WorkoutPanel({r,plan,manual=false,canStart=true,override={},game=false,onPause,onResume,onRestart}:
  {r:Recorder;plan:Plan;manual?:boolean;canStart?:boolean;override?:Partial<Facts>;game?:boolean;onPause?:()=>void;onResume?:()=>void;onRestart?:()=>void}) {
  const {c}=useTheme();
  const flow=usePlanFlow();
  const [restPlan,setRestPlan]=useState('');
  const numeric=Number(restPlan);
  const restValid=Number.isInteger(numeric)&&numeric>=0&&numeric<=3600;
  const facts={...r.facts(),...override};
  const completePlan={...plan,minRest:numeric};
  const hasEvidence=facts.count>0 || facts.technique!==null;
  return <View style={{padding:15,borderRadius:18,backgroundColor:c.surface,borderWidth:1,borderColor:c.line,gap:10}}>
    {flow.returnTo?<Button title="Вернуться к плану" variant="soft" onPress={()=>router.push({pathname:'/plan/[id]',params:{id:flow.returnTo!}})}/>:null}
    <Text accessibilityRole="header" style={{color:c.ink,fontSize:18,fontWeight:'700'}}>Запись тренировки</Text>
    {r.phase==='idle' && <>
      <Text style={{color:c.inkSoft}}>Цель: {plan.target} повторов{plan.targetSeconds ? ' · '+plan.targetSeconds+' с на повтор':''}.</Text>
      <Field label="План отдыха, секунд (если задан)" placeholder="Не задан" keyboardType="number-pad" value={restPlan} onChangeText={v=>{if(/^\d{0,4}$/.test(v)&&Number(v)<=3600)setRestPlan(v);}}/>
      {!game && <Button title="Начать запись" disabled={!restValid||!canStart} onPress={r.start}/>}
      {game && <Text style={{color:c.inkSoft}}>Запись начинается вместе с игрой.</Text>}
    </>}
    {(r.phase==='active'||r.phase==='rest') && <>
      <Text style={{color:c.ink}}>{r.phase==='rest'?'Идёт отдых':'Идёт тренировка'} · {facts.count} из {plan.target}</Text>
      {manual && <Button title="Отметить повтор" disabled={r.phase!=='active'} onPress={()=>r.rep()}/>}
      <Button variant="soft" title={r.phase==='active'?'Начать отдых':'Продолжить тренировку'} onPress={r.phase==='active'?(onPause||r.pause):(onResume||r.resume)}/>
      <Button title="Завершить тренировку" disabled={!hasEvidence} onPress={()=>{onPause?.();r.finish();}}/>
    </>}
    {r.phase==='briefing' && <Button title="Перейти к отсчёту" onPress={r.beginCountdown}/>}
    {(r.phase==='briefing'||r.phase==='countdown') && <Button variant="soft" title="Отменить старт" onPress={r.cancelStart}/>}
    {r.phase==='review' && <>
      <Text style={{color:c.ink}}>Повторы: {facts.count}/{plan.target} · активное время: {Math.round(facts.active)} с · отдых: {Math.round(facts.rest)} с.</Text>
      <Text style={{color:c.ink,fontWeight:'700'}}>Как вы себя чувствуете после тренировки?</Text>
      <Options labels={[...feelings]} selected={r.feeling} onSelect={r.setFeeling}/>
      <Button title="Сохранить результат" loading={r.saving} disabled={!r.feeling||!restValid} onPress={()=>void r.commit(completePlan,override)}/>
    </>}
    {r.message ? <Text accessibilityLiveRegion="polite" style={{color:c.ink,fontWeight:'700'}}>{r.message}</Text>:null}
    {r.phase==='saved' && <Button variant="soft" title="Новая тренировка" onPress={onRestart||r.reset}/>}
  </View>;
}

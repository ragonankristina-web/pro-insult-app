import { router, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { Text, View } from 'react-native';
import { BackHeader, TabScreen } from '../../../components/Shell';
import { Button, Notice } from '../../../components/ui';
import { useAssignedPlans } from '../../../lib/assignedPlans';
import { exerciseLibrary } from '../../../lib/exerciseLibrary';
import { usePlanFlow } from '../../../lib/planFlow';
import { useTheme } from '../../../theme/ThemeContext';

export default function PlanRun(){
  const {id}=useLocalSearchParams<{id:string}>();
  const flow=usePlanFlow();const plans=useAssignedPlans();const {c}=useTheme();
  const [error,setError]=useState('');const [busy,setBusy]=useState(false);
  const assigned=plans.find(p=>p.key===id);
  if(!flow.ready)return <TabScreen header={<BackHeader title="План тренировки"/>}><Text style={{color:c.ink}}>Загрузка плана…</Text></TabScreen>;
  if(!assigned)return <TabScreen header={<BackHeader title="План тренировки"/>}><Text style={{color:c.ink}}>План не найден. Откройте его из вкладки «Занятия».</Text></TabScreen>;
  const exercises=assigned.plan.exercises??[];const done=flow.runs[id]?.done??[];
  const next=exercises.find(e=>!done.includes(e.id));
  const start=async()=>{
    if(!next)return;setBusy(true);setError('');
    try{await flow.launch(id,next.id);const path=exerciseLibrary.find(e=>e.id===next.id)?.path;if(path||next.metric==='moto')router.push({pathname:'/workout' as never,params:{plan:id,exercise:next.id}});}
    catch{setError('Не удалось сохранить начало занятия. Попробуйте ещё раз.');}
    finally{setBusy(false);}
  };
  const mark=async()=>{
    if(!next)return;setBusy(true);setError('');
    try{await flow.complete(id,next.id);}catch{setError('Не удалось сохранить выполнение. Повторите.');}finally{setBusy(false);}
  };
  return <TabScreen header={<BackHeader title="План тренировки"/>}>
    <View style={{gap:10,padding:18,borderRadius:20,backgroundColor:c.pink}}>
      <Text style={{fontSize:22,fontWeight:'700',color:c.ink}}>{assigned.plan.title}</Text>
      <Text style={{color:c.inkSoft}}>{assigned.doctor} · {new Date(assigned.plan.at).toLocaleDateString('ru-RU')} · {assigned.plan.allDay?'В течение дня':new Date(assigned.plan.at).toLocaleTimeString('ru-RU',{hour:'2-digit',minute:'2-digit'})}</Text>
      <Text style={{color:c.magenta,fontWeight:'700'}}>Выполнено {done.length} из {exercises.length}</Text>
      {!next?<Notice tone="ok">План завершён. Все упражнения выполнены.</Notice>:<>
        <Text style={{color:c.ink,fontSize:19,fontWeight:'700'}}>Сейчас: {next.title}</Text>
        <Text style={{color:c.inkSoft}}>{next.about}</Text>
        {(next.metric==='moto'||exerciseLibrary.find(e=>e.id===next.id)?.path)?<>
          <Text style={{color:c.inkSoft}}>Выполните упражнение и сохраните его результат. Оно автоматически отметится в плане.</Text>
          <Button title={done.length?'Следующее упражнение':'Начать упражнение'} loading={busy} onPress={start}/>
        </>:<>
          <Text style={{color:c.inkSoft}}>Выполните по инструкции врача, затем подтвердите выполнение.</Text>
          <Button title="Выполнено по инструкции" loading={busy} onPress={mark}/>
        </>}
        <Button title="Пауза — продолжить позже" variant="soft" onPress={()=>router.replace('/training')}/>
      </>}
    </View>
    {error?<Notice tone="error">{error}</Notice>:null}
    {exercises.map((e,i)=><View key={e.id} style={{padding:13,borderRadius:14,backgroundColor:done.includes(e.id)?c.pink2:c.surface}}>
      <Text style={{color:c.ink,fontWeight:'600'}}>{done.includes(e.id)?'✓':`${i+1}.`} {e.title}</Text>
      <Text style={{color:c.inkSoft}}>{done.includes(e.id)?'Выполнено':e.id===next?.id?'Следующее':'Ожидает выполнения'}</Text>
      {flow.runs[id]?.results?.[e.id]?<Text style={{color:c.inkSoft}}>Результат: {flow.runs[id].results![e.id].quality}% · повторов {flow.runs[id].results![e.id].count}</Text>:done.includes(e.id)?<Text style={{color:c.inkMute}}>Выполнение подтверждено пациентом</Text>:null}
    </View>)}
    <Text style={{color:c.inkMute}}>Прогресс сохраняется в аккаунте; в тестовом режиме — на этом устройстве.</Text>
  </TabScreen>;
}

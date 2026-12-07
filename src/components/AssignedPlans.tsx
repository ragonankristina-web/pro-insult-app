import { router } from 'expo-router';
import { Text, View } from 'react-native';
import { useAssignedPlans } from '../lib/assignedPlans';
import { usePlanFlow } from '../lib/planFlow';
import { useTheme } from '../theme/ThemeContext';
import { Button } from './ui';

export function AssignedPlans({compact=false}:{compact?:boolean}){
  const {c}=useTheme();const flow=usePlanFlow();const plans=useAssignedPlans();
  const unfinished=plans.filter(p=>(flow.runs[p.key]?.done.length??0)<(p.plan.exercises?.length??0));
  const visible=compact?unfinished.slice(0,1):plans;
  if(!visible.length)return null;
  return <View style={{gap:12}}>
    <Text style={{color:c.ink,fontSize:20,fontWeight:'700'}}>{compact?'Ваша назначенная тренировка':'Планы от врача'}</Text>
    {visible.map(({key,plan,doctor})=>{
      const done=flow.runs[key]?.done.length??0;const total=plan.exercises?.length??0;
      return <View key={key} style={{padding:16,borderRadius:18,backgroundColor:c.pink,gap:9}}>
        <Text style={{color:c.ink,fontWeight:'700',fontSize:17}}>{plan.title}</Text>
        <Text style={{color:c.inkSoft}}>{doctor} · {new Date(plan.at).toLocaleDateString('ru-RU')} · {plan.allDay?'В течение дня':new Date(plan.at).toLocaleTimeString('ru-RU',{hour:'2-digit',minute:'2-digit'})}</Text>
        <Text style={{color:c.magenta,fontWeight:'700'}}>{done===total?'✓ План завершён':done?'В процессе':'Запланировано'} · {done} из {total}</Text>
        <View style={{height:7,borderRadius:5,backgroundColor:c.line}}><View style={{height:7,borderRadius:5,width:`${total?done/total*100:0}%`,backgroundColor:c.magenta}}/></View>
        <Button disabled={!flow.ready} title={done===total?'Посмотреть результат':flow.runs[key]?'Продолжить план':'Начать план'} onPress={()=>router.push({pathname:'/plan/[id]',params:{id:key}})}/>
      </View>;
    })}
  </View>;
}

import { router } from 'expo-router';
import { useEffect } from 'react';
import { Text } from 'react-native';
import { AssignedPlans } from '../../components/AssignedPlans';
import { BackHeader, TabScreen } from '../../components/Shell';
import { Button } from '../../components/ui';
import { useTheme } from '../../theme/ThemeContext';
import { useChat } from '../../lib/chat';
import { useAssignedPlans } from '../../lib/assignedPlans';
import { usePlanFlow } from '../../lib/planFlow';

export default function Training(){
  const plans=useAssignedPlans();const flow=usePlanFlow();const {c}=useTheme();const chat=useChat();
  const {ready,markPlansSeen}=flow;
  const unseen=plans.filter(p=>!(flow.seenPlans??[]).includes(p.key)).map(p=>p.key);
  const signature=JSON.stringify(unseen);
  useEffect(()=>{
    const keys=JSON.parse(signature) as string[];
    if(ready&&keys.length)void markPlansSeen(keys).catch(()=>{});
  },[signature,ready,markPlansSeen]);
  return <TabScreen header={<BackHeader title="Начать тренировку"/>}>
    <AssignedPlans/>
    {!plans.length?<Text style={{color:c.inkSoft}}>{chat.ready?'Назначенных тренировок пока нет. Они появятся здесь, когда врач составит для вас план.':'Загрузка тренировок…'}</Text>:null}
    <Button title="Все упражнения" variant="soft" onPress={()=>router.push('/lessons')}/>
  </TabScreen>;
}

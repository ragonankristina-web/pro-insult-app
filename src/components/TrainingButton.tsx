import { router } from 'expo-router';
import { Text, View } from 'react-native';
import { useAssignedPlans } from '../lib/assignedPlans';
import { usePlanFlow } from '../lib/planFlow';
import { Button } from './ui';

export function TrainingButton({large=false}:{large?:boolean}){
  const plans=useAssignedPlans();const flow=usePlanFlow();
  const count=flow.ready?plans.filter(p=>!(flow.seenPlans??[]).includes(p.key)).length:0;
  return <View style={{marginTop:8}}>
    <Button style={large?{minHeight:104}:undefined} title="Начать тренировку" onPress={()=>router.push('/training')}/>
    {count?<View accessibilityLabel={`Новых тренировок: ${count}`} pointerEvents="none" style={{position:'absolute',right:12,top:-10,minWidth:25,height:25,paddingHorizontal:5,borderRadius:13,backgroundColor:'#8050AD',borderWidth:2,borderColor:'#fff',alignItems:'center',justifyContent:'center'}}><Text style={{color:'#fff',fontSize:12,fontWeight:'700'}}>{count>99?'99+':count}</Text></View>:null}
  </View>;
}

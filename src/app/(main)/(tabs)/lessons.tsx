import { TrainingButton } from '../../../components/TrainingButton';
import { router } from 'expo-router';
import { Pressable, Text } from 'react-native';
import { DoctorLessons } from '../../../components/DoctorLessons';
import { PageHeader, TabScreen } from '../../../components/Shell';
import { useAuth } from '../../../lib/Auth';
import { areas, type Area } from '../../../lib/workout';
import { useTheme } from '../../../theme/ThemeContext';
export default function Lessons() {
  const {profile}=useAuth();
  const {c}=useTheme();
  if(profile?.role==='doctor')return <DoctorLessons/>;
  return <TabScreen contentStyle={{paddingBottom:18}} header={<PageHeader title="Занятия"/>}>
    {(Object.keys(areas) as Area[]).map(area=><Pressable key={area} accessibilityRole="button"
      accessibilityLabel={areas[area]+' — все упражнения'} onPress={()=>router.push(('/'+area) as never)}
      style={{backgroundColor:c[area],padding:20,borderRadius:18,flexDirection:'row',justifyContent:'space-between'}}>
      <Text style={{color:c.ink,fontSize:19,fontWeight:'700'}}>{areas[area]}</Text><Text style={{color:c.plum}}>Открыть →</Text>
    </Pressable>)}
    <TrainingButton large/>
  </TabScreen>;
}

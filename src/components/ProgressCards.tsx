import { router } from 'expo-router';
import { useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import Svg,{Path} from 'react-native-svg';
import { areas,quality,type Area,type Workout } from '../lib/workout';
import { useJournal } from '../lib/workoutJournal';
import { useTheme } from '../theme/ThemeContext';
import { DataChart,workoutSeries } from './DataChart';
import { Options } from './WorkoutRecorder';

export const periods=['Неделя','Месяц','Год'];
export const periodDays=(s:string)=>s==='Неделя'?7:s==='Месяц'?30:365;
export function ChartPair(){
  const {records}=useJournal(), {c}=useTheme();
  const [period,setPeriod]=useState('Неделя'),[area,setArea]=useState<Area>('moto');
  const {keys,values,counts}=workoutSeries(records,periodDays(period),area);
  const card={flex:1,minWidth:0,borderRadius:15,padding:10,backgroundColor:c.surface,gap:5};
  return <View style={{borderRadius:20,padding:12,gap:10,backgroundColor:c.pink}}>
    <Options labels={periods} selected={period} onSelect={setPeriod}/>
    <View style={{flexDirection:'row',gap:8}}>
      <Pressable accessibilityRole="button" accessibilityLabel="Открыть показатели" onPress={()=>router.push('/stats')} style={card}>
        <Text style={{color:c.ink,fontWeight:'700'}}>Прогресс →</Text>
        <DataChart values={values} labels={keys} height={150} compact/>
      </Pressable>
      <Pressable accessibilityRole="button" accessibilityLabel="Календарь занятий" onPress={()=>router.push('/calendar')} style={card}>
        <Text style={{color:c.ink,fontWeight:'700'}}>Занятия →</Text>
        <DataChart values={counts} labels={keys} bars height={150} compact/>
      </Pressable>
    </View>
    <Options labels={Object.values(areas)} selected={areas[area]} onSelect={name=>setArea((Object.keys(areas) as Area[]).find(k=>areas[k]===name)!)}/>
  </View>;
}
export function PersonalBests(){
  const {records}=useJournal(),{c}=useTheme();
  return <View style={{gap:7}}><Text style={{color:c.ink,fontWeight:'700',fontSize:18}}>Личные рекорды</Text>
    <View style={{flexDirection:'row',gap:6}}>{(Object.keys(areas) as Area[]).map(a=>{
      const best=records.filter(w=>w.area===a).reduce<Workout|null>((v,w)=>!v||quality(w)>quality(v)?w:v,null);
      return <View key={a} style={{flex:1,minWidth:0,borderRadius:15,padding:9,minHeight:120,backgroundColor:c[a],gap:4}}>
        <Svg width={25} height={25} viewBox="0 0 24 24"><Path d="M6 3h12v5a6 6 0 0 1-5 6v4h4v3H7v-3h4v-4a6 6 0 0 1-5-6z" fill={c.plum}/><Path d="M6 5H2c0 5 2 7 6 7m10-7h4c0 5-2 7-6 7" fill="none" stroke={c.plum} strokeWidth={2}/></Svg>
        <Text style={{color:c.ink,fontWeight:'700'}}>{areas[a]}</Text><Text style={{color:c.plum,fontSize:22}}>{best?quality(best)+'%':'—'}</Text>
        <Text style={{color:c.inkSoft}}>{best?best.day.split('-').reverse().join('.'):'Нет записей'}</Text>
        {best&&<Text style={{color:c.inkSoft}}>{best.title}</Text>}
      </View>;
    })}</View></View>;
}


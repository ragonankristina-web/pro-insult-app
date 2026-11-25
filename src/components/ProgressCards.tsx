import { router } from 'expo-router';
import { useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import Svg,{Circle,Line,Path,Rect} from 'react-native-svg';
import { areas,quality,recentDays,type Area,type Workout } from '../lib/workout';
import { useJournal } from '../lib/workoutJournal';
import { useTheme } from '../theme/ThemeContext';
import { Options } from './WorkoutRecorder';

export const periods=['Неделя','Месяц','Год'];
export const periodDays=(s:string)=>s==='Неделя'?7:s==='Месяц'?30:365;
export function ChartPair(){
  const {records}=useJournal(), {c}=useTheme();
  const [period,setPeriod]=useState('Неделя'),[area,setArea]=useState<Area>('moto');
  const dates=recentDays(periodDays(period));
  const keys=period==='Год'?[...new Set(dates.map(d=>d.slice(0,7)))]:dates;
  const groups=new Map<string,Workout[]>();
  for(const row of records){
    if(row.day<dates[0]||row.day>dates[dates.length-1])continue;
    const key=period==='Год'?row.day.slice(0,7):row.day;
    if(!groups.has(key))groups.set(key,[]);
    groups.get(key)!.push(row);
  }
  const values=keys.map(k=>{
    const rows=groups.get(k)?.filter(w=>w.area===area);
    return rows?.length?Math.round(rows.reduce((s,w)=>s+quality(w),0)/rows.length):null;
  });
  const counts=keys.map(k=>groups.get(k)?.length||0);
  const barMax=Math.max(1,...counts), span=144/keys.length;
  const x=(i:number)=>4+144*i/(keys.length-1);
  const y=(v:number)=>72-0.66*v;
  const card={flex:1,minWidth:0,borderRadius:15,padding:10,backgroundColor:c.surface,gap:5};
  return <View style={{borderRadius:20,padding:12,gap:10,backgroundColor:c.pink}}>
    <Options labels={periods} selected={period} onSelect={setPeriod}/>
    <View style={{flexDirection:'row',gap:8}}>
      <Pressable accessibilityRole="button" accessibilityLabel="Открыть показатели" onPress={()=>router.push('/stats')} style={card}>
        <Text style={{color:c.ink,fontWeight:'700'}}>Прогресс →</Text><Text style={{color:c.inkSoft}}>{areas[area]} · %</Text>
        <Svg width="100%" height={78} viewBox="0 0 152 78">
          {[6,39,72].map(v=><Line key={v} x1={3} x2={149} y1={v} y2={v} stroke={c.line}/>)}
          {values.map((v,i)=>v===null?null:<Circle key={i} cx={x(i)} cy={y(v)} r={2.7} fill={c.magenta}/>)}
          {values.map((v,i)=>v!==null&&i>0&&values[i-1]!==null?<Line key={i} x1={x(i-1)} y1={y(values[i-1]!)} x2={x(i)} y2={y(v)} strokeWidth={2} stroke={c.magenta}/>:null)}
        </Svg><Text style={{color:c.inkSoft}}>{values.some(v=>v!==null)?'Среднее за '+(period==='Год'?'месяц':'день'):'Пока нет записей'}</Text>
      </Pressable>
      <Pressable accessibilityRole="button" accessibilityLabel="Календарь занятий" onPress={()=>router.push('/calendar')} style={card}>
        <Text style={{color:c.ink,fontWeight:'700'}}>Занятия →</Text><Text style={{color:c.inkSoft}}>Календарь</Text>
        <Svg width="100%" height={78} viewBox="0 0 152 78">
          <Line x1={3} x2={149} y1={72} y2={72} stroke={c.line}/>
          {counts.map((n,i)=>n>0?<Rect key={i} x={4+span*i} y={72-66*n/barMax} width={span*.72} height={66*n/barMax} rx={1} fill={c.plum}/>:null)}
        </Svg><Text style={{color:c.inkSoft}}>Занятий · {counts.reduce((a,b)=>a+b,0)}</Text>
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


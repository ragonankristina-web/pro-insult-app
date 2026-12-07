import { PersonalBests,periods,periodDays } from './ProgressCards';
import { useState } from 'react';
import { Text, View } from 'react-native';
import { DataChart,workoutSeries } from './DataChart';
import { areas, components, previous, quality, recentDays, type Area, type Workout } from '../lib/workout';
import { useJournal } from '../lib/workoutJournal';
import { useTheme } from '../theme/ThemeContext';
import { Options } from './WorkoutRecorder';
const fmt=(key:string)=>key.split('-').reverse().join('.');
const delta=(n:number)=> (n>0?'+':'')+n;
export function WorkoutProgress({details=false}:{details?:boolean}) {
  const {records,ready,notice}=useJournal();
  const {c}=useTheme();const [period,setPeriod]=useState(7);
  const [area,setArea]=useState<Area>('moto');
  const [filter,setFilter]=useState('Все упражнения');
  const own=records.filter(x=>x.area===area);
  const titles=Array.from(new Set(own.map(x=>x.title)));
  const selected=own.filter(x=>filter==='Все упражнения'||x.title===filter);
  const dates=recentDays(period);
  const visible=selected.filter(x=>dates.includes(x.day));
  const series=workoutSeries(selected,period,area);
  const latest=visible[0];const prev=latest&&previous(latest,selected);
  const card={backgroundColor:c.surface,borderColor:c.line,borderWidth:1,borderRadius:18,padding:14,gap:9};
  const label={color:c.ink,fontSize:17,fontWeight:'700' as const};
  const ink={color:c.inkSoft,fontSize:14};
  return <View style={{gap:12}}>
    {details&&<PersonalBests/>}
    <View style={card}><Text style={label}>Прогресс</Text>
      <Options labels={periods} selected={period===7?'Неделя':period===30?'Месяц':'Год'} onSelect={s=>setPeriod(periodDays(s))}/>
      <Options labels={Object.values(areas)} selected={areas[area]} onSelect={s=>{setArea((Object.keys(areas) as Area[]).find(k=>areas[k]===s)!);setFilter('Все упражнения');}}/>
      {details&&titles.length>1&&<Options labels={['Все упражнения',...titles]} selected={filter} onSelect={setFilter}/>}
      <Text style={ink}>{fmt(dates[0])} — {fmt(dates[dates.length-1])} · {period} дней</Text>
      {!ready?<Text style={ink}>Загружаем результаты…</Text>:<DataChart values={series.values} labels={series.keys} height={180}/>}
      {latest?<Text style={ink}>{latest.title} · {quality(latest)}%{prev?' · '+delta(quality(latest)-quality(prev))+' п. п. к сопоставимой тренировке':''}</Text>:null}
      {!!notice&&<Text style={ink}>{notice}</Text>}
    </View>
    {details&&<>
      {visible.map(w=>{
        const past=previous(w,selected);
        const pair=(a:string,b?:string)=>a+(b?' · ранее '+b:'');
        const pace=(s:Workout)=>s.count?(s.active/s.count).toFixed(1)+' с/повтор':'—';
        const amp=(s:Workout)=>s.amplitude===null?'нет замера':s.amplitude.toFixed(1)+(s.unit||'');
        const technique=(s:Workout)=>s.technique===null?'нет замера':Math.round(s.technique*100)+'%';
        return <View key={w.id} style={card}><Text style={label}>{fmt(w.day)} · {w.title} · {quality(w)}%</Text>
          <Text style={ink}>{past?'Сравнение с '+fmt(past.day):'Первое сопоставимое занятие'}</Text>
          <Text style={ink}>Темп: {pair(pace(w),past&&pace(past))}</Text>
          <Text style={ink}>Техника: {pair(technique(w),past&&technique(past))}</Text>
          <Text style={ink}>Амплитуда: {pair(amp(w),past&&amp(past))}</Text>
          <Text style={ink}>Повторы: {pair(w.count+'/'+w.target,past&&past.count+'/'+past.target)}</Text>
          <Text style={ink}>Отдых: {pair(Math.round(w.rest)+' с',past&&Math.round(past.rest)+' с')}</Text>
          <Text style={ink}>Самочувствие: {pair(w.feeling,past?.feeling)}</Text>
          <Text style={ink}>В оценке: {components(w).filter(p=>p.value!==null).map(p=>p.name.toLowerCase()).join(', ')}.</Text>
        </View>;
      })}
    </>}
  </View>;
}

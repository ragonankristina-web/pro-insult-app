import { PersonalBests,periods,periodDays } from './ProgressCards';
import { useState } from 'react';
import { Text, View } from 'react-native';
import Svg, { Circle, Line, Polyline } from 'react-native-svg';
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
  const buckets=dates.map(day=>visible.filter(w=>w.day===day));
  const values=buckets.map(ws=>ws.length?Math.round(ws.reduce((s,w)=>s+quality(w),0)/ws.length):null);
  const points=values.map((v,i)=>v===null?null:{x:8+i*284/(period-1),y:83-v*.7});
  const segments:string[][]=[];let segment:string[]=[];
  for(const p of points){if(p)segment.push(p.x+','+p.y);else if(segment.length){segments.push(segment);segment=[];}}
  if(segment.length)segments.push(segment);
  const latest=visible[0];const prev=latest&&previous(latest,selected);
  const card={backgroundColor:c.surface,borderColor:c.line,borderWidth:1,borderRadius:18,padding:14,gap:9};
  const label={color:c.ink,fontSize:17,fontWeight:'700' as const};
  const ink={color:c.inkSoft,fontSize:14};
  return <View style={{gap:12}}>
    {details&&<PersonalBests/>}
    <View style={card}><Text style={label}>Динамика качества тренировки</Text>
      <Options labels={periods} selected={period===7?'Неделя':period===30?'Месяц':'Год'} onSelect={s=>setPeriod(periodDays(s))}/>
      <Options labels={Object.values(areas)} selected={areas[area]} onSelect={s=>{setArea((Object.keys(areas) as Area[]).find(k=>areas[k]===s)!);setFilter('Все упражнения');}}/>
      {details&&titles.length>1&&<Options labels={['Все упражнения',...titles]} selected={filter} onSelect={setFilter}/>}
      <Text style={ink}>{fmt(dates[0])} — {fmt(dates[dates.length-1])} · {period} дней</Text>
      {ready&&!visible.length&&<Svg width="100%" height={96} viewBox="0 0 300 96">{[13,48,83].map(y=><Line key={y} x1={5} x2={296} y1={y} y2={y} stroke={c.line}/>)}</Svg>}
      {!ready?<Text style={ink}>Загружаем результаты…</Text>:!visible.length?<Text style={ink}>За этот период тренировок пока нет.</Text>:<>
        <Svg width="100%" height={96} viewBox="0 0 300 96" accessibilityLabel="Средняя оценка завершённых тренировок по дням">
          {[13,48,83].map(y=><Line key={y} x1={5} x2={296} y1={y} y2={y} stroke={c.line}/>)}
          {segments.map((ps,i)=>ps.length>1?<Polyline key={i} points={ps.join(' ')} stroke={c.magenta} fill="none" strokeWidth={2.5}/>:null)}
          {points.map((p,i)=>p&&<Circle key={i} cx={p.x} cy={p.y} r={3.3} fill={c.plum}/>)}
        </Svg>
        <Text style={ink}>Шкала 0–100%. Точка — среднее за день. Дни без записей пустые.</Text>
        <Text style={label}>{latest.title} · {quality(latest)}%</Text>
        <Text style={ink}>{prev?'К предыдущему сопоставимому занятию ('+fmt(prev.day)+'): '+delta(quality(latest)-quality(prev))+' п. п.':'Первая запись с такими условиями. Сравнение появится после следующей.'}</Text>
      </>}
      {!!notice&&<Text style={ink}>{notice}</Text>}
    </View>
    {details&&<>
      <View style={card}><Text style={label}>Как считается качество</Text>
        <Text style={ink}>Техника — 30%, амплитуда — 25%, полнота — 25%, темп — 15%, отдых по плану — 5%. Учитываются только измеренные параметры. Самочувствие записывается отдельно. Это оценка выполнения задания.</Text></View>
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

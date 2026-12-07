import { Text, View } from 'react-native';
import Svg,{Circle,Line,Polyline,Rect,Text as SvgText} from 'react-native-svg';
import { quality,recentDays,type Area,type Workout } from '../lib/workout';
import { useTheme } from '../theme/ThemeContext';
export function workoutSeries(records:Workout[],days:number,area:Area){
  const dates=recentDays(days);const keys=days>30?[...new Set(dates.map(d=>d.slice(0,7)))]:dates;
  const groups=keys.map(k=>records.filter(r=>r.day>=dates[0]&&r.day<=dates.at(-1)!&&(days>30?r.day.slice(0,7):r.day)===k));
  return {keys,values:groups.map(g=>{const a=g.filter(r=>r.area===area);return a.length?Math.round(a.reduce((s,w)=>s+quality(w),0)/a.length):null;}),counts:groups.map(g=>g.length)};
}
export function DataChart({values,labels,bars=false,height=150,compact=false}:{values:(number|null)[];labels:string[];bars?:boolean;height?:number;compact?:boolean}){
  const {c}=useTheme();const W=compact?180:360,L=compact?12:30,R=W-12,T=12,B=compact?138:124,max=bars?Math.max(1,...values.map(v=>v??0)):100;
  const x=(i:number)=>L+(R-L)*(values.length < 2 ? .5 : i/(values.length-1));const y=(v:number)=>B-(B-T)*v/max;
  const segments:string[][]=[];let current:string[]=[];values.forEach((v,i)=>{if(v===null){if(current.length)segments.push(current);current=[];}else current.push(x(i)+','+y(v));});if(current.length)segments.push(current);
  return <View accessibilityLabel={bars?'График количества занятий':'График прогресса качества тренировок'}>
    <Svg width="100%" height={height} viewBox={`0 0 ${W} 150`}>
      {!compact&&[0,.5,1].map(f=><SvgText key={'n'+f} x={2} y={y(max*f)+4} fill={c.inkMute} fontSize={10}>{Math.round(max*f)}{bars?'':'%'}</SvgText>)}
      {[0,.5,1].map(f=><Line key={f} x1={L} x2={R} y1={y(max*f)} y2={y(max*f)} stroke={c.line}/>)}
      {bars?values.map((v,i)=>v?<Rect key={i} x={x(i)-Math.min(14,(R-L)/Math.max(1,values.length)*.32)} y={y(v)} height={B-y(v)} width={Math.min(28,(R-L)/Math.max(1,values.length)*.64)} rx={2} fill={c.plum}/>:null):<>
        {segments.map((a,i)=>a.length>1?<Polyline key={i} points={a.join(' ')} fill="none" stroke={c.magenta} strokeWidth={2.5}/>:null)}
        {values.map((v,i)=>v!==null?<Circle key={i} cx={x(i)} cy={y(v)} r={values.length>40?1.5:3} fill={c.magenta}/>:null)}
      </>}
      {!compact&&[...new Set([0,Math.floor((labels.length-1)/2),labels.length-1])].filter(i=>i>=0).map(i=><SvgText key={i} x={x(i)} y={145} textAnchor={i===0?'start':i===labels.length-1?'end':'middle'} fill={c.inkMute} fontSize={10}>{labels[i]?.slice(5).split('-').reverse().join('.')||labels[i]}</SvgText>)}
    </Svg>
    {!compact&&!values.some(v=>v!==null&&(bars?v>0:true))?<Text style={{color:c.inkMute,fontSize:12}}>После выполнения тренировки здесь появятся ваши результаты.</Text>:null}
  </View>;
}

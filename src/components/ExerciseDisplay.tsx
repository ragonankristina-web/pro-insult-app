import { useSyncExternalStore } from 'react';
import { Pressable, Text, View } from 'react-native';
import { useTheme } from '../theme/ThemeContext';
import type { Recorder } from './WorkoutRecorder';
import { supabase } from '../lib/supabase';

type Frame = 'patient' | 'example';
let scales = { patient: 100, example: 100 };
let last: { frame: Frame; direction: number } | null = null;
let owner:string|null=null;
let writes:Promise<void>=Promise.resolve();
export function loadFramePreferences(id:string|null,stored:unknown) {
  if(owner===id)return;
  owner=id;last=null;
  const prefs=stored as Partial<typeof scales>|undefined;
  const safe=(n:unknown)=>typeof n==='number'&&Number.isInteger(n)&&n>=0&&n<=200&&n%20===0?n:100;
  scales={patient:safe(prefs?.patient),example:safe(prefs?.example)};
  listeners.forEach(fn=>fn());
}
const listeners = new Set<()=>void>();
const subscribe = (listener:()=>void) => { listeners.add(listener); return ()=>{listeners.delete(listener);}; };
export const useFrameSizes = () => useSyncExternalStore(subscribe,()=>scales,()=>scales);
function resize(frame:Frame, value:number) {
  scales={...scales,[frame]:Math.max(0,Math.min(200,value))};
  listeners.forEach(fn=>fn());
  const id=owner,snapshot=scales;
  if(id)writes=writes.then(async()=>{
    if(owner!==id || scales!==snapshot)return;
    const {data}=await supabase.auth.getSession();
    if(data.session?.user.id===id)await supabase.auth.updateUser({data:{exercise_windows:snapshot}});
  }).catch(()=>{});
}
export function frameCommand(raw:string) {
  const text=raw.toLowerCase().replace(/ё/g,'е');
  const frame:Frame|null=/пример|образец|эталон/.test(text)?'example':/себя|камер|пациент|мое окно|меня/.test(text)?'patient':null;
  const direction=/увелич|больше|крупн|приблиз/.test(text)?1:/уменьш|меньше|мельче|отдал/.test(text)?-1:0;
  const target=frame || (/еще/.test(text)?last?.frame:null);
  if(!target)return null;
  const step=direction || (/еще/.test(text)?last?.direction:0);
  if(/скр[оы]|убер|спряч|не (хочу|нужно) видеть/.test(text)){resize(target,0);last=null;}
  else if(/показ|верн/.test(text)){resize(target,100);last=null;}
  else if(step){resize(target,scales[target]+20*step);last={frame:target,direction:step};}
  else return null;
  return (target==='patient'?'Окно камеры':'Окно примера')+(scales[target]?' — '+scales[target]+' процентов.':' скрыто.');
}
export function FrameControls({frame}:{frame:Frame}) {
  const sizes=useFrameSizes(), {c}=useTheme();
  const label=frame==='patient'?'Камера':'Пример';
  return <View style={{flexDirection:'row',alignItems:'center',gap:10}}>
    <Text style={{color:c.inkSoft,flex:1}}>{label} · {sizes[frame]}%</Text>
    {[-1,1].map(d=><Pressable key={d} accessibilityRole="button" accessibilityLabel={(d<0?'Уменьшить ':'Увеличить ')+label.toLowerCase()}
      disabled={d<0?sizes[frame]===0:sizes[frame]===200} onPress={()=>{last={frame,direction:d};resize(frame,sizes[frame]+20*d);}}
      style={{padding:10,backgroundColor:c.pink2,borderRadius:10}}><Text style={{color:c.plum,fontSize:18}}>{d<0?'−':'+'}</Text></Pressable>)}
  </View>;
}
export function ExerciseClock({r}:{r:Recorder}) {
  const {c}=useTheme();
  const caption=r.phase==='briefing'?'Брэйни объясняет технику':r.phase==='countdown'?'До начала · '+r.lead:
    r.phase==='rest'?'Пауза · '+r.seconds+' с':'Время упражнения · '+r.seconds+' с';
  return <View style={{gap:6}}><Text accessibilityLiveRegion="polite" style={{color:c.plum,fontSize:r.phase==='countdown'?26:16,fontWeight:'700'}}>{caption}</Text>
    <View accessibilityRole="progressbar" accessibilityLabel="Оставшееся время" accessibilityValue={{min:0,max:30,now:r.seconds}}
      style={{height:16,borderRadius:12,backgroundColor:c.pink2,overflow:'hidden',borderWidth:1,borderColor:c.plum}}>
      <View style={{height:'100%',width:(r.seconds/30*100+'%') as `${number}%`, flexDirection:'row',overflow:'hidden',backgroundColor:c.plum}}>
        {Array.from({length:28},(_,i)=><View key={i} style={{height:20,width:7,marginRight:9,backgroundColor:'#AB80D3',transform:[{skewX:'-22deg'}]}}/>)}
      </View></View></View>;
}


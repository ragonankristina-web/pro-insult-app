import {router,useLocalSearchParams} from 'expo-router';
import {useCallback,useEffect,useRef,useState} from 'react';
import {Image,Modal,Pressable,Text,View} from 'react-native';
import {useSafeAreaInsets} from 'react-native-safe-area-context';
import {useVideoPlayer,VideoView} from 'expo-video';
import {PoseCamera} from '../../components/PoseCamera';
import {PatientCamera} from '../../components/PatientCamera';
import {MotorExample} from '../../components/MotorExample';
import {Button} from '../../components/ui';
import {useAssignedPlans} from '../../lib/assignedPlans';
import {usePlanFlow} from '../../lib/planFlow';
import {useJournal} from '../../lib/workoutJournal';
import {speechExercises,type Verdict} from '../../lib/exercises';
import {defaultPrescription,type Prescription} from '../../lib/prescription';
import {fruitInfo,type Fruit} from '../../lib/fruitGame';
import {motorValue} from '../../lib/motorGuide';
import {MovementCycle,dayKey,feelings,type Workout} from '../../lib/workout';
import type {PoseFrame} from '../../lib/rtmpose';
import {useTheme} from '../../theme/ThemeContext';
import type {AssignedPlan} from '../../lib/assignedPlans';

export default function WorkoutScreen(){
 const params=useLocalSearchParams<{plan:string;exercise:string}>();const assigned=useAssignedPlans().find(p=>p.key===params.plan);const {c}=useTheme();
 const exercise=assigned?.plan.exercises?.find(e=>e.id===params.exercise);
 if(!assigned||!exercise)return <View style={{flex:1,padding:24,justifyContent:'center',backgroundColor:c.bg}}><Text style={{color:c.ink}}>Выберите назначенную тренировку.</Text><Button title="Мои тренировки" onPress={()=>router.replace('/training')}/></View>;
 return <Session key={params.plan+params.exercise} assigned={assigned} exerciseId={exercise.id}/>;
}
function SpeechExample({id,paused}:{id:string;paused:boolean}){const ex=speechExercises.find(e=>'speech-'+e.id===id)??speechExercises[0];const player=useVideoPlayer(ex.video,p=>{p.loop=true;p.muted=true;p.play();});useEffect(()=>{if(paused)player.pause();else player.play();},[paused,player]);return <VideoView player={player} style={{flex:1}} contentFit="contain" nativeControls={false}/>;}
function Session({assigned,exerciseId}:{assigned:AssignedPlan;exerciseId:string}){
 const {c}=useTheme();const safe=useSafeAreaInsets();const flow=usePlanFlow();const journal=useJournal();
 const exercises=assigned.plan.exercises!;const index=exercises.findIndex(e=>e.id===exerciseId);const ex=exercises[index];
 const p:Prescription=assigned.plan.prescriptions?.[exerciseId]??defaultPrescription(exerciseId);
 const [phase,setPhase]=useState<'ready'|'active'|'paused'|'rest'|'review'|'saved'>('ready');const phaseRef=useRef(phase);
 const go=useCallback((next:typeof phase)=>{phaseRef.current=next;setPhase(next);},[]);
 const [elapsed,setElapsed]=useState(0),[count,setCount]=useState(0),[rest,setRest]=useState(0),[manual,setManual]=useState(false),[height,setHeight]=useState(240),[hint,setHint]=useState('Встаньте в исходное положение, затем начните.'),[feeling,setFeeling]=useState(''),[error,setError]=useState(''),[saving,setSaving]=useState(false);
 const meter=useRef(new MovementCycle());const baseline=useRef<number|null>(null),latest=useRef<number|null>(null);
 const facts=useRef({active:0,rest:0,n:0,tech:0,techN:0,amp:0,ampN:0,restUntil:0});
 const [recordId]=useState(()=>Date.now().toString(36)+'-'+Math.random().toString(36).slice(2));
 useEffect(()=>{let last=performance.now();const tick=setInterval(()=>{const now=performance.now(),dt=(now-last)/1000;last=now;const v=facts.current;if(phaseRef.current==='active'){v.active+=dt;setElapsed(v.active);if(p.durationSeconds!==null&&v.active>=p.durationSeconds)go('review');}else if(phaseRef.current==='rest'){v.rest+=dt;const left=Math.max(0,Math.ceil((v.restUntil-Date.now())/1000));setRest(left);if(!left)go('active');}},150);return()=>clearInterval(tick);},[p.durationSeconds,go]);
 const repRef=useRef<(tech?:number|null,amp?:number|null)=>void>(()=>{});
 useEffect(()=>{repRef.current=(tech=null,amp=null)=>{if(phaseRef.current!=='active')return;const v=facts.current;v.n++;if(tech!==null){v.tech+=tech;v.techN++;}if(amp!==null){v.amp+=amp;v.ampN++;}setCount(v.n);if(v.n>=p.reps*p.sets)go('review');else if(v.n%p.reps===0&&p.restSeconds){v.restUntil=Date.now()+p.restSeconds*1000;setRest(p.restSeconds);go('rest');}};},[p.reps,p.sets,p.restSeconds,go]);
 const onPose=useCallback((frame:PoseFrame|null)=>{
  if(manual)return;
  const value=frame?motorValue(frame,p):null;latest.current=value;
  if(value===null){meter.current.clear();setHint(p.side==='both'?'Обе руки должны быть целиком в кадре.':'Рука должна быть целиком в кадре.');return;}
  if(phaseRef.current!=='active'||baseline.current===null)return;
  const amp=Math.max(0,(value-baseline.current)*(p.movement==='elbow'?-1:1));
  setHint(amp>=p.amplitude?'Цель достигнута — вернитесь в исходное положение.':`Плавно к цели: ${Math.round(amp)} / ${p.amplitude}${p.movement==='hand'?'%':'°'}`);
  let strength=amp/p.amplitude;
  if(p.side==='both' && frame && strength<0.16){
    const origin=baseline.current;
    const bothAtRest=(['left','right'] as const).every(side=>{
      const position=motorValue(frame,{...p,side});
      return position!==null && (position-origin)*(p.movement==='elbow'?-1:1)<p.amplitude*0.16;
    });
    if(!bothAtRest)strength=0.16;
  }
  const cycle=meter.current.feed(strength,null,performance.now());if(cycle)repRef.current(cycle.technique,cycle.peak*p.amplitude);
 // The prescription is fixed for this exercise screen.
 // eslint-disable-next-line react-hooks/exhaustive-deps
 },[exerciseId,manual]);
 const pausedPhase=useRef<'active'|'rest'>('active');
 const speech=speechExercises.find(e=>'speech-'+e.id===exerciseId);
 const onVerdict=useCallback((v:Verdict)=>{if(manual||phaseRef.current!=='active')return;setHint(v.hint);if(v.strength!==undefined){const result=meter.current.feed(v.strength,v.state==='ok',performance.now());if(result)repRef.current(result.technique,null);}},[manual]);
 const start=async()=>{setError('');if(ex.metric==='moto'&&!manual&&latest.current===null){setHint(p.side==='both'?'Дождитесь распознавания обеих рук или включите ручной счёт.':'Дождитесь распознавания руки или включите ручной счёт.');return;}try{await flow.launch(assigned.key,exerciseId);baseline.current=p.movement==='elbow'?180:0;meter.current.clear();go('active');}catch{setError('Не удалось начать тренировку. Повторите.');}};
 const save=async()=>{if(!feeling||!facts.current.n||saving)return;setSaving(true);const v=facts.current;
  const row:Workout={version:1,id:recordId,area:ex.metric,key:ex.metric==='moto'?p.movement+'-'+p.side+(manual?'-manual':'-camera'):ex.metric==='speech'?exerciseId.replace(/^speech-/,'')+(manual?'-manual':'-camera'):'fruit-plan',title:ex.title,target:p.reps*p.sets,targetSeconds:p.secondsPerRep,targetAmplitude:ex.metric==='moto'&&!manual?p.amplitude:null,minRest:p.restSeconds,unit:p.movement==='hand'?'%':'°',count:v.n,active:v.active,rest:v.rest,technique:v.techN?v.tech/v.techN:null,amplitude:v.ampN?v.amp/v.ampN:null,ended:Date.now(),day:dayKey(Date.now()),feeling};
  try{await journal.save(row);if(v.n>=p.reps*p.sets)await flow.record(row);go('saved');}catch{setError('Результат не сохранён. Повторите сохранение.');}finally{setSaving(false);}};
 const move=async(direction:number)=>{const next=exercises[index+direction];if(!next)return;try{await flow.launch(assigned.key,next.id);router.setParams({exercise:next.id});}catch{setError('Не удалось перейти к упражнению.');}};
 const fruitTypes:Fruit[]=['apple','pear','lemon','grape'];const fruit=fruitTypes[(index+count)%fruitTypes.length];
 const remaining=p.durationSeconds===null?null:Math.max(0,Math.ceil(p.durationSeconds-elapsed));
 return <View style={{flex:1,backgroundColor:'#17121e',paddingTop:safe.top,paddingBottom:safe.bottom}}>
  <View style={{height:52,paddingHorizontal:12,justifyContent:'center',gap:4}}><Pressable accessibilityRole="button" accessibilityLabel="Вернуться к плану" onPress={()=>router.replace({pathname:'/plan/[id]',params:{id:assigned.key}})}><Text style={{color:'#c7b4d7'}}>‹ К плану</Text></Pressable><Text numberOfLines={1} style={{color:'#fff',fontWeight:'700'}}>{index+1}/{exercises.length} · {ex.title}{phase==='rest'?' · Отдых '+rest+' с':remaining!==null?' · '+remaining+' с':''} · {count}/{p.reps*p.sets}</Text>{p.durationSeconds!==null?<View accessibilityLabel="Шкала времени упражнения" style={{height:4,backgroundColor:'#45384e',borderRadius:3}}><View style={{height:4,width:`${Math.min(1,elapsed/p.durationSeconds)*100}%`,backgroundColor:'#b18ad0'}}/></View>:null}</View>
  <View style={{flex:1,overflow:'hidden'}}>
   {ex.metric==='speech'?<SpeechExample id={exerciseId} paused={phase==='paused'}/>:ex.metric==='moto'?<MotorExample plan={p} paused={phase==='paused'}/>:<View style={{flex:1,alignItems:'center',justifyContent:'center',backgroundColor:'#221b2c'}}><Image source={fruitInfo[fruit].img} style={{width:110,height:110}} resizeMode="contain"/><Text style={{color:'#fff'}}>Найдите такой же фрукт</Text></View>}
   <Text style={{position:'absolute',left:10,top:8,color:'#fff',backgroundColor:'#0006',padding:5,borderRadius:6}}>Пример</Text>
  </View>
  <View onLayout={e=>setHeight(e.nativeEvent.layout.height)} style={{flex:1,overflow:'hidden',borderTopWidth:1,borderColor:'#51405d'}}>
   {ex.metric==='moto'?<PoseCamera onPose={onPose} target={p} compact skeleton={false} height={height}/>:<PatientCamera judge={speech?.judge} onVerdict={onVerdict}/>}
   <Text style={{position:'absolute',left:10,top:8,color:'#fff',backgroundColor:'#0006',padding:5,borderRadius:6}}>Вы</Text>
   {phase==='active'?<Text style={{position:'absolute',left:10,right:115,bottom:9,color:'#fff',backgroundColor:'#0008',padding:6,fontSize:12}}>{hint}</Text>:null}
   {ex.metric==='think'&&phase==='active'?<View style={{position:'absolute',left:15,right:115,top:50,gap:8}}><View style={{flexDirection:'row',flexWrap:'wrap',gap:6}}>{fruitTypes.map(f=><Pressable key={f} accessibilityRole="button" accessibilityLabel={fruitInfo[f].single} onPress={()=>{if(f===fruit)repRef.current(1,null);else {facts.current.techN++;setHint('Попробуйте ещё раз: найдите фрукт с примера.');}}} style={{width:'45%',padding:6,backgroundColor:'#fff',borderRadius:12,alignItems:'center'}}><Image source={fruitInfo[f].img} style={{width:50,height:50}} resizeMode="contain"/></Pressable>)}</View></View>:null}
  </View>
  <View style={{minHeight:62,padding:8,paddingRight:116,flexDirection:'row',gap:7,alignItems:'center'}}>
   <Pressable accessibilityRole="button" accessibilityLabel="Предыдущее упражнение" disabled={index===0||saving} onPress={()=>{void move(-1);}} style={{padding:11,opacity:index===0?.35:1}}><Text style={{color:'#fff',fontSize:22}}>‹</Text></Pressable>
   <View style={{flex:1}}>{phase==='ready'?<Button title="Начать" onPress={()=>{void start();}}/>:phase==='active'||phase==='rest'?<Button title="Пауза" onPress={()=>{pausedPhase.current=phase==='rest'?'rest':'active';if(phase==='rest')facts.current.restUntil=rest*1000;go('paused');}}/>:phase==='paused'?<Button title="Продолжить" onPress={()=>{if(pausedPhase.current==='rest')facts.current.restUntil+=Date.now();go(pausedPhase.current);}}/>:<Button title="Результат" onPress={()=>go('review')}/>}</View>
   <Pressable accessibilityRole="button" accessibilityLabel="Следующее упражнение" disabled={index===exercises.length-1||saving} onPress={()=>{void move(1);}} style={{padding:11,opacity:index===exercises.length-1?.35:1}}><Text style={{color:'#fff',fontSize:22}}>›</Text></Pressable>
  </View>
  {phase==='ready'&&ex.metric!=='think'?<Pressable onPress={()=>setManual(v=>!v)} accessibilityRole="button" style={{padding:6,paddingRight:116}}><Text style={{color:'#c7b4d7',textAlign:'center',fontSize:12}}>{manual?'Ручной счёт включён':'Не получается включить камеру? Ручной счёт'}</Text></Pressable>:null}
  {manual&&phase==='active'?<View style={{position:'absolute',left:12,bottom:135}}><Button title="Отметить повтор" onPress={()=>repRef.current()}/></View>:null}
  {error?<Text style={{color:'#ffc0c0',padding:8,paddingRight:116}}>{error}</Text>:null}
  <Modal visible={phase==='review'||phase==='saved'} transparent animationType="fade" onRequestClose={()=>router.replace({pathname:'/plan/[id]',params:{id:assigned.key}})}><View style={{flex:1,backgroundColor:'#0009',justifyContent:'center',padding:25}}><View style={{padding:20,borderRadius:22,backgroundColor:c.surface,gap:12}}>
   <Text style={{color:c.ink,fontSize:21,fontWeight:'700'}}>{phase==='saved'?'Результат сохранён':'Упражнение завершено'}</Text><Text style={{color:c.ink}}>Повторов: {count} / {p.reps*p.sets}</Text>
   {phase==='review'?<>{feelings.map(f=><Button key={f} title={(feeling===f?'✓ ':'')+f} variant="soft" onPress={()=>setFeeling(f)}/>)}<Button title="Сохранить результат" disabled={!feeling||!count} loading={saving} onPress={()=>{void save();}}/></>:null}
   {phase==='saved'&&index<exercises.length-1?<Button title="Следующее упражнение" onPress={()=>{void move(1);}}/>:null}
   <Button title="Вернуться к плану" variant="soft" onPress={()=>router.replace({pathname:'/plan/[id]',params:{id:assigned.key}})}/>
  </View></View></Modal>
 </View>;
}

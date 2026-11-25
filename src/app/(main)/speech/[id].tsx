import { Options, useRecorder, WorkoutPanel } from '../../../components/WorkoutRecorder';
import { MovementCycle,type Plan } from '../../../lib/workout';
import { ExerciseClock, FrameControls, useFrameSizes } from '../../../components/ExerciseDisplay';
import { PhraseExercise } from '../../../components/PhraseExercise';
import { useLocalSearchParams } from 'expo-router';
import { useVideoPlayer, VideoView } from 'expo-video';
import { useCallback, useRef, useState } from 'react';
import { Platform, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { PatientCamera } from '../../../components/PatientCamera';
import { BackHeader } from '../../../components/Shell';
import { Notice } from '../../../components/ui';
import { speechExercises, type Exercise, type Verdict } from '../../../lib/exercises';
import { useTheme } from '../../../theme/ThemeContext';
import { fonts, radius } from '../../../theme/tokens';

// Цвет рамки вокруг пациента: серая — ждём движения, зелёная — верно, жёлтая — не до конца или неравномерно.
const frame: Record<Verdict['state'], string> = { idle: '#B9B4BC', ok: '#2FD27A', warn: '#FFC93C' };

// Экран упражнения: сверху пример выполнения, снизу камера пациента в рамке.
export default function ExerciseScreen() {
  const { c } = useTheme();
  const insets = useSafeAreaInsets();
  const { id } = useLocalSearchParams<{ id: string }>();
  const ex = speechExercises.find((e) => e.id === id);

  return (
    <ScrollView
      style={{ backgroundColor: c.bg }}
      contentContainerStyle={[styles.root, { paddingTop: insets.top + 10, paddingBottom: insets.bottom + 140 }]}
    >
      <View style={styles.inner}>
        <BackHeader title={ex?.title ?? (id==='phrase'?'Повторение фразы':'Упражнение')} />
        {id==='phrase'?<PhraseExercise/>:ex ? <Body key={ex.id} ex={ex} /> : <Notice tone="error">Упражнение не найдено.</Notice>}
      </View>
    </ScrollView>
  );
}

function Body({ ex }: { ex: Exercise }) {
  const { c } = useTheme();
  const player = useVideoPlayer(ex.video, (p) => {
    p.loop = true;
    p.muted = true;
    p.play();
  });
  const [verdict, setVerdict] = useState<Verdict>({ state: 'idle', hint: 'Повторяйте за примером.' });
  const rec=useRecorder(ex.steps.join(" "));
  const sizes=useFrameSizes();
  const [manual,setManual]=useState(!ex.judge||Platform.OS!=='web');
  const meter=useRef(new MovementCycle());
  const rep=rec.rep, phase=rec.current;
  const targetSeconds:Record<string,number>={'lips-tube':5,'lips-corners':7,'tongue-forward':8,'air-roll':6};
  const plan:Plan={area:'speech',key:ex.id+(manual?'-manual':'-camera'),title:ex.title,target:ex.reps,targetSeconds:targetSeconds[ex.id],
    targetAmplitude:manual?null:100,unit:'% цели'};
  const onVerdict=useCallback((v:Verdict)=>{
    if(!manual&&phase.current==='active' && v.strength!=null){
      const cycle=meter.current.feed(v.strength,v.state==='ok',performance.now());
      if(cycle)rep(cycle.technique,100*cycle.peak);
    }else meter.current.clear();
    setVerdict(old=>(old.state===v.state&&old.hint===v.hint?old:v));
  },[manual,phase,rep]);
  const color = frame[verdict.state];

  return (
    <>
      <ExerciseClock r={rec}/>
      <View style={[styles.card, { backgroundColor: c.pink }]}>
        <FrameControls frame="example"/>
        <VideoView player={player} style={[styles.example,{height:200*sizes.example/100}]} contentFit="contain" nativeControls={false} />
        {ex.steps.map((s, i) => (
          <Text key={s} style={[styles.step, { color: c.ink }]}>{`${i + 1}. ${s}`}</Text>
        ))}
      </View>

      <View style={[styles.card, { backgroundColor: c.surface, borderWidth: 1.5, borderColor: c.line }]}>
        <View style={styles.camHead}>
          <Text style={[styles.label, { color: c.pinkInk }]}>ВЫ</Text>
          {ex.judge ? (
            <Text style={[styles.reps, { color: c.heroNum }]}>{`Повторы: ${rec.count} из ${ex.reps}`}</Text>
          ) : null}
        </View>
        <FrameControls frame="patient"/>
        <View style={[styles.camera,{height:240*sizes.patient/100}]}>
          <PatientCamera judge={ex.judge} onVerdict={onVerdict} />
          <View pointerEvents="none" style={[styles.frame, { borderColor: color }]} />
          {ex.judge ? (
            <View pointerEvents="none" style={styles.hintWrap}>
              <View style={[styles.hint, { borderColor: color }]}>
                <Text style={styles.hintText} accessibilityLiveRegion="polite">{verdict.hint}</Text>
              </View>
            </View>
          ) : null}
        </View>
        {ex.judge ? (
          <View style={styles.legend}>
            <Legend color={frame.ok} label="верно" />
            <Legend color={frame.warn} label="не до конца" />
            <Legend color={frame.idle} label="ждём движения" />
          </View>
        ) : (
          <Text style={[styles.note, { color: c.inkMute }]}>
            Для этого упражнения автопроверки пока нет — выполняйте по примеру, глядя на себя в камере.
          </Text>
        )}
      </View>

      <Options labels={ex.judge&&Platform.OS==='web'?['Камера','Ручной счёт']:['Ручной счёт']} selected={manual?'Ручной счёт':'Камера'} disabled={rec.phase!=='idle'} onSelect={v=>setManual(v==='Ручной счёт')}/>
      <WorkoutPanel r={rec} plan={plan} manual={manual}/>
    </>
  );
}

function Legend({ color, label }: { color: string; label: string }) {
  const { c } = useTheme();
  return (
    <View style={styles.legendItem}>
      <View style={[styles.sw, { borderColor: color }]} />
      <Text style={[styles.legendText, { color: c.inkMute }]}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  root: { flexGrow: 1, paddingHorizontal: 18 },
  inner: { width: '100%', maxWidth: 520, alignSelf: 'center', gap: 14 },
  card: { borderRadius: radius.m, padding: 14, gap: 8 },
  label: { fontFamily: fonts.head700, fontSize: 12, letterSpacing: 1.2 },
  example: { width: '100%',  borderRadius: radius.s, overflow: 'hidden', backgroundColor: '#E8E7EA' },
  step: { fontFamily: fonts.body500, fontSize: 14, lineHeight: 20 },
  camHead: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  reps: { fontFamily: fonts.head700, fontSize: 14, fontVariant: ['tabular-nums'] },
  camera: { width: '100%',  borderRadius: radius.s, overflow: 'hidden', backgroundColor: '#1B1420' },
  // тонкая рамка с отступом от краёв изображения
  frame: { position: 'absolute', top: 16, left: 16, right: 16, bottom: 16, borderWidth: 2.5, borderRadius: 22 },
  hintWrap: { position: 'absolute', left: 28, right: 28, bottom: 28, alignItems: 'center' },
  hint: { backgroundColor: 'rgba(20,13,25,0.72)', borderWidth: 1.5, borderRadius: radius.pill, paddingHorizontal: 14,
    paddingVertical: 8 },
  hintText: { color: '#fff', fontFamily: fonts.body600, fontSize: 13.5, textAlign: 'center' },
  legend: { flexDirection: 'row', justifyContent: 'center', gap: 14, flexWrap: 'wrap' },
  legendItem: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  sw: { width: 16, height: 12, borderRadius: 4, borderWidth: 2 },
  legendText: { fontFamily: fonts.body600, fontSize: 12 },
  note: { fontFamily: fonts.body500, fontSize: 13, lineHeight: 18, textAlign: 'center' },
});

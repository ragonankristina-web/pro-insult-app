import { TrainingButton } from '../../../components/TrainingButton';
import { useEffect, useState } from 'react';
import { ActivityIndicator, Animated, Easing, Platform, StyleSheet, View } from 'react-native';

import { BrainySpot } from '../../../components/BrainyStage';
import { Ring } from '../../../components/Charts';
import { DoctorHome } from '../../../components/DoctorHome';
import { TabScreen, Topline } from '../../../components/Shell';
import { useAuth } from '../../../lib/Auth';
import { react } from '../../../lib/brainyMood';
import { ChartPair } from '../../../components/ProgressCards';
import { useJournal } from '../../../lib/workoutJournal';
import { dayKey, quality } from '../../../lib/workout';
import { useAssignedPlans } from '../../../lib/assignedPlans';
import { usePlanFlow } from '../../../lib/planFlow';
import { usePeople } from '../../../lib/people';
import { useTheme } from '../../../theme/ThemeContext';
import { fonts, radius } from '../../../theme/tokens';

const native = Platform.OS !== 'web';

// Главный: выполнение за сегодня (с Брэйни), кнопка занятия, графики прогресса и занятий за неделю.
// У врача — своя главная «Врач» (DoctorHome): календарь занятий, сегодня и завтра.
export default function Home() {
  const { c } = useTheme();
  const { profile } = useAuth();
  const people = usePeople();
  const {records}=useJournal();
  const assigned=useAssignedPlans();const flow=usePlanFlow();
  const [currentDay]=useState(()=>dayKey(Date.now()));
  const todayPlans=assigned.filter(p=>dayKey(new Date(p.plan.at))===currentDay);
  const todayTotal=todayPlans.reduce((sum,p)=>sum+(p.plan.exercises?.length??0),0);
  const todayDone=todayPlans.reduce((sum,p)=>sum+(flow.runs[p.key]?.done.length??0),0);
  if (!profile) {
    return (
      <View style={[styles.center, { backgroundColor: c.bg }]}>
        <ActivityIndicator color={c.magenta} size="large" />
      </View>
    );
  }

  const role = profile.role;
  if (role === 'doctor') return <DoctorHome />;
  const patientName = people.patients[0]?.other_name;
  const sub = role === 'caregiver' ? `Помогаете: ${patientName ?? 'пациент не привязан'}` : 'Личный дневник занятий';

  return (
    <TabScreen header={<Topline name={profile.full_name || 'Без имени'} sub={sub} />}>
      <HeroCard share={todayTotal?todayDone/todayTotal:records[0] ? quality(records[0])/100 : null} caption={todayTotal?'план на\nсегодня':undefined} />
      <TrainingButton/>

      <ChartPair/>
    </TabScreen>
  );
}

// Карточка «выполнено сегодня» занимает всё свободное место. Сначала в её центре стоит Брэйни;
// через пару секунд он отходит вправо, а на его месте появляется кольцо с процентами.
function HeroCard({ share, caption }: { share: number | null; caption?:string }) {
  const { c } = useTheme();
  const [box, setBox] = useState({ w: 0, h: 0 });
  const [p] = useState(() => new Animated.Value(0)); // 0 — Брэйни в центре, 1 — справа, кольцо видно

  useEffect(() => {
    const anim = Animated.timing(p, { toValue: 1, duration: 800, easing: Easing.inOut(Easing.cubic), useNativeDriver: native });
    const timer = setTimeout(() => {
      react('happy');
      anim.start();
    }, 2500);
    return () => { clearTimeout(timer); anim.stop(); };
  }, [p]);

  const half = box.w / 2;
  const ring = Math.max(120, Math.min(188, half - 10, box.h - 16));
  return (
    <View
      style={[styles.hero, { backgroundColor: c.pink }]}
      onLayout={(e) => {
        const { width: w, height: h } = e.nativeEvent.layout;
        setBox((b) => (Math.abs(b.w - w) < 1 && Math.abs(b.h - h) < 1 ? b : { w, h }));
      }}
    >
      {box.w ? (
        <>
          <Animated.View
            style={[styles.half, { opacity: p, transform: [{ scale: p.interpolate({ inputRange: [0, 1], outputRange: [0.8, 1] }) }] }]}
          >
            <Ring share={share} caption={caption??(share===null?'пока нет\nтренировок':'последняя\nтренировка')} size={ring} />
          </Animated.View>
          {/* Правая половина; сначала сдвинута на четверть влево — Брэйни ровно в центре карточки. */}
          <Animated.View
            style={[styles.half, { transform: [{ translateX: p.interpolate({ inputRange: [0, 1], outputRange: [-half / 2, 0] }) }] }]}
          >
            <BrainySpot style={StyleSheet.absoluteFill} />
          </Animated.View>
        </>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  center: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  hero: { flexGrow: 1, minHeight: 220, borderRadius: radius.m, paddingVertical: 10, flexDirection: 'row', overflow: 'hidden' },
  half: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  cta: { marginTop: 10 },
  charts: { borderRadius: radius.m, padding: 14, flexDirection: 'row', gap: 11 },
  box: { flex: 1, minWidth: 0, borderRadius: radius.s, paddingHorizontal: 10, paddingTop: 11, paddingBottom: 9 },
  h4: { fontFamily: fonts.head700, fontSize: 14 },
  boxSub: { fontFamily: fonts.body500, fontSize: 11.5, marginTop: 1, marginBottom: 6 },
  segs: { flexDirection: 'row', gap: 4, marginTop: 8 },
  seg: { flex: 1, minHeight: 34, borderRadius: radius.pill, alignItems: 'center', justifyContent: 'center' },
  segText: { fontFamily: fonts.body700, fontSize: 11.5 },
  bignum: { fontFamily: fonts.head700, fontSize: 22, marginTop: 9, fontVariant: ['tabular-nums'] },
  bigSmall: { fontFamily: fonts.body600, fontSize: 12 },
});

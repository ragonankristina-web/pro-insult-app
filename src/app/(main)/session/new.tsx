import { router, useLocalSearchParams } from 'expo-router';
import { useRef, useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import {PrescriptionEditor} from '../../../components/PrescriptionEditor';
import {defaultPrescription,validPrescription,type Prescription} from '../../../lib/prescription';
import { TrainingTemplates } from '../../../components/TrainingTemplates';
import { Icon } from '../../../components/Icon';
import { exerciseLibrary } from '../../../lib/exerciseLibrary';
import { ClockFace, DateGrid, timeLabel } from '../../../components/SessionPickers';
import { pack } from '../../../lib/invitations';
import { meetingUrl } from '../../../lib/calls';
import { RoomField } from '../../../components/Calls';
import { useAuth } from '../../../lib/Auth';
import { useChat } from '../../../lib/chat';
import { BackHeader } from '../../../components/Shell';
import { Button } from '../../../components/ui';
import { shortName, useClinic, type Session } from '../../../lib/clinic';
import { addDays, monthsOf, today } from '../../../lib/dates';
import { metricName, type Metric } from '../../../lib/demo';
import { useTheme } from '../../../theme/ThemeContext';
import { fonts, radius } from '../../../theme/tokens';

const metrics: Metric[] = ['moto', 'speech', 'think'];
const lengths = [30, 45, 60];
const expired = (date: Date) => +date <= Date.now();

// Назначение занятия врачом: индивидуальное (один пациент) или групповое (несколько).
export default function NewSession() {
  const { c } = useTheme();
  const insets = useSafeAreaInsets();
  const clinic = useClinic();
  const chat=useChat();
  const {profile}=useAuth();
  const params = useLocalSearchParams<{ kind?: string; patient?: string; templates?:string }>();
  const [kind, setKind] = useState<Session['kind']>(params.kind === 'group' ? 'group' : 'individual');
  const [selectedMetrics, setSelectedMetrics] = useState<Metric[]>(['moto']);
  const [prescriptions,setPrescriptions]=useState<Record<string,Prescription>>({});
  const [exerciseIds, setExerciseIds] = useState<string[]>([]);
  const [libraryOpen, setLibraryOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [allDay, setAllDay] = useState(false);
  const metric = selectedMetrics[0] ?? 'moto';
  const selectedExercises = exerciseLibrary.filter(e => exerciseIds.includes(e.id) && selectedMetrics.includes(e.metric));
  const visibleExercises = exerciseLibrary.filter(e => selectedMetrics.includes(e.metric) && e.title.toLocaleLowerCase('ru').includes(query.trim().toLocaleLowerCase('ru')));
  const toggleMetric = (m: Metric) => {
    setSelectedMetrics(old => old.includes(m) ? old.filter(x => x !== m) : [...old, m]);
    setExerciseIds(old => old.filter(id => exerciseLibrary.find(e => e.id === id)?.metric !== m));
  };
  const [chosen, setChosen] = useState<string[]>(params.patient ? [params.patient] : []);
  const [date,setDate]=useState(()=>addDays(today(),1));
  const [time,setTime]=useState(11*60);
  const [minutes,setMinutes]=useState(30);
  const [custom,setCustom]=useState('30');
  const [picker,setPicker]=useState<'date'|'time'|'duration'|null>(null);
  const [error,setError]=useState('');
  const [saving,setSaving]=useState(false);
  const busy=useRef(false);
  const [id]=useState(()=>'n'+Date.now().toString(36)+'-'+Math.random().toString(36).slice(2));
  const [title, setTitle] = useState('');
  const [online,setOnline]=useState(false),[room,setRoom]=useState('');

  const pick = (id: string) =>
    setChosen((list) => (kind === 'individual' ? [id] : list.includes(id) ? list.filter((x) => x !== id) : [...list, id]));
  const switchKind = (k: Session['kind']) => {
    setKind(k);
    if (k === 'individual') setChosen((list) => list.slice(0, 1));
  };
  const linked=clinic.patients.filter(p=>!p.demo && chat.isReal(p.id));
  const auto = `${selectedMetrics.map(m => metricName[m]).join(' + ')} — ${kind === 'group' ? 'группа' : 'индивидуально'}`;
  const ready = profile?.role==='doctor' && chosen.every(id=>linked.some(p=>p.id===id)) &&
    (kind==='individual'?chosen.length===1:chosen.length>=2) && selectedMetrics.length>0 && selectedExercises.length>0 && selectedExercises.every(e=>validPrescription(prescriptions[e.id]??defaultPrescription(e.id))) && minutes>=1 && minutes<=1440 && (!online||Boolean(meetingUrl(room)));
  const save=async()=>{
    if(!ready || busy.current)return;
    const at=new Date(date.getFullYear(),date.getMonth(),date.getDate(),allDay?0:Math.floor(time/60),allDay?0:time%60);
    const deadline=allDay?new Date(date.getFullYear(),date.getMonth(),date.getDate()+1):at;
    if(expired(deadline)){setError('Выберите время в будущем.');return;}
    busy.current=true;setSaving(true);setError('');
    try {
      const message=pack({type:'invite',id,at:at.toISOString(),minutes,kind,metric,metrics:selectedMetrics,exerciseIds:selectedExercises.map(e=>e.id),prescriptions:Object.fromEntries(selectedExercises.map(e=>[e.id,prescriptions[e.id]??defaultPrescription(e.id)])),allDay,title:title.trim()||auto,room:online?meetingUrl(room)??undefined:undefined});
      if(message.length>4000){setError('В плане слишком много упражнений. Разделите его на несколько тренировок.');return;}
      const failure=await chat.broadcast(chosen,message);
      if(failure){setError(failure);return;}
      if(router.canGoBack())router.back();else router.replace('/lessons');
    }catch{setError('Не удалось отправить приглашения. Проверьте связь и повторите.');}
    finally{busy.current=false;setSaving(false);}
  };

  return (
    <ScrollView
      style={{ backgroundColor: c.bg }}
      contentContainerStyle={[styles.root, { paddingTop: insets.top + 10, paddingBottom: insets.bottom + 140 }]}
      keyboardShouldPersistTaps="handled"
    >
      <View style={styles.inner}>
        <BackHeader title="Новое занятие" />

        <TrainingTemplates
          defaultOpen={params.templates==='1'}
          draft={{prescriptions:Object.fromEntries(selectedExercises.map(e=>[e.id,prescriptions[e.id]??defaultPrescription(e.id)])),title:title.trim(),metrics:selectedMetrics,exerciseIds:selectedExercises.map(e=>e.id),minutes,allDay,time,kind}}
          apply={t=>{setPrescriptions(t.prescriptions??{});setSelectedMetrics(t.metrics);setExerciseIds(t.exerciseIds);setMinutes(t.minutes);setCustom(String(t.minutes));setAllDay(t.allDay);setTime(t.time);setKind(t.kind);setTitle(t.title);setChosen([]);setQuery('');setPicker(null);}}
        />
        <Field label="Вид занятия">
          <Chip on={kind === 'individual'} onPress={() => switchKind('individual')} wide>Индивидуальное</Chip>
          <Chip on={kind === 'group'} onPress={() => switchKind('group')} wide>Групповое</Chip>
        </Field>

        <Field label="Направление">
          {metrics.map((m) => (
            <Chip key={m} on={selectedMetrics.includes(m)} onPress={() => toggleMetric(m)} tint={c[m]}>{metricName[m]}</Chip>
          ))}
        </Field>

        <View style={{gap:10}}>
          <Button title={`Выбрать упражнения (${selectedExercises.length})`} variant="soft" onPress={() => setLibraryOpen(v=>!v)} disabled={!selectedMetrics.length} />
          {libraryOpen && <View style={{gap:8,backgroundColor:c.surface,padding:12,borderRadius:18}}>
            <View style={{flexDirection:'row',alignItems:'center',gap:8}}>
              <Icon name="search" size={20} color={c.inkSoft}/>
              <TextInput value={query} onChangeText={setQuery} placeholder="Поиск по названию" accessibilityLabel="Поиск упражнений" placeholderTextColor={c.inkMute} style={[styles.input,{color:c.ink,borderColor:c.line}]}/>
            </View>
            {visibleExercises.map(e=><Pressable key={e.id} accessibilityRole="checkbox" accessibilityState={{checked:exerciseIds.includes(e.id)}} onPress={()=>setExerciseIds(old=>old.includes(e.id)?old.filter(x=>x!==e.id):[...old,e.id])} style={{padding:12,borderRadius:12,backgroundColor:c[e.metric],flexDirection:'row',gap:10,alignItems:'center'}}>
              <Text style={{color:c.magenta,fontSize:23}}>{exerciseIds.includes(e.id)?'☑':'☐'}</Text>
              <View style={{flex:1}}><Text style={{color:c.ink,fontWeight:'700'}}>{e.title}</Text><Text style={{color:c.inkSoft}}>{metricName[e.metric]} · {e.about}{!e.path?' · по инструкции врача':''}</Text></View>
            </Pressable>)}
            {!visibleExercises.length && <Text style={{color:c.inkMute}}>Упражнения не найдены.</Text>}
            <Button title="Готово" onPress={()=>setLibraryOpen(false)}/>
          </View>}
          {selectedExercises.map((e,i)=><View key={e.id} style={{gap:8}}><Text style={{color:c.ink,fontWeight:'700'}}>{i+1}. {e.title}</Text><PrescriptionEditor motor={e.metric==='moto'} value={prescriptions[e.id]??defaultPrescription(e.id)} change={p=>setPrescriptions(old=>({...old,[e.id]:p}))}/></View>)}
        </View>

        <Field label={kind === 'individual' ? 'Пациент' : `Пациенты (выбрано ${chosen.length}, нужно от 2)`}>
          {linked.length===0 && <Text style={{color:c.inkSoft}}>Сначала добавьте пациента в чатах и дождитесь подтверждения связи.</Text>}
          {linked.map((p) => (
            <Chip key={p.id} on={chosen.includes(p.id)} onPress={() => pick(p.id)}>{shortName(p.name)}</Chip>
          ))}
        </Field>

        <Field label={`День · ${date.getDate()} ${monthsOf[date.getMonth()]}`}>
          <Chip on={+date===+today()} onPress={()=>{setDate(today());setPicker(null);}}>Сегодня</Chip>
          <Chip on={+date===+addDays(today(),1)} onPress={()=>{setDate(addDays(today(),1));setPicker(null);}}>Завтра</Chip>
          <Chip on={picker==='date'} onPress={()=>setPicker(picker==='date'?null:'date')}>Выбрать другой день</Chip>
          {picker==='date' && <DateGrid date={date} choose={d=>{setDate(d);setPicker(null);}}/>}
        </Field>
        <Field label={allDay?'Время · в течение дня':'Время · '+timeLabel(time)}>
          <Chip on={allDay} onPress={()=>{setAllDay(true);setPicker(null);}}>В течение дня</Chip>
          <Chip on={picker==='time'} onPress={()=>{setAllDay(false);setPicker(picker==='time'?null:'time');}}>Выбрать время</Chip>
          {picker==='time' && <ClockFace value={time} change={setTime} done={()=>setPicker(null)}/>}
        </Field>
        <Field label={'Длительность · '+(minutes||'…')+' мин'}>
          {lengths.map(m=><Chip key={m} on={minutes===m} onPress={()=>{setMinutes(m);setCustom(String(m));setPicker(null);}}>{m} мин</Chip>)}
          <Chip on={picker==='duration'} onPress={()=>setPicker(picker==='duration'?null:'duration')}>Выбрать длительность</Chip>
          {picker==='duration' && <TextInput accessibilityLabel="Длительность в минутах" placeholder="Минуты, от 1 до 1440"
            keyboardType="number-pad" maxLength={4} value={custom} onChangeText={v=>{const n=v.replace(/\D/g,'');setCustom(n);setMinutes(Number(n));}}
            style={[styles.input,{color:c.ink,borderColor:c.line}]}/>}
        </Field>

        <Field label="Формат занятия">
          <Chip on={!online} onPress={()=>setOnline(false)}>Без звонка</Chip>
          <Chip on={online} onPress={()=>setOnline(true)}>Со звонком</Chip>
          {online && <RoomField value={room} change={setRoom}/>}
        </Field>
        <Field label="Название (необязательно)">
          <TextInput
            maxLength={120}
            value={title}
            onChangeText={setTitle}
            placeholder={auto}
            placeholderTextColor={c.inkMute}
            accessibilityLabel="Название занятия"
            style={[styles.input, { borderColor: c.line, backgroundColor: c.surface, color: c.ink }]}
          />
        </Field>

        {error ? <Text accessibilityLiveRegion="polite" style={{color:c.error}}>{error}</Text> : null}
        <Button title="Назначить" onPress={save} loading={saving} disabled={!ready} />
        {(kind==='individual'?chosen.length!==1:chosen.length<2) ? (
          <Text style={[styles.hint, { color: c.inkMute }]}>
            {kind === 'individual' ? 'Выберите пациента.' : 'Выберите хотя бы двух пациентов.'}
          </Text>
        ) : null}
      </View>
    </ScrollView>
  );
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  const { c } = useTheme();
  return (
    <View style={{ gap: 8 }}>
      <Text style={[styles.label, { color: c.ink }]}>{label}</Text>
      <View style={styles.chips}>{children}</View>
    </View>
  );
}

function Chip({ on, onPress, tint, wide, children }: {
  on: boolean; onPress: () => void; tint?: string; wide?: boolean; children: ReactNode;
}) {
  const { c } = useTheme();
  return (
    <Pressable
      onPress={onPress}
      accessibilityRole="button"
      accessibilityState={{ selected: on }}
      style={[
        styles.chip,
        wide && { flex: 1 },
        { backgroundColor: on ? c.magenta : tint ?? c.pink2, borderColor: on ? c.magenta : 'transparent' },
      ]}
    >
      <Text style={[styles.chipText, { color: on ? c.onGrad : c.pinkInk }]}>{children}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  root: { flexGrow: 1, paddingHorizontal: 18 },
  inner: { width: '100%', maxWidth: 520, alignSelf: 'center', gap: 18 },
  label: { fontFamily: fonts.head700, fontSize: 15 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: 7 },
  hscroll: { gap: 7 },
  chip: { borderRadius: radius.pill, borderWidth: 1.5, paddingHorizontal: 14, minHeight: 42, alignItems: 'center',
    justifyContent: 'center' },
  chipText: { fontFamily: fonts.body700, fontSize: 13.5 },
  input: { flex: 1, borderWidth: 1.5, borderRadius: radius.pill, paddingHorizontal: 16, minHeight: 50,
    fontFamily: fonts.body500, fontSize: 15, outlineWidth: 0 },
  hint: { fontFamily: fonts.body500, fontSize: 13, textAlign: 'center', marginTop: -8 },
});

import { useEffect, useState } from 'react';
import { Text, View } from 'react-native';
import { useTheme } from '../theme/ThemeContext';
import { react } from '../lib/brainyMood';
import { findWake } from '../lib/brainy';
import { useBrainy } from './Brainy';
import { useVoice } from './useVoice';
import { ExerciseClock } from './ExerciseDisplay';
import { useRecorder, WorkoutPanel } from './WorkoutRecorder';

const target='Сегодня хороший день';
export function PhraseExercise() {
  const {c}=useTheme();
  const r=useRecorder('Послушайте фразу. '+target+'. После отсчёта повторите её в своём темпе.');
  const [last,setLast]=useState('');
  const {setPracticeListening}=useBrainy();
  const active=r.phase==='active';
  const voice=useVoice(true,(raw,final)=>{
    if(!active||!final||findWake(raw))return false;
    const words=raw.toLowerCase().replace(/[^а-яё ]/g,'').trim().split(/\s+/);
    if(!words[0])return false;
    setLast(raw);
    const matched = words.join(' ') === target.toLowerCase();
    react(matched ? 'happy' : 'sad');
    r.rep(matched ? 1 : 0);
    return true;
  });
  useEffect(()=>{setPracticeListening(active&&voice.ready);return ()=>setPracticeListening(false);},[active,voice.ready,setPracticeListening]);
  return <View style={{gap:14}}><ExerciseClock r={r}/>
    <Text style={{color:c.ink,fontSize:24,fontWeight:'700'}}>{target}</Text>
    <Text style={{color:c.inkSoft}}>{voice.error || (!voice.supported?'На этом устройстве недоступно распознавание речи.':!voice.ready?'Подключаем микрофон и русскую модель…':active?'Брэйни слушает. Произнесите фразу.':'Микрофон готов.')}</Text>
    {!!last && <Text style={{color:c.ink}}>Брэйни услышал «{last}»</Text>}
    <Text style={{color:c.inkSoft}}>Учитывается совпадение распознанных слов с образцом.</Text>
    <WorkoutPanel r={r} canStart={voice.ready} plan={{area:'speech',key:'phrase-1',title:'Повторение фразы',target:3,targetSeconds:null,targetAmplitude:null}}/>
  </View>;
}


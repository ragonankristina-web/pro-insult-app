import { useState } from 'react';
import { Text, TextInput, View } from 'react-native';
import { usePlanFlow, type TrainingTemplate } from '../lib/planFlow';
import { useTheme } from '../theme/ThemeContext';
import { Button, Notice } from './ui';

export type TemplateDraft=Omit<TrainingTemplate,'id'|'name'>;
export function TrainingTemplates({draft,apply,defaultOpen=false}:{draft:TemplateDraft;apply:(t:TrainingTemplate)=>void;defaultOpen?:boolean}){
  const {c}=useTheme();const flow=usePlanFlow();
  const [open,setOpen]=useState(defaultOpen);const [name,setName]=useState('');
  const [selected,setSelected]=useState<string|null>(null);const [error,setError]=useState('');const [note,setNote]=useState('');const [busy,setBusy]=useState(false);
  const save=async()=>{
    setError('');setNote('');
    if(!name.trim()){setError('Введите название шаблона.');return;}
    if(!draft.metrics.length||!draft.exerciseIds.length){setError('Сначала выберите направления и упражнения.');return;}
    if(draft.minutes<1||draft.minutes>1440){setError('Укажите длительность от 1 до 1440 минут.');return;}
    setBusy(true);
    try{await flow.saveTemplate({...draft,title:draft.title||name.trim(),name:name.trim(),id:selected??'t'+Date.now().toString(36)+Math.random().toString(36).slice(2)});setSelected(null);setName('');setNote('Шаблон сохранён. Его можно применить к другому пациенту и дате.');}
    catch{setError('Не удалось сохранить шаблон. Попробуйте ещё раз.');}finally{setBusy(false);}
  };
  return <View style={{gap:10}}>
    <Button title={`Мои шаблоны (${flow.templates.length})`} variant="soft" onPress={()=>setOpen(v=>!v)}/>
    {open&&<View style={{padding:14,borderRadius:18,backgroundColor:c.pink,gap:10}}>
      <Text style={{color:c.ink,fontSize:18,fontWeight:'700'}}>Шаблоны тренировок</Text>
      <Text style={{color:c.inkSoft}}>Сохраняются упражнения, направления, длительность и режим времени. Пациента и дату вы выбираете при назначении.</Text>
      {!flow.templates.length?<Text style={{color:c.inkSoft}}>Шаблонов пока нет. Составьте тренировку ниже и сохраните её здесь.</Text>:null}
      {flow.templates.map(t=><View key={t.id} style={{padding:12,borderRadius:14,backgroundColor:c.surface,gap:7}}>
        <Text style={{color:c.ink,fontWeight:'700'}}>{t.name}</Text>
        <Text style={{color:c.inkSoft}}>{t.exerciseIds.length} упражнений · {t.minutes} мин · {t.allDay?'в течение дня':'по времени'}</Text>
        <Button title={`Применить «${t.name}»`} variant="soft" onPress={()=>{apply(t);setSelected(t.id);setName(t.name);setNote('Шаблон применён. Выберите пациента и дату, затем нажмите «Назначить».');setError('');}}/>
        <Button title={`Удалить «${t.name}»`} variant="text" disabled={busy} onPress={async()=>{setBusy(true);try{await flow.deleteTemplate(t.id);if(selected===t.id){setSelected(null);setName('');}}catch{setError('Не удалось удалить шаблон.');}finally{setBusy(false);}}}/>
      </View>)}
      <TextInput value={name} onChangeText={setName} maxLength={80} placeholder="Название шаблона" accessibilityLabel="Название шаблона" placeholderTextColor={c.inkMute} style={{color:c.ink,borderColor:c.line,borderWidth:1,padding:12,borderRadius:12}}/>
      <Button title={selected?'Обновить шаблон':'Сохранить текущую тренировку как шаблон'} onPress={save} disabled={!flow.ready} loading={busy}/>
      {selected?<Button title="Сохранить как новый шаблон" variant="text" onPress={()=>{setSelected(null);setName(name+' — копия');}}/>:null}
      {error?<Notice tone="error">{error}</Notice>:null}
      {note?<Notice tone="ok">{note}</Notice>:null}
      <Text style={{color:c.inkMute}}>Шаблоны сохраняются на этом устройстве.</Text>
    </View>}
  </View>;
}

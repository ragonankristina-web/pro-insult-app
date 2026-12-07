import { Text,TextInput,View,Pressable } from 'react-native';
import { movementNames,type Prescription } from '../lib/prescription';
import {useTheme} from '../theme/ThemeContext';
export function PrescriptionEditor({value,change,motor}:{value:Prescription;change:(p:Prescription)=>void;motor:boolean}){
 const {c}=useTheme();const fields:[keyof Prescription,string][]=[['reps','Повторов'],['sets','Подходов'],['secondsPerRep','Секунд на повтор'],['restSeconds','Отдых, секунд']];
 const chip=(title:string,on:boolean,press:()=>void)=><Pressable key={title} accessibilityRole="button" accessibilityState={{selected:on}} onPress={press} style={{padding:10,borderRadius:12,backgroundColor:on?c.plum:c.pink2}}><Text style={{color:on?'#fff':c.ink}}>{title}</Text></Pressable>;
 return <View style={{gap:9,padding:12,borderRadius:14,backgroundColor:c.surface}}>
  {motor?<><View style={{flexDirection:'row',flexWrap:'wrap',gap:6}}>{(Object.keys(movementNames) as Prescription['movement'][]).map(m=>chip(movementNames[m],value.movement===m,()=>change({...value,movement:m,amplitude:Math.min(value.amplitude,m==='hand'?100:180)})))}</View>
  <View style={{flexDirection:'row',flexWrap:'wrap',gap:6}}>{chip('Левая сторона',value.side==='left',()=>change({...value,side:'left'}))}{chip('Правая сторона',value.side==='right',()=>change({...value,side:'right'}))}{chip('Обе стороны',value.side==='both',()=>change({...value,side:'both'}))}</View>
  <Text style={{color:c.ink}}>Целевая амплитуда ({value.movement==='hand'?'% раскрытия':'градусы'})</Text><TextInput accessibilityLabel="Целевая амплитуда" keyboardType="numeric" value={String(value.amplitude||'')} onChangeText={v=>change({...value,amplitude:Number(v.replace(',','.'))})} style={{color:c.ink,borderWidth:1,borderColor:c.line,padding:10,borderRadius:10}}/></>:null}
  <Text style={{color:c.ink,fontWeight:'600'}}>Время на одно упражнение</Text>
  <View style={{flexDirection:'row',flexWrap:'wrap',gap:6}}>{chip('С ограничением',value.durationSeconds!==null,()=>change({...value,durationSeconds:value.durationSeconds??60}))}{chip('Без ограничения времени',value.durationSeconds===null,()=>change({...value,durationSeconds:null}))}</View>
  {value.durationSeconds!==null?<View style={{flexDirection:'row',alignItems:'center',gap:8}}><Text style={{flex:1,color:c.ink}}>Время упражнения, секунд</Text><TextInput accessibilityLabel="Время упражнения, секунд" keyboardType="number-pad" value={String(value.durationSeconds)} onChangeText={v=>change({...value,durationSeconds:Number(v)})} style={{width:80,color:c.ink,borderWidth:1,borderColor:c.line,padding:9,borderRadius:10}}/></View>:null}
  {fields.map(([key,label])=><View key={key} style={{flexDirection:'row',alignItems:'center',gap:8}}><Text style={{flex:1,color:c.ink}}>{label}</Text><TextInput accessibilityLabel={label} keyboardType="number-pad" value={String(value[key]??'')} onChangeText={v=>change({...value,[key]:Number(v)})} style={{width:80,color:c.ink,borderWidth:1,borderColor:c.line,padding:9,borderRadius:10}}/></View>)}
 </View>;
}

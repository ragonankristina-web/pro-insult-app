import { useState } from 'react';
import { Pressable, Text, View, type GestureResponderEvent } from 'react-native';
import Svg, { Circle, Line, Text as SvgText } from 'react-native-svg';
import { today } from '../lib/dates';
import { useTheme } from '../theme/ThemeContext';

export const timeLabel = (value:number) => [Math.floor(value/60),value%60].map(n=>String(n).padStart(2,'0')).join(':');

function Choice({label,action,selected=false,disabled=false}:{label:string;action:()=>void;selected?:boolean;disabled?:boolean}) {
  const {c}=useTheme();
  return <Pressable accessibilityRole="button" accessibilityState={{selected,disabled}} disabled={disabled} onPress={action}
    style={{minWidth:40,minHeight:42,paddingHorizontal:8,alignItems:'center',justifyContent:'center',borderRadius:12,
      opacity:disabled?0.38:1,backgroundColor:selected?c.magenta:c.pink2}}>
    <Text style={{color:selected?c.onGrad:c.ink,fontWeight:'600'}}>{label}</Text>
  </Pressable>;
}

export function DateGrid({date,choose}:{date:Date;choose:(date:Date)=>void}) {
  const {c}=useTheme();
  const [month,setMonth]=useState(()=>new Date(date.getFullYear(),date.getMonth(),1));
  const first=today();
  const offset=(month.getDay()+6)%7;
  const change=(n:number)=>setMonth(new Date(month.getFullYear(),month.getMonth()+n,1));
  const count=new Date(month.getFullYear(),month.getMonth()+1,0).getDate();
  return <View style={{width:'100%',gap:8}}>
    <View style={{flexDirection:'row',alignItems:'center',justifyContent:'space-between'}}>
      <Choice label="‹" action={()=>change(-1)} disabled={month<=new Date(first.getFullYear(),first.getMonth(),1)}/>
      <Text style={{color:c.ink,fontWeight:'700'}}>{month.toLocaleDateString('ru-RU',{month:'long',year:'numeric'})}</Text>
      <Choice label="›" action={()=>change(1)}/>
    </View>
    <View style={{flexDirection:'row',flexWrap:'wrap'}}>
      {['Пн','Вт','Ср','Чт','Пт','Сб','Вс'].map(d=><Text key={d} style={{width:'14.28%',textAlign:'center',color:c.inkSoft}}>{d}</Text>)}
      {Array.from({length:offset+count},(_,i)=>{
        const n=i-offset+1, d=new Date(month.getFullYear(),month.getMonth(),n);
        return <View key={i} style={{width:'14.28%',padding:1}}>{n>0 && <Choice label={String(n)} selected={d.getTime()===date.getTime()} disabled={d<first} action={()=>choose(d)}/>}</View>;
      })}
    </View>
  </View>;
}

export function ClockFace({value,change,done}:{value:number;change:(v:number)=>void;done:()=>void}) {
  const {c}=useTheme();
  const [unit,setUnit]=useState<'hours'|'minutes'>('hours');
  const hours=Math.floor(value/60), minutes=value%60;
  const point=(turn:number,r:number)=>({x:108+r*Math.sin(turn*2*Math.PI),y:108-r*Math.cos(turn*2*Math.PI)});
  const hourHand=point((hours%12+minutes/60)/12,52), minuteHand=point(minutes/60,76);
  const drag=(ev:GestureResponderEvent)=>{
    const {locationX:x,locationY:y}=ev.nativeEvent;
    if(Math.hypot(x-108,y-108)<12)return;
    const fraction=(Math.atan2(x-108,108-y)/(2*Math.PI)+1)%1;
    change(unit==='hours'?((Math.round(fraction*12)%12)+(hours>=12?12:0))*60+minutes:hours*60+Math.round(fraction*60)%60);
  };
  const step=(n:number)=>change((value+(unit==='hours'?60:1)*n+1440)%1440);
  return <View style={{width:'100%',alignItems:'center',gap:9}}>
    <Text accessibilityLiveRegion="polite" style={{color:c.ink,fontSize:26,fontWeight:'700'}}>{timeLabel(value)}</Text>
    <View style={{flexDirection:'row',gap:8}}>
      <Choice label="Часы" selected={unit==='hours'} action={()=>setUnit('hours')}/>
      <Choice label="Минуты" selected={unit==='minutes'} action={()=>setUnit('minutes')}/>
    </View>
    <View style={{width:216,height:216}}>
      <Svg width={216} height={216} pointerEvents="none">
        <Circle cx={108} cy={108} r={106} fill={c.pink2}/>
        {Array.from({length:12},(_,i)=>{const p=point(i/12,90);return <SvgText key={i} x={p.x} y={p.y+5} textAnchor="middle" fill={c.ink} fontSize={15}>
          {unit==='hours'?(i===0?(hours>=12?12:0):i+(hours>=12?12:0)):String(i*5).padStart(2,'0')}</SvgText>;})}
        <Line x1={108} y1={108} x2={hourHand.x} y2={hourHand.y} stroke={unit==='hours'?c.magenta:c.inkMute} strokeWidth={6} strokeLinecap="round"/>
        <Line x1={108} y1={108} x2={minuteHand.x} y2={minuteHand.y} stroke={unit==='minutes'?c.magenta:c.inkMute} strokeWidth={3} strokeLinecap="round"/>
        <Circle cx={108} cy={108} r={6} fill={c.magenta}/>
      </Svg>
      <View testID="clock-drag" style={{position:'absolute',inset:0,touchAction:'none'}} onStartShouldSetResponder={()=>true}
        onResponderGrant={drag} onResponderMove={drag} onResponderTerminationRequest={()=>false}/>
    </View>
    <View style={{flexDirection:'row',gap:6}}>
      <Choice label="00–11" selected={hours<12} action={()=>change(value%720)}/>
      <Choice label="12–23" selected={hours>=12} action={()=>change(value%720+720)}/>
      <Choice label="−1" action={()=>step(-1)}/><Choice label="+1" action={()=>step(1)}/>
    </View>
    <Choice label="Готово" action={done}/>
  </View>;
}

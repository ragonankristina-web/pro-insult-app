import { useEffect, useState } from 'react';
import { AccessibilityInfo, Animated, Easing, StyleSheet, View } from 'react-native';
import Svg, { Defs, LinearGradient, Path, Rect, Stop } from 'react-native-svg';

import { useTheme } from '../theme/ThemeContext';

const ink='#4E1764';
export function WelcomeLogo() {
  const {c}=useTheme();
  const [motion]=useState(()=>new Animated.Value(0));
  useEffect(()=>{
    let live=true;
    let loop:ReturnType<typeof Animated.loop>|undefined;
    const adjust=(reduced:boolean)=>{
      if(!live)return;
      loop?.stop();motion.setValue(0);
      if(reduced)return;
      const step=(toValue:number,duration:number)=>Animated.timing(motion,{toValue,duration,easing:Easing.inOut(Easing.sin),useNativeDriver:true});
      loop=Animated.loop(Animated.sequence([step(1,750),Animated.delay(230),step(0,820),Animated.delay(850)]));loop.start();
    };
    let changed=false;
    const subscription=AccessibilityInfo.addEventListener('reduceMotionChanged',v=>{changed=true;adjust(v);});
    AccessibilityInfo.isReduceMotionEnabled().then(v=>{if(!changed)adjust(v);}).catch(()=>{});
    return ()=>{live=false;loop?.stop();subscription.remove();};
  },[motion]);
  const layer=(rise:number)=>[StyleSheet.absoluteFill,{transform:[{translateY:motion.interpolate({inputRange:[0,1],outputRange:[0,-rise]})}]}];
  return <View accessible accessibilityRole="image" accessibilityLabel="PRO Инсульт — мозг в очках с гантелью" style={{width:112,height:112,borderRadius:25,overflow:'hidden'}}>
    <Svg width={112} height={112} viewBox="0 0 256 256">
      <Defs><LinearGradient id="logoBg" x1="0" y1="0" x2="100%" y2="100%"><Stop stopColor={c.g1}/><Stop offset="1" stopColor={c.g2}/></LinearGradient></Defs>
      <Rect width={256} height={256} rx={44} fill="url(#logoBg)"/>
      <Path d="M128 56 C122 25 83 31 78 61 C62 64 51 78 53 93 C32 102 34 128 42 138 C41 166 64 180 84 173 C100 178 118 168 126 155 Q129 151 132 157 C146 177 169 174 179 174 C199 174 211 160 211 140 C223 124 219 102 202 94 C204 76 189 62 176 61 C172 31 134 29 128 56Z" fill="#FFFBFF" stroke={ink} strokeWidth={4} strokeLinejoin="round"/>
      <Path d="M62 97H119Q116 128 91 126Q68 125 62 97ZM137 97H194Q188 127 162 126Q141 125 137 97Z" fill="#AD85C1" stroke={ink} strokeWidth={7} strokeLinejoin="round"/>
      <Path d="M119 100Q128 94 138 100" fill="none" stroke={ink} strokeWidth={7}/><Path d="M72 102q1 5 5 8m108-8q-1 4-5 7" fill="none" stroke="white" strokeWidth={4} strokeLinecap="round"/>
    </Svg>
    <Animated.View pointerEvents="none" style={layer(2.5)}><Svg width={112} height={112} viewBox="0 0 256 256"><Path d="M144 85Q163 69 176 77" stroke={ink} strokeWidth={5} strokeLinecap="round" fill="none"/></Svg></Animated.View>
    <Animated.View pointerEvents="none" style={layer(5)}><Svg width={112} height={112} viewBox="0 0 256 256">
      <Rect x={47} y={199} width={162} height={10} rx={5} fill={ink}/>
      <Rect x={66} y={187} width={12} height={34} rx={4} fill="#602F79"/>
      <Rect x={81} y={177} width={20} height={52} rx={6} fill="#704388"/>
      <Rect x={155} y={177} width={20} height={52} rx={6} fill="#704388"/>
      <Rect x={178} y={187} width={12} height={34} rx={4} fill="#602F79"/>
    </Svg></Animated.View>
  </View>;
}


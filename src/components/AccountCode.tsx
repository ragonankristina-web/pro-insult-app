import * as Clipboard from 'expo-clipboard';
import Svg,{Rect} from 'react-native-svg';
import {qrMatrix} from '../lib/linkQr';
import { useState } from 'react';
import { Text, View } from 'react-native';
import { useAuth } from '../lib/Auth';
import { useTheme } from '../theme/ThemeContext';
import { Button } from './ui';

export function AccountCode() {
  const { profile } = useAuth();
  const { c } = useTheme();
  const [showQr,setShowQr]=useState(false);
  const [copied, setCopied] = useState(false);
  if (!profile) return null;
  return <View style={{ backgroundColor: c.pink, borderRadius: 18, padding: 18, gap: 10 }}>
    <Text style={{ color: c.ink, fontSize: 17, fontWeight: '700' }}>{profile.role === 'doctor' ? 'Ваш код врача' : profile.role === 'patient' ? 'Ваш код пациента' : 'Ваш код ухаживающего'}</Text>
    <Text selectable style={{ color: c.magenta, fontSize: 26, fontWeight: '700' }}>{profile.personal_number}</Text>
    <Text style={{ color: c.inkSoft }}>{profile.role === 'doctor' ? 'Передайте код пациенту. Он введёт его или отсканирует QR через «+» во вкладке «Чаты», а вы подтвердите запрос в чате.' : profile.role === 'patient' ? 'Передайте код врачу или добавьте его через «+» во вкладке «Чаты». После подтверждения в чате аккаунты будут связаны.' : 'Передайте код пациенту или добавьте его через «+» во вкладке «Чаты». Получатель подтвердит связь в чате.'}</Text>
    <Button title={showQr?'Скрыть QR-код':'Показать мой QR-код'} variant="soft" onPress={()=>setShowQr(v=>!v)}/>
    {showQr?(()=>{const matrix=qrMatrix(profile.personal_number),n=matrix.length;return <View style={{alignItems:'center',padding:12}}><Svg accessibilityLabel="QR-код для запроса связи" width={210} height={210} viewBox={`-4 -4 ${n+8} ${n+8}`}><Rect x={-4} y={-4} width={n+8} height={n+8} fill="#fff"/>{matrix.flatMap((row,r)=>row.map((dark,col)=>dark?<Rect key={r+'-'+col} x={col} y={r} width={1} height={1} fill="#111"/>:null))}</Svg><Text style={{color:c.inkSoft,textAlign:'center'}}>QR-код отправляет запрос. Связь появится только после подтверждения в чате.</Text></View>;})():null}
    <Button title={copied ? 'Код скопирован' : 'Скопировать код'} variant="soft" onPress={async () => {
      try { await Clipboard.setStringAsync(profile.personal_number); setCopied(true); } catch { setCopied(false); }
    }} />
  </View>;
}

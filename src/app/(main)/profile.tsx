import { router, useLocalSearchParams } from 'expo-router';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import {useAccountSync} from '../../lib/accountSync';
import { AccountCode } from '../../components/AccountCode';
import { ThemeToggle } from '../../components/AuthScreen';
import { DevLogin } from '../../components/DevLogin';
import { Icon } from '../../components/Icon';
import { ProfileAvatar, ProfilePhotoEditor } from '../../components/ProfilePhoto';
import { Button, Notice } from '../../components/ui';
import { useAuth } from '../../lib/Auth';

import { roleInfo } from '../../lib/supabase';
import { useTheme } from '../../theme/ThemeContext';
import { fonts, radius } from '../../theme/tokens';

function phoneText(phone: string | undefined) {
  const d = phone ?? '';
  return d.length === 11 ? `+${d[0]} ${d.slice(1, 4)} ${d.slice(4, 7)}-${d.slice(7, 9)}-${d.slice(9)}` : d;
}

// Профиль: личный номер, связи с врачом / пациентом / ухаживающим, выход. Открывается по аватару.
export default function Profile() {
  const { c } = useTheme();
  const cloud=useAccountSync();
  const insets = useSafeAreaInsets();
  const { profile, preview, session, signOut } = useAuth();
  const { welcome } = useLocalSearchParams<{ welcome?: string }>();
  if (!profile) {
    return (
      <View style={[styles.center, { backgroundColor: c.bg }]}>
        <ActivityIndicator color={c.magenta} size="large" />
      </View>
    );
  }
  const info = roleInfo[profile.role];

  return (
    <ScrollView
      style={{ backgroundColor: c.bg }}
      contentContainerStyle={[styles.root, { paddingTop: insets.top + 10, paddingBottom: insets.bottom + 140 }]}
      keyboardShouldPersistTaps="handled"
    >
      <View style={styles.inner}>
        <View style={styles.topline}>
          <Pressable
            onPress={() => (router.canGoBack() ? router.back() : router.replace('/home'))}
            accessibilityRole="button"
            accessibilityLabel="Назад"
            hitSlop={8}
            style={[styles.back, { backgroundColor: c.pink2 }]}
          >
            <Icon name="back" color={c.pinkInk} size={22} />
          </Pressable>
          <ProfileAvatar />
          <View style={{ flex: 1, minWidth: 0 }}>
            <Text style={[styles.name, { color: c.ink }]} numberOfLines={1}>{profile.full_name || 'Без имени'}</Text>
            <Text style={[styles.sub, { color: c.inkMute }]} numberOfLines={1}>{`${info.title} · ${(preview?'режим разработчика':phoneText(session?.user.phone))}`}</Text>
          </View>
          <ThemeToggle />
        </View>

        {welcome ? <Notice tone="ok">Аккаунт создан. Добро пожаловать! Ниже — ваш личный номер.</Notice> : null}

        <ProfilePhotoEditor />
        <Notice tone="info">{cloud.status}</Notice>
        <Button title="Синхронизировать данные" variant="soft" onPress={()=>{void cloud.sync();}}/>
        <AccountCode />
        <Button title="Запросы и связи — в чатах" variant="soft" onPress={()=>router.push({pathname:'/chat',params:{requests:'1'}})}/>

        {preview ? <DevLogin current={profile.role} /> : null}

        <Pressable
          onPress={async () => {
            await signOut();
            router.replace('/welcome');
          }}
          accessibilityRole="button"
          style={[styles.logout, { borderColor: c.line }]}
        >
          <Icon name="logout" color={c.inkSoft} size={20} />
          <Text style={[styles.logoutText, { color: c.inkSoft }]}>Выйти из аккаунта</Text>
        </Pressable>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  center: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  root: { flexGrow: 1, paddingHorizontal: 18 },
  inner: { width: '100%', maxWidth: 460, alignSelf: 'center', gap: 16 },
  topline: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  back: { width: 44, height: 44, borderRadius: 15, alignItems: 'center', justifyContent: 'center' },
  avatar: { width: 50, height: 50, borderRadius: 17, alignItems: 'center', justifyContent: 'center' },
  avatarText: { fontFamily: fonts.head700, fontSize: 16 },
  name: { fontFamily: fonts.head700, fontSize: 18 },
  sub: { fontFamily: fonts.body500, fontSize: 13, marginTop: 2 },
  numberCard: { borderRadius: radius.l, padding: 22, gap: 8, shadowOffset: { width: 0, height: 16 }, shadowOpacity: 1,
    shadowRadius: 30, elevation: 6 },
  numLabel: { fontFamily: fonts.body700, fontSize: 12, letterSpacing: 1.6, opacity: 0.85 },
  number: { fontFamily: fonts.head700, fontSize: 40, letterSpacing: 0.5 },
  numAbout: { fontFamily: fonts.body500, fontSize: 14, lineHeight: 20, opacity: 0.92 },
  copyBtn: { flexDirection: 'row', alignItems: 'center', gap: 8, alignSelf: 'flex-start', backgroundColor: '#FFFFFF',
    borderRadius: radius.pill, paddingHorizontal: 18, minHeight: 46, marginTop: 6 },
  copyText: { fontFamily: fonts.head700, fontSize: 15, color: '#4E1764' },
  card: { borderRadius: radius.m, padding: 16, gap: 14 },
  cardTitle: { fontFamily: fonts.head700, fontSize: 18 },
  section: { fontFamily: fonts.head700, fontSize: 17, marginTop: 4 },
  empty: { fontFamily: fonts.body500, fontSize: 14 },
  row: { borderWidth: 1, borderRadius: radius.m, padding: 14, gap: 10 },
  rowHead: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  rowAva: { width: 44, height: 44, borderRadius: 15, alignItems: 'center', justifyContent: 'center' },
  rowAvaText: { fontFamily: fonts.head700, fontSize: 14 },
  rowName: { fontFamily: fonts.body700, fontSize: 16 },
  rowMeta: { fontFamily: fonts.body500, fontSize: 13, marginTop: 2 },
  rowBtns: { flexDirection: 'row', gap: 10 },
  logout: { flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 8, minHeight: 52, borderWidth: 1.5,
    borderRadius: radius.pill, marginTop: 8 },
  logoutText: { fontFamily: fonts.body700, fontSize: 15 },
});

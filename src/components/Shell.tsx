import { router, usePathname } from 'expo-router';
import { createContext, useCallback, useContext, useRef, useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View, type StyleProp, type ViewStyle } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { useAuth } from '../lib/Auth';
import { useChatNotifications } from '../lib/notifications';
import { useStageActive } from '../lib/brainyMood';
import { useTheme } from '../theme/ThemeContext';
import { fonts, radius } from '../theme/tokens';
import { ThemeToggle } from './AuthScreen';
import { Icon, type IconName } from './Icon';
import { Grad, Notice } from './ui';
import { ProfileAvatar } from './ProfilePhoto';

// Каркас разделов из макета: нижнее меню на 4 вкладки, верхняя строка с профилем,
// короткие подсказки о том, что появится позже. Ассистент «Брэйни» — поверх всех экранов (Brainy.tsx).

export function initials(name: string) {
  return (name.trim().split(/\s+/).slice(0, 2).map((p) => p[0]).join('') || '?').toUpperCase();
}

// ── подсказка «скоро» ─────────────────────────────────────
const SoonContext = createContext<(text: string) => void>(() => {});
export const useSoon = () => useContext(SoonContext);

export function SoonProvider({ children }: { children: ReactNode }) {
  const [text, setText] = useState<string | null>(null);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const show = useCallback((t: string) => {
    setText(t);
    clearTimeout(timer.current);
    timer.current = setTimeout(() => setText(null), 2600);
  }, []);
  return (
    <SoonContext.Provider value={show}>
      {children}
      {text ? (
        <View pointerEvents="none" style={styles.toast}>
          <View style={styles.toastInner}>
            <Notice tone="info">{text}</Notice>
          </View>
        </View>
      ) : null}
    </SoonContext.Provider>
  );
}

// ── нижнее меню ───────────────────────────────────────────
type Tab = { id: string; label: string; icon: IconName; main?: boolean };

const tabs: Tab[] = [
  { id:'stats', label:'Показатели', icon:'stats' },
  { id:'lessons', label:'Занятия', icon:'list' },
  { id:'home', label:'Главная', icon:'home', main:true },
  { id:'chat', label:'Чат', icon:'chat' },
  { id:'shop', label:'Покупки', icon:'bag' },
];
const doctorTabs:Tab[]=[
  {id:'lessons',label:'Занятия',icon:'list'},
  {id:'chat',label:'Чаты',icon:'chat'},
  {id:'home',label:'Врач',icon:'doctor',main:true},
  {id:'stats',label:'Статистика',icon:'stats'},
  {id:'shop',label:'Покупки',icon:'bag'},
];

export function TabBar() {
  const { c } = useTheme();
  const insets = useSafeAreaInsets();
  const path = usePathname();
  const { profile } = useAuth();
  const list = profile?.role === 'doctor' ? doctorTabs : tabs;
  const notices=useChatNotifications();
  return (
    <View style={[styles.nav, { backgroundColor: c.surface, borderTopColor: c.line, paddingBottom: insets.bottom + 10 }]}>
      <View style={styles.navInner} accessibilityRole="tablist">
        {list.map((t) => {
          const on = path === `/${t.id}`;
          if (t.main) return <MainTab key={t.id} tab={t} on={on} />;
          const body = (
            <>

              <Icon name={t.icon} color={on ? c.onGrad : c.inkMute} size={22} />
              <Text style={[styles.navText, { color: on ? c.onGrad : c.inkMute }]}>{t.label}</Text>
            </>
          );
          return (
            <Pressable
              key={t.id}
              onPress={() => !on && router.push(`/${t.id}` as never)}
              accessibilityRole="tab"
              accessibilityState={{ selected: on }}
              accessibilityLabel={t.label.replace('\n', ' ')}
              style={styles.navItem}
            >
              {on ? <Grad style={styles.navCell}>{body}</Grad> : <View style={[styles.navCell,t.id==='home' && {borderColor:'#98949A',borderWidth:1}]}>{body}</View>}
              {t.id==='chat'&&notices.total>0?<View accessibilityLabel={`Новых запросов и сообщений: ${notices.total}`} style={{position:'absolute',top:-11,right:2,minWidth:22,height:22,paddingHorizontal:5,borderRadius:11,backgroundColor:'#8050AD',alignItems:'center',justifyContent:'center',zIndex:5,borderWidth:2,borderColor:c.surface}}><Text style={{color:'#fff',fontSize:11,fontWeight:'700'}}>{notices.total>99?'99+':notices.total}</Text></View>:null}
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

function MainTab({ tab, on }: { tab: Tab; on: boolean }) {
  const { c } = useTheme();
  return (
    <Pressable
      onPress={() => !on && router.push(`/${tab.id}` as never)}
      accessibilityRole="tab"
      accessibilityState={{ selected: on }}
      accessibilityLabel={tab.label}
      style={styles.navItem}
    >
      <View style={styles.mainCell}>
        <Grad style={[styles.mainDot, { borderColor: on ? c.surface : '#98949A', borderWidth:on?4:1, shadowColor: c.shadow }, !on && { opacity: 0.85 }]}>
          <Icon name={tab.icon} color={c.onGrad} size={28} />
        </Grad>
        <Text style={[styles.navText, { color: on ? c.magenta : c.inkMute }]}>{tab.label}</Text>
      </View>
    </Pressable>
  );
}

// ── экран вкладки ─────────────────────────────────────────
export function TabScreen({
  children,
  header,
  overlay,
  contentStyle,
}: {
  children: ReactNode;
  header?: ReactNode; // закреплено над прокруткой (верхняя строка, переключатель)
  overlay?: ReactNode; // поверх прокрутки
  contentStyle?: StyleProp<ViewStyle>;
}) {
  const { c } = useTheme();
  const insets = useSafeAreaInsets();
  // Брэйни стоит посередине экрана — место внизу под Брэйни в углу не нужно.
  const stage = useStageActive();
  return (
    <View style={{ flex: 1, backgroundColor: c.bg, paddingTop: insets.top + 8 }}>
      {header ? <View style={styles.wrap}>{header}</View> : null}
      <View style={{ flex: 1 }}>
        <ScrollView contentContainerStyle={styles.scroll} keyboardShouldPersistTaps="handled">
          <View style={[styles.wrap, styles.content, stage && { paddingBottom: 20 }, contentStyle]}>{children}</View>
        </ScrollView>
        {overlay ? (
          <View pointerEvents="box-none" style={StyleSheet.absoluteFill}>
            <View pointerEvents="box-none" style={[styles.wrap, { flex: 1 }]}>{overlay}</View>
          </View>
        ) : null}
      </View>
    </View>
  );
}

// ── верхняя строка с профилем ─────────────────────────────
export function Topline({ name, sub }: { name: string; sub: string }) {
  const { c } = useTheme();
  return (
    <View style={styles.topline}>
      <Pressable
        onPress={() => router.push('/profile')}
        accessibilityRole="button"
        accessibilityLabel="Профиль и личный номер"
        style={[styles.profile, { backgroundColor: c.blueSoft, shadowColor: c.blue }]}
      >
        <ProfileAvatar size={48}/>
      </Pressable>
      <View style={{ flex: 1, minWidth: 0 }}>
        <Text style={[styles.who, { color: c.ink }]} numberOfLines={1}>{name}</Text>
        <Text style={[styles.whoSub, { color: c.inkMute }]} numberOfLines={1}>{sub}</Text>
      </View>
      <Pressable accessibilityRole="button" accessibilityLabel="Сменить аккаунт" onPress={()=>router.push('/welcome')}
        style={{minHeight:44,justifyContent:'center',paddingHorizontal:10,borderRadius:14,backgroundColor:c.pink2}}>
        <Text style={{fontFamily:fonts.body700,color:c.pinkInk,fontSize:13}}>Сменить аккаунт</Text>
      </Pressable>
      <ThemeToggle />
    </View>
  );
}

// ── заголовок вкладки без профиля: название и переключатель темы ──
export function PageHeader({ title }: { title: string }) {
  const { c } = useTheme();
  return (
    <View style={styles.pageHead}>
      <Text style={[styles.pageTitle, { color: c.ink }]} accessibilityRole="header" numberOfLines={1}>{title}</Text>
      <ThemeToggle />
    </View>
  );
}

// ── заголовок экрана без нижнего меню: «назад», название, тема ──
export function BackHeader({ title }: { title: string }) {
  const { c } = useTheme();
  return (
    <View style={styles.pageHead}>
      <Pressable
        onPress={() => (router.canGoBack() ? router.back() : router.replace('/home'))}
        accessibilityRole="button"
        accessibilityLabel="Назад"
        hitSlop={8}
        style={[styles.backBtn, { backgroundColor: c.pink2 }]}
      >
        <Icon name="back" color={c.pinkInk} size={22} />
      </Pressable>
      <Text style={[styles.pageTitle, { color: c.ink }]} accessibilityRole="header" numberOfLines={1}>{title}</Text>
      <ThemeToggle />
    </View>
  );
}

// ── общий заголовок раздела ───────────────────────────────
export function Sect({ children }: { children: ReactNode }) {
  const { c } = useTheme();
  return <Text style={[styles.sect, { color: c.ink }]} accessibilityRole="header">{children}</Text>;
}

const styles = StyleSheet.create({
  wrap: { width: '100%', maxWidth: 520, alignSelf: 'center', paddingHorizontal: 18 },
  scroll: { flexGrow: 1 },
  content: { flexGrow: 1, gap: 14, paddingTop: 6, paddingBottom: 136 }, // снизу место под Брэйни
  toast: { position: 'absolute', left: 0, right: 0, bottom: 104, alignItems: 'center', paddingHorizontal: 18 },
  toastInner: { width: '100%', maxWidth: 460 },
  nav: { borderTopWidth: 1, paddingTop: 9, paddingHorizontal: 12 },
  navInner: { flexDirection: 'row', gap: 4, width: '100%', maxWidth: 520, alignSelf: 'center' },
  navItem: { flex: 1 },
  navCell: { minHeight: 58, borderRadius: radius.s, alignItems: 'center', justifyContent: 'center', gap: 3,
    paddingVertical: 6, paddingHorizontal: 2 },
  navText: { fontFamily: fonts.body700, fontSize: 10.5, textAlign: 'center', lineHeight: 14 },
  mainCell: { alignItems: 'center', gap: 3, marginTop: -26 },
  mainDot: { width: 66, height: 66, borderRadius: 33, alignItems: 'center', justifyContent: 'center', borderWidth: 4,
    shadowOffset: { width: 0, height: 8 }, shadowOpacity: 1, shadowRadius: 16, elevation: 6 },
  topline: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingTop: 4, paddingBottom: 8 },
  profile: { width: 50, height: 50, borderRadius: 17, alignItems: 'center', justifyContent: 'center',
    shadowOffset: { width: 0, height: 8 }, shadowOpacity: 0.45, shadowRadius: 12, elevation: 3 },
  profileText: { fontFamily: fonts.head700, fontSize: 16 },
  who: { fontFamily: fonts.head700, fontSize: 17 },
  whoSub: { fontFamily: fonts.body500, fontSize: 13, marginTop: 2 },
  pageHead: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingTop: 4, paddingBottom: 8, minHeight: 58 },
  pageTitle: { flex: 1, fontFamily: fonts.head700, fontSize: 21 },
  backBtn: { width: 44, height: 44, borderRadius: 15, alignItems: 'center', justifyContent: 'center' },
  sect: { fontFamily: fonts.head700, fontSize: 17, marginTop: 6 },
});

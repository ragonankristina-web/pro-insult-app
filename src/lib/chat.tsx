import AsyncStorage from '@react-native-async-storage/async-storage';
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';

import { useAuth } from './Auth';
import { packetPrefix } from './invitations';
import { type Message } from './demo';
import { usePeople } from './people';
import { backendConfigured, supabase } from './supabase';

// Переписка — общая для экранов чата и ассистента Брэйни (он отправляет надиктованное).
// Чат с подтверждённой связью — настоящий: сообщения в таблице messages (supabase/chat.sql), новые приходят
// сразу через Realtime. Переписка = id профиля собеседника. Пока связи нет — пример из демо-данных
// (DOCTOR_THREAD у пациента, d0…d5 у врача), он живёт только в памяти.

export const DOCTOR_THREAD = 'doctor';

type Row = {
  id: number;
  sender_id: string;
  recipient_id: string;
  body: string;
  voice: boolean;
  created_at: string;
  read_at: string | null;
  kind?: 'text' | 'video'; // столбцы видеокружков — после supabase/video-notes.sql
  media_path?: string | null;
  seconds?: number | null;
  edited_at?: string | null; // исправление и удаление — после supabase/chat-edit.sql
  deleted_at?: string | null;
};

type Chat = {
  doctorThread: string; // у пациента — переписка с лечащим врачом (или пример, если врач не привязан)
  isReal: (thread: string) => boolean;
  ready: boolean; // переписка из базы загружена
  error: string | null;
  messages: (thread: string) => Message[];
  add: (thread: string, m: Message) => Promise<string | null>; // текст ошибки или null
  broadcast: (threads:string[],body:string)=>Promise<string|null>;
  sendVideo: (thread: string, blob: Blob, mime: string, seconds: number) => Promise<string | null>;
  edit: (thread: string, id: Message['id'], text: string) => Promise<string | null>; // своё текстовое
  remove: (thread: string, id: Message['id']) => Promise<string | null>; // своё — удаляется у обоих
  unread: (thread: string) => number; // сколько сообщений собеседника ещё не открыто
  markRead: (thread: string) => void;
};

const ChatContext = createContext<Chat>({
  doctorThread: DOCTOR_THREAD, isReal: () => false, ready: true, error: null,
  messages: () => [], broadcast:async()=>'Чат недоступен.', add: async () => null, sendVideo: async () => null, edit: async () => null,
  remove: async () => null, unread: () => 0, markRead: () => {},
});
export const useChat = () => useContext(ChatContext);

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

// Добавить или обновить строки (по id) и держать их по времени.
const mergeRows = (list: Row[], add: Row[]) => {
  const byId = new Map(list.map((r) => [r.id, r]));
  add.forEach((r) => byId.set(r.id, r));
  return [...byId.values()].sort((a, b) => a.id - b.id);
};

function cleanError(m: string) {
  if (/failed to fetch|network/i.test(m)) return 'Нет связи с сервером. Проверьте интернет.';
  if (/row-level security|violates/i.test(m)) return 'Писать можно только тому, с кем связь подтверждена.';
  if (/messages.*does not exist|relation .*messages/i.test(m)) return 'Чат ещё не включён в базе: выполните supabase/chat.sql.';
  if (/bucket not found|column .*(kind|media_path|seconds)|messages_kind/i.test(m))
    return 'Видеокружки ещё не включены в базе: выполните supabase/video-notes.sql.';
  if (/exceeded|too large|payload/i.test(m)) return 'Видео слишком большое — запишите покороче.';
  if (/(edit|delete)_message|edited_at|deleted_at/i.test(m))
    return 'Исправление и удаление ещё не включены в базе: выполните supabase/chat-edit.sql.';
  return m.replace(/^ERROR:\s*/i, '');
}

export function ChatProvider({children}:{children:ReactNode}){
  const {preview,profile}=useAuth();
  if(preview && profile)return <PreviewChat me={profile.id}>{children}</PreviewChat>;
  return <AccountChat>{children}</AccountChat>;
}

function PreviewChat({me,children}:{me:string;children:ReactNode}){
  const other=me==='preview-doctor'?'preview-patient':'preview-doctor';
  const prefix='pro-insult:dev-message:';
  const isReal=(id:string)=>id===other || (me==='preview-doctor' && id==='preview-patient-2');
  type Item=Message & {sender:string;recipient?:string;id:string};
  const between=useCallback((r:Item,t:string)=>{
    const recipient=r.recipient??(r.sender==='preview-doctor'?'preview-patient':'preview-doctor');
    return (r.sender===me && recipient===t) || (r.sender===t && recipient===me);
  },[me]);
  const [items,setItems]=useState<Item[]>([]);
  const [ready,setReady]=useState(false);
  const [readAt,setReadAt]=useState<Record<string,number>>({});
  const readKey='pro-insult:chat-read:'+me;
  useEffect(()=>{let alive=true;AsyncStorage.getItem(readKey).then(raw=>{if(alive&&raw)setReadAt(JSON.parse(raw));}).catch(()=>{});return()=>{alive=false;};},[readKey]);
  const markRead=useCallback((thread:string)=>{
    const newest=items.filter(r=>between(r,thread)&&r.sender!==me).reduce((max,r)=>Math.max(max,r.at??0),0);
    if(!newest||newest<=(readAt[thread]??0))return;
    const next={...readAt,[thread]:newest};setReadAt(next);void AsyncStorage.setItem(readKey,JSON.stringify(next)).catch(()=>{});
  },[items,me,readAt,readKey,between]);
  const [error,setError]=useState<string|null>(null);
  const load=useCallback(async()=>{
    const keys=(await AsyncStorage.getAllKeys()).filter(k=>k.startsWith(prefix));
    const pairs=await AsyncStorage.multiGet(keys);
    const rows:Item[]=pairs.flatMap(([,str])=>{try{return str?[JSON.parse(str) as Item]:[];}catch{return [];}});
    setItems(rows.sort((a,b)=>(a.at??0)-(b.at??0)));setReady(true);
  },[]);
  useEffect(()=>{
    void Promise.resolve().then(load).catch(()=>setError('Не удалось открыть тестовую переписку.'));
    const changed=(e:StorageEvent)=>{if(e.key?.includes(prefix))void load().catch(()=>{});};
    if(typeof window!=='undefined')window.addEventListener('storage',changed);
    return ()=>{if(typeof window!=='undefined')window.removeEventListener('storage',changed);};
  },[load]);
  const persist=async(row:Item,remove=false)=>{
    try{
      if(remove)await AsyncStorage.removeItem(prefix+row.id);else await AsyncStorage.setItem(prefix+row.id,JSON.stringify(row));
      await load();return null;
    }catch{return 'Не удалось сохранить изменение на устройстве.';}
  };
  const own=(id:Message['id'])=>items.find(r=>r.id===id && r.sender===me);
  return <ChatContext.Provider value={{
    doctorThread:'preview-doctor',ready,error,isReal,
    messages:t=>isReal(t)?items.filter(r=>between(r,t)).map(r=>({...r,mine:r.sender===me})):[],
    add:async(t,m)=>isReal(t)?persist({...m,recipient:t,sender:me,id:Date.now()+'-'+Math.random().toString(36).slice(2),at:Date.now()}):'Выберите тестовый чат.',
    broadcast:async(threads,body)=>{
      if(!threads.length || threads.some(t=>!isReal(t)))return 'Выберите тестовых пациентов.';
      try {
        const at=Date.now();
        const pairs:[string,string][]=threads.map(recipient=>{
          const id=at+'-'+Math.random().toString(36).slice(2);
          return [prefix+id,JSON.stringify({id,at,recipient,sender:me,mine:true,text:body})];
        });
        await AsyncStorage.multiSet(pairs);await load();return null;
      }catch{return 'Не удалось сохранить приглашение.';}
    },
    edit:async(t,id,text)=>{const r=own(id);return isReal(t)&&r&&between(r,t)?persist({...r,text,edited:true}):'Выберите своё сообщение.';},
    remove:async(t,id)=>{const r=own(id);return isReal(t)&&r&&between(r,t)?persist(r,true):'Выберите своё сообщение.';},
    sendVideo:async()=> 'Видеосообщения доступны после входа в рабочий аккаунт.',
    unread:t=>items.filter(r=>between(r,t)&&r.sender!==me&&(r.at??0)>(readAt[t]??0)).length,markRead
  }}>{children}</ChatContext.Provider>;
}

function AccountChat({ children }: { children: ReactNode }) {
  const { profile,preview } = useAuth();
  const me = preview?undefined:profile?.id;
  const people = usePeople();
  const doctorThread = people.doctor?.other_id ?? DOCTOR_THREAD;

  // ── настоящая переписка ──
  const [rows, setRows] = useState<Row[]>([]);
  const [ready, setReady] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!me || !backendConfigured) return;
    let alive = true;
    const refresh=()=>supabase
      .from('messages')
      .select('*')
      .order('id', { ascending: false })
      .limit(1000)
      .then(({ data, error: e }) => {
        if (!alive) return;
        if (e) setError(cleanError(e.message));
        else {setError(null);setRows((list) => mergeRows(list, (data as Row[]) ?? []));}
        setReady(true);
      });
    // Расписание и ответы должны переживать переписку длинее обычного окна чата.
    const history=async()=>{
      let after=0;
      while(alive){
        const {data,error:e}=await supabase.from('messages').select('*').like('body',packetPrefix+'%')
          .gt('id',after).order('id').limit(500);
        if(!alive || e || !data?.length)return;
        setRows(list=>mergeRows(list,data as Row[]));
        if(data.length<500)return;
        after=data[data.length-1].id;
      }
    };
    void history();
    void refresh();
    const retry=setInterval(refresh,20000);
    // Новые сообщения и «прочитано» — сразу; правила доступа пропускают только свою переписку.
    const channel = supabase
      .channel(`messages:${me}`)
      .on('postgres_changes', { event: '*', schema: 'public', table: 'messages' }, (p) => {
        const r = p.new as Partial<Row>;
        if (r && typeof r.id === 'number') setRows((list) => mergeRows(list, [r as Row]));
      })
      .subscribe();
    return () => {
      clearInterval(retry);
      alive = false;
      supabase.removeChannel(channel);
    };
  }, [me]);

  const byThread = useMemo(() => {
    const out: Record<string, Message[]> = {};
    for (const r of rows) {
      if (r.deleted_at) continue; // удалённое не показываем ни у кого
      const other = r.sender_id === me ? r.recipient_id : r.sender_id;
      const mine = r.sender_id === me;
      (out[other] ??= []).push({
        id: r.id,
        mine,
        text: r.body,
        voice: r.voice,
        at: Date.parse(r.created_at),
        read: mine && Boolean(r.read_at),
        video: r.kind === 'video' && r.media_path ? { path: r.media_path, seconds: r.seconds ?? 0 } : undefined,
        edited: Boolean(r.edited_at),
      });
    }
    return out;
  }, [rows, me]);

  const isReal = useCallback((thread: string) => !preview && backendConfigured && uuid.test(thread), [preview]);
  const messages = useCallback((thread: string) => byThread[thread] ?? [], [byThread]);
  const add = useCallback(
    async (thread: string, m: Message) => {
      if (!isReal(thread)) return 'Сначала подтвердите связь с собеседником в профиле.';
      const { data, error: e } = await supabase
        .from('messages')
        .insert({ recipient_id: thread, body: m.text.trim(), voice: Boolean(m.voice) })
        .select()
        .single();
      if (e) return cleanError(e.message);
      setRows((list) => mergeRows(list, [data as Row]));
      return null;
    },
    [isReal],
  );

  const broadcast=async(threads:string[],body:string)=>{
    if(!threads.length || threads.some(t=>!isReal(t)))return 'Выберите пациентов с подтверждённой связью.';
    const {data,error:e}=await supabase.from('messages')
      .insert([...new Set(threads)].map(recipient_id=>({recipient_id,body,voice:false}))).select();
    if(e)return cleanError(e.message);
    setRows(list=>mergeRows(list,data as Row[]));return null;
  };

  // Видеокружок: файл — в закрытое хранилище video-notes (папка отправителя/получателя), затем сообщение.
  const sendVideo = useCallback(
    async (thread: string, blob: Blob, mime: string, seconds: number) => {
      const text = '🎥 Видеосообщение';
      if (!isReal(thread)) return 'Сначала подтвердите связь с собеседником в профиле.';
      const path = `${me}/${thread}/${Date.now()}.${mime.includes('mp4') ? 'mp4' : 'webm'}`;
      const bucket = supabase.storage.from('video-notes');
      const up = await bucket.upload(path, blob, { contentType: mime, upsert: false });
      if (up.error) return cleanError(up.error.message);
      const { data, error: e } = await supabase
        .from('messages')
        .insert({ recipient_id: thread, body: text, kind: 'video', media_path: path, seconds })
        .select()
        .single();
      if (e) {
        await bucket.remove([path]);
        return cleanError(e.message);
      }
      setRows((list) => mergeRows(list, [data as Row]));
      return null;
    },
    [isReal, me],
  );

  const edit = useCallback(
    async (thread: string, id: Message['id'], text: string) => {
      const t = text.trim();
      if (!t) return 'Сообщение не может быть пустым';
      if (!isReal(thread)) return 'Сначала подтвердите связь с собеседником в профиле.';
      const { error: e } = await supabase.rpc('edit_message', { p_id: id, p_body: t });
      if (e) return cleanError(e.message);
      const now = new Date().toISOString();
      setRows((list) => list.map((r) => (r.id === id ? { ...r, body: t, edited_at: now } : r)));
      return null;
    },
    [isReal],
  );

  const remove = useCallback(
    async (thread: string, id: Message['id']) => {
      if (!isReal(thread)) return 'Сначала подтвердите связь с собеседником в профиле.';
      const { data, error: e } = await supabase.rpc('delete_message', { p_id: id });
      if (e) return cleanError(e.message);
      // Кружок — удаляем и сам файл из хранилища.
      if (typeof data === 'string' && data) await supabase.storage.from('video-notes').remove([data]);
      const now = new Date().toISOString();
      setRows((list) => list.map((r) => (r.id === id ? { ...r, body: '', deleted_at: now } : r)));
      return null;
    },
    [isReal],
  );

  const unread = useCallback(
    (thread: string) => {
      if (isReal(thread)) {
        return rows.filter((r) => r.sender_id === thread && r.recipient_id === me && !r.read_at && !r.deleted_at).length;
      }
      return 0;
    },[isReal,rows,me]);
  const markRead = useCallback(
    (thread: string) => {
      if (!isReal(thread)) return;
      if (!rows.some((r) => r.sender_id === thread && r.recipient_id === me && !r.read_at)) return;
      const now = new Date().toISOString();
      setRows((list) => list.map((r) => (r.sender_id === thread && r.recipient_id === me && !r.read_at ? { ...r, read_at: now } : r)));
      supabase.rpc('mark_read', { p_other: thread }).then(() => {});
    },
    [isReal, rows, me],
  );

  return (
    <ChatContext.Provider value={{ doctorThread, isReal, ready, error, messages, add, broadcast, sendVideo, edit, remove, unread, markRead }}>
      {children}
    </ChatContext.Provider>
  );
}

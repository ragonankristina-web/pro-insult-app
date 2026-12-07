import {currentLinks} from './linkState';
import { useAuth } from './Auth';
import { createContext, createElement, useContext, useCallback, useEffect, useState, type ReactNode } from 'react';
import { AppState } from 'react-native';
import { developerProfiles } from './dev';

import { supabase, type Link } from './supabase';

// Связи с другими людьми: список, запрос по номеру, ответ на входящий запрос, удаление.
function useLinksState(enabled: boolean) {
  const {preview,profile}=useAuth();
  const [links, setLinks] = useState<Link[]>([]);
  const [loading, setLoading] = useState(true);
  const [error,setError]=useState<string|null>(null);

  const reload = useCallback(async () => {
    if(preview)return;
    try {
      let { data, error:e } = await supabase.rpc('my_links_v2');
      if(e && (e.code==='PGRST202'||/my_links_v2/.test(e.message))){const old=await supabase.rpc('my_links');data=old.data;e=old.error;}
      if(e)throw e;
      setLinks(currentLinks((data as Link[] | null) ?? []));setError(null);
    } catch {setError('Не удалось обновить статусы связей. Проверьте интернет.');}
    finally {setLoading(false);}
  }, [preview]);

  useEffect(() => {
    if (!enabled||preview) return;
    void Promise.resolve().then(reload);
    const timer=setInterval(()=>{if(AppState.currentState==='active')void reload();},20000);
    const sub=AppState.addEventListener('change',s=>{if(s==='active')void reload();});
    return ()=>{clearInterval(timer);sub.remove();};
  }, [enabled,preview,reload]);

  const request = useCallback(async (number: string) => {
    if(preview)return {error:'Связи доступны после входа в рабочий аккаунт.'};
    const { data, error } = await supabase.rpc('request_link_v2', { p_number: number });
    if (error) return { error: cleanError(error.message) };
    await reload();
    const row = (data as { full_name: string; role: string }[] | null)?.[0];
    return { name: row?.full_name ?? '' };
  }, [reload,preview]);

  const respond = useCallback(async (id: number, accept: boolean, reason = '') => {
    if(preview)return 'Связи доступны после входа в рабочий аккаунт.';
    const { error } = await supabase.rpc('respond_link_v2', { p_id: id, p_accept: accept, p_reason:reason.trim() });
    await reload();
    return error ? cleanError(error.message) : null;
  }, [reload,preview]);

  const remove = useCallback(async (id: number) => {
    if(preview)return 'Связи доступны после входа в рабочий аккаунт.';
    const { error } = await supabase.rpc('remove_link', { p_id: id });
    await reload();
    return error ? cleanError(error.message) : null;
  }, [reload,preview]);

  const counterpart=profile?.role==='doctor'?developerProfiles.patient:developerProfiles.doctor;
  const demoLinks:Link[]=preview?[{id:0,status:'accepted',incoming:false,other_id:counterpart.id,other_name:counterpart.full_name,other_role:counterpart.role,other_number:counterpart.personal_number,created_at:''}]:[];
  if(preview&&profile?.role==='doctor')demoLinks.push({...demoLinks[0],id:1,other_id:'preview-patient-2',other_name:'Второй тестовый пациент',other_number:'#пац-тест-2'});
  return { links:preview?demoLinks:links, loading:preview?false:loading, error, reload, request, respond, remove };
}

// Сообщения из функций базы уже на русском; убираем служебный префикс, если он есть.
function cleanError(m: string) {
  if (/failed to fetch|network/i.test(m)) return 'Нет связи с сервером. Проверьте интернет.';
  if(/my_links_v2|request_link_v2|respond_link_v2|PGRST202/.test(m))return 'Подтверждение связи пока недоступно на сервере. Обратитесь к администратору.';
  return m.replace(/^ERROR:\s*/i, '');
}

const LinksContext=createContext<ReturnType<typeof useLinksState>|null>(null);
export function LinksProvider({children}:{children:ReactNode}){
  const state=useLinksState(true);
  return createElement(LinksContext.Provider,{value:state},children);
}
export function useLinks(enabled:boolean){
  const shared=useContext(LinksContext);
  const fallback=useLinksState(enabled&&!shared);
  return shared??fallback;
}

import { useAuth } from './Auth';
import { useCallback, useEffect, useState } from 'react';

import { supabase, type Link } from './supabase';

// Связи с другими людьми: список, запрос по номеру, ответ на входящий запрос, удаление.
export function useLinks(enabled: boolean) {
  const {preview}=useAuth();
  const [links, setLinks] = useState<Link[]>([]);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(async () => {
    if(preview)return;
    const { data } = await supabase.rpc('my_links');
    setLinks((data as Link[] | null) ?? []);
    setLoading(false);
  }, [preview]);

  useEffect(() => {
    if (!enabled||preview) return;
    let alive = true;
    supabase.rpc('my_links').then(({ data }) => {
      if (!alive) return;
      setLinks((data as Link[] | null) ?? []);
      setLoading(false);
    });
    return () => {
      alive = false;
    };
  }, [enabled,preview]);

  const request = useCallback(async (number: string) => {
    if(preview)return {error:'Связи доступны после входа в рабочий аккаунт.'};
    const { data, error } = await supabase.rpc('request_link', { p_number: number });
    if (error) return { error: cleanError(error.message) };
    await reload();
    const row = (data as { full_name: string; role: string }[] | null)?.[0];
    return { name: row?.full_name ?? '' };
  }, [reload,preview]);

  const respond = useCallback(async (id: number, accept: boolean) => {
    if(preview)return 'Связи доступны после входа в рабочий аккаунт.';
    const { error } = await supabase.rpc('respond_link', { p_id: id, p_accept: accept });
    await reload();
    return error ? cleanError(error.message) : null;
  }, [reload,preview]);

  const remove = useCallback(async (id: number) => {
    if(preview)return 'Связи доступны после входа в рабочий аккаунт.';
    const { error } = await supabase.rpc('remove_link', { p_id: id });
    await reload();
    return error ? cleanError(error.message) : null;
  }, [reload,preview]);

  return { links:preview?[]:links, loading:preview?false:loading, reload, request, respond, remove };
}

// Сообщения из функций базы уже на русском; убираем служебный префикс, если он есть.
function cleanError(m: string) {
  if (/failed to fetch|network/i.test(m)) return 'Нет связи с сервером. Проверьте интернет.';
  return m.replace(/^ERROR:\s*/i, '');
}

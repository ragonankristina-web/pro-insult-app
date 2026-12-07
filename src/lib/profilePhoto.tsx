import AsyncStorage from '@react-native-async-storage/async-storage';
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import {useAccountSync} from './accountSync';
import { useAuth } from './Auth';

const prefix = 'pro-insult:profile-photo:';
type PhotoState = { uri: string | null; save: (uri: string | null) => Promise<void> };
const PhotoContext = createContext<PhotoState | null>(null);

// Account-scoped local photos also work in the offline, file:// preview.
export function ProfilePhotoProvider({ children }: { children: ReactNode }) {
  const { profile } = useAuth();
  const id = profile?.id;
  const cloud=useAccountSync();
  const remote=cloud.items.find(x=>x.scope==='photo'&&x.item_id==='avatar');
  const [photos, setPhotos] = useState<Record<string, string | null>>({});
  useEffect(() => {
    if (!id) return;
    let active = true;
    AsyncStorage.getItem(prefix + id).then(uri => {
      if (!active) return;
      setPhotos(old => Object.hasOwn(old, id) ? old : { ...old, [id]: uri });
    }).catch(() => {});
    return () => { active = false; };
  }, [id]);
  useEffect(()=>{if(id&&cloud.ready&&!cloud.status.includes('недоступна')&&!remote&&photos[id])void cloud.put('photo','avatar',photos[id]).catch(()=>{});
  // eslint-disable-next-line react-hooks/exhaustive-deps
  },[id,cloud.ready,cloud.status,remote,photos]);
  const save = useCallback(async (uri: string | null) => {
    if (!id) throw Error('Откройте профиль перед сохранением фотографии.');
    if (uri !== null && (!uri.startsWith('data:image/jpeg;base64,') || uri.length > 500000)) {
      throw Error('Не удалось подготовить фотографию. Выберите другое изображение.');
    }
    await cloud.put('photo','avatar',uri);
    if (uri) await AsyncStorage.setItem(prefix + id, uri);
    else await AsyncStorage.removeItem(prefix + id);
    setPhotos(old => ({ ...old, [id]: uri }));
  }, [id,cloud]);
  const value = useMemo(() => ({ uri: id ? remote ? remote.value as string|null : photos[id] ?? null : null, save }), [id, photos, save,remote]);
  return <PhotoContext.Provider value={value}>{children}</PhotoContext.Provider>;
}

export function useProfilePhoto() {
  const value = useContext(PhotoContext);
  if (!value) throw Error('ProfilePhotoProvider is missing');
  return value;
}

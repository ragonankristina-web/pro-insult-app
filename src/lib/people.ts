import { developerProfiles } from './dev';
import { useAuth } from './Auth';
import { useLinks } from './links';
import type { Link } from './supabase';

// Кто на другой стороне у текущего пользователя — по подтверждённым связям.
// Пока связи нет, экраны показывают людей из демо-данных макета.
export function usePeople() {
  const { profile,preview } = useAuth();
  const { links, loading } = useLinks(Boolean(profile));
  const counterpart=profile?.role==='doctor'?developerProfiles.patient:developerProfiles.doctor;
  const accepted:Link[]=preview?[{id:0,status:'accepted',incoming:false,other_id:counterpart.id,other_name:counterpart.full_name,other_role:counterpart.role,other_number:counterpart.personal_number,created_at:''}]: links.filter(l=>l.status==='accepted');
  if(preview && profile?.role==='doctor')accepted.push({...accepted[0],id:1,other_id:'preview-patient-2',other_name:'Второй тестовый пациент',other_number:'#пац-тест-2'});
  const of = (role: Link['other_role']) => accepted.filter((l) => l.other_role === role);
  return { loading, doctors:of('doctor'), doctor: of('doctor')[0] ?? null, patients: of('patient'), caregivers: of('caregiver') };
}

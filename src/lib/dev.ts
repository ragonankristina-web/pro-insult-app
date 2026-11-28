import type { Profile } from './supabase';
export type DeveloperRole = 'patient' | 'doctor';
export const developerProfiles: Record<DeveloperRole,Profile> = {
  patient: {id:'preview-patient',role:'patient',full_name:'Пациент (тест)',personal_number:'Тестовый профиль'},
  doctor: {id:'preview-doctor',role:'doctor',full_name:'Врач (тест)',personal_number:'Тестовый профиль'}
};

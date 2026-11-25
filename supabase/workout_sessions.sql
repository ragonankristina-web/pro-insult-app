-- Apply to the project's Supabase database before enabling cross-device history.
create table if not exists public.workout_sessions (
  patient_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  ended_at timestamptz not null,
  payload jsonb not null check (
    jsonb_typeof(payload)='object' and payload ?& array['id','version','area','ended','day']
    and payload->>'id'=id and payload->>'version'='1'
    and payload->>'area' in ('moto','speech','think')
  ),
  primary key(patient_id,id)
);
alter table public.workout_sessions enable row level security;
revoke all on public.workout_sessions from anon, authenticated;
grant select, insert on public.workout_sessions to authenticated;
drop policy if exists workout_read_own on public.workout_sessions;
create policy workout_read_own on public.workout_sessions for select to authenticated using(patient_id=(select auth.uid()));
drop policy if exists workout_add_own on public.workout_sessions;
create policy workout_add_own on public.workout_sessions for insert to authenticated with check(patient_id=(select auth.uid()));

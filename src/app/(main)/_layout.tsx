import { WorkoutJournal } from '../../lib/workoutJournal';
import { Redirect, Stack } from 'expo-router';

import { Brainy } from '../../components/Brainy';
import { useAuth } from '../../lib/Auth';
import { ChatProvider } from '../../lib/chat';
import { ClinicProvider } from '../../lib/clinic';

// Разделы для вошедших: без сессии — на стартовый экран, без профиля — завершить регистрацию.
// Поверх всех разделов — ассистент Брэйни.
export default function MainLayout() {
  const { ready, session, preview, profile } = useAuth();
  if (!ready) return null;
  if (!session && !preview) return <Redirect href="/welcome" />;
  if (!profile) return <Redirect href="/role" />;
  return (
    <WorkoutJournal cloud={!preview} key={profile?.id} owner={profile?.role==='patient'?profile.id:null}><ClinicProvider>
      <ChatProvider key={profile?.id}>
        <Brainy>
          <Stack screenOptions={{ headerShown: false }} />
        </Brainy>
      </ChatProvider>
    </ClinicProvider></WorkoutJournal>
  );
}

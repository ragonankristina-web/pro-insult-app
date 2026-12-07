import { Linking, Platform } from 'react-native';
import { Button } from './ui';

const mobilePractice = 'https://pro-insult-mobile-speech.majestictang1.chatgpt.site/practice/index.html';

export function SpeechPracticeButton() {
  function openPractice() {
    if (Platform.OS === 'web' && /^https?:$/.test(window.location.protocol)) {
      window.location.assign('/practice/index.html');
      return;
    }
    void Linking.openURL(mobilePractice);
  }
  return <Button title="Распознать фразу" variant="soft" onPress={openPractice} />;
}

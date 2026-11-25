/* Распознавание речи в карточке упражнения. Микрофон включается по нажатию. */
window.mountSpeech = function mountSpeech(host, dialog, note) {
  host.innerHTML = `<section class="stack speech-panel" aria-label="Распознавание речи">
    <h3>Произнесите слово или фразу</h3>
    <p>Говорите в своём темпе. Можно делать паузы. Одна запись — до минуты.</p>
    <button type="button" class="cta small" data-record>Начать запись</button>
    <p role="status" aria-live="polite" data-status></p>
    <label class="field" data-result hidden><span>Распознанный текст. Можно исправить</span>
      <textarea rows="2" maxlength="2000"></textarea></label>
    <div class="stack" data-options hidden></div>
    <button type="button" class="ghost" data-copy hidden>Добавить в заметку</button>
  </section>`;
  const button = host.querySelector('[data-record]');
  const status = host.querySelector('[data-status]');
  const result = host.querySelector('[data-result]');
  const input = result.querySelector('textarea');
  const copy = host.querySelector('[data-copy]');
  const options = host.querySelector('[data-options]');
  const onDevice = window.MobileSpeech.enabled();
  let deviceModel;
  const controller = new AbortController();
  let recorder, stream, timer, disposed = false;
  const stopTracks = () => stream?.getTracks().forEach(track => track.stop());
  const finish = () => {
    clearTimeout(timer);
    if (recorder?.state === 'recording') recorder.stop();
    stopTracks();
  };
  function dispose() {
    disposed = true;
    controller.abort();
    finish();
    deviceModel?.terminate();
    deviceModel = null;
    window.removeEventListener('pagehide', dispose);
    document.removeEventListener('visibilitychange', onHidden);
    window.removeEventListener('hashchange', onRoute);
    dialog.removeEventListener('close', dispose);
  }
  function onRoute() { if (dialog.open) dialog.close(); dispose(); }
  function onHidden() {
    if (document.hidden && onDevice && recorder?.state === 'recording') finish();
  }
  document.addEventListener('visibilitychange', onHidden);
  dialog.addEventListener('close', dispose, {once:true});
  window.addEventListener('pagehide', dispose, {once:true});
  window.addEventListener('hashchange', onRoute);
  copy.onclick = () => {
    const merged = [note.value.trim(), input.value.trim()].filter(Boolean).join('\n');
    if (merged.length > note.maxLength) { status.textContent = 'Сократите текст заметки.'; return; }
    note.value = merged;
    copy.hidden = true;
    status.textContent = 'Текст добавлен в заметку.';
  };
  if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia || !window.MediaRecorder ||
      !(window.OfflineAudioContext || window.webkitOfflineAudioContext) || (onDevice && (!window.WebAssembly || !window.Worker))) {
    button.disabled = true;
    status.textContent = 'Для микрофона откройте приложение в современном браузере через HTTPS или на этом компьютере.';
    return;
  }
  const unavailable = 'Для записи откройте локальное приложение с распознаванием речи.';
  if (location.protocol === 'file:' || (!onDevice && !/^https?:$/.test(location.protocol))) {
    button.disabled = true;
    status.textContent = onDevice ? 'Откройте мобильное приложение или его HTTPS-адрес для доступа к микрофону.' : unavailable;
    if (onDevice) return;
    const link = document.createElement('a');
    link.href = 'http://127.0.0.1:4174';
    link.textContent = 'Открыть приложение';
    status.after(link);
    return;
  }
  function showMessage(msg) {
    if (disposed) return;
    if (msg.type === 'partial') {
      if (msg.text) status.textContent = 'Проверяем фразу «' + msg.text + '»…';
      return;
    }
    input.value = msg.text;
    result.hidden = !msg.text;
    copy.hidden = !msg.text || note.readOnly;
    options.replaceChildren();
    options.hidden = !msg.alternatives?.length;
    if (!options.hidden) {
      const label = document.createElement('span');
      label.textContent = 'Возможно, вы сказали иначе';
      options.append(label);
      for (const variant of msg.alternatives) {
        const choice = document.createElement('button');
        choice.type = 'button';
        choice.className = 'ghost';
        choice.textContent = variant;
        choice.onclick = () => { input.value = variant; input.focus(); };
        options.append(choice);
      }
    }
    status.textContent = msg.text ? 'Проверьте расшифровку.' : 'Слова не удалось разобрать. Можно повторить запись.';
  }
  async function recognize(blob) {
    const samples = await speechSamples(blob);
    if (disposed) return;
    if (onDevice) {
      const text = await MobileSpeech.transcribe(deviceModel, samples, controller.signal,
        text => showMessage({type:'partial', text}));
      showMessage({type:'final', text});
      return;
    }
    const wav = speechWav(samples);
    const response = await fetch('/api/speech', {method:'POST', signal:controller.signal,
      headers:{'Content-Type':'audio/wav'}, body:wav});
    if (!response.ok) throw new SpeechMessage(response.status === 429 ?
      'Сейчас обрабатывается другая запись. Попробуйте ещё раз.' : 'Не удалось обработать запись.');
    const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
    let buffer = '', complete = false;
    while (!disposed) {
      const {value, done} = await reader.read();
      if (done) break;
      buffer += value;
      const lines = buffer.split('\n');
      buffer = lines.pop();
      for (const line of lines) {
        const msg = JSON.parse(line);
        if (msg.type === 'error') throw new SpeechMessage(msg.text);
        if (msg.type === 'final') complete = true;
        if (msg.type === 'partial' || msg.type === 'final') showMessage(msg);
      }
    }
    if (!disposed && !complete) throw new SpeechMessage('Связь прервалась. Повторите попытку.');
  }
  if (onDevice) {
    button.textContent = 'Подготовить распознавание';
    status.textContent = 'При первом использовании загружается около 52 МБ. Запись обрабатывается на этом устройстве.';
  }
  button.onclick = async () => {
    if (recorder?.state === 'recording') { finish(); return; }
    button.disabled = true;
    if (onDevice && !deviceModel) {
      status.textContent = 'Подготавливаем русскую модель. Микрофон выключен.';
      try {
        const model = await MobileSpeech.prepare(controller.signal);
        if (disposed) { model.terminate(); return; }
        deviceModel = model;
        button.textContent = 'Начать запись';
        status.textContent = 'Всё готово. Нажмите «Начать запись», когда будете готовы говорить.';
      } catch {
        if (!disposed) status.textContent = 'Не удалось открыть модель. Проверьте соединение и свободное место, затем повторите.';
      } finally { button.disabled = false; }
      return;
    }
    status.textContent = 'Подключаем микрофон…';
    try {
      if (!onDevice) {
        const ready = await fetch('/api/speech', {signal:controller.signal, cache:'no-store'});
        if (!ready.ok || !(await ready.json()).ready) throw new Error(unavailable);
      }
      stream = await navigator.mediaDevices.getUserMedia({audio:{channelCount:1}});
      if (disposed) { stopTracks(); return; }
      recorder = new MediaRecorder(stream);
      const chunks = [];
      recorder.ondataavailable = e => { if (e.data.size) chunks.push(e.data); };
      recorder.onstop = async () => {
        clearTimeout(timer);
        stopTracks();
        if (disposed) return;
        button.disabled = true;
        status.textContent = 'Распознаём фразу…';
        try { await recognize(new Blob(chunks, {type:recorder.mimeType})); }
        catch (error) {
          if (!disposed) status.textContent = error instanceof SpeechMessage ? error.message :
            'Обработка прервана. Попробуйте ещё раз.';
        }
        finally { button.textContent = 'Записать ещё раз'; button.disabled = false; }
      };
      recorder.start();
      result.hidden = true;
      options.hidden = true;
      copy.hidden = true;
      button.textContent = 'Закончить запись';
      button.disabled = false;
      status.textContent = 'Идёт запись. Нажмите «Закончить запись», когда будете готовы.';
      timer = setTimeout(finish, 60000);
    } catch (error) {
      stopTracks();
      if (disposed) return;
      button.disabled = false;
      status.textContent = error.name === 'NotAllowedError' ? 'Разрешите доступ к микрофону в настройках браузера.' :
        error.name === 'NotFoundError' ? 'Подключите микрофон и попробуйте ещё раз.' :
        onDevice ? 'Не удалось включить микрофон. Попробуйте ещё раз.' : unavailable;
    }
  };
};

class SpeechMessage extends Error {}

async function speechSamples(blob) {
  const rate = 16000;
  const Offline = window.OfflineAudioContext || window.webkitOfflineAudioContext;
  const decoder = new Offline(1, 1, rate);
  const audio = await decoder.decodeAudioData(await blob.arrayBuffer());
  const offline = new Offline(1, Math.max(1, Math.min(60 * rate, Math.ceil(audio.duration * rate))), rate);
  const source = offline.createBufferSource();
  source.buffer = audio;
  source.connect(offline.destination);
  source.start();
  return (await offline.startRendering()).getChannelData(0);
}

function speechWav(samples) {
  const rate = 16000;
  const buffer = new ArrayBuffer(44 + 2 * samples.length);
  const view = new DataView(buffer);
  function tag(offset, str) { [...str].forEach((c,i) => view.setUint8(offset+i,c.charCodeAt(0))); }
  tag(0,'RIFF'); view.setUint32(4,buffer.byteLength-8,true); tag(8,'WAVE'); tag(12,'fmt ');
  view.setUint32(16,16,true); view.setUint16(20,1,true); view.setUint16(22,1,true);
  view.setUint32(24,rate,true); view.setUint32(28,2*rate,true); view.setUint16(32,2,true);
  view.setUint16(34,16,true); tag(36,'data'); view.setUint32(40,2*samples.length,true);
  samples.forEach((s,i) => view.setInt16(44+2*i, Math.round(Math.max(-1, Math.min(1,s)) * 32767),true));
  return buffer;
}

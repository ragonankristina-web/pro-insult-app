/* Общий для мобильного сайта и WebView декодер. В сеть уходит только запрос модели. */
window.MobileSpeech = (() => {
  const asset = name => new URL('mobile-asr/' + name, document.baseURI).href;
  let library;

  function enabled() {
    const setting = window.PRO_INSULT_CONFIG?.speechMode || 'auto';
    if (setting !== 'auto') return setting === 'device';
    const phone = /Android|iPhone|iPad|iPod/i.test(navigator.userAgent) ||
      (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
    return phone;
  }

  function loadLibrary() {
    if (!library) {
      library = new Promise((resolve, reject) => {
        const script = document.createElement('script');
        script.src = asset('vosk-0.0.8.js');
        script.onload = resolve;
        script.onerror = () => { script.remove(); reject(new Error('Не удалось загрузить движок речи.')); };
        document.head.append(script);
      }).catch(error => { library = null; throw error; });
    }
    return library;
  }

  async function prepare(signal) {
    if ('serviceWorker' in navigator && window.isSecureContext && /^https?:$/.test(location.protocol)) {
      // Встроенная оболочка может запрещать Service Worker и читать ресурсы из пакета.
      const registration = await navigator.serviceWorker.register('./speech-offline.js').catch(() => null);
      const installing = registration?.installing;
      if (!navigator.serviceWorker.controller && installing && !signal.aborted) {
        // Установщик уже загружает движок в кэш. Ждём окончания вместо второй загрузки.
        await new Promise(resolve => {
          const finish = () => {
            clearTimeout(timer);
            installing.removeEventListener('statechange', changed);
            signal.removeEventListener('abort', finish);
            resolve();
          };
          const changed = () => {
            if (['activated', 'redundant'].includes(installing.state)) finish();
          };
          const timer = setTimeout(finish, 120000);
          installing.addEventListener('statechange', changed);
          signal.addEventListener('abort', finish, {once:true});
          changed();
        });
      }
    }
    if (signal.aborted) throw new DOMException('Отменено', 'AbortError');
    await loadLibrary();
    if (signal.aborted) throw new DOMException('Отменено', 'AbortError');
    const model = new Vosk.Model(asset('ru-small-0.22.tar.gz'), -1);
    // В версии 0.0.8 terminate() требует загруженную модель. При сбое
    // загрузки или отмене освобождаем ещё не инициализированный Worker.
    return new Promise((resolve, reject) => {
      const fail = () => {
        clean();
        model.worker.terminate();
        reject(new Error('Не удалось открыть русскую модель. Проверьте соединение и свободное место.'));
      };
      const loaded = event => {
        if (!event.detail.result) { fail(); return; }
        clean();
        resolve(model);
      };
      const timer = setTimeout(fail, 240000);
      function clean() {
        clearTimeout(timer);
        signal.removeEventListener('abort', fail);
        model.removeEventListener('load', loaded);
        model.removeEventListener('error', fail);
        model.worker.removeEventListener('error', fail);
      }
      signal.addEventListener('abort', fail, {once:true});
      model.addEventListener('load', loaded);
      model.addEventListener('error', fail);
      model.worker.addEventListener('error', fail);
    });
  }

  function transcribe(model, samples, signal, partial) {
    if (signal.aborted) return Promise.reject(new DOMException('Отменено', 'AbortError'));
    const recognizer = new model.KaldiRecognizer(16000);
    const segments = [];
    let index = 0, flushing = false, finished = false, timer;
    return new Promise((resolve, reject) => {
      function end(error) {
        if (finished) return;
        finished = true;
        clearTimeout(timer);
        signal.removeEventListener('abort', fail);
        model.worker.removeEventListener('error', fail);
        recognizer.remove();
        if (error) reject(error);
        else resolve(segments.join(' '));
      }
      function fail() { end(new Error('Распознавание прервалось. Попробуйте ещё раз.')); }
      function next() {
        clearTimeout(timer);
        timer = setTimeout(fail, 30000);
        if (index < samples.length) {
          const chunk = samples.subarray(index, index + 8000);
          index += chunk.length;
          recognizer.acceptWaveformFloat(chunk, 16000);
        } else {
          flushing = true;
          recognizer.retrieveFinalResult();
        }
      }
      // Одна порция в обработке. Ответ на последнюю порцию и результат
      // FinalResult имеют один тип события, но приходят на разных шагах.
      recognizer.on('result', ({result}) => {
        if (finished) return;
        if (result.text) segments.push(result.text);
        if (flushing) end();
        else { partial(segments.join(' ')); next(); }
      });
      recognizer.on('partialresult', ({result}) => {
        if (finished) return;
        partial([...segments, result.partial].filter(Boolean).join(' '));
        next();
      });
      recognizer.on('error', fail);
      model.worker.addEventListener('error', fail);
      signal.addEventListener('abort', fail, {once:true});
      next();
    });
  }
  return {enabled, prepare, transcribe};
})();

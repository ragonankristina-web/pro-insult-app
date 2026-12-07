(() => {
  // file:// storage can be recreated during a renderer reload. Keep a tab-scoped
  // backup of app data; never copy Supabase credentials or other sites' keys.
  if(location.protocol==='file:'){
    const backupKey='pro-insult:file-session-backup:v1';
    try{
      const saved=JSON.parse(sessionStorage.getItem(backupKey)||'{}');
      for(const [key,value] of Object.entries(saved)){
        if(key.startsWith('pro-insult:')&&typeof value==='string'&&localStorage.getItem(key)===null)localStorage.setItem(key,value);
      }
    }catch{}
    const backup=()=>{
      try{
        const values={};
        for(const key of Object.keys(localStorage))if(key.startsWith('pro-insult:'))values[key]=localStorage.getItem(key);
        sessionStorage.setItem(backupKey,JSON.stringify(values));
      }catch{}
    };
    window.addEventListener('pagehide',backup);
    window.addEventListener('beforeunload',backup);
  }
  const read = key => {try{return localStorage.getItem(key);}catch{return null;}};
  const baseURL = 'https://pro-insult.invalid';
  function routeUrl() {
    const route = location.hash.startsWith('#/') ? location.hash.slice(1) : '/welcome';
    return new URL(baseURL + route);
  }
  const routing = {
    get location() {return routeUrl();},
    history: {
      get state() {return history.state;},
      pushState: (state,title,path) => history.pushState(state,'','#'+path),
      replaceState: (state,title,path) => history.replaceState(state,'','#'+path),
      go: delta => history.go(delta)
    }
  };
  const modelScripts = {
    '/models/rtmpose-m-wholebody.onnx': 'pose.js',
    '/models/ru_RU-ruslan-medium.onnx': 'voice.js'
  };
  const requests = new Map();
  function modelResponse(name) {
    if(name.endsWith('.json')) return Promise.resolve(new Response(JSON.stringify(window.phoneVoiceConfig)));
    if(!Object.hasOwn(modelScripts,name)) return Promise.reject(new Error('Неизвестная модель'));
    if(!requests.has(name)) {
      const task = new Promise((resolve,reject) => {
        const script = document.createElement('script');
        script.src = new URL('PRO-Insult-models/'+modelScripts[name],document.baseURI).href;
        script.onload = () => {
          try {
            const content = window.phoneModelData[name];
            const bytes = Uint8Array.fromBase64 ? Uint8Array.fromBase64(content) : Uint8Array.from(atob(content), c => c.charCodeAt(0));
            delete window.phoneModelData[name];
            resolve(new Blob([bytes]));
          } catch(e) {reject(e);}
          script.remove();
        };
        script.onerror = () => {script.remove(); reject(new Error('Положите папку PRO-Insult-models рядом с HTML и повторите попытку.'));};
        document.head.append(script);
      }).catch(error => {requests.delete(name); throw error;});
      requests.set(name,task);
    }
    return requests.get(name).then(blob=>new Response(blob));
  }
  window.phoneModelData=Object.create(null);
  window.phoneDemo={routing,modelResponse};
  const syncTheme = () => {
    const theme=read('pro-insult:theme');
    document.documentElement.dataset.theme=theme || (matchMedia('(prefers-color-scheme: dark)').matches?'dark':'light');
  };
  syncTheme();
  document.addEventListener('click',()=>setTimeout(syncTheme,120),true);
})();

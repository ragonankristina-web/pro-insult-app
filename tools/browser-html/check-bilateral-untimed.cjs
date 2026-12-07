const fs=require('node:fs');
const path=require('node:path');
const os=require('node:os');
const {spawn}=require('node:child_process');
const {pathToFileURL}=require('node:url');
const assert=require('node:assert/strict');
const pause=ms=>new Promise(r=>setTimeout(r,ms));
const file=path.resolve(__dirname,'../../../Мобильная версия/PRO Инсульт — приложение.html');
const profile=fs.mkdtempSync(path.join(os.tmpdir(),'pro-insult-check-'));
const browser=spawn('C:/Program Files/Google/Chrome/Application/chrome.exe',[
  '--headless=new','--remote-debugging-port=0',`--user-data-dir=${profile}`,'--no-first-run','about:blank',
],{windowsHide:true,stdio:'ignore'});
async function connect(port){
  const target=await (await fetch(`http://127.0.0.1:${port}/json/new?about:blank`,{method:'PUT'})).json();
  const ws=new WebSocket(target.webSocketDebuggerUrl);
  await new Promise((ok,no)=>{ws.onopen=ok;ws.onerror=no;});
  let seq=0;const waiting=new Map();const errors=[];
  ws.onmessage=e=>{const m=JSON.parse(e.data);if(m.id){const p=waiting.get(m.id);if(p){waiting.delete(m.id);m.error?p.reject(Error(JSON.stringify(m.error))):p.resolve(m.result);}}else if(m.method==='Runtime.exceptionThrown')errors.push(m.params.exceptionDetails.text+' '+(m.params.exceptionDetails.exception?.description??''));};
  const send=(method,params={})=>new Promise((resolve,reject)=>{const id=++seq;waiting.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}));});
  await send('Runtime.enable');await send('Page.enable');
  await send('Emulation.setDeviceMetricsOverride',{width:430,height:950,deviceScaleFactor:1,mobile:false});
  const evalJS=async expression=>{const r=await send('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(r.exceptionDetails)throw Error(r.exceptionDetails.exception?.description??r.exceptionDetails.text);return r.result.value;};
  const click=label=>evalJS(`(()=>{const e=[...document.querySelectorAll('[role="button"],[role="checkbox"],button')].find(x=>x.getClientRects().length && x.innerText.trim()===${JSON.stringify(label)});if(!e)throw Error('Missing button: '+${JSON.stringify(label)});e.click();return true;})()`);
  return {send,evalJS,click,errors,ws};
}

(async()=>{try{
let port;for(let i=0;i<60;i++){try{port=fs.readFileSync(path.join(profile,'DevToolsActivePort'),'utf8').split('\n')[0];break;}catch{await pause(150);}}assert.ok(port);
const p=await connect(port),init=await p.send('Page.addScriptToEvaluateOnNewDocument',{source:"localStorage.setItem('pro-insult:developer-role','doctor');"});
const go=async route=>{await p.send('Page.navigate',{url:pathToFileURL(file).href+'#'+route});await pause(1600);};
const text=()=>p.evalJS('document.body.innerText');
const field=async(label,value)=>{await p.evalJS('document.querySelector('+JSON.stringify('[aria-label="'+label+'"]')+').focus()');await p.send('Input.dispatchKeyEvent',{type:'keyDown',key:'a',code:'KeyA',modifiers:2,windowsVirtualKeyCode:65});await p.send('Input.dispatchKeyEvent',{type:'keyUp',key:'a',code:'KeyA',modifiers:2,windowsVirtualKeyCode:65});await p.send('Input.insertText',{text:value});await pause(100);};
await go('/session/new?kind=individual&patient=preview-patient');await p.click('Выбрать упражнения (0)');
await p.evalJS("[...document.querySelectorAll('[role=checkbox]')].find(e=>e.innerText.includes('Сгибание локтя')).click()");await p.click('Готово');
await p.click('Обе стороны');await field('Время упражнения, секунд','90');await p.click('Без ограничения времени');assert.equal(await p.evalJS('Boolean(document.querySelector('+JSON.stringify('[aria-label="Время упражнения, секунд"]')+'))'),false);await field('Повторов','2');await field('Целевая амплитуда','60');await p.click('Сегодня');await p.click('В течение дня');await p.click('Назначить');await pause(400);
await p.send('Page.removeScriptToEvaluateOnNewDocument',{identifier:init.identifier});await p.send('Page.addScriptToEvaluateOnNewDocument',{source:"localStorage.setItem('pro-insult:developer-role','patient');"});
await go('/training');await p.send('Page.reload');await pause(1600);await p.click('Начать план');await pause(400);await p.click('Начать упражнение');await pause(900);
assert.ok((await text()).includes('обе стороны · цель 60°'));assert.equal(await p.evalJS('Boolean(document.querySelector('+JSON.stringify('[aria-label="Шкала времени упражнения"]')+'))'),false);assert.equal(await p.evalJS('document.querySelectorAll("input").length'),0);
const labels=await p.evalJS(`(()=>['Пример','Вы'].map(t=>{const e=[...document.querySelectorAll('div')].find(e=>e.textContent===t&&e.childElementCount===0);return e?.parentElement.getBoundingClientRect().height;}))()`);assert.ok(Math.abs(labels[0]-labels[1])<2,JSON.stringify(labels));
const shot=await p.send('Page.captureScreenshot',{format:'png'});fs.writeFileSync(path.join(__dirname,'prescribed-workout-preview.png'),Buffer.from(shot.data,'base64'));
await p.click('Не получается включить камеру? Ручной счёт');await p.click('Начать');await pause(400);await p.click('Пауза');await pause(300);assert.ok((await text()).includes('Продолжить'));await p.click('Продолжить');await p.click('Отметить повтор');await pause(100);await p.click('Отметить повтор');await pause(200);await p.click('Как обычно');await p.click('Сохранить результат');await pause(500);
assert.ok((await text()).includes('Результат сохранён'));await p.click('Вернуться к плану');await pause(500);assert.ok((await text()).includes('План завершён'));
await go('/home');assert.ok(!(await text()).includes('После выполнения тренировки здесь появятся ваши результаты.'));assert.ok(!(await text()).includes('Среднее за день'));assert.ok(!(await text()).includes('Занятий ·'));await go('/stats');assert.ok(!(await text()).includes('Как считается качество'));assert.ok(await p.evalJS('Boolean(document.querySelector('+JSON.stringify('[aria-label="График прогресса качества тренировок"]')+'))'));
await go('/profile');await p.click('Показать мой QR-код');await pause(300);assert.ok(await p.evalJS('Boolean(document.querySelector('+JSON.stringify('[aria-label="QR-код для запроса связи"]')+'))'));
assert.equal(p.errors.length,0,p.errors.join(' | '));console.log('PASS: обе стороны без таймера, сохранение назначения и результата, графики без мелких подписей.');await p.send('Browser.close').catch(()=>{});
}finally{browser.kill();}})().catch(e=>{console.error(e);process.exitCode=1;});

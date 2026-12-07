const assert = require('node:assert/strict');
const fs = require('node:fs');
const ts = require('typescript');
require.extensions['.ts'] = (module, filename) => module._compile(ts.transpileModule(fs.readFileSync(filename, 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText, filename);
require.extensions['.mp4'] = module => { module.exports = 1; };
const { exerciseLibrary } = require('../src/lib/exerciseLibrary.ts');
const { pack, unpack, describe, pendingInvitations } = require('../src/lib/invitations.ts');
const selected = exerciseLibrary.filter(e => ['moto-capture','think-fruit','speech-lips-tube'].includes(e.id));
const start = new Date(2026, 11, 4);
const plan = { type:'invite', id:'nplan-test-1234', title:'Моя тренировка', at:start.toISOString(), minutes:30,
  kind:'individual', metric:'moto', metrics:['moto','speech','think'], allDay:true, exerciseIds:selected.map(e=>e.id) };
const restored = unpack(pack(plan));
assert.deepEqual(restored.exercises, selected);
assert.deepEqual(restored.metrics, plan.metrics);
assert.match(describe(restored), /в течение дня/);
assert.match(describe(restored), /Губы трубочкой/);
assert.equal(pendingInvitations([{mine:false,text:pack(plan)}], +start + 12*3600e3).length, 1);
assert.equal(pendingInvitations([{mine:false,text:pack(plan)}], +new Date(2026,11,5)).length, 0);
assert.equal(unpack(pack({...plan,exerciseIds:['unknown']})), null);
assert.equal(unpack(pack({...plan,metrics:['invalid']})), null);
assert.equal(unpack(pack({...plan,allDay:'yes'})), null);
assert.ok(pack({...plan,exerciseIds:exerciseLibrary.map(e=>e.id)}).length < 4000);
assert.equal(unpack(pack({...plan,exerciseIds:undefined,allDay:undefined})).type,'invite');
console.log('PASS: направления, упражнения, совместимость, лимит сообщения, время и весь день.');

const {defaultPrescription}=require('../src/lib/prescription.ts');
const rx=defaultPrescription('moto-elbow');
assert.deepEqual(unpack(pack({...plan,prescriptions:{'moto-elbow':rx}})).prescriptions['moto-elbow'],rx);
assert.equal(unpack(pack({...plan,prescriptions:{'moto-elbow':{...rx,reps:0}}})),null);
const {makeLinkCode,readLinkCode,qrMatrix}=require('../src/lib/linkQr.ts');
const code='#врач-тест-1';assert.equal(readLinkCode(makeLinkCode(code)),code);assert.equal(readLinkCode('https://wrong.test'),null);
const matrix=qrMatrix(code),size=(matrix.length+8)*6,data=new Uint8ClampedArray(size*size*4).fill(255);
for(let r=0;r<matrix.length;r++)for(let c=0;c<matrix.length;c++)if(matrix[r][c])for(let dy=0;dy<6;dy++)for(let dx=0;dx<6;dx++){const i=(((r+4)*6+dy)*size+(c+4)*6+dx)*4;data[i]=data[i+1]=data[i+2]=0;}
const decoded=require('jsqr')(data,size,size);assert.equal(readLinkCode(decoded.data),code);
console.log('PASS: параметры врача валидируются, QR считывается из изображения и восстанавливает код.');

const both={...rx,side:'both',durationSeconds:null};
assert.deepEqual(unpack(pack({...plan,prescriptions:{'moto-elbow':both}})).prescriptions['moto-elbow'],both);
assert.equal(unpack(pack({...plan,prescriptions:{'moto-elbow':{...both,durationSeconds:0}}})),null);
const {motorValue,drawMotorGuide}=require('../src/lib/motorGuide.ts');
const points=Array.from({length:133},()=>({x:0,y:0,score:1}));
Object.assign(points[5],{x:100,y:50});Object.assign(points[7],{x:100,y:100});Object.assign(points[9],{x:150,y:100});
Object.assign(points[6],{x:300,y:50});Object.assign(points[8],{x:300,y:100});Object.assign(points[10],{x:300,y:150});
const frame={points,width:640,height:480,ms:10};
assert.equal(motorValue(frame,{...both,side:'left'}),90);assert.equal(motorValue(frame,both),180,'Unbent second arm must not count as a bilateral repetition');
points[10].x=250;points[10].y=100;assert.equal(motorValue(frame,both),90);
let strokes=0;const ctx={save(){},restore(){},setLineDash(){},beginPath(){},moveTo(){},lineTo(){},stroke(){strokes++;}};drawMotorGuide(ctx,frame,both);assert.equal(strokes,8,'Guide draws body once and both arms');
points[10].score=0;assert.equal(motorValue(frame,both),null,'Both arms must be tracked');
console.log('PASS: обе стороны, отсутствие таймера, неполное и полное двустороннее движение, потеря одной руки и оба контура подсказки.');

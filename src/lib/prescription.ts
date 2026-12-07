import type {Metric} from './demo';
export type Prescription={movement:'raise'|'elbow'|'hand';side:'left'|'right'|'both';reps:number;sets:number;amplitude:number;secondsPerRep:number;restSeconds:number;durationSeconds:number|null};
export const sideNames={left:'левая',right:'правая',both:'обе стороны'};
export const movementNames={raise:'Подъём руки',elbow:'Сгибание локтя',hand:'Раскрытие кисти'};
export const defaultPrescription=(id:string):Prescription=>({movement:id.includes('hand')||id.includes('library-1')?'hand':id.includes('raise')?'raise':'elbow',side:'right',reps:10,sets:1,amplitude:id.includes('hand')?60:90,secondsPerRep:5,restSeconds:30,durationSeconds:60});
export function validPrescription(p:unknown):p is Prescription{
  if(!p||typeof p!=='object')return false;const v=p as Prescription;
  return ['raise','elbow','hand'].includes(v.movement)&&['left','right','both'].includes(v.side)&&Number.isInteger(v.reps)&&v.reps>=1&&v.reps<=100&&Number.isInteger(v.sets)&&v.sets>=1&&v.sets<=6&&Number.isFinite(v.amplitude)&&v.amplitude>0&&v.amplitude<=(v.movement==='hand'?100:180)&&v.secondsPerRep>=1&&v.secondsPerRep<=60&&v.restSeconds>=0&&v.restSeconds<=300&&(v.durationSeconds===null||(Number.isFinite(v.durationSeconds)&&v.durationSeconds>=10&&v.durationSeconds<=3600));
}
export const prescriptionSummary=(p:Prescription,metric:Metric='moto')=>`${metric==='moto'?movementNames[p.movement]+' · '+sideNames[p.side]+' · '+p.amplitude+(p.movement==='hand'?'%':'°')+' · ':''}${p.sets} × ${p.reps} · ${p.durationSeconds===null?'без ограничения времени':p.durationSeconds+' с'}`;

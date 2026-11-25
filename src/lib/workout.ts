export type Area = 'moto' | 'speech' | 'think';
export const areas: Record<Area,string> = { moto:'Моторика', speech:'Речь', think:'Мышление' };
export const feelings = ['Хуже обычного', 'Как обычно', 'Лучше обычного'] as const;
export type Plan = {
  area:Area; key:string; title:string; target:number; targetSeconds:number | null;
  targetAmplitude:number | null; unit?:string; minRest?:number;
};
export type Facts = { count:number; active:number; rest:number; technique:number | null; amplitude:number | null };
export type Workout = Facts & Plan & { version:1; id:string; ended:number; day:string; feeling:string };
export const clamp = (n:number) => Math.min(1,Math.max(0,n));
export const dayKey = (t:number|Date) => {
  const d = new Date(t);
  return [d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-');
};
export function recentDays(n:number, now=new Date()) {
  return Array.from({length:n},(_,i)=>dayKey(new Date(now.getFullYear(),now.getMonth(),now.getDate()-n+1+i)));
}
export function components(s:Plan & Facts) {
  const actual = s.count>0 ? s.active/s.count : null;
  const goal = s.targetSeconds;
  return [
    {name:'Техника',weight:30,value:s.technique},
    {name:'Амплитуда',weight:25,value:s.amplitude!==null && s.targetAmplitude ? clamp(s.amplitude/s.targetAmplitude) : null},
    {name:'Полнота',weight:25,value:clamp(s.count/s.target)},
    {name:'Темп',weight:15,value:actual!==null && actual>0 && goal ? Math.min(actual/goal,goal/actual) : null},
    {name:'Отдых',weight:5,value:s.minRest ? clamp(s.rest/s.minRest) : null}
  ];
}
export function quality(s:Plan & Facts) {
  const parts=components(s).filter(p=>p.value!==null);
  return Math.round(100*parts.reduce((sum,p)=>sum+p.weight*clamp(p.value!),0)/parts.reduce((sum,p)=>sum+p.weight,0));
}
export function comparable(s:Workout) {
  return JSON.stringify([s.version,s.area,s.key,s.target,s.targetSeconds,s.targetAmplitude,s.minRest||0,
    components(s).map(p=>p.value!==null)]);
}
export function previous(s:Workout, records:Workout[]) {
  const key=comparable(s);
  return records.find(r=>r.ended<s.ended && comparable(r)===key);
}
export function validWorkout(x:unknown): x is Workout {
  if(!x || typeof x!=='object') return false;
  const s=x as Workout;
  const finite=(v:unknown)=>typeof v==='number' && Number.isFinite(v) && v>=0;
  const optional=(v:unknown)=>v===null||finite(v);
  return s.version===1 && Object.hasOwn(areas,s.area) && typeof s.id==='string' && typeof s.title==='string' &&
    typeof s.key==='string' && /^\d{4}-\d{2}-\d{2}$/.test(s.day) && finite(s.ended) &&
    finite(s.target) && s.target>0 && finite(s.count) && Number.isInteger(s.count) && finite(s.active) && finite(s.rest) &&
    optional(s.targetSeconds) && optional(s.targetAmplitude) && optional(s.technique) && optional(s.amplitude) &&
    (s.minRest===undefined || finite(s.minRest)) && feelings.some(f=>f===s.feeling);
}

// A cycle must start and end in a tracked neutral position. Ignore jitter and interrupted tracking.
export class MovementCycle {
  armed=false; peak=0; since=0; last=0; good=0; observed=0;
  clear() {this.armed=false;this.peak=0;this.last=0;this.observed=0;this.good=0;}
  feed(strength:number|null, correct:boolean|null, ms:number) {
    if(strength===null || !Number.isFinite(strength)){this.clear();return null;}
    if(this.last && ms-this.last>650) this.clear();
    this.last=ms;
    if(strength<0.16){
      const result=this.armed && this.peak>=0.32 && ms-this.since>=230
        ? {peak:this.peak, technique:this.observed?this.good/this.observed:null}:null;
      this.armed=true;this.peak=0;this.observed=0;this.good=0;this.since=ms;
      return result;
    }
    if(!this.armed)return null;
    this.peak=Math.max(this.peak,strength);
    if(strength>=0.32 && correct!==null){this.observed++;if(correct)this.good++;}
    return null;
  }
}

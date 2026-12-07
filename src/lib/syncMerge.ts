export type CloudItem={scope:string;item_id:string;value:unknown;version:number};
type Progress={done:string[];started:number;results?:Record<string,{quality:number;count:number;ended:number}>};
export function mergeProgress(a:Progress,b:Progress):Progress{
 const results={...a.results};for(const [id,value] of Object.entries(b.results??{}))if(!results[id]||value.ended>=results[id].ended)results[id]=value;
 return {...a,...b,started:Math.min(a.started,b.started),done:[...new Set([...a.done,...b.done])],results};
}
const progress=(v:unknown):v is Progress=>Boolean(v&&typeof v==='object'&&Array.isArray((v as Progress).done)&&Number.isFinite((v as Progress).started));
export function mergeAccountItems(current:CloudItem[],rows:CloudItem[]){
 const map=new Map(current.map(x=>[x.scope+':'+x.item_id,x]));
 for(const row of rows){const key=row.scope+':'+row.item_id,old=map.get(key);if(!old){map.set(key,row);continue;}
  if(row.scope==='run'&&progress(old.value)&&progress(row.value))map.set(key,{...row,version:Math.max(old.version,row.version),value:mergeProgress(old.value,row.value)});
  else if(row.version>=old.version)map.set(key,row);
 }return [...map.values()];
}

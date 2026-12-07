import { useChat } from './chat';
import { unpack, type Invitation } from './invitations';
import { usePeople } from './people';
export type AssignedPlan={key:string;plan:Invitation;doctor:string;doctorId:string};
export function useAssignedPlans(){
  const chat=useChat();const people=usePeople();
  const plans=new Map<string,AssignedPlan>();
  for(const doctor of people.doctors){
    for(const m of chat.messages(doctor.other_id)){
      const p=unpack(m.text);
      if(!m.mine&&p?.type==='invite'&&p.exercises?.length){
        const key=doctor.other_id+':'+p.id;
        plans.set(key,{key,plan:p,doctor:doctor.other_name,doctorId:doctor.other_id});
      }
    }
  }
  return [...plans.values()].sort((a,b)=>Date.parse(a.plan.at)-Date.parse(b.plan.at));
}

import type {Link} from './supabase';
// Older clients could leave two opposite requests. A confirmed relationship wins.
export function currentLinks(rows:Link[]){const chosen=new Map<string,Link>();for(const row of rows){const old=chosen.get(row.other_id);if(!old||row.status==='accepted'&&old.status!=='accepted'||row.status===old.status&&row.created_at>old.created_at||old.status!=='accepted'&&row.status!=='accepted'&&row.created_at>old.created_at)chosen.set(row.other_id,row);}return [...chosen.values()];}

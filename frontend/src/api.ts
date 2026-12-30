export type User={id:number;fullName:string;email:string;role:'CUSTOMER'|'ADMIN'};
export type Account={id:number;accountNumber:string;accountType:string;currency:string;balance:number;status:string};
export type Transfer={id:string;sourceAccountId:number;destinationAccountId:number;amount:number;status:string;idempotencyKey:string;createdAt:string};
export type Page<T>={content:T[];totalElements:number;totalPages:number;number:number};
let csrf='';
const cookie=()=>decodeURIComponent(document.cookie.split('; ').find(s=>s.startsWith('XSRF-TOKEN='))?.split('=')[1]??'');
export async function csrfInit(){const r=await fetch('/api/auth/csrf',{credentials:'include'});if(!r.ok)throw Error('CSRF initialization failed');const j=await r.json();csrf=j.token;}
export async function api<T>(path:string,method='GET',body?:unknown):Promise<T>{
 if(method!=='GET' && !csrf && !cookie())await csrfInit();
 const r=await fetch('/api'+path,{method,credentials:'include',headers:{...(body?{'Content-Type':'application/json'}:{}),...(method!=='GET'?{'X-XSRF-TOKEN':cookie()||csrf}:{})},body:body?JSON.stringify(body):undefined});
 const raw=await r.text();let parsed:any;try{parsed=raw?JSON.parse(raw):{};}catch{parsed={error:raw};}
 if(!r.ok)throw Error(parsed.error || (r.status===401?'Please sign in':`Request failed: ${r.status}`));
 return parsed as T;
}

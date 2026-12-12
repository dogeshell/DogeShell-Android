import {getStore} from '@netlify/blobs';
import {createHash,timingSafeEqual} from 'node:crypto';
import {readFile} from 'node:fs/promises';
const root='/doge/login/admin';
const digest=s=>createHash('sha256').update(s).digest();
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Content-Security-Policy':"default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'"};
const send=(code,data,extra={})=>Response.json(data,{status:code,headers:{...headers,...extra}});
export const config={path:['/doge/login/admin','/doge/login/admin/*','/doge/api/*'],rateLimit:{windowLimit:120,windowSize:60,aggregateBy:['ip']}};
function prune(next){
  for(const [id,d] of Object.entries(next.devices)) if(d.last<Date.now()-30*86400000) delete next.devices[id];
  next.notices=next.notices.filter(n=>n.time>Date.now()-7*86400000).slice(-100);
}
let downloadInfo={count:null,checked:0};
async function downloadCount(){
  if(Date.now()-downloadInfo.checked>300000){
    const response=await fetch('https://api.github.com/repos/dogeshell/DogeShell-Android/releases/tags/v1',{signal:AbortSignal.timeout(5000)});
    if(response.ok){const asset=(await response.json()).assets.find(a=>a.name==='DogeShell-v1.apk');downloadInfo={count:asset?.download_count??null,checked:Date.now()};}
  }
  return downloadInfo.count;
}

export default async function panel(request){
 const url=new URL(request.url).pathname, method=request.method;
 const admin=url===root||url.startsWith(root+'/');
 if(admin){
   const {ADMIN_ID,ADMIN_PASSWORD}=process.env;
   if(!ADMIN_ID||!ADMIN_PASSWORD||ADMIN_PASSWORD.length<16)return send(503,{error:'Admin setup required'});
   const expected='Basic '+Buffer.from(ADMIN_ID+':'+ADMIN_PASSWORD).toString('base64');
   if(!timingSafeEqual(digest(expected),digest(request.headers.get('authorization')||'')))return send(401,{error:'Sign in'},{'WWW-Authenticate':'Basic realm="DogeShell admin"'});
 }
 try {
   const store=getStore({name:'dogeshell-panel',consistency:'strong'});
   if(admin&&method==='GET'){
     if(url===root+'/report'){
       const db=await store.get('panel',{type:'json'})||{devices:{},notices:[]};prune(db);
       return send(200,{...db,downloads:await downloadCount().catch(()=>null)});
     }
     const name=new Map([[root,'index.html'],[root+'/panel.js','panel.js'],[root+'/panel.css','panel.css']]).get(url);
     if(!name)return send(404,{});
     return new Response(await readFile(name),{headers:{...headers,'Content-Type':{'index.html':'text/html; charset=utf-8','panel.js':'text/javascript','panel.css':'text/css'}[name]}});
   }
   if(method!=='POST'||![root+'/notice','/doge/api/report','/doge/api/forget'].includes(url))return send(404,{});
   if(request.headers.get('content-type')!=='application/json')return send(415,{});
   const body=await request.text();if(Buffer.byteLength(body)>4096)return send(413,{});
   let p;try{p=JSON.parse(body);}catch{return send(400,{})}if(!p||typeof p!=='object')return send(400,{});
   for(let attempt=0;attempt<5;attempt++){
     const record=await store.getWithMetadata('panel',{type:'json'});
     const next=record?.data||{devices:{},notices:[]};prune(next);
     const persist=(code,value)=>({code,value});
     const result=(()=>{    if(admin){
      if(typeof p.title!=='string'||!p.title.trim()||p.title.length>120 || (p.target!=='all'&&!Object.hasOwn(next.devices,p.target)))return send(400,{error:'Invalid title or installation'});
      if(!['https://t.me/dogeshell','https://github.com/dogeshell/DogeShell-Android/releases/latest'].includes(p.link))return send(400,{error:'Unsupported destination'});
      next.notices.push({title:p.title,target:p.target,link:p.link,time:Date.now()});return persist(201,{ok:true});
    }
    const token=request.headers.get('Authorization')||'';
    if(!/^Bearer [a-f0-9-]{36}$/.test(token))return send(401,{});
    const id=digest(token).toString('hex').slice(0,24);
    if(url.endsWith('/forget')){delete next.devices[id];next.notices=next.notices.filter(n=>n.target!==id);return persist(200,{});}
    if(!['Graphite','Matrix','Neon','OLED','Paper'].includes(p.theme)||!Number.isSafeInteger(p.seconds)||p.seconds<0||p.seconds>1e10||!Number.isInteger(p.sdk)||p.sdk<26||p.sdk>200)return send(400,{});
    if(!next.devices[id] && Object.keys(next.devices).length>=5000)return send(503,{});
    const launches=p.launches??0, crashes=p.crashes??-1;
    if(!Number.isSafeInteger(launches)||launches<0||!Number.isInteger(crashes)||crashes< -1||crashes>32)return send(400,{});
    next.devices[id]={launches,crashes,theme:p.theme,sdk:p.sdk,seconds:p.seconds,last:Date.now()};
    return persist(200,{notice:next.notices.filter(n=>n.target==='all'||n.target===id).at(-1)||null});

     })();
     if(result instanceof Response)return result;
     const saved=await store.setJSON('panel',next,record?{onlyIfMatch:record.etag}:{onlyIfNew:true});
     if(saved.modified)return send(result.code,result.value);
   }
   return send(503,{error:'Retry shortly'});
 }catch{return send(503,{error:'Service unavailable'});}
}

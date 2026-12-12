import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import {createHash, timingSafeEqual} from 'node:crypto';

const root='/doge/login/admin';
const user=process.env.ADMIN_ID, password=process.env.ADMIN_PASSWORD;
if (!user || !password || password.length<16) throw Error('Set ADMIN_ID and ADMIN_PASSWORD (16+ characters)');
const dir=path.resolve(process.env.DATA_DIR || 'dogeshell-data');
fs.mkdirSync(dir,{recursive:true,mode:0o700});
const file=path.join(dir,'panel.json');
let db=fs.existsSync(file)?JSON.parse(fs.readFileSync(file)): {devices:{},notices:[]};
const digest=s=>createHash('sha256').update(s).digest();
const expected=digest('Basic '+Buffer.from(user+':'+password).toString('base64'));
const budget=new Map();
function limited(ip,group,max){
  const k=group+ip, now=Date.now(), entry=budget.get(k);
  if(!entry || entry.until<now){budget.set(k,{until:now+60000,count:1});return false;}
  return ++entry.count>max;
}
setInterval(()=>{for(const [k,v] of budget) if(v.until<Date.now())budget.delete(k);},60000).unref();
function save(next){
  fs.writeFileSync(file+'.tmp',JSON.stringify(next),{mode:0o600});
  fs.renameSync(file+'.tmp',file);
  db=next;
}
function prune(next){
  for(const [id,d] of Object.entries(next.devices)) if(d.last<Date.now()-30*86400000) delete next.devices[id];
  next.notices=next.notices.filter(n=>n.time>Date.now()-7*86400000).slice(-100);
}
setInterval(()=>{const next=structuredClone(db);prune(next);save(next);},3600000).unref();
let downloadInfo={count:null,checked:0};
async function downloadCount(){
  if(Date.now()-downloadInfo.checked>300000){
    const response=await fetch('https://api.github.com/repos/dogeshell/DogeShell-Android/releases/tags/v1',{signal:AbortSignal.timeout(5000)});
    if(response.ok){const asset=(await response.json()).assets.find(a=>a.name==='DogeShell-v1.apk');downloadInfo={count:asset?.download_count??null,checked:Date.now()};}
  }
  return downloadInfo.count;
}
const server=http.createServer(async(req,res)=>{
  const url=req.url, method=req.method,ip=req.socket.remoteAddress;
  const send=(code,data)=>{res.writeHead(code,{'Content-Type':'application/json'});res.end(JSON.stringify(data));};
  res.setHeader('Cache-Control','no-store');res.setHeader('X-Content-Type-Options','nosniff');
  res.setHeader('Content-Security-Policy',"default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
  try{
    const admin=url===root || url.startsWith(root+'/');
    if(admin && !timingSafeEqual(expected,digest(req.headers.authorization||''))){
      if(limited(ip,'login',20))return send(429,{error:'Too many attempts'});
      res.setHeader('WWW-Authenticate','Basic realm="DogeShell admin", charset="UTF-8"');return send(401,{error:'Sign in'});
    }
    if(admin && method==='GET'){
      if(url===root+'/report')return send(200,{downloads:await downloadCount().catch(()=>null),devices:db.devices,notices:db.notices});
      const name=new Map([[root,'index.html'],[root+'/panel.js','panel.js'],[root+'/panel.css','panel.css']]).get(url);
      if(!name)return send(404,{});
      res.setHeader('Content-Type',{'index.html':'text/html; charset=utf-8','panel.js':'text/javascript','panel.css':'text/css'}[name]);
      return res.end(fs.readFileSync(new URL(name,import.meta.url)));
    }
    if(method!=='POST'|| ![root+'/notice','/doge/api/report','/doge/api/forget'].includes(url))return send(404,{});
    if(req.headers['content-type']!=='application/json')return send(415,{});
    if(limited(ip,'write',120))return send(429,{});
    let size=0, chunks=[];for await(const part of req){if((size+=part.length)>4096)return send(413,{});chunks.push(part);}
    const p=JSON.parse(Buffer.concat(chunks).toString());const next=structuredClone(db);prune(next);
    if(admin){
      if(typeof p.title!=='string'||!p.title.trim()||p.title.length>120 || (p.target!=='all'&&!Object.hasOwn(next.devices,p.target)))return send(400,{error:'Invalid title or installation'});
      if(!['https://t.me/dogeshell','https://github.com/dogeshell/DogeShell-Android/releases/latest'].includes(p.link))return send(400,{error:'Unsupported destination'});
      next.notices.push({title:p.title,target:p.target,link:p.link,time:Date.now()});save(next);return send(201,{ok:true});
    }
    const token=req.headers.authorization||'';
    if(!/^Bearer [a-f0-9-]{36}$/.test(token))return send(401,{});
    const id=digest(token).toString('hex').slice(0,24);
    if(url.endsWith('/forget')){delete next.devices[id];next.notices=next.notices.filter(n=>n.target!==id);save(next);return send(200,{});}
    if(!['Graphite','Matrix','Neon','OLED','Paper'].includes(p.theme)||!Number.isSafeInteger(p.seconds)||p.seconds<0||p.seconds>1e10||!Number.isInteger(p.sdk)||p.sdk<26||p.sdk>200)return send(400,{});
    if(!next.devices[id] && Object.keys(next.devices).length>=5000)return send(503,{});
    const launches=p.launches??0, crashes=p.crashes??-1;
    if(!Number.isSafeInteger(launches)||launches<0||!Number.isInteger(crashes)||crashes< -1||crashes>32)return send(400,{});
    next.devices[id]={launches,crashes,theme:p.theme,sdk:p.sdk,seconds:p.seconds,last:Date.now()};save(next);
    return send(200,{notice:next.notices.filter(n=>n.target==='all'||n.target===id).at(-1)||null});
  }catch{return send(400,{error:'Request could not be processed'});}
});
server.listen(Number(process.env.PORT||8787),'127.0.0.1');

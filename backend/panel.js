const at=id=>document.getElementById(id),base='/doge/login/admin';
let report;
async function refresh(){
  const r=await fetch(base+'/report');if(!r.ok)throw Error('Could not load report');
  report=await r.json();const devices=Object.entries(report.devices);
  at('summary').textContent=(report.downloads??'Unavailable')+' current APK asset downloads · '+devices.length+' opted-in installations (30 days)';
  const tbody=document.querySelector('tbody');tbody.replaceChildren();at('target').replaceChildren(new Option('All opted-in installations','all'));
  for(const [id,d] of devices){const row=tbody.insertRow();for(const value of [id,d.sdk,d.theme,Math.floor(d.seconds/60),d.launches??0,d.crashes>=0?d.crashes:"Unavailable",new Date(d.last).toLocaleString()])row.insertCell().textContent=value;at('target').add(new Option(id,id));}
}
function error(e){at('status').textContent=e.message;}
at('refresh').onclick=()=>refresh().catch(error);
at('export').onclick=()=>{if(!report)return;const url=URL.createObjectURL(new Blob([JSON.stringify(report,null,2)],{type:'application/json'}));const a=document.createElement('a');a.href=url;a.download='dogeshell-report.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);};
document.querySelector('form').onsubmit=async e=>{e.preventDefault();try{const r=await fetch(base+'/notice',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({title:at('title').value,target:at('target').value,link:at('link').value})});if(!r.ok)throw Error('Notice was not published');at('title').value='';at('status').textContent='Notice published';await refresh();}catch(e){error(e);}};
refresh().catch(error);

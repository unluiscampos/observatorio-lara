const SUPA=Deno.env.get("SUPABASE_URL")!;
const KEY=Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const MON="https://monitordolarve.com/api/v1/tasas";
const WEATHER="https://api.open-meteo.com/v1/forecast?latitude=10.0667&longitude=-69.3333&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&forecast_days=7&timezone=America%2FCaracas";
const headers={"apikey":KEY,"Authorization":"Bearer "+KEY,"Content-Type":"application/json","Prefer":"resolution=merge-duplicates,return=minimal"};
async function json(url:string){const r=await fetch(url,{signal:AbortSignal.timeout(20000)});if(!r.ok)throw Error("HTTP "+r.status);return await r.json();}
async function save(table:string,data:unknown,conflict:string){const r=await fetch(SUPA+"/rest/v1/"+table+"?on_conflict="+encodeURIComponent(conflict),{method:"POST",headers,body:JSON.stringify(data)});if(!r.ok)throw Error("DB "+r.status+" "+(await r.text()).slice(0,200));}
Deno.serve(async (req)=>{
const supplied=req.headers.get("x-observatorio-key")||"";
if(req.method!=="POST"||!/^[A-Fa-f0-9]{64}$/.test(supplied))return new Response("Unauthorized",{status:401});
// Vault is authoritative; the shared secret is never embedded in source or exposed to clients.
try{const check=await fetch(SUPA+"/rest/v1/rpc/observatorio_verify_cron_key",{method:"POST",headers:{apikey:KEY,Authorization:"Bearer "+KEY,"Content-Type":"application/json"},body:JSON.stringify({p_key:supplied}),signal:AbortSignal.timeout(10000)});if(!check.ok||await check.json()!==true)return new Response("Unauthorized",{status:401});}catch{return new Response("Unauthorized",{status:401});}
const now=new Date(), checked=now.toISOString();
const localDay=(d:Date)=>new Date(d.getTime()-4*3600000).toISOString().slice(0,10);
const dayOffset=(n:number)=>localDay(new Date(now.getTime()+n*86400000));let mode="hourly";try{mode=(await req.json()).mode??"hourly"}catch{}
const status=[];const mark=async(metric:string,success:boolean,message:string)=>{status.push({metric,checked_at:checked,success,message});};
async function rate(M:any,metric:string){const x=M.tasas?.find((t:any)=>t.clave===metric);if(!x||x.calculada===true||!Number.isFinite(x.precio)||x.precio<=0||!x.verificado)throw Error("Cotización no verificable");
const verified=new Date(x.verificado);if(!Number.isFinite(verified.getTime())||now.getTime()-verified.getTime()>3*3600000||verified.getTime()>now.getTime()+300000)throw Error("Fuente desactualizada");
let observed,grain,details;
if(metric==="binance"){observed=new Date(Math.floor(verified.getTime()/3600000)*3600000).toISOString();grain="hourly";details={compra:x.compra,venta:x.venta,source_time:x.verificado,method:"referencia P2P publicada por Monitor Dólar Venezuela"};}
else {if(!/^[0-9]{4}-[0-9]{2}-[0-9]{2}$/.test(x.fecha_valor??"")||!Number.isFinite(Date.parse(x.fecha_valor+"T00:00:00-04:00")))throw Error("Sin fecha de vigencia");observed=x.fecha_valor+"T00:00:00-04:00";grain="daily";details={effective_date:x.fecha_valor,source_time:x.verificado,next:x.proxima??null};}
const source="Monitor Dólar Venezuela / "+(metric==="binance"?"Binance P2P":"BCV");
const rows=[{metric,observed_at:observed,value:x.precio,grain,source,retrieved_at:checked,details}];
if(metric!=="binance"){
 const n=x.proxima;
 if(n&&Number.isFinite(n.precio)&&n.precio>0&&/^[0-9]{4}-[0-9]{2}-[0-9]{2}$/.test(n.desde??"")&&Number.isFinite(Date.parse(n.desde+"T00:00:00-04:00"))&&n.desde>x.fecha_valor&&n.desde<=dayOffset(14)){
  rows.push({metric,observed_at:n.desde+"T00:00:00-04:00",value:n.precio,grain:"daily",source,retrieved_at:checked,details:{effective_date:n.desde,source_time:x.verificado,published_as_next:true}});
 }
}
await save("observations",rows,"metric,observed_at,grain");
await mark(metric,true,"Consulta verificada en fuente intermediaria");}
const wanted=mode==="daily"?["bcv","euro"]:mode==="all"?["bcv","euro","binance"]:["binance"];
await Promise.all([ (async()=>{try{const M=await json(MON);for(const m of wanted){try{await rate(M,m)}catch(e){await mark(m,false,String(e).slice(0,150))}}}catch(e){for(const m of wanted)await mark(m,false,String(e).slice(0,150))}})(),(async()=>{if(mode==="daily")return;try{const w=await json(WEATHER);const x=w.current;const f=w.daily;if(f?.time?.length===7){try{const rows=f.time.map((date:string,i:number)=>({forecast_date:date,high:f.temperature_2m_max[i],low:f.temperature_2m_min[i],rain_probability:f.precipitation_probability_max[i],weather_code:f.weather_code[i],retrieved_at:checked,source:"Open-Meteo"}));if(rows.every((z:any)=>Number.isFinite(z.high)&&Number.isFinite(z.low)&&Number.isFinite(z.weather_code)))await save("forecast_daily",rows,"forecast_date");}catch(e){console.error("forecast save",String(e));}}const ts=new Date(x.time+"-04:00");if(!Number.isFinite(x.temperature_2m)||!Number.isFinite(ts.getTime())||now.getTime()-ts.getTime()>3*3600000)throw Error("Clima no verificable");await save("observations",{metric:"weather",observed_at:new Date(Math.floor(ts.getTime()/3600000)*3600000).toISOString(),value:x.temperature_2m,grain:"hourly",source:"Open-Meteo",retrieved_at:checked,details:{humidity:x.relative_humidity_2m,feels:x.apparent_temperature,code:x.weather_code,source_time:x.time+"-04:00"}},"metric,observed_at,grain");await mark("weather",true,"Consulta verificada") }catch(e){await mark("weather",false,String(e).slice(0,150))}})()]);
await save("feed_status",status,"metric");
const fill=await fetch(SUPA+"/rest/v1/rpc/observatorio_fill_reference_rates",{method:"POST",headers:{apikey:KEY,Authorization:"Bearer "+KEY,"Content-Type":"application/json"},body:JSON.stringify({p_start:dayOffset(-10),p_end:dayOffset(7)}),signal:AbortSignal.timeout(20000)});
if(!fill.ok)return Response.json({status,error:"No se pudo materializar referencias diarias"},{status:500});
return Response.json({status,references:await fill.json()});});
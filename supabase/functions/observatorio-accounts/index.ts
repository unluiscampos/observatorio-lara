const URL = Deno.env.get("SUPABASE_URL")!;
const KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const DOMAIN = "observatorio-lara.example";
const validName = (u: string) => /^[a-z][a-z0-9_]{2,31}$/.test(u);
const json = (data: unknown, status = 200) => Response.json(data, {status, headers: {"Cache-Control": "no-store"}});
const headers = {"apikey": KEY, "Authorization": "Bearer " + KEY, "Content-Type": "application/json"};
async function service(path: string, method = "GET", body?: unknown) {
  return fetch(URL + "/auth/v1" + path, {method, headers, body: body === undefined ? undefined : JSON.stringify(body), signal: AbortSignal.timeout(15000)});
}
function profile(u: any) {
  const name = u.app_metadata?.observatorio_username;
  const role = u.app_metadata?.observatorio_role;
  if (typeof name !== "string" || !validName(name) || u.email !== name + "@" + DOMAIN || (role !== "user" && role !== "admin") || (role === "admin") !== (name === "admin")) return null;
  return {username: name, role, active: u.app_metadata?.observatorio_active === true};
}
async function rpc(name: string, body: unknown) {
 return fetch(URL + "/rest/v1/rpc/" + name, {method:"POST",headers,body:JSON.stringify(body),signal:AbortSignal.timeout(15000)});
}
function sessionId(jwt: string) {
 try {const raw=jwt.split(".")[1].replace(/-/g,"+").replace(/_/g,"/"); const claims=JSON.parse(atob(raw.padEnd(Math.ceil(raw.length/4)*4,"=")));return typeof claims.session_id==="string"?claims.session_id:null;}catch{return null;}
}
Deno.serve(async (req) => {
  if (req.method !== "POST") return json({error: "Método no permitido"}, 405);
  try {
    const auth = req.headers.get("Authorization") || "";
    if (!/^Bearer [^ ]+$/.test(auth)) return json({error: "Inicia sesión"}, 401);
    const r = await fetch(URL + "/auth/v1/user", {headers: {"apikey": KEY, "Authorization": auth}, signal: AbortSignal.timeout(15000)});
    if (!r.ok) return json({error: "Sesión no válida"}, 401);
    const identity=await r.json();
    const user = profile(identity);
    if (!user || !user.active) return json({error: "Cuenta inactiva o no autorizada"}, 403);
    const sid=sessionId(auth.slice(7));if(!sid)return json({error:"Sesión no válida"},401);
    const expiry=await rpc("observatorio_session_deadline",{p_user:identity.id,p_session:sid});
    if(!expiry.ok)return json({error:"No se pudo validar la sesión"},503);
    const times=await expiry.json();if(!times||!times.deadline_ms||times.deadline_ms<=times.server_ms)return json({error:"Sesión vencida. Inicia sesión nuevamente."},401);
    const raw = await req.text();
    if (raw.length > 4096) return json({error: "Solicitud demasiado grande"}, 413);
    const body = JSON.parse(raw);
    if (body.action === "me") return json({user, ...times});
    if (user.role !== "admin" || user.username !== "admin") return json({error: "Solo el administrador puede gestionar usuarios"}, 403);
    if (body.action === "create") {
      const name = typeof body.username === "string" ? body.username.trim().toLowerCase() : "";
      const password = typeof body.password === "string" ? body.password : "";
      if (!validName(name) || name === "admin") return json({error:"Usuario inválido o reservado"}, 400);
      if (password.length < 8 || password.length > 128) return json({error:"La contraseña debe tener entre 8 y 128 caracteres"}, 400);
      const created = await service("/admin/users", "POST", {email: name + "@" + DOMAIN, password, email_confirm: true, app_metadata: {observatorio_username: name, observatorio_role:"user",observatorio_active:true}});
      if (!created.ok) {
        const err = await created.json().catch(() => ({}));
        if (created.status === 422 || err.code === "email_exists" || err.error_code === "email_exists") return json({error: "El usuario ya existe o los datos no son válidos"}, 409);
        return json({error:"No se pudo crear el usuario"}, 502);
      }
      return json({user: {username:name, role:"user", active:true}}, 201);
    }
    if (body.action === "status") {
      const name=typeof body.username==="string"?body.username.trim().toLowerCase():"";
      if(!validName(name)||name==="admin"||typeof body.active!=="boolean")return json({error:"Usuario o estado inválido"},400);
      let target:any=null;
      for(let page=1;page<=100&&!target;page++){
        const res=await service("/admin/users?page="+page+"&per_page=100");if(!res.ok)return json({error:"No se pudo consultar usuarios"},502);
        const rows=(await res.json()).users||[];target=rows.find((x:any)=>profile(x)?.username===name&&profile(x)?.role==="user");if(rows.length<100)break;
      }
      if(!target)return json({error:"Usuario no encontrado"},404);
      const res=await service("/admin/users/"+target.id,"PUT",{app_metadata:{...target.app_metadata,observatorio_active:body.active},ban_duration:body.active?"none":"876000h"});
      if(!res.ok)return json({error:"No se pudo cambiar el estado"},502);
      if(!body.active){const revoke=await rpc("observatorio_revoke_normal_sessions",{p_user:target.id});if(!revoke.ok)return json({error:"Usuario inactivo; no se pudo revocar todas las sesiones. Reintenta."},502);}
      return json({user:{username:name,role:"user",active:body.active}});
    }
    if (body.action === "list") {
      const users: any[] = [];
      for (let page=1;page<=100;page++) {
        const r = await service("/admin/users?page=" + page + "&per_page=100");
        if (!r.ok) return json({error:"No se pudo consultar usuarios"}, 502);
        const data = await r.json();
        const rows = data.users || [];
        for (const row of rows) {const p = profile(row); if (p) users.push(p);}
        if (rows.length < 100) break;
      }
      return json({users:users.sort((a,b)=>a.username.localeCompare(b.username))});
    }
    return json({error:"Acción inválida"}, 400);
  } catch (_) { return json({error:"No se pudo completar la solicitud"}, 500); }
});

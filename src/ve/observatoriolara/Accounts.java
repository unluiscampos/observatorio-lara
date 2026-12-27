package ve.observatoriolara.app;
import android.content.Context;
import android.os.SystemClock;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.provider.Settings;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
final class Accounts {
 static final String ROOT="https://xuozklckfbrprsluvktm.supabase.co";
 static final long DAY=86400000L;
 private static final String ALIAS="lara_account_v1";
 private final Context context;
 private String token,refresh,username,role;
 private volatile long wallDeadline=0,elapsedDeadline=0,tokenUntil=0;
 private long savedWall=0;private int boot=-1;
 Accounts(Context c){context=c.getApplicationContext();restore();}
 private int bootCount(){try{return Settings.Global.getInt(context.getContentResolver(),"boot_count",-1);}catch(Exception e){return -1;}}
 boolean signedIn(){long wall=System.currentTimeMillis();return wallDeadline>0&&wall<wallDeadline&&wall>=savedWall-60000L&&(bootCount()!=boot||SystemClock.elapsedRealtime()<elapsedDeadline);}
 private SecretKey key()throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
  KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());return g.generateKey();
 }
 private synchronized void persist()throws Exception{
  savedWall=System.currentTimeMillis();
  JSONObject x=new JSONObject().put("token",token).put("refresh",refresh).put("username",username).put("role",role).put("wallDeadline",wallDeadline).put("elapsedDeadline",elapsedDeadline).put("tokenUntil",tokenUntil).put("savedWall",savedWall).put("boot",boot);
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
  String out=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(c.doFinal(x.toString().getBytes("UTF-8")),Base64.NO_WRAP);
  if(!context.getSharedPreferences("account_session",0).edit().putString("encrypted",out).commit())throw new IOException("No se pudo guardar la sesión");
 }
 private void restore(){
  try{String stored=context.getSharedPreferences("account_session",0).getString("encrypted","");if(stored.isEmpty())return;
   String[] p=stored.split("\\.");Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(p[0],Base64.NO_WRAP)));
   JSONObject x=new JSONObject(new String(c.doFinal(Base64.decode(p[1],Base64.NO_WRAP)),"UTF-8"));
   token=x.getString("token");refresh=x.getString("refresh");username=x.getString("username");role=x.getString("role");wallDeadline=x.getLong("wallDeadline");elapsedDeadline=x.getLong("elapsedDeadline");tokenUntil=x.getLong("tokenUntil");savedWall=x.getLong("savedWall");boot=x.getInt("boot");
   if(!signedIn())clear();
  }catch(Exception e){clear();}
 }
 synchronized void clear(){wallDeadline=0;elapsedDeadline=0;tokenUntil=0;token=null;refresh=null;username=null;role=null;context.getSharedPreferences("account_session",0).edit().remove("encrypted").commit();}
 synchronized JSONObject snapshot()throws Exception{if(!signedIn())return new JSONObject();return new JSONObject().put("username",username).put("role",role).put("active",true).put("expiresAt",wallDeadline);}
 private static class HttpFailure extends IOException {final int status;HttpFailure(int status,String message){super(message);this.status=status;}}
 private JSONObject request(String path,JSONObject body,String bearer)throws Exception{
  HttpsURLConnection c=(HttpsURLConnection)new URL(ROOT+path).openConnection();
  try{
   c.setRequestMethod("POST");c.setConnectTimeout(10000);c.setReadTimeout(12000);c.setInstanceFollowRedirects(false);c.setDoOutput(true);
   c.setRequestProperty("apikey",MainActivity.KEY);c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Accept","application/json");
   if(bearer!=null)c.setRequestProperty("Authorization","Bearer "+bearer);
   try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
   int code=c.getResponseCode();InputStream input=code>=200&&code<300?c.getInputStream():c.getErrorStream();
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();
   if(input!=null)try(InputStream in=input){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){bytes.write(buf,0,n);if(bytes.size()>1000000)throw new IOException("Respuesta demasiado grande");}}
   JSONObject data;try{data=bytes.size()==0?new JSONObject():new JSONObject(bytes.toString("UTF-8"));}catch(Exception e){data=new JSONObject();}
   if(code<200||code>=300)throw new HttpFailure(code,path.startsWith("/auth/")?"Usuario, contraseña o sesión no válida.":data.optString("error","No se pudo completar la solicitud."));
   return data;
  }finally{c.disconnect();}
 }
 private void tokens(JSONObject auth)throws Exception{
  token=auth.getString("access_token");refresh=auth.getString("refresh_token");tokenUntil=System.currentTimeMillis()+auth.optLong("expires_in",3600)*1000L-30000L;
 }
 private JSONObject me(String jwt)throws Exception{return request("/functions/v1/observatorio-accounts",new JSONObject().put("action","me"),jwt);}
 private void setDeadline(JSONObject data,boolean fresh)throws Exception{
  long remain=Math.min(DAY,data.getLong("deadline_ms")-data.getLong("server_ms"));
  if(remain<=0)throw new HttpFailure(401,"Sesión vencida");
  long proposedWall=System.currentTimeMillis()+remain,proposedElapsed=SystemClock.elapsedRealtime()+remain;
  int b=bootCount();wallDeadline=fresh?proposedWall:Math.min(wallDeadline,proposedWall);
  elapsedDeadline=fresh||b!=boot?proposedElapsed:Math.min(elapsedDeadline,proposedElapsed);boot=b;
  if(!signedIn())throw new HttpFailure(401,"Sesión vencida");
 }
 synchronized JSONObject login(String username,String password)throws Exception{
  clear();username=username.trim().toLowerCase(java.util.Locale.ROOT);
  if(!username.matches("[a-z][a-z0-9_]{2,31}")||password.length()==0||password.length()>128)throw new IOException("Usuario o contraseña inválidos.");
  try{
   JSONObject auth=request("/auth/v1/token?grant_type=password",new JSONObject().put("email",username+"@observatorio-lara.example").put("password",password),null);
   JSONObject res=me(auth.getString("access_token")),profile=res.getJSONObject("user");
   if(!username.equals(profile.getString("username"))||!profile.optBoolean("active"))throw new IOException("Cuenta inactiva o no válida.");
   this.username=username;this.role=profile.getString("role");tokens(auth);setDeadline(res,true);persist();return snapshot();
  }catch(Exception e){clear();throw e;}
 }
 synchronized JSONObject verify()throws Exception{
  if(!signedIn()){clear();return new JSONObject();}
  try{
   if(System.currentTimeMillis()>=tokenUntil){tokens(request("/auth/v1/token?grant_type=refresh_token",new JSONObject().put("refresh_token",refresh),null));persist();}
   JSONObject res=me(token),profile=res.getJSONObject("user");
   if(!profile.optBoolean("active")||!username.equals(profile.optString("username"))||!role.equals(profile.optString("role")))throw new HttpFailure(403,"Cuenta inactiva");
   setDeadline(res,false);persist();return snapshot();
  }catch(HttpFailure e){if(e.status==400||e.status==401||e.status==403){clear();throw e;}throw e;}
 }
 synchronized JSONObject manage(String action,String username,String value)throws Exception{
  if(!signedIn())throw new IOException("Inicia sesión de nuevo.");
  if(!"admin".equals(role))throw new IOException("Solo el administrador puede gestionar usuarios.");
  verify();if(!signedIn())throw new IOException("Inicia sesión de nuevo.");
  JSONObject data=new JSONObject().put("action",action);
  if("create".equals(action))data.put("username",username).put("password",value);
  if("status".equals(action))data.put("username",username).put("active","true".equals(value));
  try{return request("/functions/v1/observatorio-accounts",data,token);}
  catch(HttpFailure e){if(e.status==401){clear();}throw e;}
 }
}

package ve.observatoriolara.app;
import android.app.*;import android.content.*;import android.content.pm.*;import android.net.Uri;import android.os.Build;import android.provider.Settings;
import org.json.*;import java.net.*;import javax.net.ssl.HttpsURLConnection;import java.io.*;import java.security.*;import java.util.*;
final class Updater {
 static final String REPO="unluiscampos/observatorio-lara";
 static final String API="https://api.github.com/repos/"+REPO+"/releases/latest";
 static JSONObject latest()throws Exception{return new JSONObject(Net.get(API,null,1000000));}
 static long versionCode(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
 static int compare(String a,String b){String[] x=a.replaceFirst("^[vV]","").split("\\."),y=b.replaceFirst("^[vV]","").split("\\.");for(int i=0;i<Math.max(x.length,y.length);i++){int m=i<x.length?Integer.parseInt(x[i]):0,n=i<y.length?Integer.parseInt(y[i]):0;if(m!=n)return m>n?1:-1;}return 0;}
 static JSONObject check(Context c)throws Exception{
   JSONObject release=latest();String version=release.optString("tag_name");
   if(!version.matches("v?[0-9]+\\.[0-9]+(\\.[0-9]+)?"))throw new IOException("Tag de versión no compatible");
   String installed=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;JSONObject out=new JSONObject();out.put("installed",installed).put("version",version);
   if(compare(version,installed)<=0)return out.put("available",false);
   JSONArray assets=release.optJSONArray("assets");if(assets==null)throw new IOException("Release sin APK");
   for(int i=0;i<assets.length();i++){JSONObject a=assets.getJSONObject(i);String url=a.optString("browser_download_url"),name=a.optString("name");if(!name.toLowerCase(Locale.ROOT).endsWith(".apk")||!url.startsWith("https://github.com/"+REPO+"/releases/download/"))continue;return out.put("available",true).put("url",url).put("size",a.optLong("size")).put("digest",a.optString("digest","")).put("notes",release.optString("body",""));}
   throw new IOException("La nueva release no contiene un APK");
 }
 static boolean hostAllowed(URL u){if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null)return false;String host=u.getHost();return host.equals("github.com")||host.equals("objects.githubusercontent.com")||host.equals("release-assets.githubusercontent.com")||host.equals("github-releases.githubusercontent.com");}
 static byte[][] signers(PackageInfo p){android.content.pm.Signature[] s=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;if(s==null||s.length==0)throw new IllegalArgumentException("Sin certificado");byte[][] r=new byte[s.length][];for(int i=0;i<s.length;i++)r[i]=s[i].toByteArray();return r;}
 static void verify(Context c,File f)throws Exception{PackageManager pm=c.getPackageManager();int flag=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;PackageInfo want=pm.getPackageArchiveInfo(f.getAbsolutePath(),flag),have=pm.getPackageInfo(c.getPackageName(),flag);
   if(want==null||!c.getPackageName().equals(want.packageName)||versionCode(want)<=versionCode(have))throw new IOException("Paquete incorrecto o no es una versión nueva");
   byte[][] a=signers(want),b=signers(have);if(a.length!=b.length)throw new IOException("Firma incompatible");for(byte[] p:a){boolean equal=false;for(byte[] q:b)equal|=MessageDigest.isEqual(p,q);if(!equal)throw new IOException("Firma incompatible");}
 }
 static synchronized File download(Context c,JSONObject meta)throws Exception{
    URL u=new URL(meta.getString("url"));if(!u.toString().startsWith("https://github.com/"+REPO+"/releases/download/"))throw new IOException("Origen no permitido");
    HttpsURLConnection conn=null;File dir=new File(c.getCacheDir(),"updates");dir.mkdirs();File part=new File(dir,"pending.apk"),target=new File(dir,"observatorio-update.apk");if(part.exists())part.delete();
    try{for(int i=0;i<6;i++){if(!hostAllowed(u))throw new IOException("Origen de descarga no permitido");conn=(HttpsURLConnection)u.openConnection();conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(20000);conn.setReadTimeout(40000);conn.setRequestProperty("User-Agent","Observatorio-Lara-Android");int status=conn.getResponseCode();if(status>=300&&status<400){String loc=conn.getHeaderField("Location");conn.disconnect();conn=null;if(loc==null)throw new IOException("Redirección inválida");u=new URL(u,loc);continue;}if(status!=200)throw new IOException("Descarga HTTP "+status);break;}if(conn==null||conn.getResponseCode()!=200)throw new IOException("No se pudo descargar");long total=0;MessageDigest sha=MessageDigest.getInstance("SHA-256");try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(part)){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1){total+=n;if(total>100L*1024*1024)throw new IOException("APK demasiado grande");sha.update(buf,0,n);out.write(buf,0,n);}}
     long size=meta.optLong("size",0);if(size>0&&total!=size)throw new IOException("Descarga incompleta");String digest=meta.optString("digest");if(digest.startsWith("sha256:")){StringBuilder hex=new StringBuilder();for(byte b:sha.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));if(!digest.substring(7).equalsIgnoreCase(hex.toString()))throw new IOException("Hash no coincide");}
     verify(c,part);if(target.exists())target.delete();if(!part.renameTo(target))throw new IOException("No se pudo guardar");return target;
    }finally{if(conn!=null)conn.disconnect();if(part.exists())part.delete();}
 }
 static File obtain(Context c,JSONObject meta)throws Exception{
  File f=new File(new File(c.getCacheDir(),"updates"),"observatorio-update.apk");
  try{verify(c,f);PackageInfo pi=c.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(),0);if(compare(pi.versionName,meta.getString("version"))==0)return f;}catch(Exception ignored){}
  return download(c,meta);
 }
 static void installAutomatically(Context c,File f,String version)throws Exception{
  verify(c,f);SharedPreferences p=c.getSharedPreferences("updates",0);
  PackageInfo apk=c.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(),0);if(apk==null||compare(apk.versionName,version)!=0)throw new IOException("Versión inesperada");
  if(Build.VERSION.SDK_INT<31||(Build.VERSION.SDK_INT>=26&&!c.getPackageManager().canRequestPackageInstalls())){
   String state=Build.VERSION.SDK_INT<31?"confirmation":"permission";
   if(!version.equals(p.getString("installVersion",""))||!state.equals(p.getString("installState","")))InstallResult.notifyUser(c,new Intent(c,MainActivity.class).putExtra("update_ready",true),"APK listo; habilita la instalación de actualizaciones en Android.");
   p.edit().putString("installVersion",version).putString("installState",state).apply();return;
  }
  String state=p.getString("installState","");
  if(version.equals(p.getString("installVersion",""))&&("confirmation".equals(state)||("installing".equals(state)&&System.currentTimeMillis()-p.getLong("installAt",0)<30*60000L)))return;
  PackageInstaller installer=c.getPackageManager().getPackageInstaller();PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
  params.setAppPackageName(c.getPackageName());params.setSize(f.length());params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
  int id=installer.createSession(params);boolean committed=false;
  try(PackageInstaller.Session session=installer.openSession(id)){
   try(InputStream in=new FileInputStream(f);OutputStream out=session.openWrite("base.apk",0,f.length())){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);session.fsync(out);}
   Intent result=new Intent(c,InstallResult.class).setAction("ve.observatoriolara.app.INSTALL_RESULT");
   PendingIntent callback=PendingIntent.getBroadcast(c,id,result,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
   p.edit().putString("installVersion",version).putString("installState","installing").putLong("installAt",System.currentTimeMillis()).commit();
   session.commit(callback.getIntentSender());committed=true;
  }finally{if(!committed){installer.abandonSession(id);p.edit().remove("installVersion").remove("installAt").putString("installState","retry").apply();}}
 }
 static boolean install(Activity a)throws Exception{
   File f=new File(new File(a.getCacheDir(),"updates"),"observatorio-update.apk");verify(a,f);
   if(Build.VERSION.SDK_INT>=26&&!a.getPackageManager().canRequestPackageInstalls()){a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));return false;}
   Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(Uri.parse("content://"+a.getPackageName()+".updates/observatorio-update.apk"),"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);a.startActivity(i);return true;
 }
}

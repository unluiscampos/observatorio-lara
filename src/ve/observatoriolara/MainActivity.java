package ve.observatoriolara.app;
import android.app.Activity;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import org.json.JSONArray;
import android.os.Bundle;
import android.webkit.*;
import android.graphics.Color;
import android.view.Window;
import org.json.JSONObject;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.util.concurrent.*;
public class MainActivity extends Activity {
  private WebView web;
  private Accounts accounts;
  private final java.util.concurrent.atomic.AtomicBoolean verifyingAccount=new java.util.concurrent.atomic.AtomicBoolean();
  private final ExecutorService authWorker=Executors.newSingleThreadExecutor();
  private final java.util.concurrent.atomic.AtomicInteger accountEpoch=new java.util.concurrent.atomic.AtomicInteger();
  private volatile boolean accountActive=false;
  private boolean authorizedSettings(){return accountActive&&accounts!=null&&accounts.signedIn();}
  private void accountReply(String method,JSONObject data){callJS(method,data.toString());}
  private JSONObject accountError(Exception e){try{return new JSONObject().put("error",e instanceof java.io.IOException?e.getMessage():"No fue posible completar la operación.");}catch(Exception ignored){return new JSONObject();}}

  private JSONArray exportRows;
  private JSONObject releaseMeta;
  private volatile boolean updating=false;
  private volatile boolean checking=false;
  private ConnectivityManager.NetworkCallback connectivity;
  private boolean connected=false;
  private final ExecutorService worker=Executors.newFixedThreadPool(3);
  static final String BASE="https://xuozklckfbrprsluvktm.supabase.co/rest/v1/";
  static final String KEY="sb_publishable_6rYnBqMh6VmgSSKJB9FRKg_UzsgD35H";
  @Override public void onCreate(Bundle state){
    super.onCreate(state);accounts=new Accounts(this);accountActive=accounts.signedIn();
    getWindow().setStatusBarColor(Color.rgb(8,22,33)); getWindow().setNavigationBarColor(Color.rgb(8,22,33));
    web=new WebView(this);web.setBackgroundColor(Color.rgb(8,22,33));setContentView(web);
    WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    web.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !r.getUrl().toString().startsWith("file:///android_asset/");}
      @Override public boolean shouldOverrideUrlLoading(WebView v,String u){return !u.startsWith("file:///android_asset/");}
    });
    web.addJavascriptInterface(new Api(),"Lara");web.loadUrl("file:///android_asset/index.html");
    SyncJob.schedule(this,false);UpdateJob.schedule(this,UpdateJob.automatic(this));
    ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
    connectivity=new ConnectivityManager.NetworkCallback(){
     @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities caps){if(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))runOnUiThread(()->{if(!connected){connected=true;verifyAccount();if(web!=null)web.evaluateJavascript("window.onInternetRestored && window.onInternetRestored()",null);SyncJob.schedule(MainActivity.this,false);UpdateJob.schedule(MainActivity.this,UpdateJob.automatic(MainActivity.this),true);}});}
     @Override public void onLost(Network n){runOnUiThread(()->{connected=false;});}
    };
    try{if(Build.VERSION.SDK_INT>=24)cm.registerDefaultNetworkCallback(connectivity);else cm.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),connectivity);}catch(Exception ignored){}

  }
  private void scheduleAlerts(boolean enabled){
    JobScheduler js=(JobScheduler)getSystemService(JOB_SCHEDULER_SERVICE);
    if(enabled){JobInfo job=new JobInfo.Builder(411,new ComponentName(this,AlertJob.class)).setPeriodic(3600000L).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build();js.schedule(job);}
    else js.cancel(411);
    getSharedPreferences("alerts",MODE_PRIVATE).edit().putBoolean("enabled",enabled).apply();
    if(web!=null)web.evaluateJavascript("window.alertState && window.alertState("+enabled+")",null);
  }
  @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==410)scheduleAlerts(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED);}
  private void callJS(String method,String value){runOnUiThread(()->{if(web!=null)web.evaluateJavascript("window."+method+" && window."+method+"("+JSONObject.quote(value)+")",null);});}
  private void checkUpdate(boolean manual){if(checking||updating)return;checking=true;worker.submit(()->{try{
   synchronized(Updater.class){releaseMeta=Updater.check(this);callJS("updateResult",releaseMeta.toString());
    if(releaseMeta.optBoolean("available")&&UpdateJob.automatic(this)){File f=Updater.obtain(this,releaseMeta);Updater.installAutomatically(this,f,releaseMeta.optString("version"));String state=getSharedPreferences("updates",0).getString("installState","");if("permission".equals(state)||"confirmation".equals(state))callJS("updateReady","APK verificado. Android requiere autorización para instalar.");else callJS("updateMessage","Actualización verificada; instalación automática en segundo plano.");}
   }
  }catch(Exception e){if(manual)callJS("updateMessage","No fue posible actualizar: "+e.getMessage());}finally{checking=false;}});}
  private void downloadUpdate(){if(updating)return;if(releaseMeta==null||!releaseMeta.optBoolean("available")){checkUpdate(true);return;}updating=true;callJS("updateMessage","Descargando y verificando firma…");worker.submit(()->{try{synchronized(Updater.class){File f=Updater.obtain(this,releaseMeta);if(UpdateJob.automatic(this)){Updater.installAutomatically(this,f,releaseMeta.optString("version"));String state=getSharedPreferences("updates",0).getString("installState","");if("permission".equals(state)||"confirmation".equals(state))callJS("updateReady","APK verificado. Android requiere autorización para instalar.");else callJS("updateMessage","Instalación automática en segundo plano.");}else callJS("updateReady","APK verificado. Confirma la instalación en Android.");}}catch(Exception e){callJS("updateMessage","Actualización no instalada: "+e.getMessage());}finally{updating=false;}});}
  private void installUpdate(){try{if(!Updater.install(this))callJS("updateReady","Permite instalar aplicaciones desde este origen, vuelve y toca Instalar.");}catch(Exception e){callJS("updateMessage",String.valueOf(e.getMessage()));}}
  @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=430||result!=RESULT_OK||data==null||data.getData()==null||exportRows==null)return;final JSONArray rows=exportRows;exportRows=null;final Uri u=data.getData();worker.submit(()->{try(OutputStream out=getContentResolver().openOutputStream(u)){if(out==null)throw new IOException("No se pudo abrir el archivo");Xlsx.write(out,rows);callJS("exportMessage","Excel guardado correctamente ("+rows.length()+" registros).");}catch(Exception e){callJS("exportMessage","No se pudo exportar: "+e.getMessage());}});}
  private boolean networkAvailable(){
    try{ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);Network n=cm.getActiveNetwork();NetworkCapabilities caps=cm.getNetworkCapabilities(n);return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);}catch(Exception e){return false;}
  }
  private void verifyAccount(){
    if(accounts==null||!accounts.signedIn()||!networkAvailable()||!verifyingAccount.compareAndSet(false,true))return;
    int generation=accountEpoch.get();
    authWorker.submit(()->{try{JSONObject status=accounts.verify();if(accountEpoch.get()==generation){accountActive=accounts.signedIn();accountReply("accountSessionResult",status);}}
      catch(Exception e){if(accountEpoch.get()==generation&&!accounts.signedIn()){accountActive=false;try{accountReply("accountSessionResult",new JSONObject().put("error","Cuenta inactiva o sesión vencida."));}catch(Exception ignored){}}}
      finally{verifyingAccount.set(false);}});
  }
  public class Api {
    @JavascriptInterface public void accountCheck(){verifyAccount();}
    @JavascriptInterface public void accountRestore(){int gen=accountEpoch.get();authWorker.submit(()->{try{
      JSONObject status=networkAvailable()&&accounts.signedIn()?accounts.verify():accounts.snapshot();
      if(accountEpoch.get()==gen){accountActive=accounts.signedIn();accountReply("accountSessionResult",status);}
     }catch(Exception e){if(accountEpoch.get()==gen){try{accountActive=accounts.signedIn();if(accountActive)accountReply("accountSessionResult",accounts.snapshot());else accountReply("accountSessionResult",new JSONObject().put("error","Cuenta inactiva o sesión vencida."));}catch(Exception ignored){}}}});}

    @JavascriptInterface public void accountLogin(String username,String password){
      int generation=accountEpoch.incrementAndGet();accountActive=false;
      authWorker.submit(()->{try{JSONObject user=accounts.login(username,password);if(accountEpoch.get()!=generation){accounts.clear();return;}accountActive=true;accountReply("accountLoginResult",user);}
        catch(Exception e){if(accountEpoch.get()==generation){accountActive=false;accountReply("accountLoginResult",accountError(e));}}});
    }
    @JavascriptInterface public void accountLogout(){accountEpoch.incrementAndGet();accountActive=false;authWorker.submit(accounts::clear);}
    @JavascriptInterface public boolean accountSignedIn(){return authorizedSettings();}
    @JavascriptInterface public void accountManage(String action,String username,String password){
      int generation=accountEpoch.get();
      authWorker.submit(()->{try{if(!authorizedSettings()||(!"list".equals(action)&&!"create".equals(action)&&!"status".equals(action)))throw new IOException("Inicia sesión de nuevo.");
        JSONObject data=accounts.manage(action,username,password);
        if(accountEpoch.get()==generation){data.put("action",action);accountReply("accountManageResult",data);}
      }catch(Exception e){if(accountEpoch.get()==generation){accountReply("accountManageResult",accountError(e));}}});
    }

    @JavascriptInterface public void checkUpdate(boolean manual){runOnUiThread(()->MainActivity.this.checkUpdate(manual));}
    @JavascriptInterface public void downloadUpdate(){runOnUiThread(()->MainActivity.this.downloadUpdate());}
    @JavascriptInterface public void installUpdate(){runOnUiThread(()->MainActivity.this.installUpdate());}
    @JavascriptInterface public boolean automaticUpdates(){return UpdateJob.automatic(MainActivity.this);}
    @JavascriptInterface public void automaticUpdates(boolean on){getSharedPreferences("updates",0).edit().putBoolean("auto",on).apply();runOnUiThread(()->{UpdateJob.schedule(MainActivity.this,on,on);if(on&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},441);});}
    @JavascriptInterface public String cachedSnapshot(){return getSharedPreferences("sync",0).getString("snapshot","");}
    @JavascriptInterface public boolean installAuthorized(){return Build.VERSION.SDK_INT<26||getPackageManager().canRequestPackageInstalls();}
    @JavascriptInterface public void authorizeInstall(){runOnUiThread(()->{if(Build.VERSION.SDK_INT>=26&&!getPackageManager().canRequestPackageInstalls())startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));});}
    @JavascriptInterface public String alertConfig(){SharedPreferences p=getSharedPreferences("alerts",0);try{return new JSONObject().put("bcv",p.getBoolean("bcv_enabled",true)).put("euro",p.getBoolean("euro_enabled",true)).put("binance",p.getBoolean("binance_enabled",true)).put("bcvPct",p.getFloat("bcv_pct",1)).put("euroPct",p.getFloat("euro_pct",1)).put("binancePct",p.getFloat("binance_pct",1)).toString();}catch(Exception e){return "{}";}}
    @JavascriptInterface public void saveAlertConfig(String json){if(!authorizedSettings()){callJS("alertConfigSaved","Inicia sesión para modificar ajustes.");return;}try{JSONObject j=new JSONObject(json);SharedPreferences.Editor e=getSharedPreferences("alerts",0).edit();for(String m:new String[]{"bcv","euro","binance"}){e.putBoolean(m+"_enabled",j.optBoolean(m,true));float p=(float)j.optDouble(m+"Pct",1);e.putFloat(m+"_pct",Math.max(.1f,Math.min(100,p)));}e.apply();callJS("alertConfigSaved","Preferencias guardadas");}catch(Exception e){callJS("alertConfigSaved","Configuración inválida");}}
    @JavascriptInterface public void exportXlsx(String json,String name){worker.submit(()->{try{JSONArray a=new JSONArray(json);if(a.length()==0||a.length()>30000)throw new IOException("Cantidad de registros inválida");exportRows=a;runOnUiThread(()->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");i.putExtra(Intent.EXTRA_TITLE,name.replaceAll("[^A-Za-z0-9_.-]","_")+".xlsx");startActivityForResult(i,430);});}catch(Exception e){callJS("exportMessage",e.getMessage());}});}
    @JavascriptInterface public boolean alertsEnabled(){return getSharedPreferences("alerts",MODE_PRIVATE).getBoolean("enabled",false);}
    @JavascriptInterface public void alerts(final boolean on){if(!authorizedSettings()){callJS("alertConfigSaved","Inicia sesión para modificar ajustes.");return;}runOnUiThread(new Runnable(){public void run(){if(on&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},410);}else scheduleAlerts(on);}});}

    @JavascriptInterface public void request(final String id,final String path){
      worker.submit(new Runnable(){public void run(){
        String data="",err="";
        try{
          if(!path.matches("^(latest_observations|monthly_observations|feed_status|observations|forecast_daily)\\?[A-Za-z0-9%&=,._~:+()*!-]{1,1600}$"))throw new IOException("Consulta inválida");
          HttpsURLConnection c=(HttpsURLConnection)new URL(BASE+path).openConnection();
          c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestProperty("apikey",KEY);c.setRequestProperty("Accept","application/json");c.setInstanceFollowRedirects(false);
          int code=c.getResponseCode(); if(code!=200&&code!=206)throw new IOException("Servidor HTTP "+code);
          InputStream is=c.getInputStream(); ByteArrayOutputStream os=new ByteArrayOutputStream(); byte[] b=new byte[8192];int n;
          while((n=is.read(b))!=-1){os.write(b,0,n);if(os.size()>3000000)throw new IOException("Respuesta muy grande");}is.close();c.disconnect();data=os.toString("UTF-8");if(path.startsWith("latest_observations?"))WidgetJob.updateFromApp(MainActivity.this,data);
        }catch(Exception ex){err=ex.getMessage()==null?"Error de conexión":ex.getMessage();}
        final String js="window.receive("+JSONObject.quote(id)+","+JSONObject.quote(data)+","+JSONObject.quote(err)+")";
        runOnUiThread(new Runnable(){public void run(){if(web!=null)web.evaluateJavascript(js,null);}});
      }});
    }
  }
  @Override protected void onResume(){super.onResume();verifyAccount();if(web!=null)web.evaluateJavascript("window.onResume && window.onResume()",null);WidgetJob.schedule(this,false);SyncJob.schedule(this,false);UpdateJob.schedule(this,UpdateJob.automatic(this));}
  @Override protected void onDestroy(){if(connectivity!=null)try{((ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(connectivity);}catch(Exception ignored){}accountActive=false;authWorker.shutdownNow();worker.shutdownNow(); if(web!=null){web.destroy();web=null;}super.onDestroy();}
}

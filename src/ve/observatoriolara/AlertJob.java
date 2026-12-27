package ve.observatoriolara.app;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import android.graphics.Color;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import org.json.*;
public class AlertJob extends JobService {
  private volatile boolean stopped=false;
  @Override public boolean onStartJob(final JobParameters params){
    stopped=false;
    new Thread(new Runnable(){public void run(){try{
      SharedPreferences prefs=getSharedPreferences("alerts",MODE_PRIVATE);
      if(!prefs.getBoolean("enabled",false))return;
      HttpsURLConnection c=(HttpsURLConnection)new URL(MainActivity.BASE+"latest_observations?select=metric,value&limit=4").openConnection();
      c.setRequestProperty("apikey",MainActivity.KEY);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);
      if(c.getResponseCode()!=200)return;InputStream i=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=i.read(buf))!=-1)b.write(buf,0,n);i.close();c.disconnect();
      JSONArray arr=new JSONArray(b.toString("UTF-8"));SharedPreferences.Editor ed=prefs.edit();StringBuilder msg=new StringBuilder();
      for(int j=0;j<arr.length();j++){JSONObject x=arr.getJSONObject(j);String m=x.getString("metric");if(m.equals("weather"))continue;float v=(float)x.getDouble("value"),old=prefs.getFloat(m,0);if(prefs.getBoolean(m+"_enabled",true)&&old>0&&Math.abs(v/old-1)>=prefs.getFloat(m+"_pct",1)/100.0){if(msg.length()>0)msg.append(" · ");msg.append(m.equals("bcv")?"USD BCV":m.equals("euro")?"EUR BCV":"USDT").append(" ").append(String.format(java.util.Locale.getDefault(),"%+.1f%%",(v/old-1)*100));}ed.putFloat(m,v);}
      if(!stopped){ed.apply();if(msg.length()>0&&prefs.getBoolean("enabled",false))notifyChange(msg.toString());}
    }catch(Exception e){}finally{if(!stopped)jobFinished(params,false);}}}).start();return true;
  }
  private void notifyChange(String msg){
    NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel("rates","Cambios de cotización",NotificationManager.IMPORTANCE_DEFAULT));
    PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    Notification.Builder nb=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"rates"):new Notification.Builder(this);
    nm.notify(412,nb.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Observatorio Lara · cambio de tasa").setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setContentIntent(pi).setAutoCancel(true).build());
  }
  @Override public boolean onStopJob(JobParameters p){stopped=true;return true;}
}

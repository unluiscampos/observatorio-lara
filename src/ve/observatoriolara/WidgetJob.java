package ve.observatoriolara.app;
import android.app.*;
import android.app.job.*;
import android.appwidget.*;
import android.content.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.text.*;
public class WidgetJob extends JobService {
 static final String REFRESH="ve.observatoriolara.app.WIDGET_REFRESH";
 static boolean exists(Context c){AppWidgetManager m=AppWidgetManager.getInstance(c);return m.getAppWidgetIds(new ComponentName(c,MarketWidget.class)).length+m.getAppWidgetIds(new ComponentName(c,WeatherWidget.class)).length>0;}
 static void schedule(Context c,boolean immediate){JobScheduler js=(JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);if(!exists(c)){js.cancel(421);js.cancel(422);return;}boolean scheduled=false;for(JobInfo job:js.getAllPendingJobs())if(job.getId()==421)scheduled=true;if(!scheduled)js.schedule(new JobInfo.Builder(421,new ComponentName(c,WidgetJob.class)).setPeriodic(3600000L).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());if(immediate)js.schedule(new JobInfo.Builder(422,new ComponentName(c,WidgetJob.class)).setOverrideDeadline(5000).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());}
 static String fmt(double d,int precision){if(!Double.isFinite(d))return "—";return String.format(new Locale("es","VE"),"%."+precision+"f",d);}
 static void render(Context c,JSONArray a,boolean fresh)throws Exception{Map<String,JSONObject> map=new HashMap<>();for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);map.put(j.getString("metric"),j);}JSONObject b=map.get("bcv"),e=map.get("euro"),u=map.get("binance"),w=map.get("weather");
  AppWidgetManager am=AppWidgetManager.getInstance(c);PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  for(Class<?> cl:new Class<?>[]{MarketWidget.class,WeatherWidget.class}){boolean market=cl==MarketWidget.class;RemoteViews rv=new RemoteViews(c.getPackageName(),market?R.layout.widget_market:R.layout.widget_weather);
   rv.setTextViewText(R.id.widget_values,market?"USD  Bs. "+fmt(b==null?Double.NaN:b.optDouble("value"),2)+"\nEUR  Bs. "+fmt(e==null?Double.NaN:e.optDouble("value"),2)+"\nUSDT  Bs. "+fmt(u==null?Double.NaN:u.optDouble("value"),2):fmt(w==null?Double.NaN:w.optDouble("value"),1)+" °C");
   SimpleDateFormat f=new SimpleDateFormat("dd/MM HH:mm",new Locale("es","VE"));f.setTimeZone(TimeZone.getTimeZone("America/Caracas"));rv.setTextViewText(R.id.widget_stamp,fresh?"Consulta "+f.format(new Date()):"Sin conexión · abre la app");
   Intent refresh=new Intent(c,cl).setAction(REFRESH);rv.setOnClickPendingIntent(R.id.widget_root,open);rv.setOnClickPendingIntent(R.id.widget_refresh,PendingIntent.getBroadcast(c,market?423:424,refresh,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));am.updateAppWidget(new ComponentName(c,cl),rv);
  }
 }
 static void updateFromApp(Context c,String json){try{JSONArray a=new JSONArray(json);c.getSharedPreferences("widget",0).edit().putString("cache",json).apply();render(c,a,true);}catch(Exception ignored){}}
 @Override public boolean onStartJob(final JobParameters p){new Thread(()->{try{String data=Net.get(MainActivity.BASE+"latest_observations?select=*&limit=4",MainActivity.KEY,3000000);updateFromApp(this,data);}catch(Exception e){try{render(this,new JSONArray(getSharedPreferences("widget",0).getString("cache","[]")),false);}catch(Exception ignored){}}finally{jobFinished(p,false);}}).start();return true;}
 @Override public boolean onStopJob(JobParameters p){return true;}
}

package ve.observatoriolara.app;
import android.app.job.*;import android.content.*;import org.json.*;import java.text.*;import java.util.*;
/** Persistent, network-constrained work remains pending while offline. */
public class SyncJob extends JobService {
 static final int ID=450; static final long HOUR=3600000L;
 static void schedule(Context c,boolean immediate){
  JobScheduler j=(JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);
  for(JobInfo job:j.getAllPendingJobs())if(job.getId()==ID||job.getId()==ID+1)return;
  enqueue(c,ID,immediate);
 }
 static void enqueue(Context c,int id,boolean immediate){
  JobScheduler j=(JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);
  long now=System.currentTimeMillis(),last=c.getSharedPreferences("sync",0).getLong("last",0);
  // Run at the next hour boundary, or immediately if a scheduled hour was missed.
  long next=last==0?0:(last/HOUR+1)*HOUR;
  long delay=immediate?0:Math.max(0,next-now);
  j.schedule(new JobInfo.Builder(id,new ComponentName(c,SyncJob.class)).setMinimumLatency(delay).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setBackoffCriteria(30000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
 }
 static String get(String path)throws Exception{return Net.get(MainActivity.BASE+path,MainActivity.KEY,3000000);}
 static String iso(){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",Locale.US);f.setTimeZone(TimeZone.getTimeZone("UTC"));return f.format(new Date());}
 private volatile boolean stopped;
 @Override public boolean onStartJob(JobParameters p){stopped=false;new Thread(()->{
  boolean ok=false;
  try{
   JSONArray a=new JSONArray(get("latest_observations?select=*&limit=4")),b=new JSONArray(get("feed_status?select=*&limit=4")),m=new JSONArray(get("monthly_observations?select=*&month=gte.2025-01&order=month.desc&limit=1000"));
   SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);f.setTimeZone(TimeZone.getTimeZone("America/Caracas"));
   JSONArray forecast=new JSONArray(get("forecast_daily?select=*&forecast_date=gte."+f.format(new Date())+"&order=forecast_date.asc&limit=7"));
   JSONObject latest=new JSONObject(),statuses=new JSONObject();for(int i=0;i<a.length();i++){JSONObject x=a.getJSONObject(i);latest.put(x.getString("metric"),x);}for(int i=0;i<b.length();i++){JSONObject x=b.getJSONObject(i);statuses.put(x.getString("metric"),x);}
   if(stopped)return;
   JSONObject snap=new JSONObject().put("latest",latest).put("statuses",statuses).put("monthly",m).put("forecastRows",forecast).put("at",iso());
   getSharedPreferences("sync",0).edit().putString("snapshot",snap.toString()).putLong("last",System.currentTimeMillis()).apply();
   WidgetJob.updateFromApp(this,a.toString());ok=true;
  }catch(Exception ignored){}finally{if(!stopped){final boolean success=ok;new android.os.Handler(getMainLooper()).post(()->{if(success)enqueue(this,p.getJobId()==ID?ID+1:ID,false);jobFinished(p,!success);});}}
 }).start();return true;}
 @Override public boolean onStopJob(JobParameters p){stopped=true;return true;}
}

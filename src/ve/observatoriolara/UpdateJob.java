package ve.observatoriolara.app;
import android.app.job.*;import android.content.*;import org.json.JSONObject;import java.io.File;
public class UpdateJob extends JobService {
 static final int ID=440,IMMEDIATE=442;static final long INTERVAL=15*60000L;
 static boolean automatic(Context c){return c.getSharedPreferences("updates",0).getBoolean("auto",true);}
 static void schedule(Context c,boolean on){schedule(c,on,false);}
 static void schedule(Context c,boolean on,boolean immediate){
  JobScheduler j=(JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);if(!on){j.cancel(ID);j.cancel(ID+1);j.cancel(IMMEDIATE);return;}
  for(JobInfo job:j.getAllPendingJobs())if(job.getId()==ID&&job.isPeriodic())j.cancel(ID); // migrate v2.1 schedule
  int id=immediate?IMMEDIATE:ID;
  for(JobInfo job:j.getAllPendingJobs())if(job.getId()==id||(!immediate&&job.getId()==ID+1))return;
  enqueue(c,id,immediate);
 }
 static void enqueue(Context c,int id,boolean immediate){
  JobScheduler j=(JobScheduler)c.getSystemService(JOB_SCHEDULER_SERVICE);
  long last=c.getSharedPreferences("updates",0).getLong("checked",0);
  long delay=immediate?0:Math.max(0,last+INTERVAL-System.currentTimeMillis());
  j.schedule(new JobInfo.Builder(id,new ComponentName(c,UpdateJob.class)).setMinimumLatency(delay).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setBackoffCriteria(30000,JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
 }
 private volatile boolean stopped;
 @Override public boolean onStartJob(JobParameters p){stopped=false;new Thread(()->{boolean ok=false;try{
  if(!automatic(this)){ok=true;return;}
  synchronized(Updater.class){
   JSONObject m=Updater.check(this);if(!stopped&&m.optBoolean("available")&&automatic(this)){
    File f=Updater.obtain(this,m);if(!stopped&&automatic(this))Updater.installAutomatically(this,f,m.optString("version"));
   }
   if(!stopped)getSharedPreferences("updates",0).edit().putLong("checked",System.currentTimeMillis()).apply();ok=true;
  }
 }catch(Exception ignored){}finally{if(!stopped){final boolean success=ok;new android.os.Handler(getMainLooper()).post(()->{if(success&&automatic(this)){if(p.getJobId()==IMMEDIATE)schedule(this,true,false);else enqueue(this,p.getJobId()==ID?ID+1:ID,false);}jobFinished(p,!success);});}}}).start();return true;}
 @Override public boolean onStopJob(JobParameters p){stopped=true;return true;}
}

package ve.observatoriolara.app;
import android.app.*;import android.content.*;import android.content.pm.PackageInstaller;import android.os.Build;
public class InstallResult extends BroadcastReceiver {
 @Override public void onReceive(Context c,Intent i){
  if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())){c.getSharedPreferences("updates",0).edit().remove("installVersion").remove("installAt").remove("installState").apply();SyncJob.schedule(c,true);UpdateJob.schedule(c,UpdateJob.automatic(c));return;}
  int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);SharedPreferences p=c.getSharedPreferences("updates",0);
  if(status==PackageInstaller.STATUS_SUCCESS){p.edit().remove("installVersion").remove("installAt").remove("installState").apply();return;}
  if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
   p.edit().putString("installState","confirmation").apply();
   Intent confirm=i.getParcelableExtra(Intent.EXTRA_INTENT);
   if(confirm!=null)notifyUser(c,confirm,"Android requiere confirmar la instalación. Toca para continuar.");
  }else{p.edit().remove("installVersion").remove("installAt").putString("installState","retry").apply();}
 }
 static void notifyUser(Context c,Intent intent,String message){
  try{NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(new NotificationChannel("updates","Actualizaciones",NotificationManager.IMPORTANCE_DEFAULT));
  PendingIntent pi=PendingIntent.getActivity(c,440,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder n=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,"updates"):new Notification.Builder(c);
  nm.notify(440,n.setContentTitle("Observatorio Lara").setContentText(message).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentIntent(pi).setAutoCancel(true).build());}catch(Exception ignored){}
 }
}

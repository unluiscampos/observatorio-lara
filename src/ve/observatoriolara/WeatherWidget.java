package ve.observatoriolara.app;
import android.appwidget.*;import android.content.*;
public class WeatherWidget extends AppWidgetProvider {
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] i){WidgetJob.schedule(c,true);}
 @Override public void onDisabled(Context c){WidgetJob.schedule(c,false);}
 @Override public void onReceive(Context c,Intent i){super.onReceive(c,i);if(WidgetJob.REFRESH.equals(i.getAction()))WidgetJob.schedule(c,true);}
}

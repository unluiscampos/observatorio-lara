package ve.observatoriolara.app;
import java.net.*;import javax.net.ssl.HttpsURLConnection;import java.io.*;
final class Net{
 static String get(String url,String key,int max)throws Exception{HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();try{c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);if(key!=null)c.setRequestProperty("apikey",key);c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","Observatorio-Lara-Android");int code=c.getResponseCode();if(code!=200&&code!=206)throw new IOException("HTTP "+code);try(InputStream i=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] x=new byte[8192];int n;while((n=i.read(x))!=-1){b.write(x,0,n);if(b.size()>max)throw new IOException("Respuesta demasiado grande");}return b.toString("UTF-8");}}finally{c.disconnect();}}
}

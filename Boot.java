package ci.shaman.retrouver;
import android.content.*;
public class Boot extends BroadcastReceiver{
 public void onReceive(Context c,Intent i){
  if(Api.p(c).contains("dev"))try{c.startForegroundService(new Intent(c,Svc.class));}catch(Exception e){}
 }}

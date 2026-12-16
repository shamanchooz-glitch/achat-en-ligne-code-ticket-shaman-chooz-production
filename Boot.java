package ci.shaman.retrouver;
import android.content.*;
public class Boot extends BroadcastReceiver{
 public void onReceive(Context c,Intent i){
  if(Api.p(c).contains("dev")&&(android.os.Build.VERSION.SDK_INT<29||c.checkSelfPermission("android.permission.ACCESS_BACKGROUND_LOCATION")==0))try{c.startForegroundService(new Intent(c,Svc.class));}catch(Exception e){}
 }}

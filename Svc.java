package ci.shaman.retrouver;
import android.app.*; import android.app.admin.DevicePolicyManager; import android.content.*; import android.location.*; import android.media.*; import android.os.*;
import android.net.*; import android.telephony.*; import java.util.List; import java.util.ArrayList;
import android.speech.tts.TextToSpeech; import android.speech.tts.UtteranceProgressListener; import java.util.Locale;
import org.json.*;
public class Svc extends Service implements LocationListener{
 volatile boolean run; volatile Location loc; Location sent; MediaPlayer mp; ToneGenerator tg; PowerManager.WakeLock wl;
 static volatile boolean essaiEcran; PowerManager.WakeLock ecran;
 volatile boolean sonne; boolean essai,ttsOk; TextToSpeech tts; long ecranT;
 Handler ui=new Handler(Looper.getMainLooper()); Runnable quiet=this::finEssai, suite=this::cycle, finSirene=this::finSirene;
 public IBinder onBind(Intent i){return null;}
 public void onLocationChanged(Location l){if(loc==null||l.getTime()-loc.getTime()>60000||l.getAccuracy()<=loc.getAccuracy())loc=l;}
 public void onProviderEnabled(String s){} public void onProviderDisabled(String s){} public void onStatusChanged(String s,int a,Bundle b){}
 Notification note(String text){
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("s","Suivi",NotificationManager.IMPORTANCE_LOW));
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
  return new Notification.Builder(this,"s").setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("SHAMAN CHOOZ TOTALE VISION : suivi actif")
   .setContentText(text).setContentIntent(open).setOngoing(true).build();
 }
 public int onStartCommand(Intent i,int f,int id){
  if(Build.VERSION.SDK_INT>=29)startForeground(1,note("Position envoyée à votre compte"),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
  else startForeground(1,note("Position envoyée à votre compte"));
  if(i!=null&&"test".equals(i.getAction()))ring(true);
  if(!run){run=true;
   /* Alarme encore active (service relancé par Android, ou téléphone redémarré) : elle reprend, et ne s'arrête que sur ordre du téléphone qui a lancé la recherche. */
   if(Api.p(this).getBoolean("ringOn",false))ring(false);
   registerReceiver(new BroadcastReceiver(){public void onReceive(Context c,Intent i){if(getResultCode()==Activity.RESULT_OK)Api.p(c).edit().putLong("smsT",System.currentTimeMillis()).apply();}},new IntentFilter("ci.shaman.SMS_SENT"),Build.VERSION.SDK_INT>=33?4:0);
   registerReceiver(new BroadcastReceiver(){public void onReceive(Context c,Intent i){urgence();}},new IntentFilter(Intent.ACTION_SHUTDOWN));
   LocationManager lm=getSystemService(LocationManager.class);
   for(String s:new String[]{"gps","network"})try{lm.requestLocationUpdates(s,30000,0,this,Looper.getMainLooper());}catch(Exception e){}
   wl=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"shaman:suivi");wl.acquire();
   new Thread(()->{int m=0;boolean etait=false;for(int n=0;run;n++){
    try{alerteSms(n);}catch(Exception e){say("SMS : "+e.getMessage());}
    SharedPreferences pp=Api.p(this);boolean vite=(!pp.getBoolean("ok",false)&&System.currentTimeMillis()-pp.getLong("actAt",0)<1800000)||pp.getBoolean("lost",false)||Math.abs(System.currentTimeMillis()-pp.getLong("askAt",0))<600000;
    /* Repère rapide : un ordre de recherche est détecté en 1 minute au lieu de 5, par une lecture minuscule qui n'alourdit presque pas le quota. */
    boolean neuf=false;
    if((!vite||sonne)&&pp.getBoolean("ok",false))try{
     String kk=Api.rt("p/"+pp.getString("uid","")+"/"+pp.getString("dev","")+"/k",null,pp.getString("idtok","")).optString("v","null");
     neuf=!kk.equals(pp.getString("kvu",""));if(neuf)pp.edit().putString("kvu",kk).apply();
    }catch(Exception e){}
    if(n%20==0||neuf||(vite&&(!sonne||n%3==0)))try{tick(m++);}catch(Exception e){say("Erreur : "+e.getMessage());}
    boolean viteA=pp.getBoolean("lost",false)||Math.abs(System.currentTimeMillis()-pp.getLong("askAt",0))<600000;
    if(viteA&&!etait)grabFix();
    if(actif(this)&&System.currentTimeMillis()-ecranT>=4000){ecranT=System.currentTimeMillis();ui.post(this::ecranPerdu);}
    etait=viteA;
    SystemClock.sleep(sonne?5000:15000);}}).start();
  }
  return START_STICKY;
 }
 void tick(int n)throws Exception{
  SharedPreferences p=Api.p(this);String dev=p.getString("dev",null);if(dev==null){stopSelf();return;}
  boolean ok=p.getBoolean("ok",false);if(!ok&&n%4!=0)return;
  String t=Api.token(this),path="/find_devices/"+dev;p.edit().putString("idtok",t).apply();
  if(n%(ok?36:4)==0)try{JSONObject f,d=Api.http(Api.URLB+Api.ROOT+path,null,null,t,false);f=d.getJSONObject("fields");ok=f.has("valide")&&f.getJSONObject("valide").optBoolean("booleanValue");p.edit().putBoolean("ok",ok).apply();}
  catch(Api.Err e){say("Serveur : "+e.getMessage());if(e.code==403||e.code==404){p.edit().remove("dev").apply();stopSelf();}return;}
  if(!ok){say("En attente de validation par l'administrateur");getSystemService(NotificationManager.class).notify(1,note("En attente de validation"));return;}
  boolean lost=false,asked=false;
  String chemin="p/"+p.getString("uid","")+"/"+dev;
  /* Économie : on ne lit que « k » (quelques octets). L'état complet n'est lu que si un ordre a été donné. */
  String k=Api.rt(chemin+"/k",null,t).optString("v","null");
  if(!k.equals(p.getString("k",""))){
   JSONObject s=Api.rt(chemin,null,t);long r=s.optLong("ringAt"),fd=s.optLong("found");
   boolean etaitVerrou=p.getBoolean("locked",false),maintenantVerrou=s.optLong("lockAt")>fd;
   p.edit().putString("k",k).putBoolean("lost",s.optBoolean("lost")).putBoolean("locked",maintenantVerrou).putString("lmsg",s.optString("lostMsg")).putString("rmsg",s.optString("msg")).putLong("askAt",s.optLong("askAt")).putLong("found",fd).apply();
   /* ringAt = heure de l'ordre « alarme activée » ; ringAt = 0 (ou « retrouvé » plus récent) = alarme coupée par le téléphone qui a lancé la recherche. */
   if(r==0||fd>=r){p.edit().putLong("ring",0).apply();ui.post(this::arret);}
   else if(r!=p.getLong("ring",0)){p.edit().putLong("ring",r).apply();if(Math.abs(System.currentTimeMillis()-r)<86400000L)ui.post(()->ring(false));}
   if(maintenantVerrou&&!etaitVerrou)ui.post(this::verrouiller);
  }
  lost=p.getBoolean("lost",false);asked=Math.abs(System.currentTimeMillis()-p.getLong("askAt",0))<600000;
  getSystemService(NotificationManager.class).notify(1,note(lost?"Téléphone déclaré perdu. "+p.getString("lmsg",""):asked?"Recherche de ce téléphone en cours":"Position envoyée à votre compte"));
  long last=p.getLong("ring",0);say("Connexion OK. Dernier ordre de sonnerie : "+(last==0?"aucun":hour(last)));
  Location l=loc;
  String num=numero();
  /* Économie du quota : toutes les 15 min, ou tout de suite si perdu, recherché, déplacé ou puce changée. */
  if(l!=null&&(lost||asked||sent==null||l.distanceTo(sent)>Math.max(150,l.getAccuracy()*2)||n%3==0||!num.equals(p.getString("envoye","")))){
   int bat=getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
   Api.rt(chemin,new JSONObject().put("lat",l.getLatitude()).put("lng",l.getLongitude()).put("acc",(double)l.getAccuracy()).put("bat",bat).put("ts",l.getTime()).toString(),t);
   if(System.currentTimeMillis()-p.getLong("vu",0)>10800000){Api.patch(path,t,"lastSeen",System.currentTimeMillis());p.edit().putLong("vu",System.currentTimeMillis()).apply();}
   extras(chemin,t,l);
   sent=l;p.edit().putString("envoye",num).apply();
  }
 }
 /* Vrai tant qu'une recherche n'a pas été arrêtée par le déclencheur, l'administrateur ou le propriétaire. */
 static boolean actif(Context c){SharedPreferences p=Api.p(c);return essaiEcran||p.getBoolean("ringOn",false)||p.getBoolean("lost",false)||p.getBoolean("locked",false);}
 /* Rallume l'écran et remet le message rouge s'il n'est pas visible. */
 void ecranPerdu(){
  if(!actif(this))return;
  allumer();
  if(!Main.LockActivity.visible){afficher();
   try{startActivity(new Intent(this,Main.LockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(Exception e){say("Affichage impossible : "+e.getMessage());}}
 }
 @SuppressWarnings("deprecation")
 void allumer(){try{
  if(ecran==null){ecran=getSystemService(PowerManager.class).newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK|PowerManager.ACQUIRE_CAUSES_WAKEUP,"shaman:ecran");ecran.setReferenceCounted(false);}
  ecran.acquire(60000);
 }catch(Exception e){}}
 void eteindre(){try{if(ecran!=null&&ecran.isHeld())ecran.release();}catch(Exception e){}}
 /* Ordre « perdu / verrouiller » : verrouillage UNE seule fois (si autorisé), puis sonnerie et écran rouge allumé. */
 void verrouiller(){
  try{DevicePolicyManager dpm=getSystemService(DevicePolicyManager.class);
   if(dpm!=null&&dpm.isAdminActive(new ComponentName(this,Main.AdminRx.class)))dpm.lockNow();}catch(Exception e){}
  if(!sonne)ring(false);
  ui.postDelayed(this::ecranPerdu,1000);
 }
 /* Dès qu'une recherche démarre : une position fraîche tout de suite, sans attendre le prochain relevé programmé (jusqu'à 30 s sinon). */
 void grabFix(){try{LocationManager lm=getSystemService(LocationManager.class);
  for(String s:new String[]{"gps","network"})try{lm.requestSingleUpdate(s,this,Looper.getMainLooper());}catch(Exception e){}
 }catch(Exception e){}}
 /* Dernier geste juste avant l'extinction : tente d'envoyer la dernière position connue avec le jeton déjà en poche (pas de nouvelle connexion). Quelques secondes à peine, et pas garanti sur tous les téléphones. */
 void urgence(){try{
  SharedPreferences p=Api.p(this);String dev=p.getString("dev",null),t=p.getString("idtok","");Location l=loc;
  if(dev==null||l==null||t.isEmpty()||!p.getBoolean("ok",false))return;
  Api.rt("p/"+p.getString("uid","")+"/"+dev,new JSONObject().put("lat",l.getLatitude()).put("lng",l.getLongitude()).put("acc",(double)l.getAccuracy()).put("ts",l.getTime()).put("eteint",true).toString(),t);
 }catch(Exception e){}}
 /* Envoyé à part : si les règles Firestore ne sont pas à jour, la position passe quand même. */
 void extras(String path,String t,Location l){try{
  SharedPreferences p=Api.p(this);if(!p.getBoolean("infos",false))return;
  String num=numero(),net="aucun";TelephonyManager tel=getSystemService(TelephonyManager.class);
  try{num=tel.getLine1Number();}catch(SecurityException e){}
  if(num==null||num.isEmpty())num=p.getString("num","");
  ConnectivityManager cm=getSystemService(ConnectivityManager.class);
  NetworkCapabilities c=cm.getNetworkCapabilities(cm.getActiveNetwork());
  if(c!=null)net=c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":"données mobiles";
  Api.rt(path,new JSONObject().put("num",num).put("modele",Build.MANUFACTURER+" "+Build.MODEL).put("sys","Android "+Build.VERSION.RELEASE)
   .put("oper",tel.getNetworkOperatorName()).put("net",net).put("alt",l.hasAltitude()?Double.valueOf(l.getAltitude()):null)
   .put("spd",l.hasSpeed()?Double.valueOf(l.getSpeed()):null).put("cap",l.hasBearing()?Double.valueOf(l.getBearing()):null).toString(),t);
 }catch(Exception e){say("Infos non envoyées : "+e.getMessage());}}
 /* Cartes SIM actives ; null si l'autorisation « Téléphone » manque. */
 static List<SubscriptionInfo> cartes(Context c){
  try{List<SubscriptionInfo> l=c.getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();return l==null?new ArrayList<>():l;}
  catch(SecurityException e){return null;}
 }
 static String ids(List<SubscriptionInfo> l){String s=",";if(l!=null)for(SubscriptionInfo i:l)s+=i.getSubscriptionId()+",";return s;}
 /* Puce différente de celles présentes à l'activation. */
 SubscriptionInfo nouvelle(SharedPreferences p,List<SubscriptionInfo> l){
  if(l==null||l.isEmpty())return null;
  String base=p.getString("sim0",",");
  if(base.equals(",")){p.edit().putString("sim0",ids(l)).apply();return null;}
  for(SubscriptionInfo i:l)if(!base.contains(","+i.getSubscriptionId()+","))return i;
  return null;
 }
 String numeroDe(SubscriptionInfo i){
  try{String n=Build.VERSION.SDK_INT>=33?getSystemService(SubscriptionManager.class).getPhoneNumber(i.getSubscriptionId()):i.getNumber();
   return n==null?"":n.replaceAll("[^0-9+]","");}catch(Exception e){return "";}
 }
 /* NP: = nouvelle puce, SR: = puce retirée. */
 String numero(){
  SharedPreferences p=Api.p(this);List<SubscriptionInfo> l=cartes(this);SubscriptionInfo s=nouvelle(p,l);
  if(s!=null)return "NP:"+numeroDe(s);
  if(l!=null&&l.isEmpty()&&!p.getString("sim0",",").equals(",")&&getSystemService(TelephonyManager.class).getSimState()==TelephonyManager.SIM_STATE_ABSENT)return "SR:";
  String v=l==null||l.isEmpty()?"":numeroDe(l.get(0));
  if(!v.isEmpty())return v;
  String saisi=p.getString("num","");return saisi.isEmpty()?"":saisi+" (saisi)";
 }
 /* Fonctionne sans Internet. Le destinataire voit le nouveau numéro comme expéditeur. */
 void alerteSms(int n){
  SharedPreferences p=Api.p(this);String dest=p.getString("secours","");
  if(dest.isEmpty()||checkSelfPermission("android.permission.SEND_SMS")!=0)return;
  SubscriptionInfo s=nouvelle(p,cartes(this));if(s==null)return;
  String cle=dest+":"+s.getSubscriptionId();
  long now=System.currentTimeMillis();
  if(!cle.equals(p.getString("sms",""))){p.edit().putString("sms",cle).putLong("smsStart",now).putLong("smsT",0).putLong("smsE",0).apply();}
  /* Arrêt : le propriétaire a touché « Téléphone retrouvé » après le début de l'alerte (ou la puce d'origine est revenue). */
  if(p.getLong("found",0)>p.getLong("smsStart",0))return;
  /* SMS réussi : rappel toutes les 2 h. Échec (pas de crédit) : nouvel essai toutes les 10 min, donc dès que du crédit est ajouté. */
  if(now-p.getLong("smsT",0)<7200000||now-p.getLong("smsE",0)<600000||(loc==null&&n<2))return;
  p.edit().putLong("smsE",now).apply();
  String m="SHAMAN : puce changee sur le telephone de "+p.getString("nom","un proche")+". Ce SMS vient du nouveau numero."+(loc==null?"":String.format(java.util.Locale.US," https://maps.google.com/?q=%.6f,%.6f",loc.getLatitude(),loc.getLongitude()));
  SmsManager sm=SmsManager.getSmsManagerForSubscriptionId(s.getSubscriptionId());
  PendingIntent pi=PendingIntent.getBroadcast(this,0,new Intent("ci.shaman.SMS_SENT").setPackage(getPackageName()),PendingIntent.FLAG_IMMUTABLE);
  for(String d:dest.split(",")){if(d.isEmpty())continue;
   ArrayList<String> parts=sm.divideMessage(m);ArrayList<PendingIntent> ok=new ArrayList<>();for(String x:parts)ok.add(pi);
   sm.sendMultipartTextMessage(d,null,parts,ok,null);}
 }
 /* Alarme : sirène forte puis voix off qui dit le message exactement et clairement, en boucle, SANS bouton d'arrêt sur ce téléphone.
    Elle ne s'arrête que sur ordre du téléphone qui a lancé la recherche (ringAt = 0) ou quand le propriétaire signale « retrouvé ». */
 void ring(boolean test){
  silence();
  essai=test;essaiEcran=test;sonne=true;
  if(!test)Api.p(this).edit().putBoolean("ringOn",true).apply();
  ecranPerdu();
  if(tts==null)try{tts=new TextToSpeech(this,sc->{ttsOk=sc==TextToSpeech.SUCCESS;if(ttsOk)ttsPret();});}catch(Exception e){tts=null;}
  cycle();
  if(test)ui.postDelayed(quiet,25000);
 }
 /* Affiche le message en plein écran sur le téléphone recherché, même verrouillé. */
 void afficher(){try{
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("a","Alarme",NotificationManager.IMPORTANCE_HIGH));
  PendingIntent pi=PendingIntent.getActivity(this,2,new Intent(this,Main.LockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE);
  nm.notify(2,new Notification.Builder(this,"a").setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Ce téléphone est recherché").setContentText(parole()).setCategory(Notification.CATEGORY_ALARM).setFullScreenIntent(pi,true).setContentIntent(pi).setOngoing(true).build());
 }catch(Exception e){say("Affichage impossible : "+e.getMessage());}}
 void ttsPret(){try{
  int r=tts.setLanguage(Locale.FRANCE);
  if(r==TextToSpeech.LANG_MISSING_DATA||r==TextToSpeech.LANG_NOT_SUPPORTED)tts.setLanguage(Locale.FRENCH);
  tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
  tts.setSpeechRate(.9f);
  tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
   public void onStart(String id){}
   public void onDone(String id){suiteVite();}
   public void onError(String id){suiteVite();}
  });
 }catch(Exception e){ttsOk=false;}}
 void suiteVite(){ui.post(()->{ui.removeCallbacks(suite);if(sonne)ui.postDelayed(suite,800);});}
 void volumeMax(){try{AudioManager am=getSystemService(AudioManager.class);am.setStreamVolume(AudioManager.STREAM_ALARM,am.getStreamMaxVolume(AudioManager.STREAM_ALARM),0);}catch(Exception e){}}
 /* Phase 1 : sirène au volume maximum. */
 void cycle(){
  if(!sonne)return;
  ui.removeCallbacks(suite);ui.removeCallbacks(finSirene);
  volumeMax();sirene();
  ui.postDelayed(finSirene,essai?3000:7000);
 }
 /* Phase 2 : la voix off dit tout le message, puis la sirène repart (suite), tant qu'aucun ordre d'arrêt n'est reçu. */
 void finSirene(){
  if(!sonne)return;
  arretSirene();volumeMax();
  ui.removeCallbacks(suite);
  if(ttsOk&&tts!=null)try{
   Bundle b=new Bundle();b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,1f);b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM,AudioManager.STREAM_ALARM);
   tts.speak(parole(),TextToSpeech.QUEUE_FLUSH,b,"shaman");
   ui.postDelayed(suite,60000);
   return;
  }catch(Exception e){}
  ui.postDelayed(suite,2500);
 }
 void sirene(){
  arretSirene();
  for(int type:new int[]{RingtoneManager.TYPE_ALARM,RingtoneManager.TYPE_RINGTONE}){
   try{mp=new MediaPlayer();mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
    mp.setDataSource(this,RingtoneManager.getDefaultUri(type));mp.setLooping(true);mp.prepare();mp.start();break;}
   catch(Exception e){if(mp!=null){mp.release();mp=null;}}
  }
  if(mp==null)try{tg=new ToneGenerator(AudioManager.STREAM_ALARM,100);tg.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK,7000);}catch(Exception e){say("Sonnerie impossible : "+e.getMessage());}
 }
 void arretSirene(){
  if(mp!=null){try{mp.release();}catch(Exception e){}mp=null;}
  if(tg!=null){try{tg.release();}catch(Exception e){}tg=null;}
 }
 /* Ce que dit la voix off : le message exact du propriétaire ou de l'administrateur, numéros lus deux chiffres par deux chiffres. */
 String parole(){
  SharedPreferences p=Api.p(this);
  if(essai)return "Test de l'alarme. Ce téléphone sonne très fort et parle clairement. S'il est perdu, l'alarme ne s'arrête que depuis le téléphone qui a lancé la recherche.";
  boolean perdu=p.getBoolean("lost",false);
  String m=perdu?p.getString("lmsg",""):"";
  if(m.isEmpty())m=p.getString("rmsg","");
  String tete=perdu?"Attention. Ce téléphone a été déclaré perdu ou volé. ":"Attention. Ce téléphone est recherché par son propriétaire. ";
  return tete+(m.isEmpty()?"Merci de contacter le propriétaire de ce téléphone.":clair(m));
 }
 static String clair(String s){
  s=s.replaceAll("(?<![.:!?])\\n",". ").replace("\n"," ");
  s=s.replace(" / "," ou ");
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\+?\\d[\\d .]{6,}\\d").matcher(s);
  StringBuffer b=new StringBuffer();
  while(m.find()){
   String d=m.group().replaceAll("[^0-9]",""),pre=m.group().startsWith("+")?"plus ":"";
   if(pre.isEmpty()==false&&d.startsWith("225")&&d.length()>3){pre+="225, ";d=d.substring(3);}
   StringBuilder o=new StringBuilder(pre);
   for(int i=0;i<d.length();i+=2){if(i>0)o.append(", ");o.append(d,i,Math.min(d.length(),i+2));}
   m.appendReplacement(b,java.util.regex.Matcher.quoteReplacement(o.toString()));
  }
  m.appendTail(b);return b.toString();
 }
 /* Arrêt du test local, ou arrêt ordonné à distance par le téléphone qui a lancé la recherche. */
 void finEssai(){essai=false;essaiEcran=false;silence();if(!actif(this)){eteindre();getSystemService(NotificationManager.class).cancel(2);}}
 void arret(){if(essai)return;silence();eteindre();getSystemService(NotificationManager.class).cancel(2);Api.p(this).edit().putBoolean("ringOn",false).putBoolean("lost",false).putBoolean("locked",false).remove("lmsg").remove("rmsg").remove("askAt").apply();}
 void silence(){sonne=false;ui.removeCallbacks(quiet);ui.removeCallbacks(suite);ui.removeCallbacks(finSirene);arretSirene();try{if(tts!=null)tts.stop();}catch(Exception e){}}
 static String hour(long t){return new java.text.SimpleDateFormat("HH:mm:ss").format(new java.util.Date(t));}
 void say(String s){Api.p(this).edit().putString("diag",hour(System.currentTimeMillis())+" : "+s).apply();}
 public void onDestroy(){run=false;essaiEcran=false;silence();eteindre();try{if(tts!=null){tts.shutdown();tts=null;}}catch(Exception e){}getSystemService(LocationManager.class).removeUpdates(this);if(wl!=null&&wl.isHeld())wl.release();}
}

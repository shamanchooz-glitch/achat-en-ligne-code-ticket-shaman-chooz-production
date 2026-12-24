package ci.shaman.retrouver;
import android.Manifest; import android.app.Activity; import android.app.KeyguardManager; import android.app.admin.*; import android.content.*; import android.net.Uri; import android.os.*; import android.provider.Settings; import android.view.WindowManager; import android.widget.*;
import org.json.*;
public class Main extends Activity{
 EditText mail,pw,name,adr; LinearLayout telL,secL; CheckBox c1,c2,c3,c4; TextView info,diag; LinearLayout box;
 final Handler h=new Handler(Looper.getMainLooper());
 final Runnable refresh=new Runnable(){public void run(){diag.setText(Api.p(Main.this).getString("diag","Aucune vérification pour le moment"));h.postDelayed(this,3000);}};
 public void onResume(){super.onResume();h.post(refresh);}
 public void onPause(){super.onPause();h.removeCallbacks(refresh);}

 /* Le compte prend le mot de passe associé au numéro. L'ancien mot de passe ne sert qu'à reprendre un compte existant. */
 static JSONObject compte(String mail,String ancien,String pw)throws Exception{
  try{return Api.login(mail,pw);}catch(Exception e){}
  String url="https://identitytoolkit.googleapis.com/v1/accounts:";
  JSONObject q=new JSONObject().put("password",pw).put("returnSecureToken",true);
  if(ancien.isEmpty())return Api.http(url+"signUp?key="+Api.KEY,q.put("email",mail).toString(),"application/json",null,false);
  q.put("idToken",Api.login(mail,ancien).getString("idToken"));
  return Api.http(url+"update?key="+Api.KEY,q.toString(),"application/json",null,false);
 }
 /* Même calcul que la page web : empreinte de « numéro|mot de passe ». */
 static void activerNumero(String num,String pw,String uid,String mail,String t)throws Exception{
  String n=num.replaceAll("[^0-9]","").replaceAll("^(00)?225(?=[0-9]{10}$)","");
  if(n.length()<8)return;
  StringBuilder h=new StringBuilder();
  for(byte o:java.security.MessageDigest.getInstance("SHA-256").digest((n+"|"+pw).getBytes("UTF-8")))h.append(String.format("%02x",o&255));
  JSONObject doc=new JSONObject().put("name",Api.ROOT+"/annuaire/"+h).put("fields",Api.fields("uid",uid,"email",mail));
  Api.http(Api.URLB+Api.ROOT+":commit",new JSONObject().put("writes",new JSONArray().put(new JSONObject().put("update",doc))).toString(),"application/json",t,false);
 }

 /* Liste dépliable : un champ au départ, « Ajouter » jusqu'à max numéros. */
 /* Champ avec un petit bouton à son extrémité droite. */
 /* Symbole simple à toucher, sans fond gris. */
 TextView picto(String signe){
  TextView t=new TextView(this);t.setText(signe);t.setTextSize(24);t.setPadding(24,12,24,12);return t;
 }
 LinearLayout rang(LinearLayout parent,EditText champ,TextView bouton){
  LinearLayout r=new LinearLayout(this);
  r.addView(champ,new LinearLayout.LayoutParams(0,-2,1f));
  r.addView(bouton,new LinearLayout.LayoutParams(-2,-2));
  parent.addView(r);return r;
 }
 LinearLayout liste(String titre,String indice,int max){
  if(!titre.isEmpty())add(new TextView(this),titre);
  LinearLayout in=new LinearLayout(this);in.setOrientation(1);
  EditText e0=new EditText(this);e0.setHint(rouge(indice));e0.setInputType(3);
  TextView fleche=picto("▶");
  rang(in,e0,fleche);
  LinearLayout suite=new LinearLayout(this);suite.setOrientation(1);suite.setVisibility(8);
  TextView plus=picto("➕ Ajouter un autre numéro");plus.setTextSize(16);
  plus.setOnClickListener(v->{int n=suite.getChildCount();if(n>=max)return;EditText e=new EditText(this);e.setHint(indice.replace("*","")+" "+(n+1));e.setInputType(3);suite.addView(e,n-1);
   if(n+1>=max)plus.setVisibility(8);});
  suite.addView(plus);
  fleche.setOnClickListener(v->{boolean ouvert=suite.getVisibility()==0;suite.setVisibility(ouvert?8:0);fleche.setText(ouvert?"▶":"▼");
   if(!ouvert&&suite.getChildCount()==1)plus.performClick();});
  in.addView(suite);box.addView(in);return in;
 }
 /* Numéros saisis, séparés par des virgules (chiffres et + seulement, sans doublon). */
 static String nums(LinearLayout in){
  java.util.List<EditText> champs=new java.util.ArrayList<>();champs.add((EditText)((LinearLayout)in.getChildAt(0)).getChildAt(0));
  LinearLayout suite=(LinearLayout)in.getChildAt(1);
  for(int i=0;i<suite.getChildCount()-1;i++)champs.add((EditText)suite.getChildAt(i));
  String s="";
  for(EditText c:champs){String x=c.getText().toString().replaceAll("[^0-9+]","");if(x.length()>16)x=x.substring(0,16);
   if(!x.isEmpty()&&!(","+s+",").contains(","+x+","))s+=(s.isEmpty()?"":",")+x;}
  return s;
 }
 /* Réaffiche ce que le propriétaire a déjà saisi, pour le modifier. */
 void remplir(LinearLayout in,String liste){
  String[] v=liste.isEmpty()?new String[0]:liste.split(",");
  if(v.length==0)return;
  ((EditText)((LinearLayout)in.getChildAt(0)).getChildAt(0)).setText(v[0]);
  LinearLayout suite=(LinearLayout)in.getChildAt(1);
  TextView plus=(TextView)suite.getChildAt(suite.getChildCount()-1);
  for(int i=1;i<v.length;i++){if(suite.getChildCount()-1<i)plus.performClick();((EditText)suite.getChildAt(i-1)).setText(v[i]);}
 }
 void prefill(){
  SharedPreferences q=Api.p(this);
  if(!q.contains("fnum")&&!q.contains("dev"))return;
  name.setText(q.getString("fnom",q.getString("nom","")));adr.setText(q.getString("fmac",""));
  remplir(telL,q.getString("fnum",q.getString("num","")));remplir(secL,q.getString("fsec",q.getString("secours","")));
  c1.setChecked(true);c2.setChecked(true);c3.setChecked(q.getBoolean("fadm",false));c4.setChecked(q.getBoolean("fver",false));
 }
 /* Astérisque à gauche de la case obligatoire, en haut : *□ */
 void etoile(CheckBox c,boolean obligatoire){
  int i=box.indexOfChild(c);box.removeView(c);
  LinearLayout r=new LinearLayout(this);TextView t=new TextView(this);t.setText("*");t.setTextSize(22);t.setTextColor(0xFFD32F2F);if(!obligatoire)t.setVisibility(4);
  r.addView(t,new LinearLayout.LayoutParams(-2,-2));r.addView(c,new LinearLayout.LayoutParams(0,-2,1f));box.addView(r,i);
 }
 static CharSequence rouge(String s){
  android.text.SpannableString x=new android.text.SpannableString(s);
  if(s.startsWith("*"))x.setSpan(new android.text.style.ForegroundColorSpan(0xFFD32F2F),0,1,33);
  return x;
 }
 <T extends TextView> T add(T v,String s){if(v instanceof EditText)v.setHint(rouge(s));else v.setText(s);box.addView(v);return v;}
 EditText npw;
 public void onCreate(Bundle b){super.onCreate(b);
  box=new LinearLayout(this);box.setOrientation(1);box.setPadding(40,60,40,60);
  add(new TextView(this),"📍 SHAMAN CHOOZ TOTALE VISION\nRemplissez les champs avec * et cochez les cases avec *.");
  mail=add(new EditText(this),"*E-mail");mail.setInputType(33);
  pw=new EditText(this);pw.setTextSize(14);pw.setHint("Ancien mot de passe (si vous l’avez changé)");pw.setInputType(129);
  LinearLayout ligne=new LinearLayout(this);ligne.addView(pw,new LinearLayout.LayoutParams(0,-2,1));
  TextView oeil=new TextView(this);oeil.setText("👁️");oeil.setTextSize(24);oeil.setPadding(24,12,24,12);oeil.setContentDescription("Afficher ou masquer le mot de passe");
  oeil.setOnClickListener(v->{boolean voir=pw.getInputType()==129;pw.setInputType(voir?145:129);pw.setSelection(pw.length());oeil.setText(voir?"🔒":"👁️");});
  ligne.addView(oeil);box.addView(ligne);
  boolean compte=Api.p(this).contains("uid")&&!Api.p(this).getBoolean("anon",false);
  if(compte)mail.setText(Api.p(this).getString("fmail",""));
  name=add(new EditText(this),"Nom du téléphone (facultatif)");
  telL=liste("","*Numéro de téléphone",3);
  npw=new EditText(this);npw.setTextSize(14);npw.setHint(rouge("*Mot de passe (8 caractères, avec une lettre)"));npw.setInputType(129);
  final TextView oeilN=picto("👁️");oeilN.setContentDescription("Afficher ou masquer le mot de passe");
  oeilN.setOnClickListener(v->{boolean cache=npw.getInputType()==129;npw.setInputType(cache?145:129);npw.setSelection(npw.length());oeilN.setText(cache?"🔒":"👁️");});
  rang(box,npw,oeilN);
  adr=add(new EditText(this),"Adresse MAC (facultatif)");adr.setInputType(4097);
  secL=liste("","Numéro de secours",10);
 /* Seuls l'e-mail, le numéro et son mot de passe restent visibles. */
  final LinearLayout options=new LinearLayout(this);options.setOrientation(1);options.setVisibility(8);
  for(android.view.View x:new android.view.View[]{ligne,name,adr,secL}){box.removeView(x);options.addView(x);}
  TextView plusOptions=add(new TextView(this),"➕ Options (facultatif)");plusOptions.setPadding(0,24,0,24);
  plusOptions.setOnClickListener(v->options.setVisibility(options.getVisibility()==0?8:0));
  box.addView(options);
  c1=add(new CheckBox(this),"Ce téléphone est à moi");etoile(c1,true);
  c2=add(new CheckBox(this),"J’accepte le suivi (position, numéro, réseau, batterie), même application fermée, et l’envoi de ma demande à l’administrateur");etoile(c2,true);
  c3=add(new CheckBox(this),"J’autorise l’administrateur à voir la position");etoile(c3,false);
  c4=add(new CheckBox(this),"Autoriser le verrouillage à distance");etoile(c4,false);
  add(new Button(this),Api.p(this).contains("dev")||Api.p(this).contains("adev")?"Enregistrer les modifications":"S’inscrire").setOnClickListener(v->{
   String manque="";
   if(!mail.getText().toString().trim().matches("[^@ ]+@[^@ ]+[.][^@ ]+"))manque+="• Écrivez votre e-mail\n";
   if(nums(telL).replaceAll("[^0-9,]","").split(",")[0].length()<8)manque+="• Écrivez votre numéro de téléphone\n";
   String mdp=npw.getText().toString();
   if(mdp.length()<8||!mdp.matches(".*\\p{L}.*"))manque+="• Mot de passe du numéro : 8 caractères au moins, avec une lettre\n";
   if(!c1.isChecked())manque+="• Cochez « Ce téléphone est à moi »\n";
   if(!c2.isChecked())manque+="• Cochez « J’accepte le suivi »\n";
   if(!manque.isEmpty()){info.setText(manque);new android.app.AlertDialog.Builder(this).setTitle("Il manque :").setMessage(manque).setPositiveButton("OK",null).show();return;}
   requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,"android.permission.POST_NOTIFICATIONS","android.permission.READ_PHONE_NUMBERS","android.permission.READ_PHONE_STATE",nums(secL).length()>0?"android.permission.SEND_SMS":Manifest.permission.ACCESS_COARSE_LOCATION},1);});
  add(new Button(this),"Arrêter le suivi").setOnClickListener(v->{
   android.content.SharedPreferences q=Api.p(this);
   if(q.getBoolean("ringOn",false)||q.getBoolean("lost",false)){info.setText("Impossible pour l'instant : ce téléphone est recherché ou déclaré perdu. Le suivi et l'alarme ne s'arrêtent que depuis le téléphone qui a lancé la recherche.");return;}
   stopService(new Intent(this,Svc.class));
   String a1=q.getString("uid",""),a2=q.getString("dev",""),a3=q.getString("rt","");
   String f1=q.getString("fnom",""),f2=q.getString("fnum",""),f3=q.getString("fsec",""),f4=q.getString("fmac","");boolean a4=q.getBoolean("anon",false),f5=q.getBoolean("fadm",false),f6=q.getBoolean("fver",false);
   SharedPreferences.Editor ed=q.edit().clear();
   if(!a2.isEmpty())ed.putString("auid",a1).putString("adev",a2).putString("art",a3).putBoolean("aanon",a4);
   ed.putString("fnom",f1).putString("fnum",f2).putString("fsec",f3).putString("fmac",f4).putBoolean("fadm",f5).putBoolean("fver",f6).apply();
   info.setText("Suivi arrêté. Vos informations sont gardées : touchez « Enregistrer les modifications » pour reprendre avec le même compte.");});
  add(new Button(this),"🗑 Supprimer mes informations").setOnClickListener(v->{
   SharedPreferences q=Api.p(this);
   if(q.getBoolean("ringOn",false)||q.getBoolean("lost",false)){info.setText("Impossible pour l'instant : ce téléphone est recherché ou déclaré perdu.");return;}
   new android.app.AlertDialog.Builder(this).setTitle("Supprimer ?").setMessage("Ce téléphone sera retiré du suivi et vos informations seront effacées. Vous pourrez vous réinscrire plus tard.")
    .setNegativeButton("Annuler",null).setPositiveButton("Supprimer",(d,w)->{
     if(!q.contains("dev")&&q.contains("adev"))q.edit().putString("rt",q.getString("art","")).putString("uid",q.getString("auid","")).putString("dev",q.getString("adev","")).commit();
     final String dv=q.getString("dev",""),us=q.getString("uid","");
     info.setText("Suppression…");
     new Thread(()->{String res;try{
       if(!dv.isEmpty()){String t=Api.token(this);
        Api.suppr(Api.URLB+Api.ROOT+"/find_devices/"+dv,t);
        try{Api.suppr(Api.RT+"/p/"+us+"/"+dv+".json?auth="+t,null);}catch(Exception e){}}
       stopService(new Intent(this,Svc.class));q.edit().clear().apply();res="ok";
      }catch(Exception e){res="Échec de la suppression : vérifiez Internet ("+e.getMessage()+")";}
      final String out=res;runOnUiThread(()->{if(out.equals("ok")){Toast.makeText(this,"Informations supprimées.",Toast.LENGTH_LONG).show();recreate();}else info.setText(out);});
     }).start();}).show();});
  info=add(new TextView(this),Api.p(this).contains("dev")?"✅ Suivi actif":"Suivi inactif");
  add(new Button(this),"🔊 Tester la sonnerie et la voix (25 s)").setOnClickListener(v->{
   if(Api.p(this).contains("dev")&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==0)startForegroundService(new Intent(this,Svc.class).setAction("test"));
   else info.setText("Activez d'abord le suivi.");});
  add(new Button(this),"🔎 Rechercher un téléphone (voix off)").setOnClickListener(v->{
   try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://shamanchooz-glitch.github.io/achat-en-ligne-code-ticket-shaman-chooz-production/retrouver-mon-telephone.html")));}catch(Exception e){info.setText("Aucun navigateur trouvé.");}});
  add(new Button(this),"🟥 Autoriser l'écran rouge (obligatoire)").setOnClickListener(v->autoriserEcran(true));
  diag=add(new TextView(this),"");
  prefill();
  ScrollView s=new ScrollView(this);s.setFitsSystemWindows(true);s.addView(box);setContentView(s);
  if(Api.p(this).contains("dev")&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==0)startForegroundService(new Intent(this,Svc.class));
 }
 /* Sans ces autorisations, Android laisse le téléphone sonner mais bloque l'écran rouge. */
 void autoriserEcran(boolean bouton){try{
  Uri moi=Uri.parse("package:"+getPackageName());
  if(!Settings.canDrawOverlays(this)){startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,moi));return;}
  if(Build.VERSION.SDK_INT>=34&&!getSystemService(android.app.NotificationManager.class).canUseFullScreenIntent()){startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,moi));return;}
  if(bouton)info.setText("✅ Écran rouge autorisé. Vérifiez avec « Tester la sonnerie ».");
 }catch(Exception e){info.setText("Ouvrez Paramètres > Applications > cette application > Afficher par-dessus les autres applications.");}}
 public void onRequestPermissionsResult(int code,String[] n,int[] r){
  if(code!=1)return;
  if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=0){info.setText("Autorisez la position précise.");return;}
  String m=mail.getText().toString().trim(),w=npw.getText().toString(),ancien=pw.getText().toString(),l=name.getText().toString().trim();
  boolean admin=c3.isChecked();
  boolean verrou=c4.isChecked();
  String secours=nums(secL);
  String num=nums(telL);
  String hx=adr.getText().toString().toUpperCase().replaceAll("[^0-9A-F]","");
  if(!adr.getText().toString().trim().isEmpty()&&hx.length()!=12){info.setText("Adresse MAC invalide (12 caractères).");return;}
  String mc=hx.isEmpty()?"":hx.replaceAll("(..)(?!$)","$1:");
  if(m.isEmpty()&&w.isEmpty()&&(num.replaceAll("[^0-9]","").length()<8||!admin)){info.setText("Écrivez votre e-mail et votre mot de passe.");return;}
  if((m.isEmpty()&&!(w.isEmpty()&&ancien.isEmpty()))||(!m.isEmpty()&&(w.length()<8||!w.matches(".*\\p{L}.*")))){info.setText("Saisissez l'e-mail et le mot de passe du numéro (8 caractères minimum, avec au moins une lettre).");return;}
  if(w.isEmpty()&&Api.p(this).contains("uid")&&!Api.p(this).getBoolean("anon",false)){info.setText("Saisissez votre e-mail et votre mot de passe pour modifier.");return;}
  info.setText("Connexion…");
  final boolean[] M=new boolean[1];
  new Thread(()->{String res;try{
    SharedPreferences p=Api.p(this);boolean anon=m.isEmpty()&&w.isEmpty();
    if(anon&&!p.contains("dev")&&p.contains("adev")&&p.getBoolean("aanon",false))p.edit().putString("rt",p.getString("art","")).putString("uid",p.getString("auid","")).putString("dev",p.getString("adev","")).putBoolean("anon",true).commit();
    JSONObject u;
    if(!anon)u=compte(m,ancien,w);
    else if(p.getBoolean("anon",false)&&p.contains("dev")){try{u=Api.reprise(this);}catch(Exception x){p.edit().remove("dev").apply();u=Api.anonyme();}}
    else u=Api.anonyme();
    String t=u.getString("idToken"),uid=u.getString("localId");
    String dev=uid.equals(p.getString("uid",""))?p.getString("dev",null):uid.equals(p.getString("auid",""))?p.getString("adev",null):null;
    long now=System.currentTimeMillis();
    String nn=num.isEmpty()?"":" · "+num.replace(",","/"),suffix=nn+(mc.isEmpty()?"":" · "+mc);
    if(suffix.length()>55)suffix=nn.length()>55?nn.substring(0,55):nn;
    String label=l.isEmpty()?Build.MODEL:l;int max=Math.max(0,60-suffix.length());if(label.length()>max)label=label.substring(0,max);label+=suffix;
    boolean maj=false;
    if(dev!=null){
     try{Api.patch("/find_devices/"+dev,t,"adminConsent",admin,"adminConsentAt",admin?(Long)now:null,"demande",true);
      Api.patch("/find_devices/"+dev,t,"label",label);maj=true;}
     catch(Api.Err pe){if(pe.code==404||pe.code==403)dev=null;else throw pe;}
    }
    if(dev==null){dev="a"+java.util.UUID.randomUUID().toString().replace("-","").substring(0,19);
     JSONObject doc=new JSONObject().put("name",Api.ROOT+"/find_devices/"+dev).put("fields",Api.fields("ownerUid",uid,"ownerEmail",m,"label",label,"consent",true,"demande",true,"consentAt",now,"adminConsent",admin,"adminConsentAt",admin?(Long)now:null));
     JSONObject wr=new JSONObject().put("update",doc).put("updateTransforms",new JSONArray().put(new JSONObject().put("fieldPath","createdAt").put("setToServerValue","REQUEST_TIME")));
     Api.http(Api.URLB+Api.ROOT+":commit",new JSONObject().put("writes",new JSONArray().put(wr)).toString(),"application/json",t,false);
    }
    M[0]=maj;
    String numErr="";
    if(!anon)try{for(String x:num.split(","))activerNumero(x,w,uid,u.getString("email"),t);}catch(Exception e){numErr=" ⚠️ Recherche par numéro non activée ("+e.getMessage()+") : utilisez l'e-mail.";}
    p.edit().putString("fmail",m).apply();
    String rtErr=null;try{Api.rt("p/"+uid+"/"+dev,new JSONObject().put("ac",admin).toString(),t);}catch(Exception e){rtErr=e.getMessage();}
    p.edit().putString("rt",u.getString("refreshToken")).putString("uid",uid).putString("dev",dev).putBoolean("anon",anon).putString("fnom",l).putString("fnum",num).putString("fsec",secours).putString("fmac",mc).putBoolean("fadm",admin).putBoolean("fver",verrou).putLong("actAt",System.currentTimeMillis()).putString("num",num).putString("nom",l.isEmpty()?Build.MODEL:l).putBoolean("infos",true).putString("secours",secours).putString("sim0",Svc.ids(Svc.cartes(this))).remove("sms").remove("ok").remove("envoye").apply();
    res=rtErr!=null?"⚠️ Demande envoyée, mais la base des positions refuse ("+rtErr+"). Prévenez l'administrateur, puis touchez à nouveau « Activer le suivi ».":M[0]?"✅ Informations mises à jour. C'est toujours le même compte."+numErr:"✅ Demande envoyée : le suivi démarre après validation (jusqu'à 10 min). Choisissez « Toujours autoriser » pour la position."+numErr;
   }catch(Exception e){res="Échec : vérifiez Internet (et l'e-mail et le mot de passe s'ils sont saisis) ("+e.getMessage()+")";}
   String out=res;runOnUiThread(()->{info.setText(out);if(out.startsWith("✅")){pw.setText("");npw.setText("");startForegroundService(new Intent(this,Svc.class));
     if(!M[0]&&Build.VERSION.SDK_INT>=29)requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},2);
     autoriserEcran(false);
     if(!M[0])try{startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName())));}catch(Exception e){}
     if(verrou){try{
       Intent di=new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
       di.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN,new ComponentName(this,AdminRx.class));
       di.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,"Permet à SHAMAN CHOOZ de verrouiller l'écran et d'afficher un message si ce téléphone est déclaré perdu ou volé. Nécessite qu'un code de verrouillage soit déjà activé sur ce téléphone.");
       startActivityForResult(di,3);
     }catch(Exception e){}}}});
  }).start();
 }
 public void onActivityResult(int rq,int rc,Intent d){super.onActivityResult(rq,rc,d);
  if(rq==3)info.setText(rc==RESULT_OK?"✅ Verrouillage à distance activé.":"Verrouillage à distance non activé (vous pouvez l'autoriser plus tard en réactivant le suivi).");
 }
/* Reçoit l'activation de l'administration de l'appareil (ne fait rien d'autre : nécessaire pour utiliser DevicePolicyManager). */
/* Protection renforcée : tant que l'administration de l'appareil est active, Android impose de la désactiver
   AVANT de pouvoir désinstaller l'application (donc avant une réinitialisation complète par les paramètres).
   On ne peut pas empêcher la désinstallation elle-même (Android ne le permet qu'aux appareils gérés en entreprise,
   et rien n'empêche une réinitialisation faite en mode recovery, hors Android). Mais on alerte immédiatement,
   avec la dernière position connue, dès qu'une tentative est faite : la fiche et l'alarme de l'administrateur
   l'affichent aussitôt, avant même que la désactivation ne soit terminée. */
public static class AdminRx extends DeviceAdminReceiver{
 public CharSequence onDisableRequested(Context c,Intent i){alerte(c,false);return "⚠️ Si vous désactivez cette protection, le propriétaire en sera averti immédiatement avec la position du téléphone.";}
 public void onDisabled(Context c,Intent i){alerte(c,true);}
 static void alerte(Context c,boolean effectif){try{
  SharedPreferences p=Api.p(c);String dev=p.getString("dev",null);if(dev==null)return;
  new Thread(()->{try{
   String t=Api.token(c);
   Api.rt("p/"+p.getString("uid","")+"/"+dev,new JSONObject().put("adminOff",true).put("adminOffAt",System.currentTimeMillis()).put("adminOffDone",effectif).toString(),t);
   Api.patch("/find_devices/"+dev,t,"adminOff",true,"adminOffAt",(Long)System.currentTimeMillis());
  }catch(Exception e){}}).start();
 }catch(Exception e){}}
}
/* Plein écran affiché par-dessus l'écran verrouillé quand le téléphone est déclaré perdu ou volé. Se ferme seul dès que « Retrouvé » est signalé. */
public static class LockActivity extends Activity{
 static volatile boolean visible;
 final Handler h=new Handler(Looper.getMainLooper());
 final Runnable poll=new Runnable(){public void run(){
   if(!Svc.actif(LockActivity.this)){finish();return;}
   h.postDelayed(this,3000);
 }};
 public void onCreate(Bundle b){super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
  try{getSystemService(KeyguardManager.class).requestDismissKeyguard(this,null);}catch(Exception e){}
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setGravity(1);l.setBackgroundColor(0xFFB00020);l.setPadding(60,160,60,60);
  TextView t1=new TextView(this);t1.setText("⚠️ TÉLÉPHONE PERDU OU VOLÉ");t1.setTextColor(0xFFFFFFFF);t1.setTextSize(26);t1.setGravity(1);l.addView(t1);
  String msg=Api.p(this).getString("lmsg","");
  TextView t2=new TextView(this);t2.setText(msg.isEmpty()?"Merci de contacter le propriétaire de ce téléphone.":msg);t2.setTextColor(0xFFFFFFFF);t2.setTextSize(26);t2.setPadding(0,60,0,0);t2.setGravity(1);l.addView(t2);
  setContentView(l);
  WindowManager.LayoutParams lp=getWindow().getAttributes();lp.screenBrightness=1f;getWindow().setAttributes(lp);
  if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true);}
  h.post(poll);
 }
 public void onBackPressed(){}
 protected void onResume(){super.onResume();visible=true;}
 protected void onPause(){super.onPause();visible=false;
  if(!isFinishing()&&Svc.actif(this))try{startActivity(new Intent(this,LockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(Exception e){}
 }
 protected void onDestroy(){super.onDestroy();h.removeCallbacks(poll);}
}
}

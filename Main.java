package ci.shaman.retrouver;
import android.Manifest; import android.app.Activity; import android.content.*; import android.net.Uri; import android.os.*; import android.provider.Settings; import android.widget.*;
import org.json.*;
public class Main extends Activity{
 EditText mail,pw,name,adr; LinearLayout telL,secL; CheckBox c1,c2,c3; TextView info,diag; LinearLayout box;
 final Handler h=new Handler(Looper.getMainLooper());
 final Runnable refresh=new Runnable(){public void run(){diag.setText(Api.p(Main.this).getString("diag","Aucune vérification pour le moment"));h.postDelayed(this,3000);}};
 public void onResume(){super.onResume();h.post(refresh);}
 public void onPause(){super.onPause();h.removeCallbacks(refresh);}

 /* Liste dépliable : un champ au départ, « Ajouter » jusqu'à max numéros. */
 LinearLayout liste(String titre,String indice,int max){
  LinearLayout in=new LinearLayout(this);in.setOrientation(1);in.setVisibility(8);
  EditText e0=new EditText(this);e0.setHint(indice);e0.setInputType(3);in.addView(e0);
  Button plus=new Button(this);plus.setText("➕ Ajouter un numéro (1/"+max+")");
  plus.setOnClickListener(v->{int n=in.getChildCount()-1;if(n>=max)return;EditText e=new EditText(this);e.setHint(indice);e.setInputType(3);in.addView(e,n);
   plus.setText(n+1>=max?"Maximum atteint ("+max+")":"➕ Ajouter un numéro ("+(n+1)+"/"+max+")");});
  in.addView(plus);
  Button tete=add(new Button(this),"▸ "+titre);
  tete.setOnClickListener(v->{boolean ouvert=in.getVisibility()==0;in.setVisibility(ouvert?8:0);tete.setText((ouvert?"▸ ":"▾ ")+titre);});
  box.addView(in);return in;
 }
 /* Numéros saisis, séparés par des virgules (chiffres et + seulement, sans doublon). */
 static String nums(LinearLayout in){
  String s="";
  for(int i=0;i<in.getChildCount();i++){android.view.View c=in.getChildAt(i);
   if(c instanceof EditText){String x=((EditText)c).getText().toString().replaceAll("[^0-9+]","");if(x.length()>16)x=x.substring(0,16);
    if(!x.isEmpty()&&!(","+s+",").contains(","+x+","))s+=(s.isEmpty()?"":",")+x;}}
  return s;
 }
 <T extends TextView> T add(T v,String s){if(v instanceof EditText)v.setHint(s);else v.setText(s);box.addView(v);return v;}
 public void onCreate(Bundle b){super.onCreate(b);
  box=new LinearLayout(this);box.setOrientation(1);box.setPadding(40,60,40,60);
  add(new TextView(this),"📍 SHAMAN CHOOZ TOTALE VISION\nUtilisez le même compte que sur le site.");
  mail=add(new EditText(this),"E-mail");mail.setInputType(33);
  pw=new EditText(this);pw.setHint("Mot de passe");pw.setInputType(129);
  LinearLayout ligne=new LinearLayout(this);ligne.addView(pw,new LinearLayout.LayoutParams(0,-2,1));
  TextView oeil=new TextView(this);oeil.setText("👁️");oeil.setTextSize(24);oeil.setPadding(24,12,24,12);oeil.setContentDescription("Afficher ou masquer le mot de passe");
  oeil.setOnClickListener(v->{boolean voir=pw.getInputType()==129;pw.setInputType(voir?145:129);pw.setSelection(pw.length());oeil.setText(voir?"🔒":"👁️");});
  ligne.addView(oeil);box.addView(ligne);
  name=add(new EditText(this),"Nom du téléphone");
  telL=liste("Numéros de ce téléphone (facultatif, 1 à 3)","Numéro de téléphone",3);
  adr=add(new EditText(this),"Adresse MAC sur le Wi-Fi SHAMAN (facultatif)");adr.setInputType(4097);
  add(new TextView(this),"Numéros de secours de proches (facultatif, 1 à 10) : si la puce est changée, ce téléphone envoie à chacun un SMS avec la position. Plus il y a de proches alertés, plus la recherche est rapide. SMS payés par la puce insérée.");
  secL=liste("Numéros de secours (facultatif, 1 à 10)","Numéro d'un proche",10);
  c1=add(new CheckBox(this),"Je suis le propriétaire de ce téléphone (obligatoire)");
  c2=add(new CheckBox(this),"J'accepte que sa position, son numéro, son modèle, son opérateur, son réseau et sa batterie soient enregistrés sur mon compte, même application fermée, et que ma demande (e-mail, nom et numéro du téléphone) soit envoyée à l'administrateur pour validation (obligatoire)");
  c3=add(new CheckBox(this),"J'autorise l'administrateur à voir la position et ces informations (facultatif)");
  add(new Button(this),"Activer le suivi").setOnClickListener(v->{
   if(!c1.isChecked()||!c2.isChecked()){info.setText("Cochez les deux cases obligatoires.");return;}
   requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,"android.permission.POST_NOTIFICATIONS","android.permission.READ_PHONE_NUMBERS","android.permission.READ_PHONE_STATE",nums(secL).length()>0?"android.permission.SEND_SMS":Manifest.permission.ACCESS_COARSE_LOCATION},1);});
  add(new Button(this),"Arrêter le suivi").setOnClickListener(v->{stopService(new Intent(this,Svc.class));Api.p(this).edit().clear().apply();info.setText("Suivi arrêté.");});
  info=add(new TextView(this),Api.p(this).contains("dev")?"✅ Suivi actif":"Suivi inactif");
  add(new Button(this),"🔊 Tester la sonnerie").setOnClickListener(v->{
   if(Api.p(this).contains("dev")&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==0)startForegroundService(new Intent(this,Svc.class).setAction("test"));
   else info.setText("Activez d'abord le suivi.");});
  add(new Button(this),"🔎 Rechercher un téléphone (voix off)").setOnClickListener(v->{
   try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://shamanchooz-glitch.github.io/achat-en-ligne-code-ticket-shaman-chooz-production/retrouver-mon-telephone.html")));}catch(Exception e){info.setText("Aucun navigateur trouvé.");}});
  diag=add(new TextView(this),"");
  ScrollView s=new ScrollView(this);s.setFitsSystemWindows(true);s.addView(box);setContentView(s);
  if(Api.p(this).contains("dev")&&checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==0)startForegroundService(new Intent(this,Svc.class));
 }
 public void onRequestPermissionsResult(int code,String[] n,int[] r){
  if(code!=1)return;
  if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=0){info.setText("Autorisez la position précise.");return;}
  String m=mail.getText().toString().trim(),w=pw.getText().toString(),l=name.getText().toString().trim();
  boolean admin=c3.isChecked();
  String secours=nums(secL);
  String num=nums(telL);
  String hx=adr.getText().toString().toUpperCase().replaceAll("[^0-9A-F]","");
  if(!adr.getText().toString().trim().isEmpty()&&hx.length()!=12){info.setText("Adresse MAC invalide (12 caractères).");return;}
  String mc=hx.isEmpty()?"":hx.replaceAll("(..)(?!$)","$1:");info.setText("Connexion…");
  new Thread(()->{String res;try{
    JSONObject u=Api.login(m,w);String t=u.getString("idToken"),uid=u.getString("localId");
    SharedPreferences p=Api.p(this);String dev=uid.equals(p.getString("uid",""))?p.getString("dev",null):null;
    long now=System.currentTimeMillis();
    String nn=num.isEmpty()?"":" · "+num.replace(",","/"),suffix=nn+(mc.isEmpty()?"":" · "+mc);
    if(suffix.length()>55)suffix=nn.length()>55?nn.substring(0,55):nn;
    String label=l.isEmpty()?Build.MODEL:l;int max=Math.max(0,60-suffix.length());if(label.length()>max)label=label.substring(0,max);label+=suffix;
    if(dev==null){dev="a"+java.util.UUID.randomUUID().toString().replace("-","").substring(0,19);
     JSONObject doc=new JSONObject().put("name",Api.ROOT+"/find_devices/"+dev).put("fields",Api.fields("ownerUid",uid,"ownerEmail",m,"label",label,"consent",true,"demande",true,"consentAt",now,"adminConsent",admin,"adminConsentAt",admin?(Long)now:null));
     JSONObject wr=new JSONObject().put("update",doc).put("updateTransforms",new JSONArray().put(new JSONObject().put("fieldPath","createdAt").put("setToServerValue","REQUEST_TIME")));
     Api.http(Api.URLB+Api.ROOT+":commit",new JSONObject().put("writes",new JSONArray().put(wr)).toString(),"application/json",t,false);
    }else{Api.patch("/find_devices/"+dev,t,"adminConsent",admin,"adminConsentAt",admin?(Long)now:null,"demande",true);
     if(!(l+num+mc).isEmpty())Api.patch("/find_devices/"+dev,t,"label",label);}
    Api.rt("p/"+uid+"/"+dev,new JSONObject().put("ac",admin).toString(),t);
    p.edit().putString("rt",u.getString("refreshToken")).putString("uid",uid).putString("dev",dev).putString("num",num).putString("nom",l.isEmpty()?Build.MODEL:l).putBoolean("infos",true).putString("secours",secours).putString("sim0",Svc.ids(Svc.cartes(this))).remove("sms").remove("ok").remove("envoye").apply();
    res="✅ Demande envoyée : le suivi démarre après validation (jusqu'à 10 min). Choisissez « Toujours autoriser » pour la position.";
   }catch(Exception e){res="Échec : vérifiez e-mail, mot de passe et Internet ("+e.getMessage()+")";}
   String out=res;runOnUiThread(()->{info.setText(out);if(out.startsWith("✅")){pw.setText("");startForegroundService(new Intent(this,Svc.class));
     if(Build.VERSION.SDK_INT>=29)requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},2);
     try{startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName())));}catch(Exception e){}}});
  }).start();
 }
}

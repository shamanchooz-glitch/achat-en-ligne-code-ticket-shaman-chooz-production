package ci.shaman.retrouver;
import android.content.*;
import java.io.*; import java.net.*;
import org.json.*;
class Api{
 static final String KEY="AIzaSyDvVEN68EduHLRZ_LVUfQCYjXTGs-A9ygQ", ROOT="projects/achat-de-code-ticket-en-ligne/databases/(default)/documents", URLB="https://firestore.googleapis.com/v1/";
 static SharedPreferences p(Context c){return c.getSharedPreferences("p",0);}
 static class Err extends IOException{int code;Err(int c){super("Erreur "+c);code=c;}Err(int c,String d){super("Erreur "+c+" "+d);code=c;}}
 /* Realtime Database : adresse US par défaut, sinon région Europe. */
 static String RT="https://achat-de-code-ticket-en-ligne-default-rtdb.firebaseio.com";
 static JSONObject rt(String path,String body,String t)throws Exception{
  try{return http(RT+"/"+path+".json?auth="+t,body,"application/json",null,true);}
  catch(org.json.JSONException e){return new JSONObject();}
  catch(Err e){if(e.code!=404||RT.contains("europe"))throw e;RT="https://achat-de-code-ticket-en-ligne-default-rtdb.europe-west1.firebasedatabase.app";return rt(path,body,t);}
 }
 static JSONObject http(String url,String body,String type,String token,boolean patch)throws Exception{
  HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
  h.setConnectTimeout(15000);h.setReadTimeout(15000);
  if(token!=null)h.setRequestProperty("Authorization","Bearer "+token);
  if(body!=null){h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type",type);
   if(patch)h.setRequestProperty("X-HTTP-Method-Override","PATCH");
   h.getOutputStream().write(body.getBytes("UTF-8"));}
  int code=h.getResponseCode(); if(code>=300){
   String d="";
   try{java.io.InputStream in=h.getErrorStream();java.util.Scanner sc=new java.util.Scanner(in,"UTF-8").useDelimiter("\\A");
    d=new JSONObject(sc.next()).getJSONObject("error").optString("message");sc.close();}catch(Exception x){}
   throw new Err(code,d);
  }
  InputStream in=h.getInputStream();ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] b=new byte[4096];
  for(int n;(n=in.read(b))>0;)o.write(b,0,n);
  String x=o.toString("UTF-8").trim();return x.startsWith("{")?new JSONObject(x):new JSONObject().put("v",x);
 }
 static JSONObject login(String mail,String pw)throws Exception{
  return http("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key="+KEY,
   new JSONObject().put("email",mail).put("password",pw).put("returnSecureToken",true).toString(),"application/json",null,false);
 }
 /* Compte automatique sans e-mail ni mot de passe. */
 static JSONObject anonyme()throws Exception{
  return http("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key="+KEY,"{\"returnSecureToken\":true}","application/json",null,false);
 }
 static JSONObject reprise(Context c)throws Exception{
  return new JSONObject().put("idToken",token(c)).put("localId",p(c).getString("uid","")).put("refreshToken",p(c).getString("rt",""));
 }
 static String token(Context c)throws Exception{
  return http("https://securetoken.googleapis.com/v1/token?key="+KEY,"grant_type=refresh_token&refresh_token="+URLEncoder.encode(p(c).getString("rt",""),"UTF-8"),
   "application/x-www-form-urlencoded",null,false).getString("id_token");
 }
 static JSONObject fields(Object... kv)throws Exception{
  JSONObject f=new JSONObject();
  for(int i=0;i<kv.length;i+=2){Object v=kv[i+1];JSONObject x=new JSONObject();
   if(v==null)x.put("nullValue",JSONObject.NULL);
   else if(v instanceof Boolean)x.put("booleanValue",v);
   else if(v instanceof Long||v instanceof Integer)x.put("integerValue",v.toString());
   else if(v instanceof Number)x.put("doubleValue",v);
   else x.put("stringValue",v);
   f.put((String)kv[i],x);}
  return f;
 }
 static void suppr(String url,String token)throws Exception{
  HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
  h.setConnectTimeout(15000);h.setReadTimeout(15000);h.setRequestMethod("DELETE");
  if(token!=null)h.setRequestProperty("Authorization","Bearer "+token);
  int c=h.getResponseCode();if(c>=300&&c!=404)throw new Err(c);
 }
 static void patch(String path,String t,Object... kv)throws Exception{
  String q="?";for(int i=0;i<kv.length;i+=2)q+="updateMask.fieldPaths="+kv[i]+"&";
  http(URLB+ROOT+path+q,new JSONObject().put("fields",fields(kv)).toString(),"application/json",t,true);
 }
}

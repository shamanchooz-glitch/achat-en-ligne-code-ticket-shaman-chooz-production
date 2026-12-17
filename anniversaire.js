/* 🎂 Anniversaires SHAMAN : formulaire, validation admin et fête automatique (appli + portail captif) */
(()=>{
const KEY='AIzaSyDvVEN68EduHLRZ_LVUfQCYjXTGs-A9ygQ',DB='https://firestore.googleapis.com/v1/projects/achat-de-code-ticket-en-ligne/databases/(default)/documents';
const admin=()=>!!(window.__isAdminUser&&window.__isAdminUser());
let tok;
const PORTAIL=!!window.__portail;
async function token(force){
 if(force)tok=null;
 if(window.__authReady){await window.__authReady;if(window.__auth.currentUser)return window.__auth.currentUser.getIdToken(!!force);}
 if(tok)return tok;
 let s={};try{s=JSON.parse(localStorage.anTok)||{}}catch(e){}
 const r=await fetch(s.r?'https://securetoken.googleapis.com/v1/token?key='+KEY:'https://identitytoolkit.googleapis.com/v1/accounts:signUp?key='+KEY,{method:'POST',headers:{'Content-Type':s.r?'application/x-www-form-urlencoded':'application/json'},body:s.r?'grant_type=refresh_token&refresh_token='+encodeURIComponent(s.r):'{"returnSecureToken":true}'});
 if(!r.ok){try{localStorage.removeItem('anTok')}catch(e){}throw Error(r.status);}
 const j=await r.json();tok=j.idToken||j.id_token;
 try{localStorage.anTok=JSON.stringify({r:j.refreshToken||j.refresh_token})}catch(e){}
 return tok;
}
async function api(path,method='GET',body,again,jwt){
 const r=await fetch(DB+path,{method,cache:'no-store',headers:{'Content-Type':'application/json',Authorization:'Bearer '+(jwt||await token(again))},body:body&&JSON.stringify(body)});
 if(!r.ok){
  if(!jwt&&!again&&(r.status===401||r.status===403))return api(path,method,body,true);
  let m='';try{const j=await r.json();m=(j.error||(j[0]||{}).error||{}).message||'';}catch(e){}
  throw Error(r.status+' '+m+' ('+method+' '+path.split('?')[0]+')');
 }
 return r.json();
}
const S=v=>({stringValue:v});
const val=f=>f?(f.stringValue??(f.arrayValue?(f.arrayValue.values||[]).map(val):f.booleanValue)):'';
const obj=d=>({id:d.name.split('/').pop(),fields:d.fields,...Object.fromEntries(Object.entries(d.fields).map(([k,v])=>[k,val(v)]))});
const E=s=>String(s||'').replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';');
const imgs=p=>[].concat(p||[]).filter(u=>/^data:image\/jpeg;base64,[\w+/=]+$/.test(u));
function el(css,html){const d=document.createElement('div');d.style.cssText=css;d.innerHTML=html;document.body.appendChild(d);return d;}
const st=document.createElement('style');
st.textContent='@keyframes anFall{to{transform:translateY(110vh) rotate(540deg)}}@keyframes anPop{from{transform:scale(.3);opacity:0}}.an-b{border:0;border-radius:30px;padding:12px 18px;font-size:16px;font-weight:700;background:#fff;color:#222;margin:5px;cursor:pointer}.an-i{display:block;box-sizing:border-box;width:100%;margin:8px 0;padding:11px;border-radius:10px;border:1px solid #bbb;font-size:16px}@media(prefers-reduced-motion:reduce){.an-c{display:none}}@keyframes anUp{to{transform:translateY(-125vh)}}@keyframes anFond{50%{background-position:100% 100%}}@keyframes anShine{to{background-position:300%}}.an-t{font-size:36px;margin:0;background:linear-gradient(90deg,#ffe66d,#ff8fb8,#7df9ff,#ffe66d);background-size:300%;-webkit-background-clip:text;background-clip:text;color:transparent;animation:anShine 4s linear infinite}.an-f{position:relative;width:min(84vw,340px);height:min(56vh,440px);margin:14px auto;border:6px solid;border-radius:26px;overflow:hidden;background:#0005;box-shadow:0 0 45px #fff7}.an-f img{position:absolute;left:0;top:0;width:100%;height:100%;object-fit:contain;opacity:0;transform:scale(1.25) rotate(4deg);transition:opacity 1s,transform 1.6s}.an-f img.on{opacity:1;transform:none}';
document.head.appendChild(st);

/* Fête : couleurs et animations tirées du nom, donc différentes pour chaque personne */
let scene;
function fete(list){
 let i=0,k=0,cle;const o=el('position:fixed;inset:0;z-index:99990;overflow:hidden auto;color:#fff;text-align:center;font-family:Georgia,serif','');
 const signe=l=>JSON.stringify(l.map(p=>[p.nom,p.message,p.photos]));
 const stop=()=>{clearInterval(t1);clearInterval(t2);o.remove();};
 const voir=()=>{o.querySelectorAll('.an-f img').forEach((x,n)=>x.classList.toggle('on',n===k));o.querySelectorAll('[data-pt]').forEach((x,n)=>x.style.opacity=n===k?1:.35);};
 const show=()=>{
  const p=list[i],h=[...p.nom].reduce((a,c)=>(a*31+c.charCodeAt(0))%360,7),ph=imgs(p.photos),c2=`hsl(${(h+180)%360} 90% 75%)`;k=0;
  o.style.background=`linear-gradient(135deg,hsl(${h} 75% 42%),hsl(${(h+80)%360} 75% 28%),hsl(${(h+200)%360} 70% 22%))`;
  o.style.backgroundSize='300% 300%';o.style.animation='anFond 9s ease infinite';
  o.innerHTML=Array.from({length:40},(_,n)=>{const up=n%4===0;return `<i class="an-c" style="position:fixed;${up?'bottom':'top'}:-12vh;left:${Math.random()*100}%;font-style:normal;color:hsl(${(h+n*47)%360} 95% 70%);font-size:${up?34:12+n%3*7}px;animation:${up?'anUp':'anFall'} ${5+Math.random()*5}s ${-Math.random()*9}s linear infinite;pointer-events:none">${up?'🎈':['●','■','★'][n%3]}</i>`;}).join('')
  +`<div style="position:relative;padding:28px 14px;animation:anPop .8s"><div style="font-size:44px">🎂</div><h1 class="an-t">Joyeux anniversaire</h1><h2 style="font-size:28px;margin:8px">${E(p.nom)}</h2><div class="an-f" style="border-color:${c2}">${ph.map(u=>`<img src="${u}" alt="">`).join('')}</div><div>${ph.length>1?ph.map(()=>'<span data-pt style="display:inline-block;width:10px;height:10px;border-radius:5px;background:#fff;margin:3px"></span>').join(''):''}</div><p style="font-size:20px;white-space:pre-wrap">${E(p.message)}</p><button class="an-b" data-x>${PORTAIL?'↩️ Retour au portail':'Continuer'}</button>${list.length>1?'<button class="an-b" data-n>Suivant 🎉</button>':''}</div>`;
  voir();o.querySelector('[data-x]').onclick=stop;
  const n=o.querySelector('[data-n]');if(n)n.onclick=()=>{i=(i+1)%list.length;show();};
 };
 const t1=setInterval(()=>{const n=o.querySelectorAll('.an-f img').length;if(n>1){k=(k+1)%n;voir();}},3500);
 /* mise à jour pendant la fête : une lecture par minute pour ménager le quota */
 const t2=setInterval(()=>{if(!document.hidden)today().catch(()=>{});},60000);
 cle=signe(list);show();
 return {o,maj(l){if(!l.length)return stop();if(signe(l)!==cle){list=l;cle=signe(l);i%=l.length;show();}}};
}
async function today(force){
 const d=new Date(),md=[mdU(d)];
 if(md[0]==='02-28'&&new Date(d.getUTCFullYear(),1,29).getMonth()!==1)md.push('02-29');
 const r=await api(':runQuery','POST',{structuredQuery:{from:[{collectionId:'anniversaires'}],where:{fieldFilter:{field:{fieldPath:'md'},op:'IN',value:{arrayValue:{values:md.map(S)}}}}}});
 const l=r.filter(x=>x.document).map(x=>obj(x.document));
 if(scene&&scene.o.isConnected)return scene.maj(l);
 if(!l.length)return;
 if(PORTAIL&&!force){try{if(sessionStorage.anVu===md[0])return;sessionStorage.anVu=md[0];}catch(e){}}
 scene=fete(l);
}
/* Compte personnel : numéro de téléphone + code secret, valable sur le portail et dans l'application */
async function compteAuth(action,body){const r=await fetch('https://identitytoolkit.googleapis.com/v1/accounts:'+action+'?key='+KEY,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({...body,returnSecureToken:true})});return r.json();}
async function espace(tel,code,creer){
 const b={email:'t'+tel+'@fete.shamanpro.ci',password:code};
 let j=await compteAuth('signInWithPassword',b);
 if(!j.idToken&&creer)j=await compteAuth('signUp',b);
 if(!j.idToken){const m=(j.error||{}).message||'';throw Error(/TOO_MANY/.test(m)?'trop d\'essais, réessayez plus tard':m==='EMAIL_EXISTS'||!creer?'numéro ou code incorrect':m||'connexion impossible');}
 return j;
}
/* efface le compte d'une fête supprimée, pour que le numéro puisse se réinscrire */
const oublier=(tel,code)=>code?espace(tel,code).then(j=>compteAuth('delete',{idToken:j.idToken})).catch(()=>{}):0;
function oeil(i){
 const w=document.createElement('div'),b=document.createElement('button');w.style.position='relative';i.replaceWith(w);i.style.paddingRight='52px';
 b.type='button';b.textContent='👁️';b.setAttribute('aria-label','Afficher ou masquer le code');b.style.cssText='position:absolute;right:6px;top:50%;transform:translateY(-50%);border:0;background:none;font-size:22px;cursor:pointer';
 b.onclick=()=>{const v=i.type==='password';i.type=v?'text':'password';b.textContent=v?'🔒':'👁️';};w.append(i,b);return w;
}

/* Photos : tout format lisible par le téléphone (+ HEIC), réduites en JPEG 600 px */
const lire=f=>new Promise((ok,ko)=>{const r=new FileReader();r.onload=()=>ok(r.result);r.onerror=()=>ko(Error('accès au fichier refusé par le téléphone'));r.readAsArrayBuffer(f);});
function dessin(src,w,h){const k=Math.min(1,600/Math.max(w,h)),c=document.createElement('canvas');c.width=Math.round(w*k);c.height=Math.round(h*k);const x=c.getContext('2d');x.fillStyle='#fff';x.fillRect(0,0,c.width,c.height);x.drawImage(src,0,0,c.width,c.height);return c.toDataURL('image/jpeg',.7);}
async function decoder(blob){
 try{const m=await createImageBitmap(blob),r=dessin(m,m.width,m.height);m.close();return r;}catch(e){}
 const url=await new Promise((ok,ko)=>{const r=new FileReader();r.onload=()=>ok(r.result);r.onerror=ko;r.readAsDataURL(blob);});
 return new Promise((ok,ko)=>{const im=new Image();im.onload=()=>ok(dessin(im,im.naturalWidth,im.naturalHeight));im.onerror=()=>ko(Error('format non reconnu'));im.src=url;});
}
const heic=()=>new Promise((ok,ko)=>{if(window.heic2any)return ok();const s=document.createElement('script');s.src='https://cdn.jsdelivr.net/npm/heic2any@0.0.4/dist/heic2any.min.js';s.onload=ok;s.onerror=()=>{s.remove();ko(Error('photo HEIC : Internet nécessaire pour la convertir'));};document.head.appendChild(s);});
async function small(f){
 const buf=await lire(f);
 if(!buf.byteLength)throw Error('fichier vide, téléchargez d\'abord la photo sur le téléphone');
 const blob=new Blob([buf],{type:f.type||'image/jpeg'});
 try{return await decoder(blob);}catch(e){
  if(!/ftyp(hei|hev|mif|msf)/.test(String.fromCharCode(...new Uint8Array(buf.slice(4,12)))))throw e;
  await heic();return decoder([].concat(await window.heic2any({blob,toType:'image/jpeg'}))[0]);
 }
}

function onglet(fiche){
 const o=el('position:fixed;inset:0;z-index:99980;overflow:auto;background:#123a8c;color:#fff;padding:20px;font-family:sans-serif',
 `<div style="max-width:430px;margin:auto"><button class="an-b" data-x>${PORTAIL?'↩️ Retour au portail':'✖ Fermer'}</button><h2>🎂 Fêter mon anniversaire</h2>
 <input class="an-i" data-tel type="tel" maxlength="20" placeholder="Numéro de téléphone">
 <input class="an-i" data-code type="password" maxlength="30" placeholder="Code secret (6 chiffres au moins)">
 <input class="an-i" data-neuf type="password" maxlength="30" placeholder="Nouveau code (seulement pour le changer)">
 <small style="display:block">N'utilisez pas votre code Mobile Money : l'administrateur peut voir ce code.</small>
 <button type="button" class="an-b" data-voir>✏️ Modifier ma fête déjà enregistrée</button>
 <input class="an-i" data-nom maxlength="60" placeholder="Nom de la personne"><label>Date de naissance<input class="an-i" type="date" data-date></label>
 <p style="margin:10px 0 2px">Photos (1 à 5)</p>
 <button type="button" class="an-b" data-cam>📷 Prendre une photo</button><button type="button" class="an-b" data-gal>🖼️ Choisir dans mes fichiers</button>
 <input type="file" accept="image/*" capture="environment" hidden data-fcam><input type="file" accept="image/*,.heic,.heif" multiple hidden data-fgal>
 <div data-apercu style="display:flex;flex-wrap:wrap;gap:12px;margin:10px 0"></div><p data-etat role="status"></p>
 <textarea class="an-i" rows="4" maxlength="500" data-msg placeholder="Message d'anniversaire"></textarea>
 <label><input type="checkbox" data-ok> La personne (ou son parent) accepte l'affichage de son nom et de ses photos sur le réseau SHAMAN</label><br>
 <button class="an-b" data-save>Enregistrer</button><button class="an-b" data-sup hidden>🗑️ Supprimer ma fête</button><p data-info></p></div>`);
 const q=s=>o.querySelector('[data-'+s+']'),info=t=>q('info').textContent=t;
 q('x').onclick=()=>o.remove();
 let photos=[];
 function apercu(){
  q('apercu').innerHTML=photos.map((u,i)=>`<div style="position:relative"><img src="${u}" alt="Photo ${i+1}" style="height:150px;max-width:100%;border-radius:12px;border:3px solid #fff;display:block"><button type="button" data-i="${i}" aria-label="Retirer la photo ${i+1}" style="position:absolute;top:-8px;right:-8px;width:34px;height:34px;border-radius:50%;border:0;background:#c1121f;color:#fff;font-size:18px">✕</button></div>`).join('');
  q('apercu').querySelectorAll('button').forEach(x=>x.onclick=()=>{photos.splice(+x.dataset.i,1);q('etat').textContent='';apercu();});
 }
 async function ajouter(input){
  const files=[...input.files];if(!files.length)return;
  const place=5-photos.length,bts=['cam','gal','save'].map(q);let msg=files.length>place?'5 photos maximum.':'';
  bts.forEach(x=>x.disabled=true);q('etat').textContent='Préparation de la photo…';
  for(const f of files.slice(0,place)){try{photos.push(await small(f));apercu();}catch(e){msg='Photo non lue ('+(f.type||f.name)+') : '+(e&&e.message||'format non pris en charge');}}
  input.value='';bts.forEach(x=>x.disabled=false);q('etat').textContent=msg;
 }
 for(const [bt,inp] of [['cam','fcam'],['gal','fgal']]){q(bt).onclick=()=>q(inp).click();q(inp).onchange=()=>ajouter(q(inp));}
 const tel=()=>q('tel').value.replace(/\D/g,'');
 /* identité : la fiche ouverte par l'administrateur, sinon le compte téléphone + code */
 const wc=oeil(q('code')),wn=oeil(q('neuf'));wn.hidden=true;
 const verrou=v=>{q('tel').readOnly=q('code').readOnly=v;wn.hidden=!v;};
 async function moi(creer){
  if(fiche)return {id:fiche.id};
  if(tel().length<8||q('code').value.length<6)throw Error('entrez votre numéro et un code secret d\'au moins 6 chiffres');
  const j=await espace(tel(),q('code').value,creer);return {id:j.localId,jwt:j.idToken};
 }
 const lireDoc=async(chemin,jwt)=>{try{return obj(await api(chemin,'GET',undefined,false,jwt));}catch(e){if(/^404/.test(e.message))return null;throw e;}};
 function remplir(p){q('nom').value=p.nom||'';q('date').value=p.date||'';q('msg').value=p.message||'';if(p.tel)q('tel').value=p.tel;photos=imgs(p.photos);apercu();q('ok').checked=true;q('sup').hidden=false;}
 if(fiche){q('voir').hidden=true;remplir(fiche);q('code').value=fiche.code||'';verrou(true);wc.hidden=wn.hidden=!fiche.code;}
 const lancer=async(btn,f)=>{q(btn).disabled=true;info('Patientez…');try{await f();}catch(e){info('Impossible : '+(e&&e.message||'erreur inconnue'));}q(btn).disabled=false;};
 q('voir').onclick=()=>lancer('voir',async()=>{const m=await moi(),p=await lireDoc('/anniv_demandes/'+m.id,m.jwt);if(!p)return info('Aucune fête enregistrée avec ce numéro.');remplir(p);verrou(true);info('Modifiez puis touchez « Enregistrer ».');});
 q('sup').onclick=()=>{if(confirm('Supprimer cette fête ?'))lancer('sup',async()=>{const m=await moi();for(const c of ['/anniversaires/','/anniv_demandes/'])await api(c+m.id,'DELETE',undefined,false,m.jwt);if(fiche)await oublier(fiche.tel,fiche.code);else{await compteAuth('delete',{idToken:m.jwt});verrou(false);q('code').value=q('neuf').value='';}['nom','date','msg'].forEach(k=>q(k).value='');photos=[];apercu();q('sup').hidden=true;info('Fête supprimée.');await today();page();compte();});};
 q('save').onclick=()=>{
  const nom=q('nom').value.trim(),date=q('date').value;
  if(!nom||!date||tel().length<8||!photos.length||!q('ok').checked)return info('Remplissez le numéro, le nom, la date, au moins une photo, et cochez l\'accord.');
  lancer('save',async()=>{
   const neuf=q('neuf').value;if(neuf&&neuf.length<6)throw Error('le nouveau code doit avoir au moins 6 caractères');
   const m=await moi(true),c={nom:S(nom),message:S(q('msg').value.trim()),photos:{arrayValue:{values:photos.map(S)}}};
   let code=fiche?fiche.code||'':q('code').value;
   if(neuf){
    const u=await compteAuth('update',{idToken:fiche?(await espace(fiche.tel,code)).idToken:m.jwt,password:neuf});
    if(!u.idToken)throw Error('changement de code refusé');
    code=q('code').value=neuf;q('neuf').value='';if(fiche)fiche.code=neuf;else m.jwt=u.idToken;
   }
   const publie=!!(await lireDoc('/anniversaires/'+m.id,m.jwt));
   if(publie)await api('/anniversaires/'+m.id,'PATCH',{fields:{...c,md:S(date.slice(5))}},false,m.jwt);
   await api('/anniv_demandes/'+m.id,'PATCH',{fields:{...c,date:S(date),tel:S(tel()),accord:{booleanValue:true},...(code?{code:S(code)}:{}),...(publie?{valide:{booleanValue:true}}:{})}},false,m.jwt);
   q('sup').hidden=false;if(!fiche)verrou(true);
   info(publie?'✅ Modifications enregistrées et visibles.':'✅ Enregistré. La fête sera publiée après validation par l\'administrateur.');
   await today(true).catch(()=>{});page();compte();
  });
 };
}
const mdU=(d=new Date())=>d.toISOString().slice(5,10);
async function tout(col){let out=[],t='';do{const r=await api('/'+col+'?pageSize=50'+(t?'&pageToken='+encodeURIComponent(t):''));out=out.concat((r.documents||[]).map(obj));t=r.nextPageToken;}while(t);return out;}
function calendrier(pub){
 const T=window.SHAMAN_THEME,n=new Date();if(!T)return '<p>Calendrier indisponible.</p>';
 let h='';
 for(let i=0;i<366;i++){
  const d=new Date(n.getFullYear(),n.getMonth(),n.getDate()+i,12),md=mdU(d),bis=new Date(d.getFullYear(),1,29).getMonth()===1;
  const f=pub.filter(p=>p.md===md||(!bis&&md==='02-28'&&p.md==='02-29')).map(p=>'🎂 <b>'+E(p.nom)+'</b>').concat(T.eventsOn(d).filter(x=>x.pr>=50).map(x=>E(x.lbl)));
  if(f.length)h+=`<p><b>${d.toLocaleDateString('fr-FR',{day:'numeric',month:'long',year:'numeric'})}</b><br>${[...new Set(f)].join('<br>')}</p>`;
 }
 return h;
}
function badge(n){const b=document.getElementById('anBadge');if(b){b.textContent=n;b.hidden=!n;}}
function carte(p,box){
 const c=document.createElement('div');c.className='card';
 c.innerHTML=`<b>${E(p.nom)}</b> · ${E(p.date||p.md)}${p.tel?' · 📞 '+E(p.tel):''}${p.code?'<br>🔑 Code : <b>'+E(p.code)+'</b>':''}<br>${imgs(p.photos).map(u=>`<img src="${u}" width="80" alt="">`).join(' ')}<p>${E(p.message)}</p>${p.valide?'':'<button class="an-b" data-v>✅ Valider</button>'}<button class="an-b" data-m>✏️ Modifier</button><button class="an-b" data-d>🗑️ Supprimer</button>`;
 c.querySelector('[data-m]').onclick=()=>onglet(p);
 const fail=e=>alert('Action impossible : '+(e&&e.message||'vérifiez la connexion')),v=c.querySelector('[data-v]');
 c.querySelector('[data-d]').onclick=()=>{if(confirm('Supprimer '+p.nom+' ?'))Promise.all([api('/anniversaires/'+p.id,'DELETE'),api('/anniv_demandes/'+p.id,'DELETE')]).then(()=>oublier(p.tel,p.code)).then(()=>liste(box)).catch(fail);};
 if(v)v.onclick=()=>{v.disabled=true;api('/anniversaires/'+p.id,'PATCH',{fields:{nom:p.fields.nom,message:p.fields.message||S(''),photos:p.fields.photos,md:S(p.date.slice(5))}}).then(()=>api('/anniv_demandes/'+p.id+'?updateMask.fieldPaths=valide','PATCH',{fields:{valide:{booleanValue:true}}})).then(()=>{liste(box);feter();}).catch(e=>{v.disabled=false;fail(e);});};
 return c;
}
let seq=0;
async function liste(box){
 const num=++seq;
 box.textContent='Chargement…';
 const res=await Promise.allSettled([tout('anniv_demandes'),tout('anniversaires')]);
 if(num!==seq)return;
 if(!admin()){box.textContent='';return;}
 const [dem,pub]=res.map(r=>r.value||[]);
 try{
  const ids=new Set(dem.map(p=>p.id)),all=dem.concat(pub.filter(p=>!ids.has(p.id)).map(p=>({...p,valide:true})));
  box.innerHTML='<button class="an-b">🔄 Actualiser</button>';box.firstChild.onclick=()=>liste(box);
  res.filter(r=>r.status==='rejected').forEach(r=>box.insertAdjacentHTML('beforeend','<p>⚠️ Erreur Firebase : '+E(r.reason.message)+'</p>'));
  for(const [titre,l] of [['À valider',all.filter(p=>!p.valide)],['Enregistrés et validés',all.filter(p=>p.valide)]]){
   box.insertAdjacentHTML('beforeend',`<h3>${titre} (${l.length})</h3>`);l.forEach(p=>box.appendChild(carte(p,box)));
  }
  badge(all.filter(p=>!p.valide).length);
  box.insertAdjacentHTML('beforeend','<h3>Fêtes du monde, indépendances et anniversaires (12 mois)</h3><div class="card">'+calendrier(pub)+'</div>');
 }catch(e){box.insertAdjacentHTML('beforeend','<p>⚠️ Erreur d\'affichage : '+E(e.message)+'</p>');}
}
async function compte(){
 if(!admin())return badge(0);
 try{const r=await api(':runQuery','POST',{structuredQuery:{from:[{collectionId:'anniv_demandes'}],select:{fields:[{fieldPath:'valide'}]}}});badge(r.filter(x=>x.document&&!x.document.fields?.valide).length);}catch(e){}
}
function page(){
 const box=document.getElementById('anAdmin');if(!box)return;
 if(!admin()){box.textContent='';return badge(0);}
 if(location.hash==='#admin-anniversaire')liste(box);
}
const S14='font-size:14px;padding:9px 14px;box-shadow:0 3px 12px #0006';
const b=el('position:fixed;right:10px;bottom:calc(10px + env(safe-area-inset-bottom,0px));z-index:99970;display:flex;flex-direction:column;align-items:flex-end',
 (PORTAIL?'':`<a class="an-b" href="http://10.10.10.1/login" style="${S14};text-decoration:none">↩️ Portail Wi-Fi</a>`)+`<button class="an-b" style="${S14}">🎂 Fêter mon anniversaire</button>`);
b.querySelector('button').onclick=()=>onglet();
const feter=()=>today().catch(e=>console.warn('anniversaire',e));
feter();let jour=mdU();setInterval(()=>{if(mdU()!==jour){jour=mdU();feter();}},300000);
if(!PORTAIL){addEventListener('hashchange',page);addEventListener('auth-changed',()=>{page();compte();});page();compte();setInterval(compte,60000);}
})();

# Serveur de téléchargement audio / vidéo — mode d'emploi

C'est le « moteur » de l'onglet **⬇️ Téléchargement audio / vidéo** (Admin). Il tourne **hors** de GitHub Pages
(GitHub Pages ne peut pas exécuter de programme). Il utilise **yt-dlp** (≈ 1 800 sites, dont YouTube, TikTok,
Facebook, Instagram, X, Vimeo, sites de streaming, sites pour adultes, liens directs) + **ffmpeg** + un contrôle
**antivirus**. Il n'accepte que **vous** (compte `admin@shamanchooz.wifi`).

## Ce qu'il ne fait pas
- Il **ne casse pas les DRM** (Netflix, Disney+, Prime Video, Canal+…). Ces vidéos sont chiffrées : l'analyse
  l'annonce clairement.
- Aucun outil ne marche sur 100 % des sites en permanence. Quand un site change, le premier réflexe est
  **🔄 Mettre à jour le moteur** (dans ⚙️ Serveur), puis relancer.

## Comment ça marche (tout est automatique, après une première installation)
- **Serveur principal** (votre téléphone avec Termux, ou votre ordinateur) + **serveur de secours** (hébergement gratuit).
- L'application teste le principal ; **s'il ne répond pas, elle bascule toute seule sur le secours**, et revient au
  principal dès qu'il revit. Si le serveur tombe **pendant** une préparation, elle la **reprend toute seule** sur
  l'autre serveur (une fois).
- Les adresses se règlent dans **Admin → ⬇️ Téléchargement → ⚙️ Serveur** (une adresse de secours par ligne).
- Une page web **ne peut pas lancer un programme** sur votre appareil : le lancement se fait donc **une seule fois**
  (bouton « 🚀 Démarrer le serveur automatiquement » dans la même page), puis le serveur se relance tout seul.

## Choisir où le faire tourner (du plus fiable au moins fiable)

### A. Sur votre téléphone Android (gratuit, le plus fiable : c'est votre adresse internet à la maison)
**Méthode automatique (recommandée)** — le dossier `serveur-telechargement` doit être publié avec l'application (même dépôt GitHub) :
1. Installez **Termux** (gratuit, depuis F-Droid). Pour que le serveur démarre aussi avec le téléphone, installez
   **Termux:Boot** (F-Droid) et ouvrez-le une fois.
2. Dans l'application : **Admin → ⬇️ Téléchargement → ⚙️ Serveur → 🚀 Démarrer le serveur automatiquement →
   📋 Copier la commande Termux**. Ouvrez Termux, appui long → **Coller** → Entrée.
3. Attendez « ✅ Serveur prêt » (la première fois, quelques minutes). C'est tout : le serveur tourne en arrière-plan,
   se relance s'il s'arrête, redémarre à chaque ouverture de Termux (et avec le téléphone si Termux:Boot est installé).
   Laissez la notification Termux affichée ; dans les réglages Android, mettez Termux en « sans restriction de batterie ».

**Méthode manuelle** — copiez le dossier dans la mémoire du téléphone, puis dans Termux :
`termux-setup-storage`, `cd ~/storage/downloads/serveur-telechargement` (adaptez), `bash termux-install.sh`.
Cela fait exactement la même installation automatique (paquets, démarrage en arrière-plan, redémarrage automatique).

Adresse à laisser dans l'application : `http://127.0.0.1:8787` (par défaut). Si le navigateur demande l'autorisation
d'accéder à l'appareil / au réseau local, acceptez. Journal du serveur : `~/shaman-telechargement/serveur.log`
(ou dans le dossier d'installation).

### B. Sur un ordinateur Windows / Mac / Linux (gratuit)
**Windows (automatique)** : dans l'application, **🚀 Démarrer le serveur automatiquement → ⬇️ Télécharger le lanceur
Windows**, puis double-cliquez sur `lancer-serveur-shaman.bat`. Ou, si vous avez déjà le dossier : double-cliquez
**`start.bat`**. Il :
1. installe **Python, ffmpeg et Deno** avec `winget` s'ils manquent (Windows 10/11) — si Python vient d'être installé et
   que le script le demande, fermez la fenêtre et double-cliquez de nouveau ;
2. crée l'environnement, installe/met à jour `yt-dlp` ;
3. **vous propose (une fois) de lancer le serveur à chaque ouverture de Windows** (fichier
   `Shaman-serveur.cmd` dans le dossier Démarrage de Windows ; supprimez-le pour désactiver) ;
4. démarre le serveur et **le relance seul s'il s'arrête**.

**Mac / Linux** : lancez `./start.sh` (installez Python 3, ffmpeg et Deno/Node avant). Pour qu'il se relance seul :
`./run-forever.sh`.

Adresse : `http://127.0.0.1:8787` (si vous utilisez l'application sur ce même ordinateur). Pour l'utiliser **depuis
un autre appareil** (votre téléphone), il faut une adresse **https://** : installez `cloudflared` (gratuit) et lancez
`cloudflared tunnel --url http://localhost:8787` ; collez l'adresse `https://….trycloudflare.com` obtenue dans
⚙️ Serveur → **Enregistrer et tester**.

### C. Hébergement gratuit sur internet = votre serveur de secours automatique (Docker)
Les offres gratuites changent : vérifiez les conditions actuelles avant de choisir.
- **Hugging Face Spaces** (type Docker) : créez un Space, envoyez tout le contenu de ce dossier, renommez
  `HUGGINGFACE-README.md` en `README.md`. Le port est 7860. Adresse : `https://VOTRE-COMPTE-NOM-DU-SPACE.hf.space`.
- **Render** : « New → Blueprint », pointez le dépôt ; `render.yaml` est prêt (antivirus ClamAV désactivé car
  trop gourmand pour 512 Mo ; les contrôles intégrés restent actifs). Adresse : `https://….onrender.com`.
- Ensuite, dans l'application : **⚙️ Serveur → Serveur(s) de secours** → collez cette adresse `https://…` →
  **Enregistrer et tester**. À partir de là, la bascule est automatique.
- N'ajoutez comme secours que des serveurs **à vous** : l'application leur envoie votre jeton administrateur.
- `ALLOWED_ORIGINS` est facultatif (par défaut tout le monde peut *appeler* le serveur, mais seul l'administrateur est
  accepté) ; pour restreindre : l'adresse de votre application (ex. `https://votre-compte.github.io`).
- Limites à connaître : mise en veille après inactivité (le réveil prend jusqu'à ~1 minute : l'application attend
  et le signale), disque **temporaire**, et surtout **les adresses de centres de données sont souvent refusées par
  YouTube et d'autres sites** (« confirmez que vous n'êtes pas un robot »). Le secours est donc un **filet de
  sécurité** ; pour ces sites, le serveur principal chez vous (A/B) reste préférable, ou renseignez `PROXY_URL`.

## Utilisation
1. Admin → **⬇️ Téléchargement audio / vidéo** → ouvrez **⚙️ Serveur** : l'état doit afficher **✅ connecté**.
2. Collez le lien → **🔍 Analyser** : vous voyez chaque obstacle rencontré et levé.
3. Quand c'est préparé et contrôlé : **⬇️ Télécharger sur cet appareil** (ou automatique si la case est cochée).

## Antivirus
- Toujours actif : contrôle de l'extension, détection d'exécutable/script déguisé en vidéo, vérification du flux
  avec ffprobe.
- **ClamAV** en plus : inclus dans l'image Docker (`WITH_CLAMAV=1`, ≈ 1 Go de mémoire pour analyser) ou installé sur
  votre machine (`sudo apt install clamav`). La page indique **honnêtement** si ClamAV a analysé ou non.
- Un fichier infecté est supprimé et refusé ; le serveur ne « nettoie » pas un virus, il l'écarte.

## Variables utiles (voir `.env.example`)
`ALLOWED_ORIGINS`, `ADMIN_TOKEN` (mot de passe de secours), `MAX_FILESIZE_MB`, `FILE_TTL_MIN`, `MAX_CONCURRENT`,
`CLAMAV` (auto/on/off), `PROXY_URL`, `COOKIES_FILE`.

## Si ça ne marche pas
| Message | Quoi faire |
|---|---|
| ❌ aucun serveur ne répond | Ni le principal ni le secours ne répondent : lancez le principal (🚀 dans ⚙️ Serveur) ou ajoutez/réveillez un secours. L'application rebascule seule dès qu'un serveur répond. Mixte http/https : utilisez `http://127.0.0.1:8787` ou une adresse `https://`. |
| Accès refusé | Reconnectez-vous à l'espace admin (le serveur vérifie `admin@shamanchooz.wifi`). |
| Pris pour un robot | Réessayez plus tard, utilisez le serveur chez vous (A/B), ou collez vos cookies (Options avancées). |
| Connexion / âge demandé | Collez les cookies de **votre** compte (extension « Get cookies.txt »), format Netscape. |
| YouTube ne marche pas | Vérifiez « YouTube ✅ » dans ⚙️ Serveur (Deno ou Node requis), puis 🔄 Mettre à jour le moteur. |
| Vidéo protégée par DRM | Impossible ici. |

## À savoir
Cet outil est réservé à l'administrateur majeur. Téléchargez uniquement ce dont vous avez le droit de faire une
copie (vos propres vidéos, contenus libres, licences qui le permettent).

---

## Téléphone introuvable : signalement, alarme et règles Firebase (mise à jour du 20 déc. 2026)

- **Erreur « permission-denied » sur la page de signalement** : la collection `radar_signalements` n'avait aucune règle dans `firestore.rules`. Le bloc est maintenant dans le fichier ; il faut le **publier** (Firebase > Firestore Database > Règles > Publier). `AJOUTER-regles-firestore.txt` contient seulement ce bloc, à coller dans vos règles actuelles juste avant l'avant-dernière accolade.
- **Alarme du téléphone recherché** : sirène au volume maximum, puis voix off qui lit le message exactement (numéros dits deux chiffres par deux chiffres), en boucle. **Aucun bouton d'arrêt** n'existe sur ce téléphone (ni dans la notification, ni sur l'écran, ni dans la page web).
- **Activer / désactiver** : seul le téléphone qui a lancé la recherche contrôle l'alarme (bouton sur la page de signalement, sur « Retrouver mon téléphone » et dans l'espace administrateur). L'ordre d'arrêt est `ringAt = 0` dans la Realtime Database : aucune nouvelle règle Realtime Database n'est nécessaire.
- **Depuis la page de signalement** (client non connecté), l'ordre passe par Firestore puis est relayé par l'espace administrateur : il doit être ouvert pour que l'activation/désactivation soit appliquée.
- **Application Android** : recompiler l'APK (le workflow GitHub « APK Retrouver » se lance tout seul après le push des fichiers `.java` et `AndroidManifest.xml`).

### Mise à jour du 21 déc. 2026 : un seul téléphone déclenche l'alarme

- **Plusieurs téléphones peuvent lancer la recherche** (page « Téléphone introuvable ? »). Le **premier** déclenche l'alarme et devient le **téléphone déclencheur** : il reçoit toutes les informations en temps réel (GPS, adresse, batterie, carte Google Maps en plan ou satellite, itinéraire) et peut **activer / désactiver** l'alarme. Les suivants ne font que **relancer la recherche** (position redemandée au téléphone + radar relancé) et sont prévenus que l'alarme sonne déjà.
- **L'administrateur** reçoit tout en temps réel dans « Retrouver un téléphone perdu » (panneau des signalements, mis à jour en direct) et peut désactiver / réactiver l'alarme et relancer la recherche. Désactiver l'alarme = téléphone retrouvé : le son s'arrête et l'écran « perdu » se libère.
- **Message sur le téléphone recherché** : « TÉLÉPHONE PERDU OU VOLÉ — Contactez d'urgence mon numéro : 07 48 93 56 86 », sonnerie très forte + voix off en boucle, sans bouton d'arrêt. Le texte se change dans `LOST_MSG_ADMIN` (index.html).
- **Relancer** : bouton « Relancer la recherche » sur chaque téléphone qui a signalé, à volonté.
- Règles Firestore : le bloc `radar_signalements` a changé (champ `relanceAt` autorisé) : le republier.

- **Vérification avant d'accepter** : un code ticket inconnu, un numéro inconnu, ou un numéro qui ne va pas avec le ticket = signalement refusé. Ensuite vous confirmez toujours la demande à l'écran.
- **Code ticket seul** : il permet de retrouver le numéro (achat en ligne ou vente), puis le téléphone enregistré, et de lancer l'alarme.

### Inscription sans mot de passe
- Sur son propre téléphone Android : application, numéro (obligatoire), accord, autorisation administrateur. E-mail facultatif.
- Il faut : connexion « Anonyme » activée dans Firebase (Authentication), votre validation du téléphone, et l'APK recompilé (workflow « APK Retrouver »).
- Avant de valider, appelez le numéro pour vérifier qu'il est bien sur ce téléphone.
- `portail-login.html` contient un lien vers `proteger-mon-telephone.html` : à renvoyer sur le MikroTik.
- Règles Firestore : la fonction fdOwner accepte maintenant la connexion anonyme : publier firestore.rules.

- **Téléchargement avant connexion** : le routeur garde une copie de l'APK dans son dossier hotspot (script `shaman-apk`, mise à jour chaque nuit). Le portail et la boutique proposent le lien.

- **Plusieurs bornes** (radar) : « Position GPS de la borne Wi-Fi » permet d'ajouter d'autres bornes (maison, dehors…). Chaque borne a une connexion : « Wi-Fi du routeur » ou un port câble (ex : ether2) ; le script `installer-radar-telephone.rsc` doit être réinstallé pour envoyer le port de chaque appareil.

- L'APK est aussi copié sur la branche `apk` (fichier `shaman-retrouver.apk`) : le routeur le récupère sans redirection.

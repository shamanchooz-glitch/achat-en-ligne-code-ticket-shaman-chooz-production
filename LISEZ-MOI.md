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

## Choisir où le faire tourner (du plus fiable au moins fiable)

### A. Sur votre téléphone Android (gratuit, le plus fiable : c'est votre adresse internet à la maison)
1. Installez **Termux** (gratuit, depuis F-Droid).
2. Copiez le dossier `serveur-telechargement` dans la mémoire du téléphone, puis dans Termux :
   `termux-setup-storage` puis `cd ~/storage/downloads/serveur-telechargement` (adaptez le chemin).
3. Tapez `bash termux-install.sh` (installe Python, ffmpeg, Node, puis démarre le serveur).
4. Laissez Termux ouvert. Dans l'application : **Admin → ⬇️ Téléchargement audio / vidéo**. L'adresse par défaut
   `http://127.0.0.1:8787` est la bonne. Si le navigateur demande l'autorisation d'accéder à l'appareil/au réseau
   local, acceptez.

### B. Sur un ordinateur Windows / Mac / Linux (gratuit)
1. Installez **Python 3**, puis ffmpeg (Windows : `winget install ffmpeg`) et Deno (`winget install DenoLand.Deno`).
2. Double-cliquez **`start.bat`** (Windows) ou lancez **`./start.sh`** (Mac/Linux).
3. Même adresse : `http://127.0.0.1:8787` (si vous utilisez l'application sur ce même ordinateur).
4. Pour l'utiliser **depuis un autre appareil** (votre téléphone), il faut une adresse **https://** : installez
   `cloudflared` (gratuit) et lancez `cloudflared tunnel --url http://localhost:8787` ; collez l'adresse
   `https://….trycloudflare.com` obtenue dans ⚙️ Serveur → **Enregistrer et tester**.

### C. Hébergement gratuit sur internet (Docker)
Les offres gratuites changent : vérifiez les conditions actuelles avant de choisir.
- **Hugging Face Spaces** (type Docker) : créez un Space, envoyez tout le contenu de ce dossier, renommez
  `HUGGINGFACE-README.md` en `README.md`. Le port est 7860.
- **Render** : « New → Blueprint », pointez le dépôt ; `render.yaml` est prêt (antivirus ClamAV désactivé car
  trop gourmand pour 512 Mo ; les contrôles intégrés restent actifs).
- Dans les deux cas, définissez `ALLOWED_ORIGINS` = l'adresse de votre application (ex. `https://votre-compte.github.io`).
- Limites à connaître : mise en veille après inactivité (1er chargement lent), disque **temporaire**, et surtout
  **les adresses de centres de données sont souvent refusées par YouTube et d'autres sites** (« confirmez que
  vous n'êtes pas un robot »). Pour ces sites, préférez A ou B, ou renseignez `PROXY_URL`.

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
| ❌ injoignable | Le serveur n'est pas démarré, ou l'adresse est fausse. Mixte http/https : utilisez `http://127.0.0.1:8787` ou une adresse `https://`. |
| Accès refusé | Reconnectez-vous à l'espace admin (le serveur vérifie `admin@shamanchooz.wifi`). |
| Pris pour un robot | Réessayez plus tard, utilisez le serveur chez vous (A/B), ou collez vos cookies (Options avancées). |
| Connexion / âge demandé | Collez les cookies de **votre** compte (extension « Get cookies.txt »), format Netscape. |
| YouTube ne marche pas | Vérifiez « YouTube ✅ » dans ⚙️ Serveur (Deno ou Node requis), puis 🔄 Mettre à jour le moteur. |
| Vidéo protégée par DRM | Impossible ici. |

## À savoir
Cet outil est réservé à l'administrateur majeur. Téléchargez uniquement ce dont vous avez le droit de faire une
copie (vos propres vidéos, contenus libres, licences qui le permettent).

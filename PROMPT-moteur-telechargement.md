# Prompt : moteur de téléchargement audio / vidéo (onglet administrateur)

> À coller tel quel dans une IA de programmation (Claude, ChatGPT…) avec le zip du projet.
> C'est le prompt qui a servi à construire le dossier `serveur-telechargement/` et l'onglet
> « ⬇️ Téléchargement audio / vidéo » de `index.html`.

---

## Rôle
Tu es un ingénieur logiciel senior (Python, JavaScript, ffmpeg, sécurité web). Tu travailles sur mon application
« Achat en ligne code ticket Shaman Chooz » (un seul `index.html` + `sw.js`, Firebase/Firestore, administrateur
`admin@shamanchooz.wifi`). Tu livres un projet **prêt à l'emploi**, testé, en **français**, avec un zip final.

## Objectif
Ajouter dans l'**espace administrateur** un onglet **« Téléchargement audio / vidéo »** qui permet de télécharger
n'importe quelle vidéo, clip, film, musique ou fichier audio, **peu importe la source** : coller l'adresse (URL),
toucher **Analyser**, attendre la préparation, puis toucher **Télécharger** pour enregistrer le fichier sur le
téléphone ou l'ordinateur.

## Moteur (côté serveur)
1. Serveur **Python (Flask)** qui pilote **yt-dlp** (le moteur le plus complet, ≈ 1 800 sites : YouTube, TikTok,
   Facebook, Instagram, X, Vimeo, Dailymotion, Twitch, SoundCloud, sites de streaming, **sites pour adultes**,
   liens directs .mp4/.mp3/.m3u8/.mpd) et **ffmpeg** (fusion image + son, conversion).
2. **Tous les formats et réglages** : vidéo MP4, MKV, WebM, MOV, AVI, FLV ; qualité de la plus petite à la 4K/8K ;
   audio MP3, M4A, AAC, Opus, OGG, FLAC, WAV, ALAC ou original ; débit audio ; sous-titres (intégrés ou .srt à part) ;
   découpe début/fin ; pochette et métadonnées ; listes de lecture (zip) ; compatibilité H.264 + AAC pour que le fichier
   se lise partout.
3. **Analyse qui lève les obstacles** (bouton Analyser) : nettoyer le lien (texte collé autour, suivis publicitaires),
   puis essayer automatiquement, du plus simple au plus avancé : méthode standard → identité de navigateur mobile /
   iPhone → imitation complète d'un navigateur (empreinte TLS) → lecteurs alternatifs YouTube → lecteur universel
   (page web / lien direct) → recherche des liens .m3u8/.mpd/.mp4 cachés dans le code de la page → proxy de
   l'administrateur s'il en a configuré un. Afficher **chaque étape en direct** (« Obstacle levé : accès refusé (403)
   → contourné avec… »). Gérer les cookies **du compte de l'administrateur** (collés, jamais conservés) pour les
   sites qui demandent une connexion ou une confirmation d'âge. Expliquer en français chaque échec (géo-blocage,
   anti-robot, connexion requise, vidéo supprimée, direct pas commencé…) avec une piste de solution.
4. **Antivirus avant livraison** : analyse du fichier avec **ClamAV** s'il est installé, plus des contrôles intégrés
   (extension dangereuse, exécutable/script déguisé en média, validité du flux avec ffprobe). Fichier infecté =
   supprimé et refusé. Afficher le verdict honnêtement (« propre » seulement si une analyse a vraiment eu lieu ;
   sinon dire que ClamAV est absent).
5. **Téléchargement en temps réel** : barre de progression (pourcentage, vitesse, temps restant, étape), possibilité
   d'annuler, **lancement automatique** du téléchargement sur l'appareil dès que le fichier est prêt (case à cocher),
   lien signé à durée limitée, reprise possible (requêtes Range), fichier effacé du serveur après un délai.
6. Mise à jour du moteur en un bouton (« 🔄 Mettre à jour le moteur ») car les sites changent tout le temps ;
   YouTube exige un moteur JavaScript (Deno) : l'inclure dans l'image Docker.

## Interface (dans `index.html`)
- Nouveau bouton dans le menu admin : **⬇️ Téléchargement audio / vidéo** (route `#admin-telechargement`).
- Un champ pour coller le lien + bouton **📋 Coller**, choix **🎬 Vidéo / 🎵 Audio**, qualité, format,
  options avancées, bouton **🔍 Analyser**, puis **⬇️ Télécharger sur cet appareil**.
- Réglage « Serveur » (adresse, test de connexion, état de yt-dlp / ffmpeg / antivirus / YouTube).
- Mobile d'abord, même style que le reste de l'application (variables CSS et thèmes existants), aucun
  `innerHTML` avec du texte venu du web (titres, erreurs) : toujours `textContent`.
- Authentification : le serveur n'accepte que l'**administrateur** (jeton Firebase de `admin@shamanchooz.wifi`
  vérifié côté serveur ; mot de passe d'API en secours). Mettre `sw.js` à jour (nouvelle version de cache, ne
  jamais intercepter `/api/`).

## Serveur gratuit, prêt à l'emploi
Fournir dans le zip, dossier `serveur-telechargement/` : `app.py`, `requirements.txt`, `Dockerfile` (ffmpeg,
ClamAV en option, Deno), `start.sh` (Linux/Mac/Termux), `start.bat` (Windows), `termux-install.sh` (téléphone
Android), `render.yaml`, modèle Hugging Face Spaces, `.env.example` et un **LISEZ-MOI.md** pas à pas en français :
1) sur le téléphone avec Termux, 2) sur un PC, 3) hébergement gratuit Docker, 4) accès depuis internet avec un tunnel.
Expliquer honnêtement les limites des offres gratuites (mise en veille, disque temporaire, adresses de centres de
données souvent bloquées par YouTube : le plus fiable est le serveur chez soi).

## Sécurité
Refuser les adresses internes (SSRF), limiter taille / durée / nombre de téléchargements simultanés, liens de
fichier signés (HMAC) qui expirent, CORS limité à l'adresse de l'application (`ALLOWED_ORIGINS`), en-tête
« accès réseau privé » pour qu'une page https puisse joindre `http://127.0.0.1`, aucun cookie ni mot de passe écrit
dans les journaux ou le zip.

## Limites à respecter (ne pas promettre l'impossible)
- **Pas de contournement des DRM** (Netflix, Disney+, Prime Video, Canal+… : Widevine / PlayReady / FairPlay).
  Le moteur doit détecter ces flux et le dire clairement au lieu de planter ou de livrer un fichier vide.
- Aucun moteur ne peut garantir « 100 % des sites, 100 % du temps » : dire que certains sites bloquent, qu'il faut
  parfois mettre à jour le moteur ou fournir ses cookies.
- Outil réservé à l'administrateur majeur, pour des contenus dont il a le droit de faire une copie.

## Livraison et tests
- Modifier le projet existant sans casser le reste (un seul onglet ajouté), garder le style et la langue.
- **Tester** : syntaxe Python et JavaScript, le serveur de bout en bout (analyse, obstacles, DRM, adresse interne,
  progression, antivirus, faux média refusé, téléchargement signé, Range, annulation), l'interface dans un navigateur
  mobile. Dire clairement ce qui a été testé pour de vrai et ce qui ne l'a pas été (ex. vrais sites sans internet).
- Livrer le **zip complet** + `LISEZ-MOI.md` + une section dans `README.md`.

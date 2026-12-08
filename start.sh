#!/usr/bin/env bash
# Démarre le serveur sur Linux, Mac, Termux (Android) ou conteneur Docker.
cd "$(dirname "$0")" || exit 1

if [ -f /.dockerenv ] || [ -n "$DOCKER_RUN" ]; then
  # Docker : mise à jour de yt-dlp au démarrage (les sites changent souvent), puis serveur de production
  pip install -q -U --user "yt-dlp[default]" 2>/dev/null || true
  (command -v freshclam >/dev/null && freshclam --quiet 2>/dev/null) || true
  exec gunicorn -k gthread -w 1 --threads 24 --timeout 3600 -b "0.0.0.0:${PORT:-7860}" app:app
fi

command -v python3 >/dev/null || { echo "Installez Python 3 (Termux : pkg install python)."; exit 1; }
command -v ffmpeg  >/dev/null || echo "⚠️  ffmpeg manquant : fusion et conversion impossibles (Termux : pkg install ffmpeg)."
command -v deno >/dev/null || command -v node >/dev/null || echo "⚠️  Ni Deno ni Node : YouTube risque de ne pas marcher (Termux : pkg install nodejs)."

[ -d .venv ] || python3 -m venv .venv
. .venv/bin/activate
if [ "$SKIP_PIP" != "1" ]; then   # SKIP_PIP=1 : redémarrage rapide (utilisé par run-forever.sh)
  pip install -q -U pip
  pip install -q -U -r requirements.txt || echo "⚠️  Installation des modules impossible (pas d'internet ?) : on essaie avec ce qui est déjà installé."
  pip install -q -U -r requirements-optional.txt 2>/dev/null || echo "(option « imitation de navigateur » non installée : ce n'est pas grave)"
fi

export PORT="${PORT:-8787}" HOST="${HOST:-0.0.0.0}"
echo "──────────────────────────────────────────────"
echo " Serveur prêt : http://127.0.0.1:$PORT"
echo " Dans l'application : Admin → Téléchargement audio / vidéo"
echo "──────────────────────────────────────────────"
exec python app.py

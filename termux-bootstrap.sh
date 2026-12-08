#!/data/data/com.termux/files/usr/bin/bash
# Télécharge le serveur depuis votre site (le dossier « serveur-telechargement » publié avec l'application)
# puis lance l'installation automatique. L'application vous donne la commande toute prête à coller dans Termux.
#   bash termux-bootstrap.sh https://VOTRE-SITE/VOTRE-DEPOT/serveur-telechargement/
set -e
BASE="${1:-$SHAMAN_BASE}"
[ -n "$BASE" ] || { echo "Adresse du dossier serveur-telechargement manquante."; exit 1; }
BASE="${BASE%/}/"
DIR="$HOME/shaman-telechargement"
mkdir -p "$DIR"
cd "$DIR"
for f in app.py requirements.txt requirements-optional.txt start.sh run-forever.sh termux-install.sh; do
  echo "Téléchargement de $f…"
  if ! curl -fsSL "$BASE$f" -o "$f.new"; then
    echo "❌ Impossible de télécharger $BASE$f"
    echo "   Le dossier serveur-telechargement doit être publié avec l'application (même dépôt GitHub)."
    rm -f "$f.new"
    exit 1
  fi
  mv "$f.new" "$f"
done
chmod +x start.sh run-forever.sh termux-install.sh
bash termux-install.sh

#!/data/data/com.termux/files/usr/bin/bash
# Installation + démarrage AUTOMATIQUE sur un téléphone Android avec l'app Termux (gratuite, F-Droid).
# À lancer une seule fois. Ensuite le serveur :
#   - tourne en arrière-plan et se relance tout seul s'il s'arrête ;
#   - redémarre à chaque ouverture de Termux ;
#   - redémarre avec le téléphone si l'app « Termux:Boot » (gratuite, F-Droid) est installée.
set -e
cd "$(dirname "$0")"
DIR="$(pwd)"
PORT="${PORT:-8787}"
export DEBIAN_FRONTEND=noninteractive

command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock || true

echo "[1/4] Installation des paquets (Python, ffmpeg, Node, curl)…"
pkg update -y
pkg install -y python ffmpeg nodejs git curl
chmod +x start.sh run-forever.sh

echo "[2/4] Démarrage automatique au lancement du téléphone (Termux:Boot)…"
mkdir -p "$HOME/.termux/boot"
cat > "$HOME/.termux/boot/shaman-serveur.sh" <<BOOT
#!/data/data/com.termux/files/usr/bin/sh
termux-wake-lock
cd "$DIR" && nohup ./run-forever.sh >> "$DIR/serveur.log" 2>&1 &
BOOT
chmod +x "$HOME/.termux/boot/shaman-serveur.sh"

echo "[3/4] Démarrage automatique à chaque ouverture de Termux…"
touch "$HOME/.bashrc"
if ! grep -q "shaman-serveur-auto" "$HOME/.bashrc" 2>/dev/null; then
  {
    echo ""
    echo "# shaman-serveur-auto : relance le serveur de téléchargement s'il n'est pas déjà actif"
    echo "(cd \"$DIR\" && nohup ./run-forever.sh >> serveur.log 2>&1 &) >/dev/null 2>&1"
  } >> "$HOME/.bashrc"
fi

echo "[4/4] Démarrage du serveur (la première fois, l'installation peut durer quelques minutes)…"
nohup ./run-forever.sh >> serveur.log 2>&1 &
ok=0
for i in $(seq 1 150); do
  if curl -fs -m 2 "http://127.0.0.1:$PORT/api/health" >/dev/null 2>&1; then ok=1; break; fi
  printf "."
  sleep 2
done
echo ""
if [ "$ok" = 1 ]; then
  echo "✅ Serveur prêt : http://127.0.0.1:$PORT"
  echo "   Retournez dans l'application : Admin → Téléchargement audio / vidéo (état : ✅ connecté)."
  echo "   Laissez la notification Termux affichée : c'est elle qui garde le serveur en vie."
else
  echo "⚠️ Le serveur n'a pas répondu à temps. Regardez les dernières lignes :  tail -n 30 $DIR/serveur.log"
fi

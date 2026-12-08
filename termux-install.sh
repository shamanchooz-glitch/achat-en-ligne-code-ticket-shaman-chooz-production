#!/data/data/com.termux/files/usr/bin/bash
# Installation en une commande sur un téléphone Android avec l'app Termux (gratuite, depuis F-Droid).
set -e
pkg update -y
pkg install -y python ffmpeg nodejs git
cd "$(dirname "$0")"
chmod +x start.sh
echo "Installation terminée. Démarrage…"
./start.sh

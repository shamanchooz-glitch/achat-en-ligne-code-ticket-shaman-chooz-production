#!/usr/bin/env bash
# Garde le serveur allumé : s'il s'arrête (plantage, mise à jour, manque de mémoire), il est relancé tout seul.
# Une seule copie à la fois : si le serveur tourne déjà, ce script ne fait rien.
cd "$(dirname "$0")" || exit 1
PORT="${PORT:-8787}"
PIDF=".run-forever.pid"

# Déjà en route ? (on vérifie que le numéro de processus noté est bien celui de ce script : après un redémarrage
# du téléphone, un vieux numéro peut être réutilisé par un autre programme)
if [ -f "$PIDF" ]; then
  old="$(cat "$PIDF" 2>/dev/null)"
  if [ -n "$old" ] && kill -0 "$old" 2>/dev/null && tr '\0' ' ' < "/proc/$old/cmdline" 2>/dev/null | grep -q "run-forever"; then exit 0; fi
fi
if command -v curl >/dev/null 2>&1 && curl -fs -m 3 "http://127.0.0.1:$PORT/api/health" >/dev/null 2>&1; then exit 0; fi
echo $$ > "$PIDF"
trap 'rm -f "$PIDF"' EXIT
trap 'rm -f "$PIDF"; exit 0' TERM INT HUP

command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock 2>/dev/null

first=1; fast=0
while true; do
  t0=$SECONDS
  if [ "$first" = 1 ]; then ./start.sh; else SKIP_PIP=1 ./start.sh; fi
  first=0
  if [ $((SECONDS - t0)) -lt 15 ]; then fast=$((fast + 1)); else fast=0; fi
  echo "[$(date '+%F %T')] Le serveur s'est arrêté : redémarrage automatique…"
  if [ "$fast" -ge 3 ]; then sleep 120; else sleep 5; fi
done

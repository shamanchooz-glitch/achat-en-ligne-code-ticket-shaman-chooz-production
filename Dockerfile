# Serveur de téléchargement Shaman Chooz — image prête pour un hébergeur gratuit (Docker).
FROM python:3.12-slim

# WITH_CLAMAV=1 : antivirus ClamAV complet (a besoin d'environ 1 Go de mémoire pour analyser).
# WITH_CLAMAV=0 : image légère (hébergeurs gratuits à 512 Mo) — il reste les contrôles intégrés.
ARG WITH_CLAMAV=1

ENV PYTHONUNBUFFERED=1 PORT=7860 DATA_DIR=/data/downloads DOCKER_RUN=1

RUN apt-get update \
 && apt-get install -y --no-install-recommends ffmpeg ca-certificates curl \
 && if [ "$WITH_CLAMAV" = "1" ]; then \
      apt-get install -y --no-install-recommends clamav clamav-freshclam \
      && (freshclam --quiet || true); \
    fi \
 && rm -rf /var/lib/apt/lists/*

# Deno : moteur JavaScript que yt-dlp exige pour YouTube
COPY --from=denoland/deno:bin /deno /usr/local/bin/deno

WORKDIR /app
COPY requirements.txt requirements-optional.txt ./
RUN pip install --no-cache-dir -r requirements.txt \
 && (pip install --no-cache-dir -r requirements-optional.txt || true)
COPY app.py start.sh ./

RUN useradd -m -u 1000 app && mkdir -p /data/downloads && chown -R app /data /app && chmod +x start.sh
USER app
EXPOSE 7860
CMD ["./start.sh"]

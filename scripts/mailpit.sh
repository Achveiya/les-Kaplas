#!/usr/bin/env bash
# Boîte mail locale pour la démo : reçoit les e-mails de Park & See (SMTP localhost:1025),
# lisibles sur http://localhost:8025. Avec podman ou docker.
set -e
OUTIL=$(command -v podman || command -v docker)
if "$OUTIL" ps -a --format '{{.Names}}' | grep -qx mailpit; then
  "$OUTIL" start mailpit >/dev/null
else
  "$OUTIL" run -d --name mailpit -p 1025:1025 -p 8025:8025 docker.io/axllent/mailpit:v1.21 >/dev/null
fi
echo "Mailpit prêt : boîte mail sur http://localhost:8025 (SMTP localhost:1025)"
echo "Dans backend/.env.local : spring.mail.host=localhost et spring.mail.port=1025"

#!/usr/bin/env bash
# Sobe o DevQuest nesta máquina e agenda as cópias e os avisos. Pode rodar de novo quando o .env mudar.
source "$(dirname "$0")/comum.sh"

docker compose version >/dev/null 2>&1 || parar "instale o Docker com o Compose e confira se seu usuário pode usá-lo (docker ps)."

if [ ! -f .env ]; then
  senha="$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')"
  sed "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=$senha/" .env.example > .env
  avisar "Criei $PWD/.env. Preencha DOMAIN, ADMIN_EMAIL e ADMIN_PASSWORD e rode este comando de novo."
  exit 0
fi

dominio="$(valor DOMAIN)"
[ -n "$dominio" ] || parar "preencha DOMAIN no .env."
case "$dominio" in *[:/\ ]*) parar "DOMAIN é só o endereço, sem https:// e sem barra. Exemplo: devquest.com.br" ;; esac

baixar_e_subir

if [ -d /run/systemd/system ]; then
  avisar "Agendando a cópia diária (3h30) e a verificação a cada 10 minutos"
  agendar() { # nome, comando, quando
    sudo tee "/etc/systemd/system/$1.service" >/dev/null <<EOF
[Unit]
Description=DevQuest: $1
After=docker.service

[Service]
Type=oneshot
User=$(id -un)
ExecStart=$2
EOF
    sudo tee "/etc/systemd/system/$1.timer" >/dev/null <<EOF
[Unit]
Description=DevQuest: $1

[Timer]
OnCalendar=$3
Persistent=true

[Install]
WantedBy=timers.target
EOF
  }
  agendar devquest-copia "/usr/bin/env bash \"$PWD/copiar.sh\"" "*-*-* 03:30:00 America/Sao_Paulo"
  agendar devquest-vigia "/usr/bin/env python3 \"$PWD/vigiar.py\"" "*:0/10"
  sudo systemctl daemon-reload
  sudo systemctl enable --now devquest-copia.timer devquest-vigia.timer
fi

[ -n "$(valor SMTP_HOST)" ] || avisar "Falta o serviço de e-mail (SMTP_HOST): por enquanto, ninguém confirma o cadastro por e-mail."
avisar "No ar: https://$dominio"

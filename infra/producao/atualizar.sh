#!/usr/bin/env bash
# Põe no ar a versão mais nova da main. Antes, faz uma cópia de segurança.
source "$(dirname "$0")/comum.sh"

bash ./copiar.sh
avisar "Buscando a configuração mais nova"
git pull --ff-only
# O script pode ter mudado no git pull: carrega de novo.
source ./comum.sh
baixar_e_subir
docker compose restart proxy
docker image prune -f >/dev/null
avisar "Atualizado: https://$(valor DOMAIN)"

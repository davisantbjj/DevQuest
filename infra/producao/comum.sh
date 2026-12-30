# Usado pelos outros scripts desta pasta.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"
umask 077

avisar() { printf '\n==> %s\n' "$*"; }
parar() { printf '\nErro: %s\n' "$*" >&2; exit 1; }

# Valor de uma variável do .env, lido pelo próprio Compose.
valor() { docker compose config --environment | sed -n "s/^$1=//p"; }

pasta_das_copias() {
  local pasta
  pasta="$(valor BACKUP_DIR)"
  [ -n "$pasta" ] || pasta="$HOME/devquest-copias"
  mkdir -p "$pasta"
  (cd "$pasta" && pwd)
}

consultar() { docker compose exec -T db psql -U devquest -d devquest -v ON_ERROR_STOP=1 -Atc "$1"; }

baixar_e_subir() {
  avisar "Baixando a versão $(valor DEVQUEST_VERSION)"
  docker compose pull -q proxy db
  if ! docker compose pull -q api web; then
    avisar "Não deu para baixar as imagens prontas. Montando aqui, o que pede uns 4 GB de memória"
    docker compose build api web
  fi
  avisar "Subindo"
  docker compose up -d --wait --remove-orphans
}

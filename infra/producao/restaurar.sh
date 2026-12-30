#!/usr/bin/env bash
# Troca o banco e as imagens atuais pelos de uma cópia. Uso: restaurar.sh ARQUIVO
source_dir="$(dirname "$0")"
arquivo="$(realpath "${1:?informe o arquivo da cópia}")"
source "$source_dir/comum.sh"

trabalho="$(mktemp -d)"
trap 'rm -rf "$trabalho"' EXIT
tar -C "$trabalho" -xf "$arquivo" banco.dump imagens.tar

if [ "${2:-}" != "--sim" ]; then
  printf 'Tudo o que mudou no site depois desta cópia será perdido:\n%s\nDigite RESTAURAR para continuar: ' "$arquivo"
  read -r resposta
  [ "$resposta" = "RESTAURAR" ] || parar "nada foi mudado."
fi

docker compose up -d --wait db
docker compose stop api
# Quem já excluiu a conta. A cópia pode trazer essas pessoas de volta. Banco novo ainda não tem a tabela.
excluidas=""
if [ "$(consultar "SELECT to_regclass('users') IS NOT NULL")" = t ]; then
  excluidas="$(consultar "SELECT id FROM users WHERE status = 'DELETED'" | paste -sd, -)"
  # Até aqui nada mudou: guarda o estado atual, para dar para voltar atrás.
  bash ./copiar.sh
fi

avisar "Restaurando o banco e as imagens"
docker compose exec -T db pg_restore -U devquest -d postgres --clean --if-exists --create --exit-on-error < "$trabalho/banco.dump"
docker compose run --rm -T --no-deps --entrypoint sh api \
  -c 'find /data/assets -mindepth 1 -delete && tar -C /data/assets -xf -' < "$trabalho/imagens.tar"

ERASE_AGAIN=""
if [ -n "$excluidas" ]; then
  ERASE_AGAIN="$(consultar "SELECT id FROM users WHERE status <> 'DELETED' AND id = ANY('{$excluidas}')" | paste -sd, -)"
fi
export ERASE_AGAIN
docker compose up -d --wait
if [ -n "$ERASE_AGAIN" ]; then
  avisar "Contas excluídas de novo: $(tr ',' '\n' <<< "$ERASE_AGAIN" | wc -l)"
fi
avisar "Restaurado. Confira o site: https://$(valor DOMAIN)"

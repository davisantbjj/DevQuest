#!/usr/bin/env bash
# Cópia de segurança do banco e das imagens das lições, em um arquivo só.
source "$(dirname "$0")/comum.sh"

pasta="$(pasta_das_copias)"
nome="devquest-$(date -u +%Y%m%dT%H%M%SZ).tar"
trabalho="$(mktemp -d "$pasta/.copia-XXXXXX")"
trap 'rm -rf "$trabalho"' EXIT

avisar "Copiando o banco e as imagens"
docker compose exec -T db pg_dump -U devquest -Fc devquest > "$trabalho/banco.dump"
docker compose exec -T db pg_restore --list < "$trabalho/banco.dump" >/dev/null
# Depois do banco: uma imagem enviada no meio sobra na cópia, mas nenhuma falta.
docker compose run --rm -T --no-deps --entrypoint tar api -C /data/assets -cf - . > "$trabalho/imagens.tar"
tar -C "$trabalho" -cf "$trabalho/$nome" banco.dump imagens.tar
mv "$trabalho/$nome" "$pasta/$nome"

dias="$(valor BACKUP_DAYS)"
find "$pasta" -maxdepth 1 -name 'devquest-*.tar' -mtime "+${dias:-14}" -delete

destino="$(valor BACKUP_UPLOAD_URL)"
if [ -n "$destino" ]; then
  avisar "Enviando para fora da máquina"
  # Pela entrada padrão: o endereço dá permissão de gravar e não deve aparecer na lista de processos.
  printf 'url = "%s/%s"\n' "${destino%/}" "$nome" |
    curl -fsS --retry 3 -o /dev/null -T "$pasta/$nome" -K -
fi

avisar "Cópia pronta: $pasta/$nome"

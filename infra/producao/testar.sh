#!/usr/bin/env bash
# Sobe a produção em localhost, faz uma cópia, estraga tudo e restaura. O CI roda isto em cada pull request.
# Usa volumes próprios (projeto devquest-teste) e as portas 18080 e 18443, para não disputar a 80 e a 443.
set -euo pipefail
cd "$(dirname "$0")"
trabalho="$(mktemp -d)"
# Uma variável do terminal vale mais que o arquivo do teste.
unset ADMIN_EMAIL ADMIN_PASSWORD DOMAIN POSTGRES_PASSWORD
export COMPOSE_PROJECT_NAME=devquest-teste COMPOSE_ENV_FILES="$trabalho/teste.env"
cat > "$COMPOSE_ENV_FILES" <<EOF
DOMAIN=localhost
HTTP_PORT=18080
HTTPS_PORT=18443
POSTGRES_PASSWORD=so-para-o-teste
ADMIN_EMAIL=admin@exemplo.com
ADMIN_PASSWORD='senha do \$administrador'
BACKUP_DIR=$trabalho/copias
EOF
limpar() {
  local codigo=$?
  [ "$codigo" = 0 ] || docker compose logs --no-color --tail 100
  docker compose down -v
  rm -rf "$trabalho"
}
trap limpar EXIT

falhar() { echo "FALHOU: $*" >&2; exit 1; }
sql() { docker compose exec -T db psql -U devquest -d devquest -v ON_ERROR_STOP=1 -qAtc "$1"; }
no_api() { docker compose exec -T api sh -c "$1"; }

# O endereço continua http(s)://localhost; só a conexão vai para as portas do teste.
curl() { command curl --noproxy localhost --connect-to localhost:80:127.0.0.1:18080 --connect-to localhost:443:127.0.0.1:18443 "$@"; }

docker compose up -d --wait

echo "== HTTPS"
[ "$(curl -s -o /dev/null -w '%{http_code} %{redirect_url}' http://localhost/)" = "308 https://localhost/" ] || falhar "HTTP não leva a HTTPS"
curl -fsSk https://localhost/trilhas | grep '<div id="root">' >/dev/null || falhar "a tela não abriu"
curl -fsSk -D "$trabalho/cabecalhos" -c "$trabalho/cookies" -o /dev/null https://localhost/api/v1/auth/csrf
grep -qi '^strict-transport-security' "$trabalho/cabecalhos" || falhar "sem HSTS"

echo "== Login do administrador, com cookie só por HTTPS"
token="$(awk '$6 == "XSRF-TOKEN" { print $7 }' "$trabalho/cookies")"
curl -fsSk -b "$trabalho/cookies" -D "$trabalho/cabecalhos" -o /dev/null -H "X-XSRF-TOKEN: $token" \
  --json '{"email":"admin@exemplo.com","password":"senha do $administrador"}' https://localhost/api/v1/auth/login
grep -i '^set-cookie: SESSION=' "$trabalho/cabecalhos" | grep -i 'secure' >/dev/null || falhar "cookie da sessão sem Secure"

echo "== Cópia e restauração"
sql "INSERT INTO users (id, name, email, status, email_verified_at) VALUES
  ('00000000-0000-0000-0000-00000000000a', 'Fica', 'fica@exemplo.com', 'ACTIVE', now()),
  ('00000000-0000-0000-0000-00000000000b', 'Sai', 'sai@exemplo.com', 'ACTIVE', now())"
no_api 'echo imagem > /data/assets/teste.png'
bash ./copiar.sh
copia="$(ls "$trabalho"/copias/devquest-*.tar)"

sql "UPDATE users SET status = 'DELETED', email = NULL, email_verified_at = NULL WHERE name = 'Sai';
  DELETE FROM users WHERE name = 'Fica'"
no_api 'rm /data/assets/teste.png'
bash ./restaurar.sh "$copia" --sim

[ "$(no_api 'cat /data/assets/teste.png')" = imagem ] || falhar "a imagem não voltou"
no_api 'echo outra > /data/assets/outra.png' || falhar "a API não consegue mais gravar imagens"
[ "$(sql "SELECT status FROM users WHERE email = 'fica@exemplo.com'")" = ACTIVE ] || falhar "a conta não voltou"
[ "$(sql "SELECT status FROM users WHERE id = '00000000-0000-0000-0000-00000000000b'")" = DELETED ] || falhar "a exclusão não foi refeita"
[ -z "$(sql "SELECT 1 FROM users WHERE email = 'sai@exemplo.com'")" ] || falhar "o e-mail de quem saiu voltou"

echo "== Vigia"
python3 vigiar.py
docker compose stop -t 1 web
if python3 vigiar.py; then falhar "o vigia não viu um serviço parado"; fi

echo "PASSOU"

-- Parte 1: espera crescente em login, cadastro e reenvio de e-mail.
-- A chave é um hash: a tabela não guarda o e-mail nem o IP em texto.

CREATE TABLE attempt_limits (
  key           text PRIMARY KEY,
  attempts      int NOT NULL,
  blocked_until timestamptz,
  updated_at    timestamptz NOT NULL
);
CREATE INDEX ON attempt_limits (updated_at);

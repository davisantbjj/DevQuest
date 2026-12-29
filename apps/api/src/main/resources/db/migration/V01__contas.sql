-- Parte 1: conta por e-mail, papéis e aceite dos termos.
-- As tabelas spring_session e spring_session_attributes vêm do script oficial do Spring Session JDBC.

CREATE TABLE users (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name              text NOT NULL,
  email             text UNIQUE,
  email_verified_at timestamptz,
  password_hash     text,                      -- nulo para quem só usa Google
  status            text NOT NULL DEFAULT 'PENDING_VERIFICATION'
                    CHECK (status IN ('PENDING_VERIFICATION','ACTIVE','BLOCKED','DELETED')),
  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  CHECK (email = lower(btrim(email))),
  CHECK (status = 'DELETED' OR email IS NOT NULL),
  CHECK (status <> 'DELETED' OR (email IS NULL AND password_hash IS NULL)),
  CHECK (status <> 'ACTIVE' OR email_verified_at IS NOT NULL)
);

CREATE TABLE user_roles (
  user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role    text NOT NULL CHECK (role IN ('STUDENT','CONTENT_EDITOR','CONTENT_REVIEWER','ADMIN')),
  PRIMARY KEY (user_id, role)
);

-- Confirmação de e-mail e recuperação de senha. Guarda só o hash do token.
CREATE TABLE user_tokens (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  purpose    text NOT NULL CHECK (purpose IN ('EMAIL_VERIFICATION','PASSWORD_RESET')),
  token_hash text NOT NULL UNIQUE,
  expires_at timestamptz NOT NULL,
  used_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON user_tokens (user_id, purpose);

CREATE TABLE user_consents (
  user_id     uuid NOT NULL REFERENCES users(id),
  document    text NOT NULL CHECK (document IN ('TERMS','PRIVACY')),
  version     text NOT NULL,
  accepted_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, document, version)
);

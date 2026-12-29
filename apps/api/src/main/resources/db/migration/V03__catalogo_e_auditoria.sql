-- Parte 3: áreas, trilhas, jornadas, módulos, unidades e auditoria administrativa.

CREATE TABLE learning_areas (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  slug        text NOT NULL UNIQUE,
  title       text NOT NULL,
  description text NOT NULL DEFAULT '',
  status      text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED'))
);

CREATE TABLE learning_paths (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  area_id     uuid NOT NULL REFERENCES learning_areas(id),
  slug        text NOT NULL UNIQUE,
  title       text NOT NULL,
  description text NOT NULL DEFAULT '',
  difficulty  text NOT NULL CHECK (difficulty IN ('BEGINNER','BASIC','INTERMEDIATE','ADVANCED')),
  status      text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED')),
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON learning_paths (area_id, status);

CREATE TABLE path_prerequisites (
  path_id              uuid NOT NULL REFERENCES learning_paths(id) ON DELETE CASCADE,
  prerequisite_path_id uuid NOT NULL REFERENCES learning_paths(id),
  PRIMARY KEY (path_id, prerequisite_path_id),
  CHECK (path_id <> prerequisite_path_id)
);

-- DEFERRABLE permite trocar posições dentro de uma transação.
CREATE TABLE modules (
  id       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  path_id  uuid NOT NULL REFERENCES learning_paths(id),
  title    text NOT NULL,
  position int  NOT NULL CHECK (position > 0),
  UNIQUE (path_id, position) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE units (
  id        uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  module_id uuid NOT NULL REFERENCES modules(id),
  title     text NOT NULL,
  position  int  NOT NULL CHECK (position > 0),
  UNIQUE (module_id, position) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE audit_logs (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  actor_user_id uuid REFERENCES users(id),     -- nulo quando a ação é do sistema
  action        text NOT NULL,
  target_type   text NOT NULL,
  target_id     uuid,
  metadata      jsonb NOT NULL DEFAULT '{}',
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON audit_logs (created_at DESC);
CREATE INDEX ON audit_logs (target_type, target_id);

-- Jornada: sequência de trilhas para quem quer um caminho pronto, como "Do zero ao primeiro projeto".
CREATE TABLE journeys (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  slug        text NOT NULL UNIQUE,
  title       text NOT NULL,
  description text NOT NULL DEFAULT '',
  status      text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED'))
);

CREATE TABLE journey_paths (
  journey_id uuid NOT NULL REFERENCES journeys(id) ON DELETE CASCADE,
  path_id    uuid NOT NULL REFERENCES learning_paths(id),
  position   int  NOT NULL CHECK (position > 0),
  PRIMARY KEY (journey_id, path_id),
  UNIQUE (journey_id, position) DEFERRABLE INITIALLY DEFERRED
);

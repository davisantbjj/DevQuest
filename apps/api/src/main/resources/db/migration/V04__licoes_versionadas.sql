-- Parte 4: lições com versões imutáveis, revisão editorial e imagens.

-- A lição é só a identidade e o lugar na trilha. O conteúdo mora na versão.
CREATE TABLE lessons (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  unit_id     uuid NOT NULL REFERENCES units(id),
  position    int  NOT NULL CHECK (position > 0),
  archived_at timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  UNIQUE (unit_id, position) DEFERRABLE INITIALLY DEFERRED
);

-- Pré-requisito extra, além da ordem da trilha. Pode apontar para lição de outra trilha.
CREATE TABLE lesson_prerequisites (
  lesson_id              uuid NOT NULL REFERENCES lessons(id) ON DELETE CASCADE,
  prerequisite_lesson_id uuid NOT NULL REFERENCES lessons(id),
  PRIMARY KEY (lesson_id, prerequisite_lesson_id),
  CHECK (lesson_id <> prerequisite_lesson_id)
);

CREATE TABLE lesson_versions (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  lesson_id         uuid NOT NULL REFERENCES lessons(id),
  version           int  NOT NULL CHECK (version > 0),
  status            text NOT NULL DEFAULT 'DRAFT'
                    CHECK (status IN ('DRAFT','TECHNICAL_REVIEW','PEDAGOGICAL_REVIEW','APPROVED','PUBLISHED','ARCHIVED')),
  title             text NOT NULL,
  objective         text NOT NULL DEFAULT '',
  estimated_minutes int  NOT NULL DEFAULT 5 CHECK (estimated_minutes BETWEEN 1 AND 60),
  xp_reward         int  NOT NULL DEFAULT 20 CHECK (xp_reward BETWEEN 0 AND 100),
  content           jsonb NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(content) = 'array'),
  source_references jsonb NOT NULL DEFAULT '[]' CHECK (jsonb_typeof(source_references) = 'array'),
  lock_version      int  NOT NULL DEFAULT 0,    -- trava otimista do editor
  author_id         uuid NOT NULL REFERENCES users(id),
  published_by      uuid REFERENCES users(id),
  published_at      timestamptz,
  created_at        timestamptz NOT NULL DEFAULT now(),
  updated_at        timestamptz NOT NULL DEFAULT now(),
  UNIQUE (lesson_id, version),
  UNIQUE (id, lesson_id),
  CHECK (status <> 'PUBLISHED' OR (published_at IS NOT NULL AND published_by IS NOT NULL))
);
CREATE UNIQUE INDEX one_published_version ON lesson_versions (lesson_id) WHERE status = 'PUBLISHED';
CREATE UNIQUE INDEX one_open_version ON lesson_versions (lesson_id)
  WHERE status IN ('DRAFT','TECHNICAL_REVIEW','PEDAGOGICAL_REVIEW','APPROVED');

CREATE TABLE content_reviews (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  lesson_version_id uuid NOT NULL REFERENCES lesson_versions(id) ON DELETE CASCADE,
  stage             text NOT NULL CHECK (stage IN ('TECHNICAL','PEDAGOGICAL','PUBLICATION')),
  decision          text NOT NULL CHECK (decision IN ('APPROVED','CHANGES_REQUESTED')),
  comment           text NOT NULL DEFAULT '',
  reviewer_id       uuid NOT NULL REFERENCES users(id),
  created_at        timestamptz NOT NULL DEFAULT now(),
  -- PUBLICATION só registra a devolução de uma versão já aprovada; publicar fica em lesson_versions.
  CHECK (stage <> 'PUBLICATION' OR decision = 'CHANGES_REQUESTED'),
  CHECK (decision = 'APPROVED' OR btrim(comment) <> '')
);
CREATE INDEX ON content_reviews (lesson_version_id, created_at);

CREATE TABLE content_assets (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  lesson_id   uuid NOT NULL REFERENCES lessons(id),
  storage_key text NOT NULL UNIQUE,
  mime_type   text NOT NULL,
  size_bytes  int  NOT NULL CHECK (size_bytes > 0),
  alt_text    text NOT NULL CHECK (btrim(alt_text) <> ''),
  credit      text NOT NULL DEFAULT '',         -- autoria e licença da imagem
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ON content_assets (lesson_id);

-- Fora do rascunho, o conteúdo não muda mais: só o status e os dados de publicação.
CREATE FUNCTION guard_lesson_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.status <> 'DRAFT' THEN
      RAISE EXCEPTION 'versao % nao e rascunho e nao pode ser apagada', OLD.id;
    END IF;
    RETURN OLD;
  END IF;
  IF OLD.status <> 'DRAFT' AND
     (NEW.lesson_id, NEW.version, NEW.title, NEW.objective, NEW.estimated_minutes, NEW.xp_reward,
      NEW.content, NEW.source_references, NEW.author_id)
     IS DISTINCT FROM
     (OLD.lesson_id, OLD.version, OLD.title, OLD.objective, OLD.estimated_minutes, OLD.xp_reward,
      OLD.content, OLD.source_references, OLD.author_id) THEN
    RAISE EXCEPTION 'versao % esta congelada (status %)', OLD.id, OLD.status;
  END IF;
  IF OLD.status = 'ARCHIVED' AND NEW.status <> 'ARCHIVED'
     OR OLD.status = 'PUBLISHED' AND NEW.status NOT IN ('PUBLISHED','ARCHIVED') THEN
    RAISE EXCEPTION 'versao % nao pode voltar de % para %', OLD.id, OLD.status, NEW.status;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER lesson_version_guard BEFORE UPDATE OR DELETE ON lesson_versions
  FOR EACH ROW EXECUTE FUNCTION guard_lesson_version();

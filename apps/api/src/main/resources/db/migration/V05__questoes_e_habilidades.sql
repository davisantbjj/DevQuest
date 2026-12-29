-- Parte 5: questões, gabarito separado e habilidades.

CREATE TABLE skills (
  id       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  code     text NOT NULL UNIQUE,
  name     text NOT NULL,
  area_id  uuid NOT NULL REFERENCES learning_areas(id)
);

-- body vai para o navegador; answer_key e explanation só saem depois da resposta.
CREATE TABLE questions (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  lesson_version_id uuid NOT NULL REFERENCES lesson_versions(id) ON DELETE CASCADE,
  question_key      uuid NOT NULL DEFAULT gen_random_uuid(),  -- igual em todas as versões da mesma questão
  position          int  NOT NULL CHECK (position > 0),
  type              text NOT NULL CHECK (type IN ('SINGLE_CHOICE','MULTIPLE_CHOICE','FILL_BLANK','ORDER_BLOCKS')),
  prompt            text NOT NULL,
  body              jsonb NOT NULL,
  answer_key        jsonb NOT NULL,
  hint              text,
  explanation       text NOT NULL,
  UNIQUE (lesson_version_id, position) DEFERRABLE INITIALLY DEFERRED,
  UNIQUE (lesson_version_id, question_key),
  UNIQUE (id, lesson_version_id)
);

CREATE TABLE question_skills (
  question_id uuid NOT NULL REFERENCES questions(id) ON DELETE CASCADE,
  skill_id    uuid NOT NULL REFERENCES skills(id),
  PRIMARY KEY (question_id, skill_id)
);
CREATE INDEX ON question_skills (skill_id);

CREATE FUNCTION guard_question() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE st text;
BEGIN
  IF TG_OP IN ('UPDATE','DELETE') THEN
    SELECT status INTO st FROM lesson_versions WHERE id = OLD.lesson_version_id;
    IF st <> 'DRAFT' THEN RAISE EXCEPTION 'questao de versao congelada (status %)', st; END IF;
  END IF;
  IF TG_OP IN ('INSERT','UPDATE') THEN
    SELECT status INTO st FROM lesson_versions WHERE id = NEW.lesson_version_id;
    IF st <> 'DRAFT' THEN RAISE EXCEPTION 'questao de versao congelada (status %)', st; END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END $$;
CREATE TRIGGER question_guard BEFORE INSERT OR UPDATE OR DELETE ON questions
  FOR EACH ROW EXECUTE FUNCTION guard_question();

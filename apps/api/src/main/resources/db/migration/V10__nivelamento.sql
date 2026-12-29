-- Parte 10: teste por módulo, para pular o que o aluno já domina, e nivelamento geral na entrada.

-- SKIPPED = dispensada pelo teste do módulo ou pelo nivelamento geral. Libera a lição seguinte e conta para concluir a trilha, mas não paga XP.
-- Se o aluno abrir uma lição dispensada, ela continua SKIPPED até ser concluída, para não bloquear as próximas.
ALTER TABLE lesson_progress DROP CONSTRAINT lesson_progress_status_check;
ALTER TABLE lesson_progress ADD CONSTRAINT lesson_progress_status_check
  CHECK (status IN ('IN_PROGRESS','SKIPPED','COMPLETED'));

CREATE TABLE placement_tests (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id),
  module_id   uuid NOT NULL REFERENCES modules(id) ON DELETE CASCADE,
  started_at  timestamptz NOT NULL DEFAULT now(),
  finished_at timestamptz,
  score       int CHECK (score BETWEEN 0 AND 100),
  passed      boolean,
  CHECK ((finished_at IS NULL) = (score IS NULL)),
  CHECK ((finished_at IS NULL) = (passed IS NULL))
);
CREATE UNIQUE INDEX one_open_placement_test ON placement_tests (user_id, module_id) WHERE finished_at IS NULL;
CREATE INDEX ON placement_tests (user_id, module_id, finished_at DESC);

-- As questões são sorteadas ao abrir o teste, entre as lições publicadas do módulo.
CREATE TABLE placement_test_questions (
  test_id     uuid NOT NULL REFERENCES placement_tests(id) ON DELETE CASCADE,
  question_id uuid NOT NULL REFERENCES questions(id),
  position    int  NOT NULL CHECK (position > 0),
  answer      jsonb,
  is_correct  boolean,
  PRIMARY KEY (test_id, question_id),
  UNIQUE (test_id, position)
);

-- Nivelamento geral: percorre várias trilhas, ajusta a dificuldade e sugere onde começar.
CREATE TABLE level_assessments (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id       uuid NOT NULL REFERENCES users(id),
  started_at    timestamptz NOT NULL DEFAULT now(),
  finished_at   timestamptz,
  overall_level text CHECK (overall_level IN ('BEGINNER','BASIC','INTERMEDIATE','ADVANCED')),
  accepted_at   timestamptz,                   -- quando o aluno confirmou o ponto de partida
  CHECK ((finished_at IS NULL) = (overall_level IS NULL)),
  CHECK (accepted_at IS NULL OR finished_at IS NOT NULL)
);
CREATE UNIQUE INDEX one_open_assessment ON level_assessments (user_id) WHERE finished_at IS NULL;
CREATE INDEX ON level_assessments (user_id, finished_at DESC);

-- Resultado por trilha. Sem contato prévio, a trilha não recebe perguntas e fica como BEGINNER.
CREATE TABLE level_assessment_paths (
  assessment_id       uuid NOT NULL REFERENCES level_assessments(id) ON DELETE CASCADE,
  path_id             uuid NOT NULL REFERENCES learning_paths(id),
  position            int NOT NULL CHECK (position > 0),   -- a ordem em que as trilhas são testadas e mostradas
  has_experience      boolean NOT NULL,
  level               text CHECK (level IN ('BEGINNER','BASIC','INTERMEDIATE','ADVANCED')),
  mastered_modules    int CHECK (mastered_modules >= 0),
  total_modules       int CHECK (total_modules >= mastered_modules),
  suggested_module_id uuid REFERENCES modules(id) ON DELETE SET NULL,   -- nulo ao fim = nada a sugerir
  chosen_module_id    uuid REFERENCES modules(id) ON DELETE SET NULL,   -- o que o aluno confirmou
  PRIMARY KEY (assessment_id, path_id),
  UNIQUE (assessment_id, position),
  CHECK ((level IS NULL) = (mastered_modules IS NULL)),
  CHECK ((level IS NULL) = (total_modules IS NULL))
);

-- Uma linha por pergunta mostrada. A próxima só é escolhida depois da resposta anterior.
CREATE TABLE level_assessment_answers (
  assessment_id uuid NOT NULL,
  path_id       uuid NOT NULL,
  question_id   uuid NOT NULL REFERENCES questions(id),
  module_id     uuid NOT NULL REFERENCES modules(id) ON DELETE CASCADE,
  position      int  NOT NULL CHECK (position > 0),
  answer        jsonb,                         -- nulo depois de respondida = "não sei"
  is_correct    boolean,
  answered_at   timestamptz,
  PRIMARY KEY (assessment_id, question_id),
  FOREIGN KEY (assessment_id, path_id) REFERENCES level_assessment_paths (assessment_id, path_id) ON DELETE CASCADE,
  UNIQUE (assessment_id, position),
  CHECK ((answered_at IS NULL) = (is_correct IS NULL)),
  CHECK (answer IS NULL OR answered_at IS NOT NULL)
);
CREATE UNIQUE INDEX one_pending_question ON level_assessment_answers (assessment_id) WHERE answered_at IS NULL;

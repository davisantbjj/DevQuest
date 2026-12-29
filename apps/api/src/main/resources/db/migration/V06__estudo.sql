-- Parte 6: matrícula, passagem pela lição e tentativas.

CREATE TABLE path_enrollments (
  user_id      uuid NOT NULL REFERENCES users(id),
  path_id      uuid NOT NULL REFERENCES learning_paths(id),
  status       text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','COMPLETED')),
  started_at   timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz,
  PRIMARY KEY (user_id, path_id),
  CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);

-- Uma passagem do aluno pela lição, presa à versão que ele abriu.
CREATE TABLE lesson_sessions (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id           uuid NOT NULL REFERENCES users(id),
  lesson_id         uuid NOT NULL,
  lesson_version_id uuid NOT NULL,
  started_at        timestamptz NOT NULL DEFAULT now(),
  completed_at      timestamptz,
  score             int CHECK (score BETWEEN 0 AND 100),   -- % de acerto na primeira tentativa
  FOREIGN KEY (lesson_version_id, lesson_id) REFERENCES lesson_versions (id, lesson_id),
  UNIQUE (id, lesson_version_id),
  CHECK ((completed_at IS NULL) = (score IS NULL))
);
CREATE UNIQUE INDEX one_open_session ON lesson_sessions (user_id, lesson_id) WHERE completed_at IS NULL;
CREATE INDEX ON lesson_sessions (user_id, completed_at DESC);

-- A chave composta impede responder, numa sessão, questão de outra lição ou versão.
CREATE TABLE question_attempts (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  session_id        uuid NOT NULL,
  lesson_version_id uuid NOT NULL,
  question_id       uuid NOT NULL,
  attempt_number    int  NOT NULL CHECK (attempt_number > 0),
  client_attempt_id uuid NOT NULL,             -- gerado no navegador; reenvio não duplica
  answer            jsonb NOT NULL,
  is_correct        boolean NOT NULL,
  attempted_at      timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (session_id, lesson_version_id) REFERENCES lesson_sessions (id, lesson_version_id),
  FOREIGN KEY (question_id, lesson_version_id) REFERENCES questions (id, lesson_version_id),
  UNIQUE (session_id, question_id, attempt_number),
  UNIQUE (session_id, client_attempt_id)
);
CREATE INDEX ON question_attempts (question_id);

-- No máximo uma jornada ativa por aluno. Sem linha aqui, ele estuda só as trilhas que escolheu.
-- O progresso da jornada é calculado a partir das trilhas; sair dela não apaga nada.
CREATE TABLE student_journeys (
  user_id    uuid PRIMARY KEY REFERENCES users(id),
  journey_id uuid NOT NULL REFERENCES journeys(id),
  started_at timestamptz NOT NULL DEFAULT now()
);

-- Parte 9: missões diárias e semanais, e revisão espaçada.

ALTER TABLE daily_activity
  ADD COLUMN reviews_done int NOT NULL DEFAULT 0 CHECK (reviews_done >= 0);

CREATE TABLE mission_templates (
  id        uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  code      text NOT NULL UNIQUE,
  title     text NOT NULL,
  period    text NOT NULL CHECK (period IN ('DAILY','WEEKLY')),
  metric    text NOT NULL CHECK (metric IN ('LESSONS_COMPLETED','REVIEWS_DONE')),
  target    int  NOT NULL CHECK (target > 0),
  xp_reward int  NOT NULL CHECK (xp_reward > 0),
  active    boolean NOT NULL DEFAULT true
);

-- target e xp_reward são copiados do modelo: mudar o modelo não altera missão já entregue.
CREATE TABLE user_missions (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      uuid NOT NULL REFERENCES users(id),
  template_id  uuid NOT NULL REFERENCES mission_templates(id),
  period_start date NOT NULL,                  -- dia, ou segunda-feira da semana, no fuso do aluno
  target       int  NOT NULL CHECK (target > 0),
  xp_reward    int  NOT NULL CHECK (xp_reward > 0),
  progress     int  NOT NULL DEFAULT 0 CHECK (progress >= 0),
  completed_at timestamptz,
  UNIQUE (user_id, template_id, period_start)
);

-- Uma linha por questão a revisar. Usa question_key, que sobrevive a novas versões da lição.
CREATE TABLE review_items (
  user_id       uuid NOT NULL REFERENCES users(id),
  lesson_id     uuid NOT NULL REFERENCES lessons(id),
  question_key  uuid NOT NULL,
  interval_days int  NOT NULL DEFAULT 1 CHECK (interval_days > 0),
  due_on        date NOT NULL,
  PRIMARY KEY (user_id, question_key)
);
CREATE INDEX ON review_items (user_id, due_on);

CREATE TABLE review_attempts (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id           uuid NOT NULL REFERENCES users(id),
  question_id       uuid NOT NULL REFERENCES questions(id),
  client_attempt_id uuid NOT NULL,
  answer            jsonb NOT NULL,
  is_correct        boolean NOT NULL,
  attempted_at      timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, client_attempt_id)
);

INSERT INTO mission_templates (code, title, period, metric, target, xp_reward) VALUES
  ('DAILY_LESSON',   'Conclua 1 lição hoje',            'DAILY',  'LESSONS_COMPLETED', 1,  5),
  ('DAILY_REVIEW',   'Revise 5 questões hoje',          'DAILY',  'REVIEWS_DONE',      5,  5),
  ('WEEKLY_LESSONS', 'Conclua 5 lições nesta semana',   'WEEKLY', 'LESSONS_COMPLETED', 5, 20);

-- Quem já errou questões não começa com a revisão vazia: cada uma volta no dia seguinte ao último erro de primeira.
-- O dia segue o fuso do perfil, como na V08.
INSERT INTO review_items (user_id, lesson_id, question_key, due_on)
SELECT s.user_id, s.lesson_id, q.question_key,
       max((a.attempted_at AT TIME ZONE coalesce(z.name, 'America/Sao_Paulo'))::date) + 1
FROM question_attempts a
JOIN lesson_sessions s ON s.id = a.session_id
JOIN questions q ON q.id = a.question_id
LEFT JOIN student_profiles p ON p.user_id = s.user_id
LEFT JOIN pg_timezone_names z ON z.name = p.timezone
WHERE a.attempt_number = 1 AND NOT a.is_correct
GROUP BY s.user_id, s.lesson_id, q.question_key;

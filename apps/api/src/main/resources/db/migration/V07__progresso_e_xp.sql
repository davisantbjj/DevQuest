-- Parte 7: progresso por lição e livro-razão de XP.

-- Resumo para montar o mapa da trilha sem varrer o histórico.
CREATE TABLE lesson_progress (
  user_id            uuid NOT NULL REFERENCES users(id),
  lesson_id          uuid NOT NULL REFERENCES lessons(id),
  status             text NOT NULL CHECK (status IN ('IN_PROGRESS','COMPLETED')),
  best_score         int CHECK (best_score BETWEEN 0 AND 100),
  first_completed_at timestamptz,
  last_activity_at   timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, lesson_id),
  CHECK ((status = 'COMPLETED') = (first_completed_at IS NOT NULL))
);

CREATE TABLE xp_transactions (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id         uuid NOT NULL REFERENCES users(id),
  amount          int  NOT NULL CHECK (amount <> 0),
  source_type     text NOT NULL CHECK (source_type IN ('LESSON','LESSON_BONUS','MISSION','ADJUSTMENT')),
  source_id       uuid,
  reason          text NOT NULL,
  idempotency_key text NOT NULL,               -- ex.: lesson:<id da lição>
  created_at      timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, idempotency_key),
  CHECK (amount > 0 OR source_type = 'ADJUSTMENT')
);
CREATE INDEX ON xp_transactions (user_id, created_at DESC);

-- Total mantido na mesma transação do livro-razão.
CREATE TABLE student_stats (
  user_id  uuid PRIMARY KEY REFERENCES users(id),
  total_xp int NOT NULL DEFAULT 0 CHECK (total_xp >= 0)
);

-- Quem abriu lições na parte 6 já aparece no mapa.
INSERT INTO lesson_progress (user_id, lesson_id, status, best_score, first_completed_at, last_activity_at)
SELECT user_id, lesson_id, CASE WHEN min(completed_at) IS NULL THEN 'IN_PROGRESS' ELSE 'COMPLETED' END,
       max(score), min(completed_at), max(coalesce(completed_at, started_at))
FROM lesson_sessions GROUP BY user_id, lesson_id;

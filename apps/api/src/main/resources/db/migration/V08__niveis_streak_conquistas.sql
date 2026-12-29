-- Parte 8: níveis, sequência de estudos e conquistas.

CREATE TABLE level_rules (
  level       int PRIMARY KEY CHECK (level > 0),
  xp_required int NOT NULL UNIQUE CHECK (xp_required >= 0),
  title       text NOT NULL
);

CREATE TABLE daily_activity (
  user_id           uuid NOT NULL REFERENCES users(id),
  activity_date     date NOT NULL,
  lessons_completed int  NOT NULL DEFAULT 0 CHECK (lessons_completed >= 0),
  PRIMARY KEY (user_id, activity_date)
);

ALTER TABLE student_stats
  ADD COLUMN current_streak     int NOT NULL DEFAULT 0 CHECK (current_streak >= 0),
  ADD COLUMN longest_streak     int NOT NULL DEFAULT 0,
  ADD COLUMN last_activity_date date,
  ADD CHECK (longest_streak >= current_streak);

CREATE TABLE achievements (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  code        text NOT NULL UNIQUE,
  title       text NOT NULL,
  description text NOT NULL,
  metric      text NOT NULL CHECK (metric IN ('LESSONS_COMPLETED','PERFECT_LESSONS','PATHS_COMPLETED','STREAK_DAYS','SKILLS_MASTERED')),
  threshold   int  NOT NULL CHECK (threshold > 0),
  active      boolean NOT NULL DEFAULT true
);

CREATE TABLE user_achievements (
  user_id        uuid NOT NULL REFERENCES users(id),
  achievement_id uuid NOT NULL REFERENCES achievements(id),
  unlocked_at    timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, achievement_id)
);

INSERT INTO level_rules (level, xp_required, title)
SELECT n, 10 * (n - 1) * (n + 3),
       CASE WHEN n < 5 THEN 'Iniciante' WHEN n < 10 THEN 'Aprendiz' WHEN n < 15 THEN 'Praticante' ELSE 'Especialista' END
FROM generate_series(1, 20) AS n;

INSERT INTO achievements (code, title, description, metric, threshold) VALUES
  ('FIRST_LESSON',   'Primeiro commit',  'Conclua sua primeira lição.',                         'LESSONS_COMPLETED', 1),
  ('TEN_LESSONS',    'Pegou o ritmo',    'Conclua 10 lições.',                                  'LESSONS_COMPLETED', 10),
  ('PERFECT_FIVE',   'Sem conflitos',    'Conclua 5 lições sem errar na primeira tentativa.',   'PERFECT_LESSONS',   5),
  ('FIRST_PATH',     'Trilha completa',  'Conclua uma trilha inteira.',                         'PATHS_COMPLETED',   1),
  ('STREAK_7',       'Semana cheia',     'Estude 7 dias seguidos.',                             'STREAK_DAYS',       7),
  ('SKILL_MASTERED', 'Domínio de tópico','Domine uma habilidade.',                              'SKILLS_MASTERED',   1);


-- Quem já concluiu lições não começa do zero. O dia segue o fuso do perfil, ou o de São Paulo para quem não tem perfil
-- ou usa um nome que o banco não conhece.
INSERT INTO daily_activity (user_id, activity_date, lessons_completed)
SELECT s.user_id, (s.completed_at AT TIME ZONE coalesce(z.name, 'America/Sao_Paulo'))::date, count(*)
FROM lesson_sessions s
LEFT JOIN student_profiles p ON p.user_id = s.user_id
LEFT JOIN pg_timezone_names z ON z.name = p.timezone
WHERE s.completed_at IS NOT NULL
GROUP BY 1, 2;

-- Em dias seguidos, a data menos a posição dela dá sempre o mesmo valor: é o que separa uma sequência da outra.
WITH days AS (
  SELECT user_id, activity_date,
         activity_date - (row_number() OVER (PARTITION BY user_id ORDER BY activity_date))::int AS streak
  FROM daily_activity
), streaks AS (
  SELECT user_id, count(*)::int AS length, max(activity_date) AS last_day FROM days GROUP BY user_id, streak
)
INSERT INTO student_stats (user_id, current_streak, longest_streak, last_activity_date)
SELECT DISTINCT ON (user_id) user_id, length, max(length) OVER (PARTITION BY user_id), last_day
FROM streaks ORDER BY user_id, last_day DESC
ON CONFLICT (user_id) DO UPDATE SET current_streak = excluded.current_streak,
  longest_streak = excluded.longest_streak, last_activity_date = excluded.last_activity_date;

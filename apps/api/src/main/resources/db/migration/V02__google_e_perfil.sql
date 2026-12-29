-- Parte 2: login Google e onboarding.

CREATE TABLE user_identities (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id          uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  provider         text NOT NULL CHECK (provider IN ('GOOGLE')),
  provider_subject text NOT NULL,
  created_at       timestamptz NOT NULL DEFAULT now(),
  UNIQUE (provider, provider_subject),
  UNIQUE (user_id, provider)
);

CREATE TABLE student_profiles (
  user_id                 uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  university_course       text,
  experience_level        text NOT NULL CHECK (experience_level IN ('BEGINNER','BASIC','INTERMEDIATE','ADVANCED')),
  -- Como quer começar: do zero, pelo nivelamento (parte 10) ou escolhendo as trilhas.
  starting_point          text NOT NULL CHECK (starting_point IN ('FROM_SCRATCH','LEVEL_ASSESSMENT','CHOOSE_PATHS')),
  goals                   text[] NOT NULL DEFAULT '{}',
  prior_knowledge         text[] NOT NULL DEFAULT '{}',
  timezone                text NOT NULL DEFAULT 'America/Sao_Paulo',   -- nome IANA
  daily_goal_minutes      int  NOT NULL DEFAULT 10 CHECK (daily_goal_minutes BETWEEN 5 AND 240),
  onboarding_completed_at timestamptz
);

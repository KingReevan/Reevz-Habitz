-- Reevz Habitz: the cloud copy of the habits, their ticks and the categories (Neon project
-- silent-queen-33954804, database neondb — shared with Reevz Actz, whose table is public.acts).
-- Applied to the production branch on 2026-12-14; safe to re-run.
--
-- Devices talk to it only through the Neon Data API, signed in with Neon Auth (the same accounts
-- as Reevz Actz): each request runs as the `authenticated` role, and row-level security limits it
-- to the signed-in account's rows.
--
-- Every row has the same id on every device. Nothing is ever deleted here:
-- - A category or habit deleted for good on a device (deleting a category, Remove Habit without
--   stats, Clear deleted stats) stays with deleted = true, so the other devices drop it too.
--   Devices never send deleted = false for these: an edit made elsewhere can't bring one back.
-- - A completion is one habit ticked on one day. Unticking sets deleted = true; ticking that day
--   again sets it back to false.

CREATE TABLE IF NOT EXISTS public.habit_categories (
  id         uuid        PRIMARY KEY,
  user_id    text        NOT NULL DEFAULT (auth.user_id()),
  name       text        NOT NULL,
  color_key  text        NOT NULL,
  icon_key   text        NOT NULL,
  deleted    boolean     NOT NULL DEFAULT false,
  updated_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE IF NOT EXISTS public.habits (
  id                  uuid        PRIMARY KEY,
  user_id             text        NOT NULL DEFAULT (auth.user_id()),
  name                text        NOT NULL,
  description         text        NOT NULL,
  -- Its minimal version; '' for habits from before minimal completion, until edited.
  minimal_description text        NOT NULL DEFAULT '',
  color_key           text        NOT NULL,
  icon_key            text        NOT NULL,
  start_date          date        NOT NULL,
  -- When it was made, in epoch milliseconds (the phone's clock), as on the phone.
  created_at          bigint      NOT NULL,
  -- Removed with its stats kept (Statistics still shows it); null while active.
  deleted_on          date,
  -- The weekdays it is due on, a mask: Monday = 1, Tuesday = 2, … Sunday = 64; 127 = every day.
  days                integer     NOT NULL DEFAULT 127,
  -- The days of the month it is due on instead, a mask: the 1st = 1, the 2nd = 2, … the 31st =
  -- 2^30; 0 = it goes by its weekdays (every habit from before 2026-12-23).
  month_days          integer     NOT NULL DEFAULT 0,
  -- Its earlier schedules, as the apps write them: 'until:w<ISO weekdays>' or 'until:m<days>',
  -- joined by ';' (e.g. '2026-12-22:w1234567'); '' if its days never changed.
  past_schedules      text        NOT NULL DEFAULT '',
  -- Its place on Home (Habit Order): lower comes first.
  home_position       integer     NOT NULL DEFAULT 0,
  -- A habit_categories id, or null for none. Not a foreign key: the category may be deleted.
  category_id         uuid,
  deleted             boolean     NOT NULL DEFAULT false,
  updated_at          timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE IF NOT EXISTS public.habit_completions (
  habit_id   uuid        NOT NULL,
  day        date        NOT NULL,
  user_id    text        NOT NULL DEFAULT (auth.user_id()),
  -- Done only in the habit's minimal version.
  minimal    boolean     NOT NULL DEFAULT false,
  deleted    boolean     NOT NULL DEFAULT false,
  updated_at timestamptz NOT NULL DEFAULT clock_timestamp(),
  PRIMARY KEY (habit_id, day)
);

-- Added 2026-12-23 (a habit's days can change, or be days of the month): for a table made before.
ALTER TABLE public.habits ADD COLUMN IF NOT EXISTS month_days integer NOT NULL DEFAULT 0;
ALTER TABLE public.habits ADD COLUMN IF NOT EXISTS past_schedules text NOT NULL DEFAULT '';

-- A device asks for "this account's rows changed since <updated_at>", table by table.
CREATE INDEX IF NOT EXISTS habit_categories_user_updated ON public.habit_categories (user_id, updated_at);
CREATE INDEX IF NOT EXISTS habits_user_updated ON public.habits (user_id, updated_at);
CREATE INDEX IF NOT EXISTS habit_completions_user_updated ON public.habit_completions (user_id, updated_at);

-- The server stamps every write, so "changed since" never depends on a device's clock. Kept out
-- of `public`, which the Data API exposes.
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC;

CREATE OR REPLACE FUNCTION private.habitz_touch() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.updated_at := clock_timestamp();
  RETURN NEW;
END
$$;

DROP TRIGGER IF EXISTS habit_categories_touch ON public.habit_categories;
CREATE TRIGGER habit_categories_touch BEFORE INSERT OR UPDATE ON public.habit_categories
  FOR EACH ROW EXECUTE FUNCTION private.habitz_touch();

DROP TRIGGER IF EXISTS habits_touch ON public.habits;
CREATE TRIGGER habits_touch BEFORE INSERT OR UPDATE ON public.habits
  FOR EACH ROW EXECUTE FUNCTION private.habitz_touch();

DROP TRIGGER IF EXISTS habit_completions_touch ON public.habit_completions;
CREATE TRIGGER habit_completions_touch BEFORE INSERT OR UPDATE ON public.habit_completions
  FOR EACH ROW EXECUTE FUNCTION private.habitz_touch();

-- Each account sees and writes only its own rows. A request without a user (no `sub`) matches
-- nothing: NULL = user_id is never true.
ALTER TABLE public.habit_categories ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS habit_categories_own ON public.habit_categories;
CREATE POLICY habit_categories_own ON public.habit_categories FOR ALL TO authenticated
  USING ((SELECT auth.user_id()) = user_id)
  WITH CHECK ((SELECT auth.user_id()) = user_id);

ALTER TABLE public.habits ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS habits_own ON public.habits;
CREATE POLICY habits_own ON public.habits FOR ALL TO authenticated
  USING ((SELECT auth.user_id()) = user_id)
  WITH CHECK ((SELECT auth.user_id()) = user_id);

ALTER TABLE public.habit_completions ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS habit_completions_own ON public.habit_completions;
CREATE POLICY habit_completions_own ON public.habit_completions FOR ALL TO authenticated
  USING ((SELECT auth.user_id()) = user_id)
  WITH CHECK ((SELECT auth.user_id()) = user_id);

-- Read, add and change; never DELETE — deletions are marked, and the cloud keeps everything.
-- Nothing for `anonymous`.
GRANT USAGE ON SCHEMA public TO authenticated;
REVOKE ALL ON public.habit_categories, public.habits, public.habit_completions FROM PUBLIC, anonymous;
GRANT SELECT, INSERT, UPDATE ON public.habit_categories, public.habits, public.habit_completions TO authenticated;
REVOKE DELETE, TRUNCATE ON public.habit_categories, public.habits, public.habit_completions FROM authenticated;

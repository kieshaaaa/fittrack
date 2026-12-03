CREATE TABLE IF NOT EXISTS exercises (
    id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    name_key TEXT NOT NULL UNIQUE,
    muscle_group TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS workout_templates (
    id INTEGER PRIMARY KEY,
    name TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS template_exercises (
    template_id INTEGER NOT NULL REFERENCES workout_templates(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position > 0),
    exercise_id INTEGER NOT NULL REFERENCES exercises(id),
    planned_sets INTEGER NOT NULL CHECK (planned_sets > 0),
    planned_reps INTEGER NOT NULL CHECK (planned_reps > 0),
    PRIMARY KEY (template_id, position)
);
CREATE TABLE IF NOT EXISTS workout_sessions (
    id INTEGER PRIMARY KEY,
    session_date TEXT NOT NULL,
    notes TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS workout_exercises (
    id INTEGER PRIMARY KEY,
    session_id INTEGER NOT NULL REFERENCES workout_sessions(id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position > 0),
    exercise_id INTEGER NOT NULL REFERENCES exercises(id),
    UNIQUE (session_id, position)
);
CREATE TABLE IF NOT EXISTS set_entries (
    workout_exercise_id INTEGER NOT NULL REFERENCES workout_exercises(id) ON DELETE CASCADE,
    set_number INTEGER NOT NULL CHECK (set_number > 0),
    weight_kg REAL NOT NULL CHECK (weight_kg >= 0),
    reps INTEGER NOT NULL CHECK (reps > 0),
    PRIMARY KEY (workout_exercise_id, set_number)
);
CREATE INDEX IF NOT EXISTS sessions_by_date ON workout_sessions(session_date);
CREATE INDEX IF NOT EXISTS workouts_by_exercise ON workout_exercises(exercise_id);
CREATE INDEX IF NOT EXISTS templates_by_exercise ON template_exercises(exercise_id);

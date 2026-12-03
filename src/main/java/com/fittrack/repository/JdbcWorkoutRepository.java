package com.fittrack.repository;

import com.fittrack.model.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public final class JdbcWorkoutRepository implements WorkoutRepository {
    private final DatabaseManager database;

    public JdbcWorkoutRepository(DatabaseManager database) { this.database = database; }

    @Override
    public long save(WorkoutSession session) throws SQLException {
        return database.transaction(connection -> {
            long id = saveHeader(connection, session);
            try (var insertExercise = connection.prepareStatement("""
                    INSERT INTO workout_exercises(session_id, position, exercise_id)
                    VALUES (?, ?, ?) RETURNING id
                    """);
                 var insertSet = connection.prepareStatement("""
                    INSERT INTO set_entries(workout_exercise_id, set_number, weight_kg, reps)
                    VALUES (?, ?, ?, ?)
                    """)) {
                int position = 0;
                for (var entry : session.exercises()) {
                    insertExercise.setLong(1, id);
                    insertExercise.setInt(2, ++position);
                    insertExercise.setLong(3, entry.exercise().id());
                    long entryId = returnedId(insertExercise);
                    int number = 0;
                    for (var set : entry.sets()) {
                        insertSet.setLong(1, entryId);
                        insertSet.setInt(2, ++number);
                        insertSet.setDouble(3, set.weightKg());
                        insertSet.setInt(4, set.reps());
                        insertSet.addBatch();
                    }
                    insertSet.executeBatch();
                }
            }
            return id;
        });
    }

    private long saveHeader(Connection connection, WorkoutSession session) throws SQLException {
        if (session.id() == 0) {
            try (var statement = connection.prepareStatement("""
                    INSERT INTO workout_sessions(session_date, notes) VALUES (?, ?) RETURNING id
                    """)) {
                statement.setString(1, session.date().toString());
                statement.setString(2, session.notes());
                return returnedId(statement);
            }
        }
        try (var statement = connection.prepareStatement("""
                UPDATE workout_sessions SET session_date = ?, notes = ? WHERE id = ?
                """)) {
            statement.setString(1, session.date().toString());
            statement.setString(2, session.notes());
            statement.setLong(3, session.id());
            if (statement.executeUpdate() != 1) throw new SQLException("Workout no longer exists.");
        }
        try (var statement = connection.prepareStatement("DELETE FROM workout_exercises WHERE session_id = ?")) {
            statement.setLong(1, session.id());
            statement.executeUpdate();
        }
        return session.id();
    }

    private long returnedId(PreparedStatement statement) throws SQLException {
        try (var rows = statement.executeQuery()) {
            if (!rows.next()) throw new SQLException("Insert did not return an identifier.");
            return rows.getLong(1);
        }
    }

    @Override
    public Optional<WorkoutSession> findById(long id) throws SQLException {
        return read(null, null, null, id).stream().findFirst();
    }

    @Override
    public List<WorkoutSession> findByDateRange(LocalDate from, LocalDate to, Long exerciseId) throws SQLException {
        return read(from, to, exerciseId, null);
    }

    private List<WorkoutSession> read(LocalDate from, LocalDate to, Long exerciseId, Long id) throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT s.id AS session_id, s.session_date, s.notes, w.id AS entry_id,
                       e.id AS exercise_id, e.name, e.muscle_group, t.weight_kg, t.reps
                FROM workout_sessions s
                JOIN workout_exercises w ON w.session_id = s.id
                JOIN exercises e ON e.id = w.exercise_id
                JOIN set_entries t ON t.workout_exercise_id = w.id
                WHERE 1 = 1
                """);
        List<Object> parameters = new ArrayList<>();
        if (from != null) { sql.append(" AND s.session_date >= ?"); parameters.add(from.toString()); }
        if (to != null) { sql.append(" AND s.session_date <= ?"); parameters.add(to.toString()); }
        if (id != null) { sql.append(" AND s.id = ?"); parameters.add(id); }
        if (exerciseId != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM workout_exercises f WHERE f.session_id = s.id AND f.exercise_id = ?)");
            parameters.add(exerciseId);
        }
        sql.append(" ORDER BY s.session_date DESC, s.id DESC, w.position, t.set_number");
        try (var connection = database.open(); var statement = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < parameters.size(); i++) statement.setObject(i + 1, parameters.get(i));
            try (var rows = statement.executeQuery()) {
                Map<Long, SessionRows> sessions = new LinkedHashMap<>();
                while (rows.next()) {
                    long sessionId = rows.getLong("session_id");
                    SessionRows session = sessions.get(sessionId);
                    if (session == null) {
                        session = new SessionRows(LocalDate.parse(rows.getString("session_date")), rows.getString("notes"));
                        sessions.put(sessionId, session);
                    }
                    long entryId = rows.getLong("entry_id");
                    ExerciseRows entry = session.exercises.get(entryId);
                    if (entry == null) {
                        entry = new ExerciseRows(new Exercise(rows.getLong("exercise_id"),
                                rows.getString("name"), rows.getString("muscle_group")), new ArrayList<>());
                        session.exercises.put(entryId, entry);
                    }
                    entry.sets.add(new SetEntry(rows.getDouble("weight_kg"), rows.getInt("reps")));
                }
                return sessions.entrySet().stream().map(row -> new WorkoutSession(row.getKey(),
                        row.getValue().date, row.getValue().notes, row.getValue().exercises.values().stream()
                        .map(entry -> new WorkoutExercise(entry.exercise, entry.sets)).toList())).toList();
            }
        }
    }

    @Override
    public void delete(long id) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("DELETE FROM workout_sessions WHERE id = ?")) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }

    private record ExerciseRows(Exercise exercise, List<SetEntry> sets) {}

    private static final class SessionRows {
        final LocalDate date;
        final String notes;
        final Map<Long, ExerciseRows> exercises = new LinkedHashMap<>();

        SessionRows(LocalDate date, String notes) {
            this.date = date;
            this.notes = notes;
        }
    }
}

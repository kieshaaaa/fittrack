package com.fittrack.repository;

import com.fittrack.model.*;
import java.sql.*;
import java.util.*;

public final class CatalogueRepository {
    private final DatabaseManager database;

    public CatalogueRepository(DatabaseManager database) { this.database = database; }

    public List<Exercise> exercises() throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("SELECT id, name, muscle_group FROM exercises ORDER BY name_key");
             var rows = statement.executeQuery()) {
            List<Exercise> result = new ArrayList<>();
            while (rows.next()) result.add(new Exercise(rows.getLong(1), rows.getString(2), rows.getString(3)));
            return result;
        }
    }

    public boolean saveExercise(Exercise exercise, String nameKey) throws SQLException {
        String sql = exercise.id() == 0
                ? "INSERT INTO exercises(name, name_key, muscle_group) VALUES (?, ?, ?) ON CONFLICT(name_key) DO NOTHING"
                : "UPDATE OR IGNORE exercises SET name = ?, name_key = ?, muscle_group = ? WHERE id = ?";
        try (var connection = database.open(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, exercise.name());
            statement.setString(2, nameKey);
            statement.setString(3, exercise.muscleGroup());
            if (exercise.id() != 0) statement.setLong(4, exercise.id());
            return statement.executeUpdate() == 1;
        }
    }

    public List<WorkoutTemplate> templates() throws SQLException {
        try (var connection = database.open(); var statement = connection.prepareStatement("""
                SELECT t.id, t.name, e.id, e.name, e.muscle_group, x.planned_sets, x.planned_reps
                FROM workout_templates t
                JOIN template_exercises x ON x.template_id = t.id
                JOIN exercises e ON e.id = x.exercise_id
                ORDER BY t.name COLLATE NOCASE, t.id, x.position
                """); var rows = statement.executeQuery()) {
            Map<Long, String> names = new LinkedHashMap<>();
            Map<Long, List<TemplateExercise>> entries = new HashMap<>();
            while (rows.next()) {
                long id = rows.getLong(1);
                names.put(id, rows.getString(2));
                entries.computeIfAbsent(id, ignored -> new ArrayList<>()).add(new TemplateExercise(
                        new Exercise(rows.getLong(3), rows.getString(4), rows.getString(5)),
                        rows.getInt(6), rows.getInt(7)));
            }
            return names.entrySet().stream()
                    .map(row -> new WorkoutTemplate(row.getKey(), row.getValue(), entries.get(row.getKey()))).toList();
        }
    }

    public void saveTemplate(WorkoutTemplate template) throws SQLException {
        database.transaction(connection -> {
            long id = template.id();
            if (id == 0) {
                try (var statement = connection.prepareStatement("INSERT INTO workout_templates(name) VALUES (?) RETURNING id")) {
                    statement.setString(1, template.name());
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next()) throw new SQLException("Insert did not return a template identifier.");
                        id = rows.getLong(1);
                    }
                }
            } else {
                try (var update = connection.prepareStatement("UPDATE workout_templates SET name = ? WHERE id = ?");
                     var clear = connection.prepareStatement("DELETE FROM template_exercises WHERE template_id = ?")) {
                    update.setString(1, template.name());
                    update.setLong(2, id);
                    if (update.executeUpdate() != 1) throw new SQLException("Template no longer exists.");
                    clear.setLong(1, id);
                    clear.executeUpdate();
                }
            }
            try (var statement = connection.prepareStatement("""
                    INSERT INTO template_exercises(template_id, position, exercise_id, planned_sets, planned_reps)
                    VALUES (?, ?, ?, ?, ?)
                    """)) {
                int position = 0;
                for (var entry : template.exercises()) {
                    statement.setLong(1, id);
                    statement.setInt(2, ++position);
                    statement.setLong(3, entry.exercise().id());
                    statement.setInt(4, entry.plannedSets());
                    statement.setInt(5, entry.plannedReps());
                    statement.addBatch();
                }
                statement.executeBatch();
            }
            return null;
        });
    }

    public void deleteTemplate(long id) throws SQLException {
        try (var connection = database.open();
             var statement = connection.prepareStatement("DELETE FROM workout_templates WHERE id = ?")) {
            statement.setLong(1, id);
            statement.executeUpdate();
        }
    }
}

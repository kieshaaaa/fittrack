package com.fittrack.controller;

import com.fittrack.model.*;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.time.LocalDate;
import java.util.*;

final class Editors {
    private Editors() {}

    static HBox row(Node... nodes) { return new HBox(8, nodes); }

    static Button button(String text, Runnable action) {
        Button button = new Button(text);
        button.setOnAction(event -> action.run());
        return button;
    }

    static <T> ComboBox<T> choice(List<T> options, String prompt) {
        ComboBox<T> choice = new ComboBox<>();
        choice.getItems().setAll(options);
        choice.setPromptText(prompt);
        choice.setPrefWidth(210);
        return choice;
    }

    static VBox card(Node... nodes) {
        VBox box = new VBox(8, nodes);
        box.getStyleClass().add("card");
        return box;
    }

    static int integer(TextField field, String label) {
        try { return Integer.parseInt(field.getText().strip()); }
        catch (NumberFormatException failure) { throw new IllegalArgumentException(label + " must be a whole number."); }
    }

    static double decimal(TextField field, String label) {
        try { return Double.parseDouble(field.getText().strip()); }
        catch (NumberFormatException failure) { throw new IllegalArgumentException(label + " must be a number."); }
    }

    static final class WorkoutEditor {
        final DatePicker date = new DatePicker(LocalDate.now());
        final TextArea notes = new TextArea();
        final VBox entries = new VBox(10);
        final List<WorkoutRow> rows = new ArrayList<>();
        final List<Exercise> exercises;
        final Runnable changed;
        long id;

        WorkoutEditor(List<Exercise> exercises, Runnable changed) {
            this.exercises = exercises;
            this.changed = changed;
            date.setEditable(false);
            notes.setPromptText("Session notes (optional)");
            notes.setPrefRowCount(2);
            date.valueProperty().addListener((obs, before, after) -> changed.run());
            notes.textProperty().addListener((obs, before, after) -> changed.run());
        }

        void load(WorkoutSession session) {
            id = session.id();
            date.setValue(session.date());
            notes.setText(session.notes());
            rows.clear();
            entries.getChildren().clear();
            for (var entry : session.exercises()) add(entry.exercise(), entry.sets());
        }

        void add(Exercise selected, List<SetEntry> sets) {
            WorkoutRow entry = new WorkoutRow(exercises, selected, changed);
            entry.box.getChildren().add(0, row(entry.exercise, button("Remove exercise", () -> {
                rows.remove(entry);
                entries.getChildren().remove(entry.box);
                changed.run();
            })));
            for (var set : sets) entry.add(Double.toString(set.weightKg()), Integer.toString(set.reps()));
            if (sets.isEmpty()) entry.add("", "");
            rows.add(entry);
            entries.getChildren().add(entry.box);
            changed.run();
        }

        WorkoutSession draft() {
            List<WorkoutExercise> result = new ArrayList<>();
            for (var row : rows) {
                Exercise exercise = row.exercise.getValue();
                if (exercise == null) throw new IllegalArgumentException("Choose an exercise for each entry.");
                List<SetEntry> sets = new ArrayList<>();
                for (var set : row.sets) {
                    String label = exercise.name() + ", set " + (sets.size() + 1);
                    sets.add(new SetEntry(decimal(set.weight, label + " weight"), integer(set.reps, label + " repetitions")));
                }
                result.add(new WorkoutExercise(exercise, sets));
            }
            return new WorkoutSession(id, date.getValue(), notes.getText(), result);
        }
    }

    private static final class WorkoutRow {
        final ComboBox<Exercise> exercise;
        final VBox setsBox = new VBox(6);
        final VBox box;
        final List<SetFields> sets = new ArrayList<>();
        final Runnable changed;

        WorkoutRow(List<Exercise> exercises, Exercise selected, Runnable changed) {
            this.changed = changed;
            exercise = choice(exercises, "Choose exercise");
            exercise.setValue(selected);
            exercise.valueProperty().addListener((obs, before, after) -> changed.run());
            box = card(setsBox, button("Add set", () -> add("", "")));
        }

        void add(String weight, String reps) {
            TextField weightField = new TextField(weight);
            weightField.setPromptText("Weight (kg)");
            weightField.setPrefColumnCount(10);
            TextField repsField = new TextField(reps);
            repsField.setPromptText("Reps");
            repsField.setPrefColumnCount(8);
            Label number = new Label();
            HBox line = row(number, new Label("Weight (kg)"), weightField, new Label("Reps"), repsField);
            SetFields fields = new SetFields(number, weightField, repsField);
            line.getChildren().add(button("Remove set", () -> {
                sets.remove(fields);
                setsBox.getChildren().remove(line);
                numberSets();
                changed.run();
            }));
            weightField.textProperty().addListener((obs, before, after) -> changed.run());
            repsField.textProperty().addListener((obs, before, after) -> changed.run());
            sets.add(fields);
            setsBox.getChildren().add(line);
            numberSets();
            changed.run();
        }

        private void numberSets() {
            for (int i = 0; i < sets.size(); i++) sets.get(i).number.setText("Set " + (i + 1));
        }
    }

    private record SetFields(Label number, TextField weight, TextField reps) {}

    static final class TemplateEditor {
        final TextField name = new TextField();
        final VBox entries = new VBox(8);
        final List<TemplateFields> rows = new ArrayList<>();
        final List<Exercise> exercises;
        final Runnable changed;
        final long id;

        TemplateEditor(List<Exercise> exercises, WorkoutTemplate template, Runnable changed) {
            this.exercises = exercises;
            this.changed = changed;
            id = template == null ? 0 : template.id();
            name.setPromptText("Template name");
            if (template != null) {
                name.setText(template.name());
                for (var entry : template.exercises()) add(entry);
            }
            name.textProperty().addListener((obs, before, after) -> changed.run());
        }

        void add(TemplateExercise entry) {
            ComboBox<Exercise> exercise = choice(exercises, "Choose exercise");
            TextField sets = new TextField(entry == null ? "3" : Integer.toString(entry.plannedSets()));
            TextField reps = new TextField(entry == null ? "10" : Integer.toString(entry.plannedReps()));
            sets.setPrefColumnCount(5);
            reps.setPrefColumnCount(5);
            if (entry != null) exercise.setValue(entry.exercise());
            TemplateFields fields = new TemplateFields(exercise, sets, reps);
            HBox line = row(exercise, new Label("Sets"), sets, new Label("Reps"), reps);
            line.getChildren().add(button("Remove", () -> {
                rows.remove(fields);
                entries.getChildren().remove(line);
                changed.run();
            }));
            exercise.valueProperty().addListener((obs, before, after) -> changed.run());
            sets.textProperty().addListener((obs, before, after) -> changed.run());
            reps.textProperty().addListener((obs, before, after) -> changed.run());
            rows.add(fields);
            entries.getChildren().add(line);
            changed.run();
        }

        WorkoutTemplate draft() {
            List<TemplateExercise> result = new ArrayList<>();
            for (var entry : rows) {
                result.add(new TemplateExercise(entry.exercise.getValue(), integer(entry.sets, "Planned sets"),
                        integer(entry.reps, "Planned repetitions")));
            }
            return new WorkoutTemplate(id, name.getText(), result);
        }
    }

    private record TemplateFields(ComboBox<Exercise> exercise, TextField sets, TextField reps) {}
}

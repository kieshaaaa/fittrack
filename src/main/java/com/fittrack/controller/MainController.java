package com.fittrack.controller;

import com.fittrack.model.*;
import com.fittrack.service.*;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.sql.SQLException;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import static com.fittrack.controller.Editors.*;

public final class MainController {
    private static final Logger LOG = Logger.getLogger(MainController.class.getName());

    @FXML private VBox sidebar;
    @FXML private ScrollPane scroll;
    @FXML private VBox content;
    @FXML private Label status;
    private WorkoutService workouts;
    private TemplateService templates;
    private ProgressService progress;
    private boolean dirty;
    private Task<?> pending;

    public void configure(WorkoutService workouts, TemplateService templates, ProgressService progress) {
        this.workouts = workouts;
        this.templates = templates;
        this.progress = progress;
        showDashboard();
    }

    public boolean canLeave() {
        return !dirty || confirm("Discard the unsaved changes?");
    }

    @FXML private void showDashboard() { navigate(this::dashboard); }
    @FXML private void showWorkout() { navigate(() -> workoutEditor(null)); }
    @FXML private void showExercises() { navigate(this::exerciseCatalogue); }
    @FXML private void showTemplates() { navigate(this::templateCatalogue); }
    @FXML private void showHistory() { navigate(this::history); }
    @FXML private void showProgress() { navigate(this::progressView); }

    private void dashboard() {
        page("Dashboard");
        Label week = new Label();
        Label latest = new Label("Loading sessions…");
        latest.getStyleClass().add("metric");
        LocalDate today = LocalDate.now();
        LocalDate monday = progress.weekStart(today);
        LocalDate sunday = monday.plusDays(6);
        Label count = new Label("…");
        count.getStyleClass().add("metric");
        week.setText(monday + " to " + sunday);
        content.getChildren().addAll(card(heading("This week"), week, count),
                card(heading("Latest workout"), latest),
                primary("Log workout", this::showWorkout));
        load(() -> workouts.history(null, null, null), sessions -> {
            long total = progress.weeklyCount(sessions, today);
            count.setText(total + (total == 1 ? " workout" : " workouts"));
            latest.setText(sessions.isEmpty() ? "No workouts saved" : summary(sessions.getFirst()));
        });
    }

    private void exerciseCatalogue() throws SQLException {
        List<Exercise> exercises = templates.exercises();
        page("Exercises");
        TableView<Exercise> table = new TableView<>();
        column(table, "Exercise", Exercise::name);
        column(table, "Muscle group", Exercise::muscleGroup);
        table.getItems().setAll(exercises);
        table.setPlaceholder(new Label("Add an exercise to start logging workouts."));
        Button edit = button("Rename or edit", () -> exerciseForm(table.getSelectionModel().getSelectedItem()));
        edit.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        content.getChildren().addAll(row(primary("Add exercise", () -> exerciseForm(null)), edit), table);
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    private void exerciseForm(Exercise exercise) {
        page(exercise == null ? "New exercise" : "Edit exercise");
        TextField name = new TextField(exercise == null ? "" : exercise.name());
        TextField muscle = new TextField(exercise == null ? "" : exercise.muscleGroup());
        name.textProperty().addListener((obs, before, after) -> draftChanged());
        muscle.textProperty().addListener((obs, before, after) -> draftChanged());
        content.getChildren().addAll(card(new Label("Exercise name"), name, new Label("Muscle group (optional)"), muscle),
                row(primary("Save exercise", () -> perform(() -> {
                    templates.saveExercise(new Exercise(exercise == null ? 0 : exercise.id(), name.getText(), muscle.getText()));
                    saved("Exercise saved.", this::exerciseCatalogue);
                }, "Exercise could not be saved.")), button("Cancel", this::showExercises)));
    }

    private void templateCatalogue() throws SQLException {
        List<WorkoutTemplate> routines = templates.templates();
        page("Templates");
        TableView<WorkoutTemplate> table = new TableView<>();
        column(table, "Template", WorkoutTemplate::name);
        column(table, "Planned exercises", template -> template.exercises().stream()
                .map(entry -> entry.exercise().name() + " (" + entry.plannedSets() + " × " + entry.plannedReps() + ")")
                .reduce((a, b) -> a + ", " + b).orElse(""));
        table.getItems().setAll(routines);
        table.setPlaceholder(new Label("Create a template for a routine you repeat."));
        var selected = table.getSelectionModel().selectedItemProperty();
        Button edit = button("Edit", () -> perform(() -> templateEditor(selected.get()), "Template could not be opened."));
        Button start = button("Start workout", () -> perform(
                () -> workoutEditor(templates.newDraft(selected.get(), LocalDate.now())), "Workout could not be opened."));
        Button delete = button("Delete", () -> {
            if (confirm("Delete “" + selected.get().name() + "”?")) {
                perform(() -> {
                    templates.deleteTemplate(selected.get().id());
                    saved("Template deleted.", this::templateCatalogue);
                }, "Template could not be deleted.");
            }
        });
        for (Button button : List.of(edit, start, delete)) button.disableProperty().bind(selected.isNull());
        content.getChildren().addAll(row(primary("New template", () -> perform(
                () -> templateEditor(null), "Exercise catalogue could not be loaded.")), edit, start, delete), table);
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    private void templateEditor(WorkoutTemplate template) throws SQLException {
        List<Exercise> exercises = templates.exercises();
        if (exercises.isEmpty()) throw new IllegalArgumentException("Add an exercise before creating a template.");
        page(template == null ? "New template" : "Edit template");
        TemplateEditor editor = new TemplateEditor(exercises, template, this::draftChanged);
        if (template == null) editor.add(null);
        dirty = false;
        content.getChildren().addAll(card(new Label("Template name"), editor.name, editor.entries,
                        button("Add exercise", () -> editor.add(null))),
                row(primary("Save template", () -> perform(() -> {
                    templates.saveTemplate(editor.draft());
                    saved("Template saved.", this::templateCatalogue);
                }, "Template could not be saved.")), button("Cancel", this::showTemplates)));
    }

    private void workoutEditor(WorkoutSession session) throws SQLException {
        List<Exercise> exercises = templates.exercises();
        List<WorkoutTemplate> routines = templates.templates();
        page(session == null || session.id() == 0 ? "Log workout" : "Edit workout");
        if (exercises.isEmpty()) {
            content.getChildren().addAll(new Label("Add an exercise before logging a workout."),
                    primary("Add exercise", () -> exerciseForm(null)));
            return;
        }
        WorkoutEditor editor = new WorkoutEditor(exercises, this::draftChanged);
        if (session != null) editor.load(session);
        else editor.add(null, List.of());
        dirty = session != null && session.id() == 0;
        content.getChildren().add(card(row(new Label("Workout date"), editor.date), editor.notes));
        if (!routines.isEmpty() && editor.id == 0) {
            ComboBox<WorkoutTemplate> choice = choice(routines, "Choose a template");
            Button apply = button("Load template", () -> {
                if (canLeave()) editor.load(templates.newDraft(choice.getValue(), editor.date.getValue()));
            });
            apply.disableProperty().bind(choice.valueProperty().isNull());
            content.getChildren().add(row(choice, apply));
        }
        content.getChildren().addAll(editor.entries, button("Add exercise", () -> editor.add(null, List.of())),
                row(primary("Save workout", () -> perform(() -> {
                    long id = workouts.save(editor.draft());
                    saved("Workout saved.", () -> history(id));
                }, "Workout could not be saved. Your draft is still open.")), button("Cancel", this::showHistory)));
    }

    private void history() throws SQLException { history(0); }

    private void history(long selectedId) throws SQLException {
        List<Exercise> exercises = templates.exercises();
        page("History");
        DatePicker from = dateFilter("Start date");
        DatePicker to = dateFilter("End date");
        ComboBox<Exercise> exercise = choice(exercises, "All exercises");
        exercise.setPrefWidth(175);
        TableView<WorkoutSession> table = new TableView<>();
        column(table, "Date", session -> session.date().toString());
        column(table, "Exercises", session -> session.exercises().stream().map(entry -> entry.exercise().name())
                .reduce((a, b) -> a + ", " + b).orElse(""));
        column(table, "Sets", session -> Integer.toString(session.exercises().stream().mapToInt(entry -> entry.sets().size()).sum()));
        table.setPrefHeight(245);
        table.setPlaceholder(new Label("No workouts match these filters."));
        VBox details = card(new Label("Select a workout to view its sets."));
        var selected = table.getSelectionModel().selectedItemProperty();
        selected.addListener((obs, before, after) -> showDetails(details, after));

        Runnable filter = () -> {
            LocalDate start = from.getValue();
            LocalDate end = to.getValue();
            Exercise picked = exercise.getValue();
            load(() -> workouts.history(start, end, picked == null ? null : picked.id()),
                    sessions -> table.getItems().setAll(sessions));
        };
        Button edit = button("Edit workout", () -> perform(() -> workoutEditor(selected.get()), "Workout could not be opened."));
        Button delete = button("Delete workout", () -> {
            WorkoutSession session = selected.get();
            if (confirm("Delete the workout from " + session.date() + "?")) {
                perform(() -> {
                    workouts.delete(session.id());
                    message("Workout deleted.", false);
                    filter.run();
                }, "Workout could not be deleted.");
            }
        });
        edit.disableProperty().bind(selected.isNull());
        delete.disableProperty().bind(selected.isNull());
        content.getChildren().addAll(row(from, to, exercise, primary("Filter", filter), button("Clear", () -> {
            from.setValue(null);
            to.setValue(null);
            exercise.setValue(null);
            filter.run();
        })), table, row(edit, delete), details);
        load(() -> workouts.history(null, null, null), sessions -> {
            table.getItems().setAll(sessions);
            sessions.stream().filter(session -> session.id() == selectedId).findFirst().ifPresent(session -> {
                table.getSelectionModel().select(session);
                table.scrollTo(session);
            });
        });
    }

    private void showDetails(VBox details, WorkoutSession session) {
        details.getChildren().clear();
        if (session == null) {
            details.getChildren().add(new Label("Select a workout to view its sets."));
            return;
        }
        details.getChildren().add(heading("Workout on " + session.date()));
        if (!session.notes().isBlank()) {
            Label notes = new Label(session.notes());
            notes.setWrapText(true);
            details.getChildren().add(notes);
        }
        for (var entry : session.exercises()) {
            details.getChildren().add(heading(entry.exercise().name()));
            int number = 0;
            for (var set : entry.sets()) {
                details.getChildren().add(new Label("Set " + ++number + "   " + number(set.weightKg()) + " kg × " + set.reps()));
            }
        }
    }

    private void progressView() throws SQLException {
        List<Exercise> exercises = templates.exercises();
        page("Progress");
        if (exercises.isEmpty()) {
            content.getChildren().add(new Label("Add an exercise and log a workout to see progress."));
            return;
        }
        ComboBox<Exercise> exercise = choice(exercises, "Select exercise");
        DatePicker week = new DatePicker(LocalDate.now());
        week.setEditable(false);
        Label frequency = new Label("Loading weekly workout count…");
        VBox results = new VBox(12);
        content.getChildren().addAll(card(row(new Label("Week containing"), week), frequency), row(exercise), results);
        load(() -> workouts.history(null, null, null), sessions -> {
            Runnable update = () -> {
                var monday = progress.weekStart(week.getValue());
                long count = progress.weeklyCount(sessions, week.getValue());
                frequency.setText(monday + " to " + monday.plusDays(6) + "   •   "
                        + count + (count == 1 ? " workout" : " workouts"));
                drawProgress(results, sessions, exercise.getValue());
            };
            exercise.setValue(exercises.getFirst());
            exercise.setOnAction(event -> update.run());
            week.setOnAction(event -> update.run());
            update.run();
        });
    }

    private void drawProgress(VBox panel, List<WorkoutSession> sessions, Exercise exercise) {
        panel.getChildren().clear();
        var days = progress.byDate(sessions, exercise.id());
        if (days.isEmpty()) {
            panel.getChildren().add(new Label("No sets recorded for " + exercise.name() + " yet."));
            return;
        }
        double max = days.values().stream().mapToDouble(ProgressService.DayPerformance::maxWeight).max().orElseThrow();
        double volume = days.lastEntry().getValue().volume();
        var previous = days.lowerEntry(days.lastKey());
        Label volumeLabel = new Label(number(volume) + " kg");
        volumeLabel.getStyleClass().add("metric");
        VBox volumeCard = card(heading("Latest daily volume"), volumeLabel, new Label(days.lastKey().toString()));
        if (previous != null) {
            double prior = previous.getValue().volume();
            double change = volume - prior;
            String percent = prior > 0 ? " (" + signed(100 * change / prior) + "%)" : "";
            volumeCard.getChildren().add(new Label(signed(change) + " kg" + percent + " since " + previous.getKey()));
        }
        ComboBox<Double> weights = choice(sessions.stream().flatMap(s -> s.exercises().stream())
                .filter(entry -> entry.exercise().id() == exercise.id()).flatMap(entry -> entry.sets().stream())
                .map(set -> set.weightKg() == 0 ? 0.0 : set.weightKg()).distinct().sorted().toList(), "Select weight (kg)");
        weights.setValue(max == 0 ? 0.0 : max);
        Label reps = new Label();
        Runnable update = () -> reps.setText(progress.maxRepsAtWeight(sessions, exercise.id(), weights.getValue()).getAsInt()
                + " reps at " + number(weights.getValue()) + " kg");
        update.run();
        weights.setOnAction(event -> update.run());

        panel.getChildren().addAll(row(card(heading("Maximum weight"), new Label(number(max) + " kg")),
                        volumeCard, card(heading("Rep record"), weights, reps)),
                chart("Volume (kg)", days, ProgressService.DayPerformance::volume),
                chart("Maximum weight (kg)", days, ProgressService.DayPerformance::maxWeight));
    }

    private LineChart<String, Number> chart(String label, NavigableMap<LocalDate, ProgressService.DayPerformance> days,
                                             java.util.function.ToDoubleFunction<ProgressService.DayPerformance> value) {
        CategoryAxis dates = new CategoryAxis();
        dates.setLabel("Workout date");
        NumberAxis values = new NumberAxis();
        values.setLabel(label);
        LineChart<String, Number> chart = new LineChart<>(dates, values);
        chart.setTitle(label);
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setMinHeight(260);
        chart.setPrefHeight(290);
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        days.forEach((date, point) -> series.getData().add(new XYChart.Data<>(date.toString(), value.applyAsDouble(point))));
        chart.getData().add(series);
        return chart;
    }

    private DatePicker dateFilter(String prompt) {
        DatePicker picker = new DatePicker();
        picker.setEditable(false);
        picker.setPromptText(prompt);
        picker.setPrefWidth(130);
        return picker;
    }

    private String summary(WorkoutSession session) {
        int count = session.exercises().size();
        return session.date() + "   •   " + count + (count == 1 ? " exercise" : " exercises");
    }

    private static String number(double value) { return new DecimalFormat("0.##").format(value); }
    private static String signed(double value) { return (value > 0 ? "+" : "") + number(value); }

    private Label heading(String title) {
        Label result = new Label(title);
        result.getStyleClass().add("subheading");
        return result;
    }

    private Button primary(String title, Runnable action) {
        Button button = button(title, action);
        button.getStyleClass().add("primary");
        return button;
    }

    private <T> void column(TableView<T> table, String name, Function<T, String> value) {
        TableColumn<T, String> column = new TableColumn<>(name);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        table.getColumns().add(column);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private void page(String title) {
        if (pending != null) pending.cancel();
        String section = switch (title) {
            case "Log workout", "Edit workout" -> "Log Workout";
            case "New exercise", "Edit exercise" -> "Exercises";
            case "New template", "Edit template" -> "Templates";
            default -> title;
        };
        var active = PseudoClass.getPseudoClass("active");
        for (Node node : sidebar.getChildren()) {
            if (node instanceof Button button) button.pseudoClassStateChanged(active, section.equals(button.getText()));
        }
        Label heading = new Label(title);
        heading.getStyleClass().add("heading");
        content.getChildren().setAll(heading);
        scroll.setVvalue(0);
        dirty = false;
    }

    private void draftChanged() {
        dirty = true;
        if (status.getStyleClass().contains("error")) message("", false);
    }

    private void navigate(SqlAction action) {
        if (canLeave()) {
            message("", false);
            perform(action, "This view could not be loaded.");
        }
    }

    private void saved(String success, SqlAction refresh) {
        dirty = false;
        message(success, false);
        perform(refresh, success + " The view could not be refreshed.");
    }

    private void perform(SqlAction action, String storageError) {
        try { action.run(); }
        catch (IllegalArgumentException failure) { message(failure.getMessage(), true); }
        catch (SQLException failure) { storageFailure(storageError, failure); }
    }

    private <T> void load(Callable<T> read, Consumer<T> render) {
        if (pending != null) pending.cancel();
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return read.call(); }
        };
        task.setOnSucceeded(event -> {
            if (pending == task) render.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            if (pending != task) return;
            if (task.getException() instanceof IllegalArgumentException invalid) message(invalid.getMessage(), true);
            else storageFailure("Saved workout data could not be loaded.", task.getException());
        });
        pending = task;
        Thread worker = new Thread(task, "fittrack-read");
        worker.setDaemon(true);
        worker.start();
    }

    private void storageFailure(String message, Throwable failure) {
        LOG.log(Level.WARNING, message, failure);
        message(message, true);
    }

    private void message(String text, boolean error) {
        status.setText(text);
        status.getStyleClass().remove("error");
        if (error) status.getStyleClass().add("error");
    }

    private boolean confirm(String question) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, question, ButtonType.CANCEL, ButtonType.OK);
        alert.initOwner(content.getScene().getWindow());
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    @FunctionalInterface private interface SqlAction { void run() throws SQLException; }
}

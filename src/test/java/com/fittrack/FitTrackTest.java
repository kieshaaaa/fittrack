package com.fittrack;

import com.fittrack.model.*;
import com.fittrack.repository.*;
import com.fittrack.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FitTrackTest {
    @TempDir Path directory;
    private DatabaseManager database;
    private JdbcWorkoutRepository repository;
    private WorkoutService workouts;
    private TemplateService templates;
    private Exercise bench;
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);

    @BeforeEach
    void initialize() throws Exception {
        database = new DatabaseManager(directory.resolve("fittrack.db"));
        database.initialize();
        repository = new JdbcWorkoutRepository(database);
        workouts = new WorkoutService(repository);
        templates = new TemplateService(new CatalogueRepository(database));
        templates.saveExercise(new Exercise(0, " Bench press ", "Chest"));
        bench = templates.exercises().getFirst();
    }

    @Test
    void validatesInputsAndNormalizesExerciseNames() throws Exception {
        assertEquals("Bench press", bench.name());
        assertThrows(IllegalArgumentException.class, () -> templates.saveExercise(new Exercise(0, "bench PRESS", "")));
        assertThrows(IllegalArgumentException.class, () -> templates.saveExercise(new Exercise(0, " ", "")));
        assertThrows(IllegalArgumentException.class, () -> workouts.save(session(0, null, 20, 10)));
        assertThrows(IllegalArgumentException.class, () -> workouts.save(new WorkoutSession(0, MONDAY, "", List.of())));
        assertThrows(IllegalArgumentException.class, () -> workouts.save(new WorkoutSession(0, MONDAY, "",
                List.of(new WorkoutExercise(bench, List.of())))));
        for (double invalid : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> workouts.save(session(0, MONDAY, invalid, 10)));
        }
        assertThrows(IllegalArgumentException.class, () -> workouts.save(session(0, MONDAY, 20, 0)));
        assertTrue(workouts.history(null, null, null).isEmpty());
        long id = workouts.save(session(0, MONDAY, 0, 10));
        assertEquals(0, repository.findById(id).orElseThrow().exercises().getFirst().sets().getFirst().weightKg());
    }

    @Test
    void persistsOrderedSetsFiltersAndEditsAcrossReopen() throws Exception {
        templates.saveExercise(new Exercise(0, "Squat", "Legs"));
        Exercise squat = templates.exercises().getLast();
        long id = workouts.save(new WorkoutSession(0, MONDAY, "original", List.of(
                new WorkoutExercise(squat, List.of(new SetEntry(40, 6), new SetEntry(50, 4))),
                new WorkoutExercise(bench, List.of(new SetEntry(20, 10))))));
        long other = workouts.save(session(0, MONDAY, 25, 8));
        var reopened = new DatabaseManager(directory.resolve("fittrack.db"));
        reopened.initialize();
        var reopenedRepository = new JdbcWorkoutRepository(reopened);
        assertEquals(List.of(other, id), reopenedRepository.findByDateRange(MONDAY, MONDAY, bench.id())
                .stream().map(WorkoutSession::id).toList());
        var found = reopenedRepository.findByDateRange(MONDAY, MONDAY, squat.id()).getFirst();
        assertEquals("original", found.notes());
        assertEquals(List.of(squat, bench), found.exercises().stream().map(WorkoutExercise::exercise).toList());
        assertEquals(List.of(new SetEntry(40, 6), new SetEntry(50, 4)), found.exercises().getFirst().sets());
        assertTrue(reopenedRepository.findByDateRange(MONDAY.plusDays(1), null, null).isEmpty());

        templates.saveExercise(new Exercise(bench.id(), "Barbell bench press", "Chest"));
        assertEquals("Barbell bench press", reopenedRepository.findById(id).orElseThrow()
                .exercises().getLast().exercise().name());
        assertEquals(id, workouts.save(session(id, MONDAY.plusDays(1), 22.5, 10)));
        assertEquals(new SetEntry(22.5, 10), reopenedRepository.findById(id).orElseThrow()
                .exercises().getFirst().sets().getFirst());
        assertEquals(25, reopenedRepository.findById(other).orElseThrow().exercises().getFirst().sets().getFirst().weightKg());
        workouts.delete(id);
        assertTrue(reopenedRepository.findById(id).isEmpty());
        try (var connection = reopened.open(); var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*) FROM set_entries")) {
            assertTrue(rows.next());
            assertEquals(3, rows.getInt(1));
        }
    }

    @Test
    void rollsBackFailedNewSessionAndRestoresPreviousVersionOnFailedEdit() throws Exception {
        long id = workouts.save(session(0, MONDAY, 20, 10));
        WorkoutSession original = repository.findById(id).orElseThrow();
        try (var connection = database.open(); var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TRIGGER reject_test_set BEFORE INSERT ON set_entries
                    WHEN NEW.weight_kg = 99 BEGIN SELECT RAISE(ABORT, 'forced test failure'); END
                    """);
        }
        var entries = List.of(new WorkoutExercise(bench, List.of(new SetEntry(21, 8), new SetEntry(99, 1))));
        assertThrows(SQLException.class, () -> workouts.save(new WorkoutSession(0, MONDAY, "", entries)));
        assertThrows(SQLException.class, () -> workouts.save(new WorkoutSession(id, MONDAY.plusDays(1), "updated", entries)));
        assertEquals(List.of(original), workouts.history(null, null, null));
    }

    @Test
    void keepsCompletedSessionsIndependentOfTemplateChanges() throws Exception {
        templates.saveTemplate(new WorkoutTemplate(0, "Upper body", List.of(new TemplateExercise(bench, 3, 10))));
        WorkoutTemplate template = templates.templates().getFirst();
        long id = workouts.save(templates.newDraft(template, MONDAY));
        templates.saveTemplate(new WorkoutTemplate(template.id(), "New plan", List.of(new TemplateExercise(bench, 2, 8))));
        assertEquals(2, templates.newDraft(templates.templates().getFirst(), MONDAY).exercises().getFirst().sets().size());
        templates.deleteTemplate(template.id());
        assertTrue(templates.templates().isEmpty());
        assertEquals(Collections.nCopies(3, new SetEntry(0, 10)),
                repository.findById(id).orElseThrow().exercises().getFirst().sets());
    }

    @Test
    void calculatesVolumeRecordsAndDistinctMondayToSundayFrequency() throws Exception {
        workouts.save(session(0, MONDAY, 20, 10));
        workouts.save(session(0, MONDAY.plusDays(2), 22.5, 10));
        var progress = new ProgressService();
        var example = progress.byDate(workouts.history(null, null, null), bench.id());
        assertEquals(600, example.firstEntry().getValue().volume());
        assertEquals(675, example.lastEntry().getValue().volume());
        assertEquals(12.5, (675.0 - 600) / 600 * 100);

        workouts.save(session(0, MONDAY.plusDays(2), 22.5, 12));
        workouts.save(session(0, MONDAY.minusDays(1), 15, 8));
        workouts.save(session(0, MONDAY.plusDays(6), 15, 8));
        workouts.save(session(0, MONDAY.plusDays(7), 15, 8));
        var sessions = workouts.history(null, null, null);
        assertEquals(new ProgressService.DayPerformance(1485, 22.5),
                progress.byDate(sessions, bench.id()).get(MONDAY.plusDays(2)));
        assertEquals(12, progress.maxRepsAtWeight(sessions, bench.id(), 22.5).orElseThrow());
        assertTrue(progress.maxRepsAtWeight(sessions, bench.id(), 75).isEmpty());
        var withDuplicate = new java.util.ArrayList<>(sessions);
        withDuplicate.add(sessions.get(1));
        assertEquals(4, progress.weeklyCount(withDuplicate, MONDAY.plusDays(4)));
    }

    private WorkoutSession session(long id, LocalDate date, double weight, int reps) {
        return new WorkoutSession(id, date, "", List.of(new WorkoutExercise(bench,
                Collections.nCopies(3, new SetEntry(weight, reps)))));
    }
}

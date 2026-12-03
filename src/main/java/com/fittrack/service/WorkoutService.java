package com.fittrack.service;

import com.fittrack.model.WorkoutSession;
import com.fittrack.repository.WorkoutRepository;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public final class WorkoutService {
    private final WorkoutRepository repository;

    public WorkoutService(WorkoutRepository repository) { this.repository = repository; }

    public long save(WorkoutSession draft) throws SQLException {
        if (draft.date() == null) throw new IllegalArgumentException("Choose a workout date.");
        if (draft.exercises().isEmpty()) throw new IllegalArgumentException("Add at least one exercise.");
        for (var entry : draft.exercises()) {
            if (entry.exercise() == null) throw new IllegalArgumentException("Choose an exercise for each entry.");
            if (entry.sets().isEmpty()) throw new IllegalArgumentException("Add a set for " + entry.exercise().name() + ".");
            int number = 0;
            for (var set : entry.sets()) {
                String label = entry.exercise().name() + ", set " + ++number;
                if (!Double.isFinite(set.weightKg()) || set.weightKg() < 0) {
                    throw new IllegalArgumentException(label + " requires a finite, nonnegative weight.");
                }
                if (set.reps() <= 0) throw new IllegalArgumentException(label + " requires at least one repetition.");
            }
        }
        return repository.save(new WorkoutSession(draft.id(), draft.date(),
                draft.notes() == null ? "" : draft.notes().strip(), draft.exercises()));
    }

    public List<WorkoutSession> history(LocalDate from, LocalDate to, Long exerciseId) throws SQLException {
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("The start date must be on or before the end date.");
        }
        return repository.findByDateRange(from, to, exerciseId);
    }

    public void delete(long id) throws SQLException { repository.delete(id); }
}

package com.fittrack.model;

import java.time.LocalDate;
import java.util.List;

public record WorkoutSession(long id, LocalDate date, String notes, List<WorkoutExercise> exercises) {
    public WorkoutSession { exercises = List.copyOf(exercises); }
}

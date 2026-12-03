package com.fittrack.model;

import java.util.List;

public record WorkoutExercise(Exercise exercise, List<SetEntry> sets) {
    public WorkoutExercise { sets = List.copyOf(sets); }
}

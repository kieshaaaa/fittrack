package com.fittrack.model;

import java.util.List;

public record WorkoutTemplate(long id, String name, List<TemplateExercise> exercises) {
    public WorkoutTemplate { exercises = List.copyOf(exercises); }
    @Override public String toString() { return name; }
}

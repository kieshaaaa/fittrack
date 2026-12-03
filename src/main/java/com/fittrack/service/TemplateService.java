package com.fittrack.service;

import com.fittrack.model.*;
import com.fittrack.repository.CatalogueRepository;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;

public final class TemplateService {
    private final CatalogueRepository catalogue;

    public TemplateService(CatalogueRepository catalogue) { this.catalogue = catalogue; }

    public void saveExercise(Exercise exercise) throws SQLException {
        String name = requiredName(exercise.name(), "Exercise");
        String muscle = exercise.muscleGroup().strip();
        if (!catalogue.saveExercise(new Exercise(exercise.id(), name, muscle), name.toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("An exercise with this name already exists, or the original was removed.");
        }
    }

    public List<Exercise> exercises() throws SQLException { return catalogue.exercises(); }

    public List<WorkoutTemplate> templates() throws SQLException { return catalogue.templates(); }

    public void saveTemplate(WorkoutTemplate template) throws SQLException {
        String name = requiredName(template.name(), "Template");
        if (template.exercises().isEmpty()) throw new IllegalArgumentException("Add at least one exercise.");
        for (var entry : template.exercises()) {
            if (entry.exercise() == null) throw new IllegalArgumentException("Choose an exercise for each entry.");
            if (entry.plannedSets() < 1 || entry.plannedSets() > 1000 || entry.plannedReps() < 1) {
                throw new IllegalArgumentException("Enter 1–1,000 sets and at least one repetition per exercise.");
            }
        }
        catalogue.saveTemplate(new WorkoutTemplate(template.id(), name, template.exercises()));
    }

    public void deleteTemplate(long id) throws SQLException { catalogue.deleteTemplate(id); }

    public WorkoutSession newDraft(WorkoutTemplate template, LocalDate date) {
        return new WorkoutSession(0, date, "", template.exercises().stream()
                .map(entry -> new WorkoutExercise(entry.exercise(),
                        Collections.nCopies(entry.plannedSets(), new SetEntry(0, entry.plannedReps())))).toList());
    }

    private String requiredName(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(label + " name is required.");
        return value.strip();
    }
}

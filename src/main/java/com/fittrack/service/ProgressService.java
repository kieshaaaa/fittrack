package com.fittrack.service;

import com.fittrack.model.WorkoutSession;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

public final class ProgressService {
    public record DayPerformance(double volume, double maxWeight) {}

    public NavigableMap<LocalDate, DayPerformance> byDate(List<WorkoutSession> sessions, long exerciseId) {
        NavigableMap<LocalDate, DayPerformance> days = new TreeMap<>();
        for (var session : sessions) {
            for (var entry : session.exercises()) {
                if (entry.exercise().id() != exerciseId) continue;
                for (var set : entry.sets()) {
                    days.merge(session.date(), new DayPerformance(set.weightKg() * set.reps(), set.weightKg()),
                            (a, b) -> new DayPerformance(a.volume() + b.volume(), Math.max(a.maxWeight(), b.maxWeight())));
                }
            }
        }
        return days;
    }

    public OptionalInt maxRepsAtWeight(List<WorkoutSession> sessions, long exerciseId, double weightKg) {
        return sessions.stream().flatMap(session -> session.exercises().stream())
                .filter(entry -> entry.exercise().id() == exerciseId)
                .flatMap(entry -> entry.sets().stream())
                .filter(set -> set.weightKg() == weightKg)
                .mapToInt(set -> set.reps()).max();
    }

    public LocalDate weekStart(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public long weeklyCount(List<WorkoutSession> sessions, LocalDate date) {
        LocalDate monday = weekStart(date);
        LocalDate sunday = monday.plusDays(6);
        return sessions.stream().filter(session -> !session.date().isBefore(monday) && !session.date().isAfter(sunday))
                .map(WorkoutSession::id).distinct().count();
    }
}

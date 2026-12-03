package com.fittrack.repository;

import com.fittrack.model.WorkoutSession;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkoutRepository {
    long save(WorkoutSession session) throws SQLException;
    Optional<WorkoutSession> findById(long id) throws SQLException;
    List<WorkoutSession> findByDateRange(LocalDate from, LocalDate to, Long exerciseId) throws SQLException;
    void delete(long id) throws SQLException;
}

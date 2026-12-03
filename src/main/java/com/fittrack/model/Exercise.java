package com.fittrack.model;

public record Exercise(long id, String name, String muscleGroup) {
    @Override public String toString() { return name; }
}

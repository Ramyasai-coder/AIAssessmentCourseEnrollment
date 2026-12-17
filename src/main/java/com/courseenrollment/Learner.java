package com.courseenrollment;

import java.util.Set;
import java.util.HashSet;

public class Learner {
    private final String id;
    private final Set<String> completedCourseCodes;

    public Learner(String id, Set<String> completedCourseCodes) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Learner ID cannot be blank");
        }
        this.id = id.trim();
        this.completedCourseCodes = new HashSet<>();
        if (completedCourseCodes != null) {
            this.completedCourseCodes.addAll(completedCourseCodes);
        }
    }

    public String id() {
        return id;
    }

    public synchronized Set<String> completedCourseCodes() {
        return Set.copyOf(completedCourseCodes);
    }

    public synchronized boolean hasCompleted(String courseCode) {
        return completedCourseCodes.contains(courseCode);
    }

    public synchronized void completeCourse(String courseCode) {
        if (courseCode != null && !courseCode.isBlank()) {
            completedCourseCodes.add(courseCode);
        }
    }

    public synchronized void revokeCourse(String courseCode) {
        if (courseCode != null) {
            completedCourseCodes.remove(courseCode);
        }
    }
}

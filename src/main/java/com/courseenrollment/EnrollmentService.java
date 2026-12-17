package com.courseenrollment;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Deque;

public class EnrollmentService {

    public record Snapshot(
        List<String> enrolledLearnerIds,
        List<String> waitlist
    ) {
        public Snapshot {
            enrolledLearnerIds = Collections.unmodifiableList(
                new ArrayList<>(enrolledLearnerIds)
            );
            waitlist = Collections.unmodifiableList(
                new ArrayList<>(waitlist)
            );
        }
    }

    private final CourseOffering offering;
    private final Map<String, Learner> learners;
    private final Set<String> enrolledLearnerIds;
    private final Deque<String> waitlist;

    public EnrollmentService(CourseOffering offering, Map<String, Learner> learners) {
        if (offering == null) {
            throw new IllegalArgumentException("Offering cannot be null");
        }
        if (offering.capacity() <= 0) {
            throw new IllegalArgumentException("Capacity must be positive");
        }
        if (learners == null) {
            throw new IllegalArgumentException("Learners cannot be null");
        }

        this.offering = offering;
        this.learners = new HashMap<>();
        for (Map.Entry<String, Learner> entry : learners.entrySet()) {
            String key = normalizeId(entry.getKey());
            Learner learner = entry.getValue();
            if (key == null) {
                throw new IllegalArgumentException("Learner ID cannot be blank");
            }
            if (learner == null) {
                throw new IllegalArgumentException("Learner cannot be null");
            }
            if (!key.equals(learner.id())) {
                throw new IllegalArgumentException(
                    "Learner map key and learner ID must match"
                );
            }
            if (this.learners.containsKey(key)) {
                throw new IllegalArgumentException(
                    "Duplicate learner ID after whitespace normalization"
                );
            }
            this.learners.put(key, learner);
        }
        this.enrolledLearnerIds = new LinkedHashSet<>();
        this.waitlist = new ArrayDeque<>();
    }

    public synchronized EnrollmentResult enroll(String learnerId) {
        String normalizedId = normalizeId(learnerId);
        if (normalizedId == null) {
            return EnrollmentResult.INVALID_LEARNER_ID;
        }
        if (!learners.containsKey(normalizedId)) {
            return EnrollmentResult.UNKNOWN_LEARNER;
        }

        promoteWaitlist();

        if (enrolledLearnerIds.contains(normalizedId)) {
            return EnrollmentResult.ALREADY_ENROLLED;
        }
        if (waitlist.contains(normalizedId)) {
            return EnrollmentResult.ALREADY_WAITLISTED;
        }
        if (!isEligible(normalizedId)) {
            return EnrollmentResult.INELIGIBLE;
        }
        if (enrolledLearnerIds.size() < offering.capacity()) {
            enrolledLearnerIds.add(normalizedId);
            return EnrollmentResult.ENROLLED;
        }

        waitlist.addLast(normalizedId);
        return EnrollmentResult.WAITLISTED;
    }

    public synchronized EnrollmentResult drop(String learnerId) {
        String normalizedId = normalizeId(learnerId);
        if (normalizedId == null) {
            return EnrollmentResult.INVALID_LEARNER_ID;
        }
        if (!learners.containsKey(normalizedId)) {
            return EnrollmentResult.UNKNOWN_LEARNER;
        }
        if (enrolledLearnerIds.remove(normalizedId)) {
            promoteWaitlist();
            return EnrollmentResult.DROPPED;
        }
        if (waitlist.remove(normalizedId)) {
            return EnrollmentResult.WAITLIST_DROPPED;
        }

        return EnrollmentResult.NOT_FOUND;
    }

    public synchronized Set<String> getEnrolledLearnerIds() {
        return Set.copyOf(enrolledLearnerIds);
    }

    public synchronized List<String> getWaitlist() {
        return Collections.unmodifiableList(new ArrayList<>(waitlist));
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(
            new ArrayList<>(enrolledLearnerIds),
            new ArrayList<>(waitlist)
        );
    }

    private void promoteWaitlist() {
        List<String> remainingWaitlist = new ArrayList<>();

        while (!waitlist.isEmpty()) {
            String learnerId = waitlist.removeFirst();
            if (enrolledLearnerIds.size() >= offering.capacity()) {
                remainingWaitlist.add(learnerId);
                remainingWaitlist.addAll(waitlist);
                break;
            }
            if (!isEligible(learnerId)) {
                remainingWaitlist.add(learnerId);
                continue;
            }

            enrolledLearnerIds.add(learnerId);
        }

        waitlist.clear();
        waitlist.addAll(remainingWaitlist);
    }

    private boolean isEligible(String learnerId) {
        Learner learner = learners.get(learnerId);
        return learner != null
            && learner.hasCompleted(offering.requiredCourseCode());
    }

    private String normalizeId(String learnerId) {
        if (learnerId == null || learnerId.isBlank()) {
            return null;
        }
        return learnerId.trim();
    }
}

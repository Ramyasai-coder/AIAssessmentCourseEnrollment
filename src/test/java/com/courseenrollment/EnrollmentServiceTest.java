package com.courseenrollment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Timeout;

class EnrollmentServiceTest {

    private static final String REQUIRED_COURSE = "CS101";

    @Test
    void enrollWithCapacityAvailable() {
        EnrollmentService service = serviceWith(
            offering(2),
            learner("learner-1", true)
        );

        EnrollmentResult result = service.enroll("learner-1");

        assertEquals(EnrollmentResult.ENROLLED, result);
        assertState(service, Set.of("learner-1"), List.of());
    }

    @Test
    void enrollWhenFullJoinsWaitlist() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true),
            learner("learner-2", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));

        EnrollmentResult result = service.enroll("learner-2");

        assertEquals(EnrollmentResult.WAITLISTED, result);
        assertState(service, Set.of("learner-1"), List.of("learner-2"));
    }

    @Test
    void duplicateEnrollWhileEnrolledIsRejected() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));

        EnrollmentResult result = service.enroll("learner-1");

        assertEquals(EnrollmentResult.ALREADY_ENROLLED, result);
        assertState(service, Set.of("learner-1"), List.of());
    }

    @Test
    void duplicateEnrollWhileWaitlistedIsRejected() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true),
            learner("learner-2", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-2"));

        EnrollmentResult result = service.enroll("learner-2");

        assertEquals(EnrollmentResult.ALREADY_WAITLISTED, result);
        assertState(service, Set.of("learner-1"), List.of("learner-2"));
    }

    @Test
    void prerequisiteFailureIsRejectedAndNotWaitlisted() {
        EnrollmentService service = serviceWith(
            offering(2),
            learner("learner-1", false)
        );

        EnrollmentResult result = service.enroll("learner-1");

        assertEquals(EnrollmentResult.INELIGIBLE, result);
        assertState(service, Set.of(), List.of());
    }

    @Test
    void dropPromotesEarliestEligibleWithThreeWaitingLearners() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true),
            learner("learner-2", true),
            learner("learner-3", true),
            learner("learner-4", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-2"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-3"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-4"));

        EnrollmentResult result = service.drop("learner-1");

        assertEquals(EnrollmentResult.DROPPED, result);
        assertState(service, Set.of("learner-2"), List.of("learner-3", "learner-4"));
    }

    @Test
    void ineligibleHeadIsSkippedAndStaysInPlace() {
        Learner ineligibleHead = learner("learner-1", true);
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-0", true),
            ineligibleHead,
            learner("learner-2", true),
            learner("learner-3", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-0"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-2"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-3"));
        ineligibleHead.revokeCourse(REQUIRED_COURSE);

        EnrollmentResult result = service.drop("learner-0");

        assertEquals(EnrollmentResult.DROPPED, result);
        assertState(service, Set.of("learner-2"), List.of("learner-1", "learner-3"));
    }

    @Test
    void ineligibleHeadCanBePromotedLater() {
        Learner head = learner("learner-1", true);
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-0", true),
            head,
            learner("learner-2", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-0"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-2"));
        head.revokeCourse(REQUIRED_COURSE);
        assertEquals(EnrollmentResult.DROPPED, service.drop("learner-0"));

        head.completeCourse(REQUIRED_COURSE);

        EnrollmentResult result = service.drop("learner-2");

        assertEquals(EnrollmentResult.DROPPED, result);
        assertState(service, Set.of("learner-1"), List.of());
    }

    @Test
    void allIneligibleWaitingLearnersLeaveSeatOpen() {
        Learner learner1 = learner("learner-1", true);
        Learner learner2 = learner("learner-2", true);
        Learner learner3 = learner("learner-3", true);
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-0", true),
            learner1,
            learner2,
            learner3
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-0"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-2"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-3"));
        learner1.revokeCourse(REQUIRED_COURSE);
        learner2.revokeCourse(REQUIRED_COURSE);
        learner3.revokeCourse(REQUIRED_COURSE);

        EnrollmentResult result = service.drop("learner-0");

        assertEquals(EnrollmentResult.DROPPED, result);
        assertState(
            service,
            Set.of(),
            List.of("learner-1", "learner-2", "learner-3")
        );
    }

    @Test
    void newcomerCannotJumpAheadOfLearnerWhoRegainedEligibility() {
        Learner regainedLearner = learner("learner-1", true);
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-0", true),
            regainedLearner,
            learner("learner-2", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-0"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-1"));
        regainedLearner.revokeCourse(REQUIRED_COURSE);
        assertEquals(EnrollmentResult.DROPPED, service.drop("learner-0"));
        regainedLearner.completeCourse(REQUIRED_COURSE);

        EnrollmentResult result = service.enroll("learner-2");

        assertEquals(EnrollmentResult.WAITLISTED, result);
        assertState(service, Set.of("learner-1"), List.of("learner-2"));
    }

    @Test
    void dropOfUnknownLearnerIsRejected() {
        EnrollmentService service = serviceWith(
            offering(2),
            learner("learner-1", true)
        );

        EnrollmentResult result = service.drop("unknown");

        assertEquals(EnrollmentResult.UNKNOWN_LEARNER, result);
        assertState(service, Set.of(), List.of());
    }

    @Test
    void dropOfNeverEnrolledLearnerIsRejected() {
        EnrollmentService service = serviceWith(
            offering(2),
            learner("learner-1", true)
        );

        EnrollmentResult result = service.drop("learner-1");

        assertEquals(EnrollmentResult.NOT_FOUND, result);
        assertState(service, Set.of(), List.of());
    }

    @Test
    void repeatedDropIsRejected() {
        EnrollmentService service = serviceWith(
            offering(2),
            learner("learner-1", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.DROPPED, service.drop("learner-1"));

        EnrollmentResult result = service.drop("learner-1");

        assertEquals(EnrollmentResult.NOT_FOUND, result);
        assertState(service, Set.of(), List.of());
    }

    @Test
    void dropFromWaitlistRemovesLearner() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true),
            learner("learner-2", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-2"));

        EnrollmentResult result = service.drop("learner-2");

        assertEquals(EnrollmentResult.WAITLIST_DROPPED, result);
        assertState(service, Set.of("learner-1"), List.of());
    }

    @Test
    void nullAndBlankEnrollIdsAreRejectedWithoutStateChange() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true)
        );

        assertEquals(EnrollmentResult.INVALID_LEARNER_ID, service.enroll(null));
        assertState(service, Set.of(), List.of());

        assertEquals(EnrollmentResult.INVALID_LEARNER_ID, service.enroll(""));
        assertState(service, Set.of(), List.of());

        assertEquals(EnrollmentResult.INVALID_LEARNER_ID, service.enroll("   "));
        assertState(service, Set.of(), List.of());
    }

    @Test
    void nullAndBlankDropIdsAreRejectedWithoutStateChange() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true)
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));

        assertEquals(EnrollmentResult.INVALID_LEARNER_ID, service.drop(null));
        assertState(service, Set.of("learner-1"), List.of());

        assertEquals(EnrollmentResult.INVALID_LEARNER_ID, service.drop(""));
        assertState(service, Set.of("learner-1"), List.of());

        assertEquals(EnrollmentResult.INVALID_LEARNER_ID, service.drop("   "));
        assertState(service, Set.of("learner-1"), List.of());
    }

    @Test
    void unknownEnrollIdIsRejectedWithoutPromotingWaitlist() {
        Learner waiting = learner("learner-2", true);
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true),
            waiting
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));
        assertEquals(EnrollmentResult.WAITLISTED, service.enroll("learner-2"));
        assertEquals(
            EnrollmentResult.UNKNOWN_LEARNER,
            service.enroll("unknown")
        );
        assertState(
            service,
            Set.of("learner-1"),
            List.of("learner-2")
        );
    }

    @Test
    void whitespaceAroundKnownIdIsAcceptedConsistently() {
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true)
        );

        assertEquals(
            EnrollmentResult.ENROLLED,
            service.enroll("  learner-1  ")
        );
        assertState(service, Set.of("learner-1"), List.of());
    }

    @Test
    void learnerMapKeyMustMatchLearnerId() {
        Learner learner = learner("learner-2", true);

        assertThrows(
            IllegalArgumentException.class,
            () -> new EnrollmentService(
                offering(1),
                Map.of("learner-1", learner)
            )
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void zeroOrNegativeCapacityIsRejected(int capacity) {
        assertThrows(
            IllegalArgumentException.class,
            () -> new EnrollmentService(
                new CourseOffering("COURSE", capacity, REQUIRED_COURSE),
                Map.of("learner-1", learner("learner-1", true))
            )
        );
    }

    @Test
    @Timeout(10)
    void fiftyThreadsEnrollWithLatchAndFillExactlyFiveSeats()
        throws Exception {
        Map<String, Learner> learners = new HashMap<>();
        for (int i = 1; i <= 50; i++) {
            String id = "learner-" + i;
            learners.put(id, learner(id, true));
        }
        EnrollmentService service = new EnrollmentService(
            offering(5),
            learners
        );

        ExecutorService executor = Executors.newFixedThreadPool(50);
        CountDownLatch ready = new CountDownLatch(50);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<EnrollmentResult>> futures = new java.util.ArrayList<>();
            for (int i = 1; i <= 50; i++) {
                String id = "learner-" + i;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return service.enroll(id);
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<EnrollmentResult> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }

        Set<String> enrolled = service.getEnrolledLearnerIds();
        List<String> waitlist = service.getWaitlist();
        assertEquals(5, enrolled.size());
        assertEquals(45, waitlist.size());
        assertEquals(50, enrolled.size() + waitlist.size());
        assertEquals(
            waitlist.size(),
            waitlist.stream().distinct().count()
        );
        assertTrue(Collections.disjoint(enrolled, Set.copyOf(waitlist)));
    }

    @Test
    @Timeout(10)
    void concurrentDropsAndEnrollsPreserveInvariants() throws Exception {
        Map<String, Learner> learners = new HashMap<>();
        for (int i = 1; i <= 30; i++) {
            String id = "learner-" + i;
            learners.put(id, learner(id, true));
        }
        EnrollmentService service = new EnrollmentService(
            offering(10),
            learners
        );

        for (int i = 1; i <= 10; i++) {
            assertEquals(
                EnrollmentResult.ENROLLED,
                service.enroll("learner-" + i)
            );
        }
        for (int i = 11; i <= 20; i++) {
            assertEquals(
                EnrollmentResult.WAITLISTED,
                service.enroll("learner-" + i)
            );
        }

        ExecutorService executor = Executors.newFixedThreadPool(20);
        CountDownLatch ready = new CountDownLatch(20);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<EnrollmentResult>> futures = new java.util.ArrayList<>();
            for (int i = 1; i <= 10; i++) {
                String enrolledId = "learner-" + i;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return service.drop(enrolledId);
                }));
            }
            for (int i = 11; i <= 20; i++) {
                String newcomerId = "learner-" + i;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return service.enroll(newcomerId);
                }));
            }

            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<EnrollmentResult> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }

        Set<String> enrolled = service.getEnrolledLearnerIds();
        List<String> waitlist = service.getWaitlist();
        assertTrue(enrolled.size() <= 10);
        assertEquals(
            enrolled.size(),
            enrolled.stream().distinct().count()
        );
        assertEquals(
            waitlist.size(),
            waitlist.stream().distinct().count()
        );
        assertTrue(Collections.disjoint(enrolled, Set.copyOf(waitlist)));
        assertTrue(waitlist.stream().allMatch(learners::containsKey));
    }

    @Test
    void learnerAndReadSnapshotsCannotExposeMutableState() {
        Learner learner = learner("learner-1", true);
        EnrollmentService service = serviceWith(
            offering(1),
            learner
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));

        Set<String> enrolled = service.getEnrolledLearnerIds();
        assertThrows(
            UnsupportedOperationException.class,
            () -> enrolled.add("learner-2")
        );

        Set<String> completed = learner.completedCourseCodes();
        assertThrows(
            UnsupportedOperationException.class,
            () -> completed.clear()
        );
        assertEquals(Set.of(REQUIRED_COURSE), completed);
    }

    @Test
    void snapshotKeepsEnrolledLearnersInInsertionOrder() {
        EnrollmentService service = serviceWith(
            offering(3),
            learner("learner-3", true),
            learner("learner-1", true),
            learner("learner-2", true)
        );

        assertEquals(
            EnrollmentResult.ENROLLED,
            service.enroll("learner-3")
        );
        assertEquals(
            EnrollmentResult.ENROLLED,
            service.enroll("learner-1")
        );
        assertEquals(
            EnrollmentResult.ENROLLED,
            service.enroll("learner-2")
        );

        EnrollmentService.Snapshot snapshot = service.snapshot();
        assertEquals(
            List.of("learner-3", "learner-1", "learner-2"),
            snapshot.enrolledLearnerIds()
        );
        assertThrows(
            UnsupportedOperationException.class,
            () -> snapshot.enrolledLearnerIds().add("learner-4")
        );
        assertThrows(
            UnsupportedOperationException.class,
            () -> snapshot.waitlist().add("learner-4")
        );
    }

    @Test
    @Timeout(10)
    void secondEnrollCannotFinishWhileFirstEnrollIsBlocked()
        throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Learner blockingLearner = new Learner("learner-1", Set.of(REQUIRED_COURSE)) {
            @Override
            public boolean hasCompleted(String courseCode) {
                entered.countDown();
                try {
                    assertTrue(release.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(
                        "Interrupted while waiting to release eligibility check",
                        exception
                    );
                }
                return super.hasCompleted(courseCode);
            }
        };
        EnrollmentService service = serviceWith(
            offering(1),
            blockingLearner,
            learner("learner-2", true)
        );

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<EnrollmentResult> first =
                executor.submit(() -> service.enroll("learner-1"));
            assertTrue(entered.await(5, TimeUnit.SECONDS));

            Future<EnrollmentResult> second =
                executor.submit(() -> service.enroll("learner-2"));

            assertThrows(
                TimeoutException.class,
                () -> second.get(200, TimeUnit.MILLISECONDS)
            );

            release.countDown();
            assertEquals(
                EnrollmentResult.ENROLLED,
                first.get(5, TimeUnit.SECONDS)
            );
            assertEquals(
                EnrollmentResult.WAITLISTED,
                second.get(5, TimeUnit.SECONDS)
            );
        } finally {
            release.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void eligibilityChangeAllowsLaterPromotion() {
        Learner learner2 = learner("learner-2", true);
        EnrollmentService service = serviceWith(
            offering(1),
            learner("learner-1", true),
            learner2
        );
        assertEquals(EnrollmentResult.ENROLLED, service.enroll("learner-1"));
        assertEquals(
            EnrollmentResult.WAITLISTED,
            service.enroll("learner-2")
        );
        learner2.revokeCourse(REQUIRED_COURSE);
        learner2.completeCourse(REQUIRED_COURSE);

        assertEquals(
            EnrollmentResult.DROPPED,
            service.drop("learner-1")
        );
        assertEquals(Set.of("learner-2"), service.getEnrolledLearnerIds());
        assertEquals(List.of(), service.getWaitlist());
    }

    private static EnrollmentService serviceWith(
        CourseOffering offering,
        Learner... learners
    ) {
        Map<String, Learner> learnerById = new HashMap<>();
        for (Learner learner : learners) {
            learnerById.put(learner.id(), learner);
        }
        return new EnrollmentService(offering, learnerById);
    }

    private static CourseOffering offering(int capacity) {
        return new CourseOffering("COURSE", capacity, REQUIRED_COURSE);
    }

    private static Learner learner(String id, boolean eligible) {
        Set<String> completedCourses = new HashSet<>();
        if (eligible) {
            completedCourses.add(REQUIRED_COURSE);
        }
        return new Learner(id, completedCourses);
    }

    private static void assertState(
        EnrollmentService service,
        Set<String> enrolled,
        List<String> waitlist
    ) {
        assertEquals(enrolled, service.getEnrolledLearnerIds());
        assertEquals(waitlist, service.getWaitlist());
    }
}

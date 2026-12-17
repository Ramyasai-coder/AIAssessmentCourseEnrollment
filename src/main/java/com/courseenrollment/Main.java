package com.courseenrollment;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.Locale;

public class Main {
    public static void main(String[] args) {
        Map<String, Learner> learners = sampleLearners();
        CourseOffering offering = new CourseOffering(
            "COURSE",
            2,
            "CS101"
        );
        EnrollmentService service = new EnrollmentService(offering, learners);

        try (Scanner scanner = new Scanner(System.in)) {
            while (scanner.hasNextLine()) {
                String line = scanner.hasNextLine() ? scanner.nextLine().trim() : "";
                String[] parts = line.isEmpty()
                    ? new String[0]
                    : line.split("\\s+", 2);
                String command = parts.length == 0
                    ? ""
                    : parts[0].toLowerCase(Locale.ROOT);
                String learnerId = parts.length == 2 ? parts[1].trim() : null;

                if ("exit".equals(command)) {
                    return;
                }

                EnrollmentResult result = handle(
                    service,
                    command,
                    learnerId
                );
                if (result != null) {
                    System.out.println("Result: " + result);
                }
                if ("status".equals(command)
                    || result != null) {
                    printState(service);
                }
            }
        }
    }

    private static EnrollmentResult handle(
        EnrollmentService service,
        String command,
        String learnerId
    ) {
        return switch (command) {
            case "enroll" -> service.enroll(learnerId);
            case "drop" -> service.drop(learnerId);
            case "status" -> null;
            default -> null;
        };
    }

    private static Map<String, Learner> sampleLearners() {
        Map<String, Learner> learners = new HashMap<>();
        learners.put("A", learner("A", true));
        learners.put("B", learner("B", true));
        learners.put("C", learner("C", false));
        learners.put("D", learner("D", true));
        return learners;
    }

    private static Learner learner(String id, boolean eligible) {
        Set<String> completedCourseCodes = new HashSet<>();
        if (eligible) {
            completedCourseCodes.add("CS101");
        }
        return new Learner(id, completedCourseCodes);
    }

    private static void printState(EnrollmentService service) {
        EnrollmentService.Snapshot snapshot = service.snapshot();
        System.out.println("Enrolled: " + snapshot.enrolledLearnerIds());
        System.out.println("Waitlist: " + snapshot.waitlist());
    }
}

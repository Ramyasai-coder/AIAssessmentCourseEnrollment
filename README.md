# Course Enrollment

This project provides an in-memory enrollment service for one course offering.
The CLI accepts `enroll`, `drop`, and `status` commands and prints the result and
state.

## Prerequisites

- Java 17
- Maven

## Build

```text
mvn test-compile
```

To produce the compiled classes:

```text
mvn package
```

## Test

Run the JUnit 5 test suite:

```text
mvn test
```

## Run

Compile the project first, then start the CLI:

```text
mvn test-compile
java -cp target/classes com.courseenrollment.Main
```

The runner seeds one course offering with capacity 2 and the following learners:

| Learner | Required course |
|---------|-----------------|
| A | Completed |
| B | Completed |
| C | Not completed |
| D | Completed |

## CLI Commands

- `enroll <learner-id>`
- `drop <learner-id>`
- `status`
- `exit`

After an operation that produces a result, the CLI prints the `EnrollmentResult`
and current enrolled and waitlisted learners. `status` prints only the current
state.

## Sample CLI Session

```text
status
Enrolled: []
Waitlist: []
enroll A
Result: ENROLLED
Enrolled: [A]
Waitlist: []
enroll B
Result: ENROLLED
Enrolled: [A, B]
Waitlist: []
enroll C
Result: INELIGIBLE
Enrolled: [A, B]
Waitlist: []
drop A
Result: DROPPED
Enrolled: [B]
Waitlist: []
status
Enrolled: [B]
Waitlist: []
exit
```

## Waitlist Policy

- Eligible learners join the waitlist in FIFO order when the course is full.
- An ineligible new enrollment is rejected and is not added to the waitlist.
- Before handling a new enrollment, open seats are filled from the waitlist.
- Promotion rechecks eligibility. Ineligible learners are skipped and keep their
  waitlist position.
- Dropping an enrolled learner promotes eligible learners from the waitlist.
- Dropping a waitlisted learner removes only that learner.
- `Learner.completeCourse` and `Learner.revokeCourse` change completion state but
  do not promote or demote waitlist members.
- A learner cannot be both enrolled and waitlisted or appear in a collection
  more than once.
- Promotion occurs during a new enrollment or after dropping an enrolled learner,
  not directly after completion or revocation.

## Limitations

- State exists only in memory and is lost when the process exits.
- The service supports one process only; it has no distributed coordination.
- The service supports one course offering and one required course code.
- Completion and revocation are learner-model mutations, with no separate service
  result code or CLI command.
- A learner can become ineligible while remaining enrolled.
- There is no authentication or authorization.
- There is no database or persistent learner registration.

# Course Enrollment Service Design

## Scope and API

The system manages one in-memory course offering. It tracks:

- preconfigured, registered learners and their completed course codes;
- an enrolled learner ID set;
- an ordered FIFO waitlist;
- one required course code and a fixed positive capacity.

The public service operations are `enroll`, `drop`, and read-only state snapshots.
Learners can also be changed through `Learner.completeCourse` and
`Learner.revokeCourse`; these methods are learner-model mutations, not enrollment
service operations. They do not promote or demote learners and add no result code.
The CLI dispatches `enroll`, `drop`, and `status`; it applies no business rules.
The implementation uses Java 17, Maven, JUnit 5, and the standard library only.

## Validation and ID Rules

IDs are normalized with `trim()`. A null or whitespace-only ID is
`INVALID_LEARNER_ID`. A present, normalized ID absent from the learner registration
map is `UNKNOWN_LEARNER`. IDs and course codes are compared exactly and
case-sensitively. Blank IDs cannot identify learners, and constructor learner map
keys must match the learner's own ID.

The learner registration map is copied at construction. A learner is eligible exactly
when `Learner.hasCompleted(requiredCourseCode)` is true. An enrolled learner does
not lose enrollment because it later becomes ineligible.

## Enrollment

For a known, syntactically valid learner:

1. Perform waitlist promotion before the request-specific checks.
2. Reject `ALREADY_ENROLLED` if enrolled.
3. Reject `ALREADY_WAITLISTED` if waitlisted.
4. Reject `INELIGIBLE` if the learner lacks the required course code.
5. Add to enrolled state and return `ENROLLED` if a seat is open.
6. Otherwise append to the waitlist and return `WAITLISTED`.

Promotion does not run for null, blank, or unknown learner IDs. It may run before a
known learner is rejected for another reason. A rejected request does not itself
change enrollment or waitlist state, although promotion may have changed state
first. `INELIGIBLE` is reserved for known, eligible-policy failures.

## Drop

For a known, normalized learner:

- If enrolled, remove the learner, promote from the waitlist, and return `DROPPED`.
- If waitlisted, remove that learner only and return `WAITLIST_DROPPED`.
- Otherwise return `NOT_FOUND`.

Dropping a waitlisted learner does not attempt promotion. Dropping twice for the
same learner returns `NOT_FOUND`; a completed/revoked state is independent of
enrollment membership.

## Result Codes

`ENROLLED`, `WAITLISTED`, `DROPPED`, `WAITLIST_DROPPED`,
`ALREADY_ENROLLED`, `ALREADY_WAITLISTED`, `INELIGIBLE`, `NOT_FOUND`,
`INVALID_LEARNER_ID`, and `UNKNOWN_LEARNER` cover every result. The result enum
contains no completion or revocation outcome.

## Promotion

Promotion runs:

- before a known learner's enrollment is handled; and
- after an enrolled learner is dropped.

It does not run in `completeCourse`, `revokeCourse`, or waitlist-drop handling.

In one pass, dequeue learners from the FIFO head. Skip each learner that is no
longer eligible and preserve it in the pass list. If a seat exists, a currently
eligible learner is enrolled and processing continues. Eligible learners can
promote around an ineligible head. When the pass ends, rebuild the waitlist in its
original relative order with ineligible and not-yet-seated learners; promoted
learners are removed.

## State and Snapshots

Enrolled IDs use a `LinkedHashSet`, preserving first enrollment insertion order.
The waitlist uses an `ArrayDeque`. The service maintains its invariants:

- no ID is duplicated or appears in both collections;
- enrollment count never exceeds capacity;
- waitlist order remains FIFO among retained learners;
- an ineligible learner is never newly enrolled;
- and accepted promotion fills open seats whenever eligible waitlist learners exist.

`snapshot()` returns a `Snapshot` containing immutable, defensive copies of the
enrolled and waitlisted lists. Enrolled order is insertion order. `getEnrolledLearnerIds`
and `getWaitlist` also return read-only copies. The snapshot record itself is
immutable, and neither list can be mutated.

## Concurrency

`enroll`, `drop`, and state reads are synchronized on the service instance.
Validation and a complete state transition execute inside that lock. Promotion
executes in the same critical section. `Learner` completion state is synchronized
by its methods, and snapshots copy state while holding the service lock.

This provides process-local serialization only. It does not coordinate multiple
service instances or processes.

## Decisions for Edge Cases

- Capacity must be positive; zero and negative values throw `IllegalArgumentException`.
- Capacity and prerequisite configuration are fixed for the service lifetime.
- Completion state may change through `Learner.completeCourse` and `revokeCourse`.
- Rejected null, blank, unknown, duplicate, or ineligible requests do not add/remove
  request-specific state; valid known requests may trigger independent promotion.
- `ALREADY_ENROLLED` and `ALREADY_WAITLISTED` take precedence over new waitlist
  handling after promotion.
- An ID already in neither collection is `NOT_FOUND` on drop.
- Repeated drops of the same ID remain `NOT_FOUND`.
- Trimming occurs at the service boundary; exact matching and course-code matching
  are case-sensitive.
- Waitlist position is acceptance FIFO order, not an external timestamp.
- A one-pass promotion skips ineligible learners and retains their relative order.
- Capacity changes and bulk promotion are unsupported.
- State is process-local and lost on exit.

# Repository instructions

- Use Java 17, Maven, JUnit 5, and the standard library only.
- Do not add Spring, databases, frontend frameworks, or any other dependencies unless explicitly requested.
- Implement only one course offering with enroll, drop, and FIFO waitlist promotion.
- Keep all business rules in one service class. Keep the CLI responsible only for parsing input and printing output.
- Return a result code for expected failures; do not use exceptions for expected request failures.
- Treat null or blank learner IDs and unknown learners as invalid requests.
- Never change state when a request is rejected.
- Use small methods and clear names. Avoid speculative abstractions.
- Ask the user about ambiguous requirements instead of guessing.

# Java formatting (TECHNOLOGY-020)

- Follow Spring Java Format with its defaults.
- Format modified Java files before completing a task: `./backend/gradlew -p backend format`.
- Ensure `./backend/gradlew -p backend checkFormat` passes; it is part of `check` and `build`.
- Never manually override formatter output.
- Do not introduce alternative Java formatters.
- Follow the DDD, Lombok (`lombok.md`) and documentation (`java-documentation.md`) conventions.

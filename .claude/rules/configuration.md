# Constants and configuration
Rules: TECHNOLOGY-021, names: ARCHITECTURE-004.

- No magic literals whose meaning is not obvious, and no constants that only rename a value.
- A constant lives with its owner: a domain type first, then the single class that uses it. No global constants class. Another BC's rule is asked for through its `api`.
- Own configuration: an immutable, validated `@ConfigurationProperties` record under `app.<bc|bff|library group>.*`, never in `domain` or `api`. Never `@Value` or `System.getenv`.
- No default for a secret or an environment's endpoint: `${APP_<NAME>}` without default.
- Document every property in the same change (record Javadoc, comment in YAML, `.env.example`).
- A module with its first record adds `annotationProcessor(platform(project(":platform")))` and `annotationProcessor(libs.spring.boot.configuration.processor)`, then relocks.
- One `application.yml` per app; `local` is the only profile and never deployed.
- The product's name only in `backend/gradle.properties`. Keycloak only where TECHNOLOGY-007 allows it.
- Web app: no `environment.*.ts`; values of the contract that a form repeats only in `limits.ts`.

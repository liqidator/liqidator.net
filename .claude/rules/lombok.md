# Lombok
Rules: TECHNOLOGY-019. `verifyLombokUsage` checks the prohibitions.

- Records first. No project has the dependency yet; add it with the first class that needs it.
- Domain: no `@Data`, `@Setter`, `@Value` or `@EqualsAndHashCode`.
- JPA entities: no `@Data` or `@EqualsAndHashCode`; no secrets, personal data or associations in `toString()`.
- Nowhere: `@SneakyThrows`, `@Cleanup`, `val`/`var`, `@Synchronized`, `@UtilityClass`.

# Lombok coding standard

Binding only once TECHNOLOGY-019 is Accepted. Until then do not add Lombok to the build.
Records first. Use Lombok only where it removes boilerplate without hiding behavior.

## Domain (`..domain..`)
- Value objects: Java `record`. Use `@Value` only when a record is unsuitable.
- Entities and aggregates: regular classes. Enforce invariants explicitly in constructors, factories and behavior methods.
- `@Getter` only on selected fields or types that need it. Never expose mutation through generated code.
- Never use `@Data` or class-level `@Setter`.
- Never use Lombok-generated equality (`@EqualsAndHashCode`, `@Value`) on entities or aggregates; write identity equality by hand.
- `@Builder` only if every built instance satisfies all invariants; validate in the constructor the builder calls.

## Application (`..application..`)
- Immutable DTOs, commands and queries: `record`.
- `@RequiredArgsConstructor` for constructor injection; `@Slf4j` for logging.
- `@Builder` only for complex immutable structures.

## Infrastructure (`..infrastructure..`: persistence and other adapters)
- Use Lombok selectively; no `@Data` on JPA entities.
- No generated equals/hashCode from mutable JPA fields; use identifier-based equality written by hand.
- Exclude secrets, personal data and relationships (lazy associations) from `toString()`: use `@ToString(onlyExplicitlyIncluded = true)` or no generated `toString()`.

## General
- No `@SneakyThrows`, `@Cleanup`, `val`/`var`, `@Synchronized` or `@UtilityClass`.
- Do not weaken `ArchitectureTest`; domain and application stay free of persistence frameworks and domain stays free of Spring regardless of Lombok.

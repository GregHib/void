# CLAUDE.md

**Void** is a 2011 RuneScape private server emulator (revision 634) written in Kotlin. JVM 21+, Gradle 9. Main artefact: `void-server.jar`.

## Key Rules

- **Minimise companion and top-level functions** — helpers are `private` class members unless another class already calls them. See [Code Style](code-style.md#content--scripts).

## Further Reading

- [Build](build.md) — build and tests
- [Modules](modules.md) — module layout and dependency direction
- [Architecture](architecture.md) — content scripts, events, DI, game loop, inventory
- [Testing](testing.md) — WorldTest, integration vs unit patterns
- [Code Style](code-style.md) — ktlint, structural patterns, naming conventions
- [Groml Config](groml.md) — config format spec and examples
- [Reference Material](../docs/Reference-Material.md) — sources, validating them, citing them in comments


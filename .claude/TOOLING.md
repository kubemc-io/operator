# Dev Toolchain

Format, import order, build hygiene, DDD architecture rules, and git
hooks for the KubeMC Operator. Run
`./mvnw formatter:validate impsort:check enforcer:enforce test -Dtest='*ArchitectureTest'`
before opening a PR — the same command the pre-commit hook runs.

---

## At a Glance

| Tool                             | Purpose                                  | Config                                               | Run                                              |
| -------------------------------- | ---------------------------------------- | ---------------------------------------------------- | ------------------------------------------------ |
| `formatter-maven-plugin`         | Eclipse JDT code formatter               | `eclipse-format.xml`                                 | `./mvnw formatter:format` / `formatter:validate` |
| `impsort-maven-plugin`           | Import sorting + unused import prune     | `pom.xml` (inline)                                   | `./mvnw impsort:sort` / `impsort:check`          |
| `maven-compiler-plugin`          | Java 17 compile check                    | `pom.xml` (inline)                                   | `./mvnw compile`                                 |
| `maven-enforcer-plugin`          | Build hygiene (Java/Maven/deps)          | `pom.xml` (inline)                                   | `./mvnw enforcer:enforce`                        |
| ArchUnit                         | DDD architecture rules                   | `src/test/java/io/kubemc/architecture/`              | `./mvnw test -Dtest='*ArchitectureTest'`         |
| `git-build-hook-maven-plugin`    | Git hook installer                       | `pom.xml` (inline)                                   | `./mvnw initialize` (once)                       |
| `.githooks/pre-commit`           | Pre-commit gate                          | `.githooks/pre-commit`                               | auto on `git commit`                             |

---

## Tools

### `formatter-maven-plugin` (Eclipse JDT)

- **Config:** `eclipse-format.xml` (repo root) — the Quarkus upstream
  profile, vendored from
  `quarkusio/quarkus@3.32.3 → independent-projects/ide-config/`.
- **Run:** `./mvnw formatter:format` (fix) / `./mvnw formatter:validate`
  (check only, used by the hook).
- **Why Eclipse JDT, not Spotless / Palantir / google-java-format:**
  - The Eclipse JDT formatter is driven by an XML profile that drops
    into Eclipse, IntelliJ (via the Eclipse Formatter plugin), and
    `formatter-maven-plugin` — all three produce byte-identical output.
    "Format on save" in the IDE never fights CI.
  - It's what Quarkus itself uses upstream, and the profile is the one
    Quarkus ships. Staying on the same profile means the operator's
    Java reads like the Quarkus codebase — a win for anyone landing
    here from a Quarkus background.
  - Palantir Java Format is a single-vendor fork of google-java-format
    with narrow adoption outside Palantir. Spotless can wrap the same
    Eclipse XML but loses the IDE↔build-parity story (Spotless CLI is
    not the Eclipse JDT save path).
- **Line endings:** forced to LF in `pom.xml` to keep Windows checkouts
  consistent.

### `impsort-maven-plugin`

- **Config:** inline in `pom.xml`.
- **Run:** `./mvnw impsort:sort` (fix) / `./mvnw impsort:check` (gate).
- **Groups:** `java., javax., jakarta., org., com.` — the Quarkus
  convention. Everything else (`io.kubemc.*`, `net.*`, …) falls into the
  default "other" group.
- **Why a separate plugin:** the Eclipse JDT formatter does not handle
  import ordering or unused-import removal well. Quarkus pairs the
  formatter with impsort for exactly this reason; we do the same.
- **`removeUnused: true`:** unused imports fail `impsort:check`,
  which keeps the `import` block honest.

### `maven-compiler-plugin`

- **Config:** inline in `pom.xml`, `maven.compiler.release = 17`,
  `parameters = true` (preserves parameter names for reflection — Quarkus
  CDI and the operator SDK both want this).
- **Run:** `./mvnw compile`.
- **Role in the hook:** the "typecheck" analogue. Fast, JVM-warm after
  the first run, and catches anything the formatter/impsort can't see.

### `maven-enforcer-plugin` (build hygiene)

- **Config:** inline in `pom.xml` (plugin-level, so CLI and phase
  binding share the same rules).
- **Run:** `./mvnw enforcer:enforce` (standalone) or automatically on
  the `validate` phase of any lifecycle.
- **Rules in force:**
  - `requireMavenVersion` ≥ `3.9.0` — floors the Maven baseline.
  - `requireJavaVersion` = `17` — guards against a silent toolchain bump
    desyncing from `maven.compiler.release`.
  - `dependencyConvergence` — fails if the transitive graph pulls more
    than one version of the same artifact. The Quarkus BOM usually
    prevents this, but anything outside the BOM can slip through.
  - `banDuplicatePomDependencyVersions` — catches accidental duplicate
    `<dependency>` declarations in `pom.xml`.
- **Why these rules:** this is the Quarkus upstream enforcer set,
  trimmed for a single-module project. Each rule defends against a real
  class of breakage (JDK drift, BOM escape, copy-paste typos in
  `pom.xml`).

### ArchUnit (DDD architecture rules)

- **Config:** `src/test/java/io/kubemc/architecture/DddArchitectureTest.java`
- **Run:** `./mvnw test -Dtest='*ArchitectureTest'`.
- **Rules enforced** (all four tests, no violations tolerated):
  - **`domain_must_not_depend_on_application`** — the DDD inward rule.
    `..domain..` may not import anything in `..application..`.
  - **`bounded_contexts_are_isolated`** — the strict BC isolation rule.
    `slices().matching("io.kubemc.(*)..").should().notDependOnEachOther()`.
    One BC cannot reach into another. If that becomes necessary, add
    an explicit shared package as a deliberate design decision, not by
    drift.
  - **`reconcilers_live_in_application`** — any class whose simple name
    ends in `Reconciler` must reside in `..application..`.
  - **`no_cycles_between_bounded_contexts`** — no cyclic dependencies
    between top-level BCs.
- **Why ArchUnit, not Checkstyle/PMD imports blocks:** ArchUnit is what
  Quarkus itself uses upstream. Rules are ordinary JUnit 5 tests, which
  means the IDE runs them one-click, Surefire runs them in CI, and
  the failure message is a full class-graph violation trace rather than
  a line-level "import not allowed". You see the *why*, not just the
  *where*.
- **Running just the arch tests:** we filter by class-name pattern
  (`-Dtest='*ArchitectureTest'`), not JUnit tags. ArchUnit's JUnit 5
  engine generates tests from `@ArchTest` fields, and the class-level
  `@Tag` does not propagate to those field-tests in Surefire — a known
  quirk. The class-name pattern sidesteps it.

### `git-build-hook-maven-plugin`

- **Config:** inline in `pom.xml` — `core.hooksPath = .githooks/`.
- **Run:** `./mvnw initialize` (bound automatically; any Maven lifecycle
  that hits `initialize` will install). Needs to run **once per clone**.
- **What it does:** sets `git config core.hooksPath .githooks` so git
  reads hook scripts from the versioned `.githooks/` directory instead
  of `.git/hooks/` (which is not under version control).
- **Why this, not Lefthook:** Lefthook is a Go binary added as a
  devDependency in the Node world; for a JVM-only repo that would mean
  pulling a Node/Go toolchain just for hooks. The Maven plugin is
  RH-native: no extra binary, installed via the build you already have.

### `.githooks/pre-commit`

- **File:** `.githooks/pre-commit` (owner-executable).
- **Contents:** one command chain —
  `./mvnw -q formatter:validate impsort:check enforcer:enforce test -Dtest='*ArchitectureTest'`.
- **Scope:** whole project, not staged-only. The codebase is small
  enough that project-wide checks stay fast, and we avoid the fragile
  shell plumbing needed to pass staged files into Maven.
- **Fail mode:** any non-zero Maven exit blocks the commit.
  - Formatting / import violation → `./mvnw formatter:format impsort:sort`,
    re-stage, commit again.
  - Enforcer violation → fix `pom.xml` (e.g., remove a duplicate
    dependency or resolve a version divergence).
  - ArchUnit violation → the failure message names the offending class
    and the rule; fix the import or move the class.

---

## Composite Commands

- **Fix:** `./mvnw formatter:format impsort:sort` — rewrites files in
  place. Run before committing.
- **Gate:**
  `./mvnw formatter:validate impsort:check enforcer:enforce test -Dtest='*ArchitectureTest'`
  — exits 0 only if formatting, imports, build hygiene, and DDD
  architecture rules are all clean. This is exactly what the pre-commit
  hook runs.
- **Full CI gate:** `./mvnw verify` — runs the above plus the complete
  test and integration-test lifecycle.
- **One-time install:** `./mvnw initialize` — rewires git to use
  `.githooks/`. Run once after cloning.

---

## Config Locations (quick reference)

| File                                                           | Purpose                                                                 |
| -------------------------------------------------------------- | ----------------------------------------------------------------------- |
| `pom.xml`                                                      | Plugin declarations and inline configs for every tool listed above.     |
| `eclipse-format.xml`                                           | Quarkus upstream Eclipse JDT formatter profile. Do not hand-edit.       |
| `src/test/java/io/kubemc/architecture/DddArchitectureTest.java`| ArchUnit rule set. Add new rules here; don't split across files yet.    |
| `.githooks/pre-commit`                                         | Pre-commit script invoked by git; runs the Maven gate.                  |
| `.claude/CLAUDE.md`                                            | High-level project briefing for Claude.                                 |
| `.claude/TOOLING.md`                                           | This file.                                                              |

---

## Do / Don't

- **Do** run `./mvnw initialize` once after cloning, or the pre-commit
  hook won't fire.
- **Do** run `./mvnw formatter:format impsort:sort` before committing
  large changes — cheaper than a rejected commit.
- **Do** keep `eclipse-format.xml` in sync with Quarkus's version when
  bumping the Quarkus BOM. Pin to the matching Quarkus tag.
- **Don't** replace the Eclipse profile with Spotless / Palantir /
  google-java-format without also updating the IDE side — the
  IDE↔build-parity story only holds with the Eclipse JDT formatter.
- **Don't** add Checkstyle or SpotBugs yet. The codebase is too young
  for the noise. Quarkiverse adds them once the shape stabilises; we
  follow that pattern.
- **Don't** run the full test suite in the pre-commit hook. Only the
  `*ArchitectureTest` class runs there; everything else stays on CI so
  devs don't reach for `--no-verify`.
- **Don't** commit the commit message format — this project follows
  Quarkus upstream, which uses free-form messages with traceability in
  PR titles / GitHub issues, not Conventional Commits.
- **Do** add new bounded contexts as top-level packages under
  `io.kubemc.*` with the `domain/` + `application/` split. The Slices
  rule picks them up automatically — no ArchUnit change needed.
- **Don't** `@Disabled` an ArchUnit test to land a PR. If the rule
  blocks a legitimate design, introduce a documented shared package and
  adjust the rule explicitly.
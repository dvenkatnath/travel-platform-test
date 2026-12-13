# 0001. Monorepo with Gradle for Java and pnpm for TypeScript

Date: 2026-12-13 · Status: Accepted

## Context

The platform is ~23 microservices (Java 21 / Spring Boot), TypeScript BFFs and React front ends, built by a small team. The architecture (approved 2026-12-12) chose a monorepo.

## Decision

- **Gradle** (Kotlin DSL, wrapper pinned) builds all Java modules. Shared conventions live in `build-logic/` as the `tp.java-library` plugin: Java 21, Spring Boot BOM, JUnit 5, warnings as errors.
- Java modules are **discovered automatically**: any folder under `libs/java`, `services` or `connectors` with a `build.gradle.kts` becomes a project named after its folder. Adding a service or a supplier connector needs no central edit.
- Dependency versions live in one catalog, `gradle/libs.versions.toml`.
- **pnpm workspaces** build TypeScript packages under `apps/`, `bff/` and `libs/ts/`, sharing `tsconfig.base.json` (strict).
- **GitHub Actions** runs both builds on every pull request.

## Consequences

- One PR can change a contract and all its users together.
- Folder names must be unique across Java modules (they become project names).
- CI time grows with the repo; we will add affected-module builds when it passes ~10 minutes.

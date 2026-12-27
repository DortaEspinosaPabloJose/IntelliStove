# AGENTS.md

## 1. Project Overview

This project is developed using Java and Maven, with IntelliJ IDEA as the primary IDE.

The project is in an early development stage. The first implemented component is the central server foundation, which provides an in-memory appliance registry and an HTTP/JSON telemetry contract. User interface and appliance controller components have not been implemented yet.

For information about the project goals, architecture and component responsibilities, read `agents/ARCHITECTURE.md`.

## 2. Development Philosophy

This project follows a human-in-the-loop development approach.

AI agents are development assistants, not autonomous decision-makers. Their responsibility is to help implement the project while keeping the human developer involved in important decisions.

The following principles must be respected:

- The human developer has the final authority over project decisions.
- Agents should explain important decisions instead of silently making them.
- Agents should present alternatives when multiple reasonable solutions exist.
- Agents must not assume that a technically valid solution is necessarily the desired solution.
- When requirements are unclear, ask the human before proceeding with implementation.
- Prefer asking for approval over making assumptions that could affect the architecture or future development.

## 3. Development Guidelines

### 3.1. General Principles

- Follow clean code principles.
- Prefer simple and maintainable solutions over unnecessary complexity.
- Use meaningful names for classes, methods and variables.
- Keep classes focused on a single responsibility.
- Avoid duplicated code.
- Do not introduce unnecessary abstractions.
- Do not implement functionality that has not been requested or agreed upon.
- Respect the existing project structure and conventions.

### 3.2. Human Approval and Decision Making

The following decisions require explicit human approval before implementation:

- Introducing new frameworks, libraries or significant dependencies.
- Changing the project architecture or established design patterns.
- Creating new Maven modules or significantly restructuring existing ones.
- Changing the Java or Maven version.
- Introducing new communication protocols or data formats.
- Making decisions that affect compatibility between system components.
- Removing existing functionality or changing established behavior.
- Introducing significant abstractions, design patterns or architectural complexity.

For these decisions, agents must:

1. Explain the problem that needs to be solved.
2. Present the proposed solution.
3. Explain the advantages and disadvantages.
4. Present reasonable alternatives when applicable.
5. Wait for explicit human approval before implementing the change.

Small implementation details that do not affect architecture, dependencies or established requirements can be decided autonomously.

### 3.3. Java

- Follow standard Java naming conventions:
  - Classes and interfaces: `PascalCase`.
  - Methods and variables: `camelCase`.
  - Constants: `UPPER_SNAKE_CASE`.
  - Packages: lowercase.
- Use appropriate access modifiers.
- Prefer immutable objects when possible.
- Handle exceptions explicitly.
- Avoid empty catch blocks and unexplained magic numbers.
- Use the Java version configured in Maven.

### 3.4. Maven

- Use Maven for dependency management and project builds.
- Declare dependencies in `pom.xml`.
- Do not manually add external JAR files when a Maven dependency is available.
- Keep the Maven configuration clean and consistent.
- Do not change Java or Maven versions without a clear reason.
- Verify that the project builds successfully after making changes.

### 3.5. Code Documentation

Source code must be documented clearly enough that a human programmer or an AI agent can understand its purpose, behavior and design without needing additional context. Apply the same standard to Java sources and to build, tooling and scripting code.

- Document every public and protected class, interface, record, enum, constructor and method with concise Javadoc describing its purpose, contract, parameters, return values, thrown exceptions and observable side effects.
- Document non-obvious implementation details, invariants, concurrency assumptions and important design decisions with focused comments.
- Explain why non-trivial decisions were made rather than merely restating what the code does.
- Prefer self-explanatory names and small focused units; documentation complements clear code rather than replacing it.
- Keep comments and Javadoc accurate whenever code changes, and remove documentation that becomes stale or misleading.
- When modifying or reviewing existing code, improve its documentation sensibly so it meets this standard.

## 4. Testing

- Write tests for new functionality whenever practical.
- Use Maven to execute tests.
- Keep tests independent and reproducible.
- Test expected behavior and relevant error conditions.
- Do not remove or modify existing tests simply to make a build pass.
- Run the relevant tests before considering a task complete.
- Report test results to the human developer.

## 5. Git and Version Control

### 5.1. General Rules

- Make small, focused commits.
- Use descriptive commit messages.
- Do not commit generated files, build artifacts or IDE-specific temporary files.
- Do not commit credentials, API keys or other secrets.
- Keep `.gitignore` updated.
- Do not rewrite Git history or force-push unless explicitly requested.

### 5.2. Branching Workflow

- Each feature or independent task must be developed in its own Git branch.
- Never develop features directly on the `main` branch.
- Use descriptive branch names:
  - `feature/<feature-name>` for new features.
  - `fix/<issue-name>` for bug fixes.
  - `refactor/<component-name>` for refactoring.
  - `docs/<documentation-name>` for documentation changes.
- Keep each branch focused on a single feature or task.
- Once implementation is complete, run the relevant tests and verify that the build succeeds.
- Present the changes to the human for review and approval.
- Never merge, rebase into `main`, or otherwise integrate changes into `main` without explicit human approval.
- If changes are rejected, address the requested modifications in the same feature branch and request approval again.
- Do not delete feature branches unless explicitly authorized.

### 5.3. Human Review

Before integrating a feature into `main`, the agent must present:

1. A summary of the implemented functionality.
2. The main files created or modified.
3. Important implementation decisions.
4. Test results.
5. Any known limitations or pending work.

The human developer must explicitly approve the changes before merging.

## 6. AI Agent Workflow

When working on this project, follow these steps:

### 6.1. Before Starting

1. Inspect the existing project structure.
2. Read the relevant source files and Maven configuration.
3. Read `agents/ARCHITECTURE.md` before implementing architectural components.
4. Understand the requested task and identify any unclear requirements.
5. Ask the human for clarification or approval when necessary.
6. Identify architectural or dependency decisions that might be required.

### 6.2. Planning

Before implementing non-trivial functionality:

1. Explain the proposed implementation.
2. Identify the components and files that will be affected.
3. Present alternatives when there are relevant design choices.
4. Identify potential dependencies or architectural changes.
5. Wait for human approval if the implementation requires decisions listed in section 3.2.

Do not create extensive plans for trivial changes.

### 6.3. Implementation

1. Create a dedicated Git branch for the task.
2. Follow the approved implementation plan.
3. Keep changes focused on the requested functionality.
4. Avoid unrelated modifications.
5. Do not introduce unapproved dependencies or architectural changes.
6. Document new and modified code in accordance with section 3.5.
7. Report unexpected problems or requirements discovered during implementation.

If implementation requires changing an approved decision, stop and request approval before proceeding.

### 6.4. Verification

1. Run the relevant Maven build.
2. Execute the available tests.
3. Review the modified files and verify that affected code documentation is complete and accurate.
4. Check for unintended changes.
5. Report the results and any remaining issues.

### 6.5. Completion and Integration

1. Present a summary of the completed work.
2. Explain relevant implementation decisions.
3. Report test and build results.
4. Present the changes for human review.
5. Wait for explicit human approval.
6. Only after approval, merge the feature branch into `main`.

Never consider a feature fully integrated until the human has approved and the merge has been completed.

## 7. Documentation

Documentation must be kept up to date as the project evolves. Agents are responsible for maintaining existing documentation and creating new Markdown files when necessary.

### 7.1. General Rules

- Use Markdown (`.md`) for project documentation.
- Update existing documentation whenever an implementation changes previously documented behavior, architecture or development procedures.
- Create new Markdown files when a topic requires dedicated documentation or when adding information to an existing file would make it unnecessarily large or difficult to maintain.
- Keep documentation consistent with the actual implementation.
- Do not document planned functionality as if it were already implemented.
- Avoid duplicating information across multiple documentation files.
- Use clear headings and concise descriptions.
- Write documentation in English unless the human developer requests otherwise.

### 7.2. Documentation Structure

- `AGENTS.md`: Development guidelines, workflow and instructions for AI agents.
- `agents/ARCHITECTURE.md`: System architecture, architectural patterns and component responsibilities.
- `README.md`: Root project entry point (to be created on `main` after the initial code documentation pass).
- `docs/API.md`: HTTP/JSON contract implemented by the central server.
- `docs/uml/README.md`: PlantUML diagrams for the major system modules and regeneration instructions.

Additional documentation should be placed in an appropriate directory according to its purpose.

### 7.3. Documentation Workflow

When implementing a feature or making significant changes:

1. Check whether existing documentation needs updating.
2. Update the relevant Markdown files and code documentation to reflect the changes.
3. Create new documentation files when necessary.
4. Ensure that documentation accurately describes the implemented functionality.
5. Include documentation changes in the same feature branch as the corresponding implementation.
6. Present documentation changes alongside code changes during human review.

Documentation changes are subject to the same Git branching and human approval rules as source code changes.

### 7.4. UML Diagrams

- Maintain a PlantUML diagram for each major module: central server, appliance controllers and clients.
- Store diagram sources and rendered SVGs in `docs/uml/`, and embed them in `docs/uml/README.md`.
- Do not edit generated `.puml` or `.svg` files manually.
- Regenerate diagrams with `./scripts/generate-uml.sh`. The script runs `scripts/generate_uml.py` to produce the `.puml` files and `mvn -Puml plantuml:generate` to render them to SVG.
- Implemented modules use class diagrams generated from `src/main/java`. Modules without implementation classes use component diagrams explicitly marked as planned.
- Regenerate and commit the diagrams together with changes to Java sources that affect them.

### 7.5. Root README

- The repository root must contain a `README.md` on the `main` branch as the primary entry point for human programmers and agents.
- The README will be created after the initial code documentation pass and must then be maintained as the project evolves.
- Once created, it should cover the project purpose, current status, prerequisites, build, test and run instructions, high-level project structure and links to detailed documentation.
- Update the README whenever setup, build, usage, project structure or status changes.

## 8. Project Status

The project is in an early development stage.

The next priority, before continuing application development, is to document the existing code to the standard in section 3.5. After that, a root `README.md` will be created on `main` and maintained as described in section 7.5.

The central server foundation and showcase vertical slice are implemented in a single Maven module:

- Immutable domain objects with builders (`Appliance`, `SensorReading`, `ConfigurationRequest`) plus capability, usage-session and automatic-task models.
- Internal Observer notifications for telemetry updates.
- In-memory appliance, telemetry history, usage-session and task repositories.
- Capability-aware HTTP/JSON endpoints for appliance registration, telemetry ingestion and queries, usage tracking and automatic task management (see `docs/API.md`).
- A synthetic appliance simulator with fridge, oven, dishwasher and stove profiles that publishes telemetry, polls tasks and reports task status.
- A static browser dashboard that shows live telemetry, trend charts, capability-gated tracking and task controls, and a dynamic task creation popup.

Real appliance hardware controllers and general configuration controls are not implemented yet. Persistence is not implemented; all server data is kept in memory. The appliance controllers and client diagrams in `docs/uml/` describe the implemented showcase simulator and static dashboard.

Do not assume the existence of modules, classes, services, interfaces or configurations that have not yet been created.

Introduce new components incrementally as functionality is developed.
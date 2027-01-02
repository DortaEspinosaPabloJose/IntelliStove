# IntelliStove

IntelliStove aims to turn any kitchen into a smart kitchen by monitoring and managing
kitchen appliances over a local network. Appliances report telemetry to a central server,
which stores the information and exposes an HTTP/JSON API for clients. The system is
designed around a central server, appliance controllers and a user interface.

## Current status

The project is in an early development stage. It provides a showcase vertical slice in
a single Maven module:

- Immutable domain objects with builders (`Appliance`, `SensorReading`,
  `ConfigurationRequest`) plus capability-aware usage sessions and automatic tasks.
- Internal Observer notifications for telemetry updates.
- SQLite persistence with hand-written SQL for appliances, telemetry history and latest
  readings, usage sessions and accumulated statistics, automatic tasks and FIFO queue
  order. All server state survives restarts.
- 24-hour retention for telemetry history, latest readings and finished tasks, measured
  from server ingestion time and task `completedAt`, with periodic background cleanup and
  cleanup during relevant operations.
- HTTP/JSON endpoints for appliance registration, telemetry ingestion and queries,
  usage tracking and automatic task management, plus an admin flush endpoint.
- Capability-gated operations: appliances advertise an explicit `capabilities` list and
  only supported tracking and task controls are accepted or shown.
- Usage tracking that reports session duration, reading count and temperature
  statistics, keeping at most three sessions per appliance and persisting their
  accumulated statistics independently of telemetry retention.
- Automatic tasks with ten task types, fixed parameter validation, per-appliance FIFO
  queueing with queue position and schedule estimates, capability-only creation
  restrictions, head-only start and a controller-driven lifecycle
  (`SCHEDULED → RUNNING → COMPLETED | FAILED | CANCELLED`).
- A synthetic appliance simulator that registers a fridge, an oven, a dishwasher and a
  stove, publishes deterministic telemetry, polls the queue-head task and reports task
  status through the HTTP API.
- A browser dashboard served by the central server that shows live appliance metrics,
  telemetry trend charts, capability-gated tracking and task controls, queue information,
  a dynamic task creation popup whose fields depend on the selected task type, and a flush
  confirmation popup with optional full reset.

The simulator and browser dashboard are showcase components built on artificial data;
real appliance controllers and general configuration controls are not implemented yet.

See [`agents/ARCHITECTURE.md`](agents/ARCHITECTURE.md) for the system architecture and
design patterns.

## Requirements

- JDK 27, as configured in `pom.xml`.
- Maven 3.9.6 or newer.
- IntelliJ IDEA is the primary development environment, although any Java IDE or CLI
  build works.

## Build and test

From the project root:

```bash
mvn clean verify
```

This compiles the main and test sources, runs the JUnit test suite and builds the
application jar.

## Run the central server

In IntelliJ IDEA, run the `org.ull.esit.Main` class. The server listens on port `8080` by
default; pass program arguments to override the port or database path when needed.

From the command line:

```bash
mvn compile
mvn dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
java -cp "target/classes:$(cat target/classpath.txt)" org.ull.esit.Main --port 8080 --db data/intellistove.db
```

The port can be supplied with `--port <port>` or `--port=<port>`, or as a legacy single
numeric argument, and must be between `1` and `65535`. The database path can be supplied
with `--db <path>` or `--db=<path>`. When no CLI path is given, the `INTELLISTOVE_DB`
environment variable is used; otherwise the default `data/intellistove.db` is used.
Parent directories are created automatically. The selected port and database path are
printed on startup. Adjust the classpath separator and `cat` command when running on
Windows.

## Showcase demo

1. Start the central server as described above. With the Maven classpath already built,
   the server runs with `java -cp "target/classes:$(cat target/classpath.txt)" org.ull.esit.Main`.
2. In a second terminal, start the synthetic appliance fleet against the default server
   URL `http://localhost:8080`:

   ```bash
   java -cp "target/classes:$(cat target/classpath.txt)" org.ull.esit.appliances.SimulatorMain
   ```

   Pass a base URL as the single optional argument when the server uses another host or
   port, for example `http://localhost:9090`. The simulator can also be run from
   IntelliJ IDEA by executing `org.ull.esit.appliances.SimulatorMain`.

3. Open `http://localhost:8080/` in a browser. The dashboard refreshes every two seconds
   and shows the registered appliances, latest temperature and power usage, operating
   state, temperature/power trend charts, tracking controls and automatic task controls.
   Tracking and task sections appear only for appliances that advertise the corresponding
   capabilities. Use **Start tracking** / **Stop tracking** to collect duration and
   temperature statistics. Use **Add task** to open the popup menu, choose one of the
   appliance's supported task types and fill in the fields for that type. Queued tasks
   show their queue position and estimated schedule; active tasks can be cancelled from
   the task list. **Flush data** opens a confirmation popup; checking **Full reset**
   displays an additional warning in red and is rejected while active tracking sessions or
   unfinished tasks exist.

The simulator registers `fridge-1`, `oven-1`, `dishwasher-1` and `stove-1` and sends one
reading per appliance every two seconds. The oven and stove stay `OFF` with zero power
until a task is active. Each simulated controller polls the task list, claims the
queue-head `SCHEDULED` task, changes its synthetic telemetry while the task runs and
reports completion. If those appliances are already registered, the simulator resumes
publishing telemetry instead of failing. Stop the simulator with Ctrl+C.

Server state is persisted in SQLite at the configured database path. Restarting the
server preserves registered appliances, telemetry history, tracking sessions, accumulated
statistics, tasks and queue order; the simulator can resume publishing telemetry without
re-registering. Telemetry history, latest readings and finished tasks are removed after
24 hours; use **Flush data** to clear transient data or fully reset the server.

## HTTP API

The server exposes its API under `/api/appliances`:

- `POST /api/appliances` registers an appliance.
- `GET /api/appliances` lists registered appliances with their latest readings.
- `GET /api/appliances/{id}` returns one appliance.
- `POST /api/appliances/{id}/telemetry` ingests a telemetry reading.
- `GET /api/appliances/{id}/telemetry` returns a registered appliance's stored telemetry
  history in ingestion order.
- `POST /api/appliances/{id}/tracking` starts usage tracking.
- `POST /api/appliances/{id}/tracking/stop` stops usage tracking.
- `GET /api/appliances/{id}/tracking` returns the active and completed tracking sessions.
- `POST /api/appliances/{id}/tasks` creates an automatic task.
- `GET /api/appliances/{id}/tasks` lists automatic tasks.
- `PATCH /api/appliances/{id}/tasks/{taskId}` reports a controller-driven task status
  transition.
- `POST /api/appliances/{id}/tasks/{taskId}/cancel` cancels an active task.

The administrative API is exposed under `/api/admin`:

- `POST /api/admin/flush` removes transient data by default and supports an optional
  `fullReset` request that removes appliances as well, guarded against active tracking
  sessions and unfinished tasks.

The static browser dashboard is served at `/` alongside the JSON API. See
[`docs/API.md`](docs/API.md) for request and response schemas, validation rules and
error status codes.

## Project structure

```text
src/main/java/org/ull/esit/
├── Main.java          Standalone server entry point
├── appliances/        Synthetic appliance simulator, task runner and HTTP client
├── model/             Domain objects, capabilities, tracking sessions and tasks
├── observer/          Observer pattern for telemetry event notifications
├── repository/        Repository contracts and SQLite-backed persistence
├── server/            HTTP server bootstrap, routing, JSON API and static assets
└── service/           Appliance, tracking, task, retention and flush coordination
src/main/resources/
├── schema.sql         SQLite schema for persistent server state
└── web/
    ├── index.html     Browser dashboard markup
    ├── styles.css     Dashboard styles
    └── app.js         Dashboard refresh, tracking/task UI, dynamic task modal and flush modal
src/test/java/org/ull/esit/
└── ...                Unit and HTTP integration tests
docs/
├── API.md             HTTP/JSON API contract
└── uml/               Generated PlantUML diagrams and instructions
agents/
└── ARCHITECTURE.md    Architecture, components and design patterns
```

Source code is documented with Javadoc for public APIs and focused comments for
non-obvious behavior.

## UML diagrams

PlantUML diagrams for the major modules are stored in [`docs/uml/`](docs/uml/README.md).
The local `scripts/` directory is ignored by Git; when available, run
`./scripts/generate-uml.sh` to regenerate the `.puml` and `.svg` files.

## Development workflow

Read [`AGENTS.md`](AGENTS.md) before making changes. Development follows a
human-in-the-loop workflow with dedicated branches, code and documentation updates,
review and approval before merging into `main`.

## License

This project is licensed under the GNU General Public License v3. See [`LICENSE`](LICENSE).

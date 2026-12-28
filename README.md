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
- In-memory appliance, telemetry history, usage-session and task repositories.
- HTTP/JSON endpoints for appliance registration, telemetry ingestion and queries,
  usage tracking and automatic task management.
- Capability-gated operations: appliances advertise an explicit `capabilities` list and
  only supported tracking and task controls are accepted or shown.
- Usage tracking that reports session duration, reading count and temperature
  statistics, retaining completed sessions in memory.
- Automatic tasks with ten task types, fixed parameter validation and a controller-driven
  lifecycle (`PENDING → RUNNING → COMPLETED | FAILED | CANCELLED`).
- A synthetic appliance simulator that registers a fridge, an oven, a dishwasher and a
  stove, publishes deterministic telemetry, polls tasks and reports task status through
  the HTTP API.
- A browser dashboard served by the central server that shows live appliance metrics,
  telemetry trend charts, capability-gated tracking and task controls, and a dynamic task
  creation popup whose fields depend on the selected task type.

The simulator and browser dashboard are showcase components built on artificial data;
real appliance controllers and configuration controls are not implemented yet.
Persistence and general configuration endpoints are also not implemented. All server data
is kept in memory and is lost when the process stops.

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
default; pass a port number as a program argument to override it.

From the command line:

```bash
mvn compile
mvn dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
java -cp "target/classes:$(cat target/classpath.txt)" org.ull.esit.Main 8080
```

The port argument is optional and must be between `1` and `65535`. The selected port is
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
   appliance's supported task types and fill in the fields for that type. Active tasks can
   be cancelled from the task list.

The simulator registers `fridge-1`, `oven-1`, `dishwasher-1` and `stove-1` and sends one
reading per appliance every two seconds. The oven and stove stay `OFF` with zero power
until a task is active. Each simulated controller polls the task list, claims a pending
task, changes its synthetic telemetry while the task runs and reports completion. If
those appliances are already registered, the simulator resumes publishing telemetry
instead of failing. Stop the simulator with Ctrl+C.

This is an in-memory demo: restarting the server clears registered appliances and
telemetry history. Restart the simulator after the server so it can register appliances
again.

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

The static browser dashboard is served at `/` alongside the JSON API. See
[`docs/API.md`](docs/API.md) for request and response schemas, validation rules and
error status codes.

## Project structure

```text
src/main/java/org/ull/esit/
├── Main.java          Standalone server entry point
├── appliances/        Synthetic appliance simulator, task runner and HTTP client
├── model/             Domain objects, capabilities, tracking sessions and tasks
├── observer/          Observer pattern and telemetry history store
├── repository/        In-memory appliance, telemetry, session and task storage
├── server/            HTTP server bootstrap, routing, JSON API and static assets
└── service/           Appliance, tracking and task coordination
src/main/resources/web/
├── index.html         Browser dashboard markup
├── styles.css         Dashboard styles
└── app.js             Dashboard refresh, tracking/task UI and dynamic task modal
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

# IntelliStove

IntelliStove aims to turn any kitchen into a smart kitchen by monitoring and managing
kitchen appliances over a local network. Appliances report telemetry to a central server,
which stores the information and exposes an HTTP/JSON API for clients. The system is
designed around a central server, appliance controllers and a user interface.

## Current status

The project is in an early development stage. The central server foundation is
implemented in a single Maven module:

- Immutable domain objects with builders (`Appliance`, `SensorReading`,
  `ConfigurationRequest`).
- Internal Observer notifications for telemetry updates.
- In-memory appliance repository and telemetry history store.
- HTTP/JSON endpoints for appliance registration, telemetry ingestion and appliance
  queries.

The user interface and appliance controllers are not implemented yet. Persistence,
configuration endpoints and command dispatch are also not implemented. All server data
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

## HTTP API

The server exposes its API under `/api/appliances`:

- `POST /api/appliances` registers an appliance.
- `GET /api/appliances` lists registered appliances with their latest readings.
- `GET /api/appliances/{id}` returns one appliance.
- `POST /api/appliances/{id}/telemetry` ingests a telemetry reading.

See [`docs/API.md`](docs/API.md) for request and response schemas, validation rules and
error status codes.

## Project structure

```text
src/main/java/org/ull/esit/
├── Main.java          Standalone server entry point
├── model/             Immutable domain objects and validation
├── observer/          Observer pattern and telemetry history store
├── repository/        In-memory appliance and latest-reading storage
├── server/            HTTP server bootstrap, routing and JSON API models
└── service/           Appliance registration and telemetry coordination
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

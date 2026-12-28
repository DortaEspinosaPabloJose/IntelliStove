# Architecture

## 1. Project Description

This project aims to turn any kitchen into a smart kitchen by monitoring and managing kitchen appliances through a local network.

The system supports two types of appliances:

1. Appliances with built-in network connectivity.
2. Appliances equipped with manually installed sensors and single-board computers.

All appliances communicate with a central server, which collects their data and provides configuration options when available.

The project is divided into three main components:

1. User interface: Displays appliance information and provides configuration options.
2. Appliance controllers: Collect data from appliances and execute configuration commands.
3. Central server: Handles communication with appliance controllers and provides data to the user interface.

## 2. Architectural Patterns

The system follows two architectural patterns:

- Model-View-Controller (MVC).
- Client-Server (C-S).

These patterns describe different aspects of the system and are intended to work together.

## 3. Model-View-Controller (MVC)

MVC separates the application into three main components.

### 3.1. Model

Responsible for managing application data and the logic associated with it.

In this project, it represents information collected from appliances, such as temperatures, operating states and configuration options.

It also manages access to the data and maintains the information required by the application.

### 3.2. View

Responsible for presenting information to the end user.

In this project, it corresponds to the user interface, where users can consult appliance data and access available configuration options.

Its responsibility is to display information clearly without directly managing application data.

### 3.3. Controller

Responsible for handling interactions between the user, the model and the view.

It processes user actions and requests the necessary operations from the model.

In this project, it handles actions such as requesting appliance status or modifying configuration parameters.

## 4. Client-Server (C-S)

This architecture divides the system into clients and a central server that communicate through the local network.

### 4.1. Client

Responsible for requesting information or services from the server.

In this project, there are two main types of clients:

- User interface: Requests appliance information and sends configuration changes.
- Appliance controllers: Send collected data to the central server and receive configuration commands.

### 4.2. Server

Responsible for receiving and processing client requests while centralizing system data and communication.

In this project, the server:

- Receives data collected by appliance controllers.
- Makes appliance information available to the user interface.
- Processes configuration requests.
- Sends the corresponding commands to appliance controllers.
- Coordinates communication with the different appliances.

### 4.3. Communication

Communication between the different components takes place through the local network.

The user interface and appliance controllers communicate with the central server without requiring direct communication between one another.

This organization centralizes system management and facilitates the integration of new appliances without requiring changes to the existing components.

## 5. Architectural Considerations

- The central server is the main communication point of the system.
- Appliance controllers should operate independently of the user interface.
- The user interface should not communicate directly with appliance controllers.
- Communication protocols and data formats must be defined before implementing the corresponding integrations.
- New appliances should be integrable without requiring significant modifications to the existing system.

## 6. Software Design Patterns

In addition to the architectural patterns, the project explicitly incorporates two software design patterns:

- Observer.
- Builder.

These patterns address specific implementation problems and help maintain modularity, extensibility and maintainability.

### 6.1. Observer Pattern

The Observer pattern establishes a one-to-many relationship between objects. When an object changes its state, all registered observers are notified automatically.

In this project, the pattern is used to manage changes in appliance data and state.

The central server can notify different components whenever an appliance sends new information or changes its operating state.

For example, when a refrigerator reports a new temperature reading, the server can notify several interested components:

- Data storage: Saves the new reading.
- Monitoring system: Checks whether the reading is within the expected range.
- Notification system: Alerts the user when a relevant condition is detected.

#### 6.1.1. Main Components

- Subject: Maintains the list of registered observers and notifies them when relevant changes occur.
- Observer: Defines the interface that interested components must implement to receive notifications.
- Concrete Observer: Implements the observer interface and performs a specific action when notified.

#### 6.1.2. Implementation Considerations

- Observers should be able to register and unregister themselves.
- The subject should not depend on the concrete implementations of its observers.
- Notifications should contain enough information for observers to process the event.
- The pattern should be used for internal event notifications, without coupling it to a specific network communication protocol.

### 6.2. Builder Pattern

The Builder pattern separates the construction of complex objects from their representation. It allows objects to be created step by step, avoiding constructors with excessive parameters.

In this project, the pattern is used when constructing objects representing appliances, sensor readings and configuration requests.

These objects may contain several attributes, some of which are optional depending on the appliance or the information available.

For example, an appliance may require an identifier and a name but have optional attributes such as manufacturer, model, network address or available sensors.

The Builder pattern allows these objects to be constructed incrementally while validating the required attributes before creation.

#### 6.2.1. Main Components

- Product: The object that needs to be constructed.
- Builder: Defines the methods required to configure the different attributes and build the product.
- Concrete Builder: Implements the construction process and creates the final object.

#### 6.2.2. Implementation Considerations

- Use the Builder pattern for objects with several attributes or optional parameters.
- Validate required attributes before creating the final object.
- Prefer immutable objects when possible.
- Avoid introducing builders for simple objects that can be constructed easily using a regular constructor.
- Keep object construction separate from the business logic that uses the object.

### 6.3. Capability Model, Usage Tracking and Automatic Tasks

The central server, appliance controllers and browser dashboard share a capability-aware
contract for optional operations.

#### 6.3.1. Capabilities

Each registered appliance advertises an explicit, ordered set of `ApplianceCapability`
values separately from its telemetry `sensors`. A capability describes an action the
appliance controller can perform rather than a measurement it reports. The capability
list includes `USAGE_TRACKING` and the ten task capabilities `START_AT_LEVEL`,
`BAKE_AT_TEMPERATURE`, `START_PROGRAM`, `SUPER_COOL`, `KEEP_WARM`, `PREHEAT`,
`DELAYED_START`, `AUTO_SHUTOFF`, `DEFROST` and `ECO_MODE`.

Capabilities are established at registration and returned by appliance queries. The
server rejects tracking or task requests that require a capability the appliance did not
advertise, and the dashboard uses the same list to hide unsupported controls and task
types. Appliances without capabilities remain valid and continue to support telemetry.

#### 6.3.2. Usage Tracking

`UsageTrackingService` manages persisted `UsageSession` records through
`SqliteUsageSessionRepository`. At most one session per appliance may be active and at
most three sessions are retained per appliance in total, including the active session.
Starting a session records its start instant and evicts the oldest completed session when
the three-session limit would be exceeded; active sessions are never evicted. Eviction and
session creation happen in one transaction so pre-existing over-limit or active-only data
cannot leave the appliance inconsistent. Stopping a session records its end instant.
Completed sessions are returned by the tracking query endpoint, newest first.

Session statistics are accumulated as telemetry events reach the service and persisted
with the session, so they survive telemetry retention cleanup, default flushes and server
restarts. Readings whose timestamps are not before the session start contribute to the
reading count and temperature statistics: current, minimum, maximum and average
temperature. Sessions without temperature readings omit temperature values. Elapsed
duration is computed from the injected `Clock` for active sessions and from the stored
start and end instants for completed sessions.

#### 6.3.3. Automatic Tasks

`TaskService` manages `ApplianceTask` snapshots through `SqliteTaskRepository` and
validates each request against the task capability and the fixed `TaskType` validation
rules. Capability support is the only compatibility restriction; any number of supported
tasks may be queued for an appliance. `TaskType` owns the parameter schema for each task
type, including allowed ranges and required fields; `TaskParameters` carries only the
optional parameters a task type may use. Invalid or irrelevant parameters are rejected
before persistence.

Tasks are ordered per appliance by a persisted FIFO queue sequence and exposed as
`ScheduledTask` views with `queuePosition`, `scheduledStartAt` and `scheduledEndAt`.
Queue estimates accumulate known task durations from the current instant, or from the
running task's actual start; queued tasks behind an unknown duration such as `PREHEAT`
omit their start and end estimates, and `DELAYED_START` includes its delay in its
duration. Tasks follow the lifecycle `SCHEDULED → RUNNING → COMPLETED | FAILED`, with
cancellation possible from `SCHEDULED` or `RUNNING` into `CANCELLED`. Creation always
yields a `SCHEDULED` task, and only the queue-head `SCHEDULED` task may start; at most one
task may be `RUNNING` per appliance. Appliance controllers poll the task endpoint, claim
the queue head and report transitions through `PATCH`; the dashboard can cancel active
tasks. Terminal states reject further transitions. Task mutations are synchronized and
transactional so concurrent requests preserve lifecycle invariants.

The server does not execute appliance commands itself. It stores desired tasks and
records controller-reported state. This keeps the central server independent of specific
appliance hardware while allowing controllers to poll at their own cadence.

#### 6.3.5. Persistence, Retention and Maintenance

The server uses SQLite through the `sqlite-jdbc` driver with plain JDBC and hand-written
SQL as defined in `src/main/resources/schema.sql`; no ORM is used. Repository interfaces
(`ApplianceRepository`, `TelemetryRepository`, `UsageSessionRepository`,
`TaskRepository` and `TransactionManager`) isolate services from JDBC details and are
implemented by `Sqlite*Repository` classes. `SqliteDatabase` owns the shared connection,
initializes the schema, creates parent directories for file-backed databases and
coordinates synchronized reentrant transactions so multi-repository operations are
atomic. `Instants` encodes instants in a fixed-width UTC ISO-8601 format so SQLite text
comparisons preserve chronological order.

`RetentionService` removes telemetry history and finished tasks older than 24 hours. It
uses the server ingestion instant for telemetry and `completedAt` for terminal tasks; a
latest telemetry reading is removed together with expired history. Active tasks and
tracking sessions are never affected. The server injects a `Clock`, runs a periodic
background purge, and also triggers cleanup during relevant appliance and task
operations. Telemetry observers are notified only after the ingestion transaction has
committed, avoiding lock inversion between the database and observer callbacks.

`MaintenanceService` implements user-triggered flushes exposed through
`AdminHttpHandler` at `POST /api/admin/flush`. A default flush removes telemetry history,
latest readings, completed tracking sessions and finished tasks while preserving
appliances, active tracking sessions with their statistics and unfinished tasks. A full
reset additionally removes appliance registrations but is rejected with `409 Conflict`
while any active tracking session or `SCHEDULED`/`RUNNING` task exists. Both operations
run transactionally and return counts of removed records.

`CentralServer` wires the SQLite repositories, services and scheduler together and closes
the database and background threads on shutdown. `Main` resolves the port and database
path, with CLI `--db` taking precedence over the `INTELLISTOVE_DB` environment variable
and then over the default `data/intellistove.db`, while retaining the legacy single
numeric port argument.

#### 6.3.4. Simulator and Dashboard Integration

The showcase simulator registers `fridge-1`, `oven-1`, `dishwasher-1` and `stove-1` with
their respective capability lists. The fridge and dishwasher follow deterministic
telemetry cycles, whereas the oven and stove remain `OFF` at ambient temperature with zero
power until a task is active. Each `SimulatedApplianceController` polls tasks for its
appliance, claims the queue-head `SCHEDULED` task when idle, reports `RUNNING`, applies a
simplified synthetic effect from `SimulatedAppliance` to subsequent telemetry readings and
reports `COMPLETED` when the simulated duration or preheat target is reached. Cancelled
tasks release the active synthetic effect without reporting completion, returning the oven
or stove to its off state.

The browser dashboard loads appliances, telemetry history, tracking state and tasks on
each refresh. It renders tracking and task sections only when the appliance advertises
the relevant capabilities, displays `SCHEDULED` status and queue/schedule metadata, and
updates task controls accordingly. The task creation popup is generated dynamically: the
task type selector lists only the appliance's supported task capabilities and the form
fields are rebuilt from that task type's parameter schema when the selection changes.
A flush button opens a confirmation popup with a full-reset checkbox; checking it reveals
an additional warning message in red, and the dashboard reports the flush result or
conflict error and refreshes its data.

## 7. Pattern Usage Guidelines

- MVC and Client-Server define the overall organization of the system.
- Observer manages notifications between components when relevant events occur.
- Builder manages the construction of complex objects.
- Design patterns should be applied where they solve an actual problem rather than being introduced unnecessarily.
- New patterns may be proposed when they provide a clear benefit, subject to human approval.

## 8. UML Diagrams

PlantUML diagrams document the structure of the three major modules:

- Central server: class diagram generated from the implemented Java classes.
- Appliance controllers: class diagram generated from the implemented synthetic simulator classes in `org.ull.esit.appliances`. Real appliance hardware controllers are not implemented yet.
- Clients (User Interface): component diagram for the static browser dashboard served from `src/main/resources/web`. The dashboard implements capability-gated tracking controls, task queue display and cancellation, the dynamic task popup, and the flush confirmation popup with optional full reset; general configuration controls are not implemented yet.

The diagram sources and rendered SVGs are stored in `docs/uml/` and embedded in `docs/uml/README.md`. Run `./scripts/generate-uml.sh` after Java source changes that affect a module diagram. The `.puml` and `.svg` files are generated and must not be edited manually.

## 9. Code Documentation and Project Entry Point

The implementation must be understandable from the source code and repository documentation without requiring additional context. Code documentation rules are defined in `AGENTS.md`.

The root `README.md` is the project entry point and is maintained alongside future changes. Existing source code is documented with Javadoc and focused comments.

The architecture is subject to change as the project develops and implementation requirements become clearer.
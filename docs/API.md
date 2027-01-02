# Central Server HTTP API

The central server exposes an HTTP/JSON API on the local network. It is started from `org.ull.esit.Main`. The default port is `8080` and can be overridden with `--port <port>`, `--port=<port>` or the legacy single numeric argument:

```bash
java -cp target/classes:<classpath> org.ull.esit.Main --port 8080 --db data/intellistove.db
```

In IntelliJ IDEA, run `Main` and pass program arguments when configuration overrides are needed.

The server persists appliances, telemetry history, latest readings, usage-tracking sessions, accumulated session statistics and automatic tasks in a SQLite database. The database path is resolved with the following precedence: `--db <path>` (or `--db=<path>`) on the command line, then the `INTELLISTOVE_DB` environment variable, then the default `data/intellistove.db`. Parent directories are created automatically.

All appliance endpoints use the base path `/api/appliances`. Administrative endpoints use `/api/admin`. Request and response bodies use `application/json`.

The central server also serves the static showcase dashboard at `/` (`/index.html`, `/styles.css` and `/app.js`). The dashboard reads the API described in this document.

## Persistence and retention

All server state is stored in SQLite and survives server restarts. The server keeps telemetry history and finished tasks for 24 hours:

- Telemetry expiry is measured from the server's ingestion instant, not from the device-reported reading timestamp. When a latest reading expires, it is removed together with the expired telemetry.
- Finished tasks (`COMPLETED`, `FAILED`, `CANCELLED`) expire 24 hours after `completedAt`.
- Active tasks (`SCHEDULED`, `RUNNING`) and usage-tracking sessions are never removed by retention.
- Expired data is purged periodically by a background task and during relevant appliance and task operations.
- Usage-tracking sessions retain their accumulated statistics even after telemetry history is purged or flushed.

## Error responses

Errors return a JSON object with an `error` message:

```json
{
  "error": "Appliance not found: fridge-1"
}
```

| Status | Meaning |
| --- | --- |
| `400` | Invalid JSON, missing or invalid field, invalid operating state, invalid task parameters or an operation unsupported by the appliance's declared capabilities |
| `404` | Appliance, task or endpoint not found |
| `405` | HTTP method not allowed for the endpoint; the response includes an `Allow` header |
| `409` | Duplicate appliance, tracking conflict, invalid task status transition or full reset blocked by active state |
| `500` | Unexpected server error |

## Register an appliance

`POST /api/appliances`

Request body:

```json
{
  "id": "fridge-1",
  "name": "Kitchen fridge",
  "type": "refrigerator",
  "manufacturer": "Acme",
  "model": "Cool-100",
  "networkAddress": "192.168.1.10",
  "sensors": ["temperature", "power"],
  "capabilities": ["USAGE_TRACKING", "SUPER_COOL", "DEFROST", "ECO_MODE"]
}
```

`id`, `name` and `type` are required. `manufacturer`, `model`, `networkAddress`, `sensors` and `capabilities` are optional. Optional scalar fields are omitted from responses when they have no value; `sensors` and `capabilities` are returned as arrays (possibly empty).

`capabilities` lists the operations an appliance controller supports. Valid names are `USAGE_TRACKING`, `START_AT_LEVEL`, `BAKE_AT_TEMPERATURE`, `START_PROGRAM`, `SUPER_COOL`, `KEEP_WARM`, `PREHEAT`, `DELAYED_START`, `AUTO_SHUTOFF`, `DEFROST` and `ECO_MODE` (case-insensitive on input, returned in canonical upper case). Unknown capability names return `400 Bad Request`. Candidate capabilities that are not advertised by the appliance are rejected by the tracking and task endpoints.

Response: `201 Created`

```json
{
  "id": "fridge-1",
  "name": "Kitchen fridge",
  "type": "refrigerator",
  "manufacturer": "Acme",
  "model": "Cool-100",
  "networkAddress": "192.168.1.10",
  "sensors": ["temperature", "power"],
  "capabilities": ["USAGE_TRACKING", "SUPER_COOL", "DEFROST", "ECO_MODE"]
}
```

Returns `409 Conflict` if an appliance with the same `id` already exists.

## Submit telemetry

`POST /api/appliances/{id}/telemetry`

The appliance must already be registered.

Request body:

```json
{
  "timestamp": "2026-01-01T10:15:30Z",
  "temperature": 4.5,
  "powerUsage": 120.0,
  "operatingState": "ON"
}
```

- `timestamp` is required and must be an ISO-8601 instant.
- At least one of `temperature`, `powerUsage` or `operatingState` is required.
- `temperature` and `powerUsage` must be finite numbers.
- `operatingState` is one of `ON`, `OFF`, `STANDBY`, `ERROR` (case-insensitive).

Response: `201 Created`

```json
{
  "applianceId": "fridge-1",
  "timestamp": "2026-01-01T10:15:30Z",
  "temperature": 4.5,
  "powerUsage": 120.0,
  "operatingState": "ON"
}
```

The reading becomes the appliance's latest reading and is published to registered internal observers.

## Get telemetry history

`GET /api/appliances/{id}/telemetry`

Returns the telemetry readings stored for a registered appliance in chronological ingestion order, oldest first:

```json
[
  {
    "applianceId": "fridge-1",
    "timestamp": "2026-01-01T10:15:30Z",
    "temperature": 4.5,
    "powerUsage": 120.0,
    "operatingState": "ON"
  }
]
```

Response: `200 OK` with a JSON array of readings. When no telemetry has been received for the appliance, the response is an empty array. Returns `404 Not Found` for an unknown appliance.

## List appliances

`GET /api/appliances`

Response: `200 OK` with a JSON array of appliance objects ordered by `id`. Each object has the registration fields plus `latestReading` when telemetry has been received:

```json
[
  {
    "id": "fridge-1",
    "name": "Kitchen fridge",
    "type": "refrigerator",
    "sensors": [],
    "capabilities": [],
    "latestReading": {
      "applianceId": "fridge-1",
      "timestamp": "2026-01-01T10:15:30Z",
      "temperature": 4.5,
      "operatingState": "ON"
    }
  }
]
```

## Get an appliance

`GET /api/appliances/{id}`

Response: `200 OK` with the appliance object, including `latestReading` when telemetry has been received. Returns `404 Not Found` for an unknown appliance.


## Usage tracking

Usage tracking is available only for appliances that advertise the `USAGE_TRACKING` capability. At most one session may be active per appliance and at most three sessions are retained per appliance in total, including the active session. Starting a new session when three sessions already exist evicts the oldest completed session; active sessions are never evicted. Completed sessions are persisted and returned by the query endpoint, newest first.

A session summary has this shape (properties whose values are `null` are omitted from JSON responses):

```json
{
  "id": "1f5d1c32-8a8d-4c47-a6c5-0d8e7f7f3a11",
  "applianceId": "fridge-1",
  "startedAt": "2026-01-01T10:00:00Z",
  "endedAt": "2026-01-01T10:05:00Z",
  "active": false,
  "durationSeconds": 300,
  "readingCount": 12,
  "currentTemperature": 4.5,
  "minimumTemperature": 3.7,
  "maximumTemperature": 4.7,
  "averageTemperature": 4.2
}
```

Fields:

- `durationSeconds` is the elapsed duration for an active session and the final duration for a completed session.
- `readingCount` counts telemetry readings received between `startedAt` and the end of the session.
- `currentTemperature`, `minimumTemperature`, `maximumTemperature` and `averageTemperature` are accumulated from temperature values reported during the session, persisted with the session, and omitted when no temperature reading was received.
- `endedAt` is omitted while the session is active.

### Start tracking

`POST /api/appliances/{id}/tracking`

Starts a tracking session and returns `201 Created` with the active session summary. Returns `404 Not Found` for an unknown appliance, `400 Bad Request` if the appliance does not advertise `USAGE_TRACKING`, and `409 Conflict` if tracking is already active.

### Stop tracking

`POST /api/appliances/{id}/tracking/stop`

Stops the active session and returns `200 OK` with its final summary. Returns `404 Not Found` for an unknown appliance, `400 Bad Request` if the appliance lacks `USAGE_TRACKING`, and `409 Conflict` if no session is active.

### Get tracking state

`GET /api/appliances/{id}/tracking`

Returns `200 OK` with the active session (if any) and completed sessions:

```json
{
  "active": {
    "id": "1f5d1c32-8a8d-4c47-a6c5-0d8e7f7f3a11",
    "applianceId": "fridge-1",
    "startedAt": "2026-01-01T10:00:00Z",
    "active": true,
    "durationSeconds": 42,
    "readingCount": 4,
    "currentTemperature": 4.1,
    "minimumTemperature": 3.9,
    "maximumTemperature": 4.4,
    "averageTemperature": 4.2
  },
  "completed": []
}
```

`active` is omitted when tracking is stopped. `completed` is always present and contains completed sessions ordered newest first. Returns `404 Not Found` for an unknown appliance.

## Automatic tasks

Automatic tasks ask an appliance controller to execute a predefined operation. Each task type requires one capability advertised by the appliance. Unsupported task types are rejected by the server and hidden by the dashboard. Supported tasks are queued per appliance in FIFO order; any number of supported tasks may be queued. Controllers poll `GET /api/appliances/{id}/tasks`, report lifecycle transitions with `PATCH`, and act on the queue-head `SCHEDULED` task.

Each task response includes queue metadata:

- `queuePosition` is the 1-based position among active (`SCHEDULED` or `RUNNING`) tasks, and is omitted for terminal tasks.
- `scheduledStartAt` is the actual start time for a `RUNNING` task, or the estimated start time for a `SCHEDULED` task. It is omitted when the start time cannot be estimated because a preceding task has an unknown duration, such as `PREHEAT` without a duration.
- `scheduledEndAt` is the estimated completion time for active tasks, and is omitted when the duration or start time is unknown. `DELAYED_START` duration includes its configured delay.

### Task types and parameters

Each request has a `type` field and only the parameters listed for that type. Unknown or irrelevant fields, missing required fields and out-of-range values return `400 Bad Request`. Program names are case-insensitive and returned in upper case.

| Task type | Required capability | Parameters and limits |
| --- | --- | --- |
| `START_AT_LEVEL` | `START_AT_LEVEL` | `level` integer `1`–`5`, `durationMinutes` integer `1`–`1440` |
| `BAKE_AT_TEMPERATURE` | `BAKE_AT_TEMPERATURE` | `targetTemperature` number `40`–`300`, `durationMinutes` integer `1`–`1440` |
| `START_PROGRAM` | `START_PROGRAM` | `program` one of `ECO`, `NORMAL`, `INTENSE`, `durationMinutes` integer `1`–`1440` |
| `SUPER_COOL` | `SUPER_COOL` | `durationMinutes` integer `1`–`1440` |
| `KEEP_WARM` | `KEEP_WARM` | `targetTemperature` number `30`–`100`, `durationMinutes` integer `1`–`1440` |
| `PREHEAT` | `PREHEAT` | `targetTemperature` number `40`–`300` |
| `DELAYED_START` | `DELAYED_START` | `delayMinutes` integer `1`–`1440`, `durationMinutes` integer `1`–`1440` |
| `AUTO_SHUTOFF` | `AUTO_SHUTOFF` | `durationMinutes` integer `1`–`1440` |
| `DEFROST` | `DEFROST` | `durationMinutes` integer `1`–`1440` |
| `ECO_MODE` | `ECO_MODE` | `durationMinutes` integer `1`–`1440` |

Temperatures are in degrees Celsius and durations and delays are in minutes.

### Create a task

`POST /api/appliances/{id}/tasks`

Example request:

```json
{
  "type": "START_AT_LEVEL",
  "level": 4,
  "durationMinutes": 30
}
```

Response: `201 Created`

```json
{
  "id": "5d2c6e1a-6f5f-4f7b-8c1a-3c8d6b9c2e54",
  "applianceId": "stove-1",
  "type": "START_AT_LEVEL",
  "parameters": {
    "durationMinutes": 30,
    "level": 4
  },
  "status": "SCHEDULED",
  "createdAt": "2026-01-01T10:00:00Z",
  "queuePosition": 1,
  "scheduledStartAt": "2026-01-01T10:00:00Z",
  "scheduledEndAt": "2026-01-01T10:30:00Z"
}
```

Returns `404 Not Found` for an unknown appliance, `400 Bad Request` if the appliance lacks the required capability or the parameters are invalid. New tasks are appended to the appliance queue with status `SCHEDULED` and have no `startedAt`, `completedAt` or `errorMessage`. Optional fields with `null` values are omitted from JSON responses.

### List tasks

`GET /api/appliances/{id}/tasks`

Returns `200 OK` with a JSON array of tasks for the appliance in FIFO queue order (creation sequence, oldest first). Returns `404 Not Found` for an unknown appliance. The returned tasks have the same shape as the creation response; terminal tasks retain their order and omit queue metadata.

### Report a task status transition

`PATCH /api/appliances/{id}/tasks/{taskId}`

Used by appliance controllers to report lifecycle changes. Request body:

```json
{
  "status": "RUNNING"
}
```

or, for failures:

```json
{
  "status": "FAILED",
  "errorMessage": "Sensor unavailable"
}
```

Allowed controller transitions are:

- `SCHEDULED` → `RUNNING` (only for the queue-head task and only when no task is already `RUNNING`; sets `startedAt`)
- `RUNNING` → `COMPLETED` (sets `completedAt`)
- `RUNNING` → `FAILED` (sets `completedAt` and optional `errorMessage`)

Response: `200 OK` with the updated task. Returns `404 Not Found` for an unknown appliance or task, `400 Bad Request` for an invalid status or `errorMessage` on a non-failed transition, and `409 Conflict` for transitions that are not allowed, including attempts to start a task that is not at the head of the queue or to start a second task while one is already running. `CANCELLED` and `SCHEDULED` cannot be set through this endpoint.

### Cancel a task

`POST /api/appliances/{id}/tasks/{taskId}/cancel`

Cancels a `SCHEDULED` or `RUNNING` task. Response: `200 OK` with the task marked `CANCELLED` and `completedAt` set. Returns `404 Not Found` for an unknown appliance or task and `409 Conflict` if the task is already in a terminal state (`COMPLETED`, `FAILED` or `CANCELLED`).

### Task lifecycle

Tasks are created `SCHEDULED` and queued FIFO per appliance. Only the queue-head `SCHEDULED` task may transition to `RUNNING`, and at most one task may be `RUNNING` per appliance. Tasks move through the lifecycle `SCHEDULED → RUNNING → COMPLETED | FAILED`, or may be cancelled from `SCHEDULED` or `RUNNING` into `CANCELLED`. Terminal tasks accept no further transitions or cancellation and are retained for 24 hours after `completedAt`. The showcase simulator polls the queue-head scheduled task and reports `RUNNING` and `COMPLETED`, or ignores tasks cancelled before execution.

## Admin flush

`POST /api/admin/flush`

Removes stored data while operating on the same SQLite database as the appliance endpoints. The request body is optional. An empty body or `{}` performs the default flush; `{"fullReset": true}` performs a full reset.

Default flush removes:

- telemetry history,
- latest telemetry readings,
- completed usage-tracking sessions,
- finished tasks (`COMPLETED`, `FAILED`, `CANCELLED`).

Default flush preserves appliance registrations, active usage-tracking sessions with their accumulated statistics, and unfinished tasks (`SCHEDULED`, `RUNNING`).

Full reset additionally removes appliance registrations, completed tracking sessions and finished tasks. It is rejected with `409 Conflict` while any active tracking session or `SCHEDULED`/`RUNNING` task exists; no data is removed in that case.

Response: `200 OK`

```json
{
  "fullReset": false,
  "appliancesRemoved": 0,
  "latestReadingsRemoved": 1,
  "telemetryReadingsRemoved": 12,
  "trackingSessionsRemoved": 2,
  "tasksRemoved": 3
}
```

Returns `400 Bad Request` for invalid JSON, `405 Method Not Allowed` for methods other than `POST`, and `409 Conflict` if `fullReset` is requested while active state exists. The dashboard exposes this action through a **Flush data** button that opens a confirmation popup with a full-reset checkbox; enabling the full-reset option displays an additional red warning.

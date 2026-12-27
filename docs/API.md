# Central Server HTTP API

The central server exposes an HTTP/JSON API on the local network. It is started from `org.ull.esit.Main`. The default port is `8080` and can be overridden with an optional command-line argument:

```bash
java -cp target/classes:<classpath> org.ull.esit.Main 8080
```

In IntelliJ IDEA, run `Main` and pass the port as a program argument when a different port is needed.

All endpoints use the base path `/api/appliances`. Request and response bodies use `application/json`.

The central server also serves the static showcase dashboard at `/` (`/index.html`, `/styles.css` and `/app.js`). The dashboard reads the API described in this document.

The current implementation stores appliances, telemetry history, usage-tracking sessions and automatic tasks in memory. Data is lost when the server stops.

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
| `409` | Duplicate appliance, tracking conflict or invalid task status transition |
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

Usage tracking is available only for appliances that advertise the `USAGE_TRACKING` capability. At most one session may be active per appliance. Completed sessions are retained in memory and returned by the query endpoint, newest first.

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
- `currentTemperature`, `minimumTemperature`, `maximumTemperature` and `averageTemperature` are computed from temperature values reported during the session and are omitted when no temperature reading was received.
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

Automatic tasks ask an appliance controller to execute a predefined operation. Each task type requires one capability advertised by the appliance. Unsupported task types are rejected by the server and hidden by the dashboard. Controllers poll `GET /api/appliances/{id}/tasks`, report lifecycle transitions with `PATCH`, and act on `PENDING` tasks.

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
  "status": "PENDING",
  "createdAt": "2026-01-01T10:00:00Z"
}
```

Returns `404 Not Found` for an unknown appliance, `400 Bad Request` if the appliance lacks the required capability or the parameters are invalid. New tasks are created with status `PENDING` and have no `startedAt`, `completedAt` or `errorMessage`. Optional fields with `null` values are omitted from JSON responses.

### List tasks

`GET /api/appliances/{id}/tasks`

Returns `200 OK` with a JSON array of tasks for the appliance ordered by creation time, oldest first. Returns `404 Not Found` for an unknown appliance. The returned tasks have the same shape as the creation response.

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

- `PENDING` → `RUNNING` (sets `startedAt`)
- `RUNNING` → `COMPLETED` (sets `completedAt`)
- `RUNNING` → `FAILED` (sets `completedAt` and optional `errorMessage`)

Response: `200 OK` with the updated task. Returns `404 Not Found` for an unknown appliance or task, `400 Bad Request` for an invalid status or `errorMessage` on a non-failed transition, and `409 Conflict` for transitions that are not allowed. `CANCELLED` and `PENDING` cannot be set through this endpoint.

### Cancel a task

`POST /api/appliances/{id}/tasks/{taskId}/cancel`

Cancels a `PENDING` or `RUNNING` task. Response: `200 OK` with the task marked `CANCELLED` and `completedAt` set. Returns `404 Not Found` for an unknown appliance or task and `409 Conflict` if the task is already in a terminal state (`COMPLETED`, `FAILED` or `CANCELLED`).

### Task lifecycle

Tasks move through the lifecycle `PENDING → RUNNING → COMPLETED | FAILED`, or may be cancelled from `PENDING` or `RUNNING` into `CANCELLED`. Terminal tasks accept no further transitions or cancellation. The showcase simulator polls pending tasks and reports `RUNNING`, `COMPLETED` (or ignores tasks cancelled before execution) through the API.

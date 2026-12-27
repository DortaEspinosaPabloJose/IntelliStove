# Central Server HTTP API

The central server exposes an HTTP/JSON API on the local network. It is started from `org.ull.esit.Main`. The default port is `8080` and can be overridden with an optional command-line argument:

```bash
java -cp target/classes:<classpath> org.ull.esit.Main 8080
```

In IntelliJ IDEA, run `Main` and pass the port as a program argument when a different port is needed.

All endpoints use the base path `/api/appliances`. Request and response bodies use `application/json`.

The central server also serves the static showcase dashboard at `/` (`/index.html`, `/styles.css` and `/app.js`). The dashboard reads the API described in this document.

The current implementation stores appliances and telemetry in memory. Data is lost when the server stops.

## Error responses

Errors return a JSON object with an `error` message:

```json
{
  "error": "Appliance not found: fridge-1"
}
```

| Status | Meaning |
| --- | --- |
| `400` | Invalid JSON, missing or invalid field, or invalid operating state |
| `404` | Appliance or endpoint not found |
| `405` | HTTP method not allowed for the endpoint |
| `409` | An appliance with the same id is already registered |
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
  "sensors": ["temperature", "power"]
}
```

`id`, `name` and `type` are required. `manufacturer`, `model`, `networkAddress` and `sensors` are optional. Optional fields are omitted from responses when they have no value.

Response: `201 Created`

```json
{
  "id": "fridge-1",
  "name": "Kitchen fridge",
  "type": "refrigerator",
  "manufacturer": "Acme",
  "model": "Cool-100",
  "networkAddress": "192.168.1.10",
  "sensors": ["temperature", "power"]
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

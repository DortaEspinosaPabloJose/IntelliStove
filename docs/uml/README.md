# UML Diagrams

This directory contains the PlantUML diagrams for the three major modules of
IntelliStove. The `.puml` source files and rendered `.svg` files are generated
from the Java sources and must not be edited manually.

## Central Server

Class diagram generated from the implemented server classes and `Main`.

![Central Server class diagram](server.svg)

Source: [`server.puml`](server.puml)

## Appliance Controllers

Class diagram generated from the implemented showcase simulator in
`org.ull.esit.appliances`. The simulator publishes artificial telemetry through
the central server's HTTP API, polls automatic tasks and reports task status
transitions.

![Appliance Controllers class diagram](appliances.svg)

Source: [`appliances.puml`](appliances.puml)

## Clients (User Interface)

Component diagram for the static browser dashboard served from
`src/main/resources/web` by the central server. The dashboard queries the
central server's HTTP API, displays capability-gated tracking and task controls
with queue metadata, provides a dynamic task creation popup, and exposes the
flush confirmation popup with an optional full reset.

![Clients module diagram](clients.svg)

Source: [`clients.puml`](clients.puml)

## Regeneration

Run the generator wrapper from the project root:

```bash
./scripts/generate-uml.sh
```

The wrapper performs two steps:

1. `scripts/generate_uml.py` scans `src/main/java` and the static web assets in
   `src/main/resources/web`, then writes the `.puml` files. Java modules receive a
   class diagram, the static browser client receives a component diagram, and
   modules without implementation files receive a component diagram clearly
   marked as planned.
2. `mvn -Puml plantuml:generate` renders every `.puml` file to SVG using
   PlantUML.

Regenerate and commit the diagrams whenever Java sources that affect a module
diagram change. The generator writes files deterministically to keep diffs
focused.

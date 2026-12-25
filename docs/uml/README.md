# UML Diagrams

This directory contains the PlantUML diagrams for the three major modules of
IntelliStove. The `.puml` source files and rendered `.svg` files are generated
from the Java sources and must not be edited manually.

## Central Server

Class diagram generated from the implemented server classes and `Main`.

![Central Server class diagram](server.svg)

Source: [`server.puml`](server.puml)

## Appliance Controllers

The appliance controller module is not implemented yet. The generated diagram
is a placeholder component diagram marked as planned.

![Appliance Controllers module diagram](appliances.svg)

Source: [`appliances.puml`](appliances.puml)

## Clients (User Interface)

The user interface module is not implemented yet. The generated diagram is a
placeholder component diagram marked as planned.

![Clients module diagram](clients.svg)

Source: [`clients.puml`](clients.puml)

## Regeneration

Run the generator wrapper from the project root:

```bash
./scripts/generate-uml.sh
```

The wrapper performs two steps:

1. `scripts/generate_uml.py` scans `src/main/java` and writes the `.puml` files.
   Implemented modules receive a class diagram. Modules without implementation
   classes receive a component diagram clearly marked as planned.
2. `mvn -Puml plantuml:generate` renders every `.puml` file to SVG using
   PlantUML.

Regenerate and commit the diagrams whenever Java sources that affect a module
diagram change. The generator writes files deterministically to keep diffs
focused.

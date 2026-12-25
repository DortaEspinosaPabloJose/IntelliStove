#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

python3 "${ROOT_DIR}/scripts/generate_uml.py"
mvn -f "${ROOT_DIR}/pom.xml" -Puml plantuml:generate

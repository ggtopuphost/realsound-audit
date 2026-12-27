#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

if ! command -v java >/dev/null 2>&1; then
  echo "ERROR: Java 25 is required." >&2; exit 1
fi
JAVA_VERSION="$(java -version 2>&1 | sed -n '1s/.*version "\([0-9]*\).*/\1/p')"
if [[ "$JAVA_VERSION" != "25" ]]; then
  echo "ERROR: Java 25 is required; found Java ${JAVA_VERSION:-unknown}." >&2; exit 1
fi
if ! command -v gradle >/dev/null 2>&1; then
  echo "ERROR: Gradle is not installed. Install Gradle 9.x, then rerun ./build.sh." >&2; exit 1
fi

gradle --no-daemon clean test shadowJar
echo "Built: $ROOT/build/libs/REALSOUND-Ultimate-1.0.1-dev.jar"

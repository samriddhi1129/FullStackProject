#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

JAVA_BIN="java"
if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
  JAVA_BIN="${JAVA_HOME}/bin/java"
elif [[ -x "/usr/lib/jvm/openjdk21/bin/java" ]]; then
  JAVA_BIN="/usr/lib/jvm/openjdk21/bin/java"
fi

cd "$REPO_ROOT"
exec "$JAVA_BIN" "$SCRIPT_DIR/LoadTestRunner.java" "$@"

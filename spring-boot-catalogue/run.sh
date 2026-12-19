#!/usr/bin/env bash
set -euo pipefail

# One-command build, test, and run script for the E-commerce Product Catalogue API.
# Usage:
#   ./run.sh                Build, run full JUnit 5/MockMvc suite, and launch the server
#   ./run.sh --test-only    Build and run tests/benchmarks without starting the server
#   ./run.sh --build-only   Compile and package the JAR (skip tests)
#   ./run.sh --skip-tests   Package without tests and launch the server
#   ./run.sh --help         Show this help text

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

MODE="all"
for arg in "$@"; do
  case "$arg" in
    --test-only) MODE="test-only" ;;
    --build-only) MODE="build-only" ;;
    --skip-tests) MODE="skip-tests" ;;
    -h|--help)
      sed -n '3,9p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "Unknown option: $arg (use --help for usage)" >&2
      exit 2
      ;;
  esac
done

require_cmd() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Error: '$1' is required but not installed or not on PATH." >&2
    exit 1
  fi
}

require_cmd java
require_cmd mvn

JAVA_MAJOR="$(java -version 2>&1 | awk -F'[".]' '/version/ {if ($2 == 1) print $3; else print $2; exit}')"
if [[ -z "$JAVA_MAJOR" || "$JAVA_MAJOR" -lt 21 ]]; then
  echo "Error: Java 21+ is required (detected major version: ${JAVA_MAJOR:-unknown})." >&2
  exit 1
fi

echo "==> Toolchain verified: Java ${JAVA_MAJOR}, $(mvn -v | head -n1)"

case "$MODE" in
  test-only)
    echo "==> Running clean build, MockMvc security tests, and 20,000-record benchmarks..."
    mvn -B clean verify
    echo "==> All tests passed."
    exit 0
    ;;
  build-only)
    echo "==> Packaging JAR (tests skipped)..."
    mvn -B clean package -DskipTests
    echo "==> Artifact ready: target/ecommerce-product-catalogue.jar"
    exit 0
    ;;
  skip-tests)
    echo "==> Packaging JAR (tests skipped)..."
    mvn -B clean package -DskipTests
    ;;
  all)
    echo "==> Running clean build, MockMvc security tests, and 20,000-record benchmarks..."
    mvn -B clean verify
    ;;
esac

# Generate an ephemeral CSPRNG JWT secret for local execution if caller did not supply one.
if [[ -z "${JWT_SECRET:-}" ]]; then
  if command -v openssl >/dev/null 2>&1; then
    JWT_SECRET="$(openssl rand -base64 48 | tr -d '\n')"
  else
    JWT_SECRET="$(head -c 48 /dev/urandom | base64 | tr -d '\n')"
  fi
  export JWT_SECRET
  echo "==> Generated ephemeral JWT_SECRET for this local session (set JWT_SECRET env var in production)."
fi

export SERVER_PORT="${SERVER_PORT:-8080}"
export CATALOGUE_SEED_COUNT="${CATALOGUE_SEED_COUNT:-20000}"

JAR_FILE="target/ecommerce-product-catalogue.jar"
if [[ ! -f "$JAR_FILE" ]]; then
  echo "Error: Expected artifact not found at $JAR_FILE" >&2
  exit 1
fi

echo "==> Starting E-commerce Product Catalogue on port ${SERVER_PORT} (seed count: ${CATALOGUE_SEED_COUNT})..."
exec java -Xms256m -Xmx512m -XX:+UseG1GC -jar "$JAR_FILE"

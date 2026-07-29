#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPOSITORY_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

DATASET_PATH="${1:-${REPOSITORY_ROOT}/../research-data/full-matrix-v1/full-matrix-v1-20260728-104926}"
OUTPUT_ROOT="${2:-${SCRIPT_DIR}}"
CONFIG_PATH="${SCRIPT_DIR}/config/analysis-config.json"
JAR_PATH="${SCRIPT_DIR}/target/analysis-pipeline.jar"

if [[ ! -d "${DATASET_PATH}" ]]; then
  echo "Dataset path does not exist: ${DATASET_PATH}" >&2
  exit 1
fi

mvn -q -f "${SCRIPT_DIR}/pom.xml" test
mvn -q -f "${SCRIPT_DIR}/pom.xml" -DskipTests package
java -jar "${JAR_PATH}" --dataset "${DATASET_PATH}" --output "${OUTPUT_ROOT}" --config "${CONFIG_PATH}"

#!/usr/bin/env bash

set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="$ROOT_DIR/.env"

if [[ ! -f "$ENV_FILE" ]]; then
    echo "Error: $ENV_FILE was not found." >&2
    echo "Create a .env file before running the application." >&2
    exit 1
fi

echo "==> Building application"

./gradlew build

echo "==> Starting application"

exec ./gradlew run --args="run"

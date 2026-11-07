#!/usr/bin/env bash

set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

INFRA_DIR="$ROOT_DIR/infra"
INFRA_CONFIG_DIR="$ROOT_DIR/infra-config"

INFRA_PROJECT="pr_test"
IMAGE_NAME="planetrealms-test-orchestrator"
ORCHESTRATOR_CONTAINER="pr_test_orchestrator"

INFRA_COMPOSE="$INFRA_DIR/build/docker-compose.infra.yml"
GENERATED_COMPOSE="$INFRA_DIR/build/docker-compose.generated.yml"
MONGODB_SNAPSHOT="$INFRA_CONFIG_DIR/mongodb.archive.gz"

NETWORK_NAME=""

compose() {
    docker compose \
        -p "$INFRA_PROJECT" \
        -f "$INFRA_COMPOSE" \
        -f "$GENERATED_COMPOSE" \
        "$@"
}


cleanup() {
    local exit_code=$?

    trap - EXIT
    set +e

    echo "==> Cleaning up"

    docker rm -f "$ORCHESTRATOR_CONTAINER" >/dev/null 2>&1 || true

    if [[ -f "$INFRA_COMPOSE" && -f "$GENERATED_COMPOSE" ]]; then
        if (( exit_code != 0 )); then
            echo "==> Test run failed; recent proxy logs:"
            compose logs --no-color --tail 200 proxy || true
        fi
        compose down --remove-orphans --volumes >/dev/null 2>&1 || true
    fi

    if [[ -n "$NETWORK_NAME" ]]; then
        docker network rm "$NETWORK_NAME" >/dev/null 2>&1 || true
    fi

    rm -f "$INFRA_DIR/config.json"
    rm -f "$INFRA_DIR/.env"
    rm -f "$INFRA_DIR/disabled-plugins.json"
    rm -f "$INFRA_DIR/variables/test-environment"

    exit "$exit_code"
}

trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM


echo "==> Preparing infrastructure"

cp "$INFRA_CONFIG_DIR/config.json" "$INFRA_DIR/config.json"
cp "$INFRA_CONFIG_DIR/.env" "$INFRA_DIR/.env"
cp "$INFRA_CONFIG_DIR/disabled-plugins.json" "$INFRA_DIR/disabled-plugins.json"


echo "==> Building test orchestrator"

docker build \
    -t "$IMAGE_NAME" \
    "$ROOT_DIR"


echo "==> Exporting test variables"

docker run \
    --rm \
    --volume "$INFRA_DIR:$INFRA_DIR" \
    --volume "$INFRA_CONFIG_DIR:$ROOT_DIR/infra-config" \
    "$IMAGE_NAME" \
    export-environment


echo "==> Building infrastructure"

docker run \
    --rm \
    --volume "$INFRA_DIR:$INFRA_DIR" \
    --workdir "$INFRA_DIR" \
    python:3.13-slim \
    sh -c '
        pip install \
            --disable-pip-version-check \
            --no-cache-dir \
            -r requirements.txt

        python3 build.py validate
        python3 build.py build
    '


NETWORK_NAME="$(
    awk '
        /^networks:$/ { found = 1; next }
        found && /^[[:space:]]+name:/ {
            gsub(/"/, "", $2)
            print $2
            exit
        }
    ' "$GENERATED_COMPOSE"
)"

echo "==> Creating Docker network: $NETWORK_NAME"

docker network inspect "$NETWORK_NAME" >/dev/null 2>&1 \
    || docker network create "$NETWORK_NAME" >/dev/null


echo "==> Resetting previous infrastructure"

compose down --remove-orphans --volumes >/dev/null 2>&1 || true


echo "==> Starting MongoDB"

compose up -d --wait mongodb


echo "==> Restoring MongoDB snapshot"

compose exec -T mongodb sh -c '
    mongorestore \
        --username "$MONGO_INITDB_ROOT_USERNAME" \
        --password "$MONGO_INITDB_ROOT_PASSWORD" \
        --authenticationDatabase admin \
        --archive \
        --gzip \
        --drop
' < "$MONGODB_SNAPSHOT"


echo "==> Starting infrastructure"

compose up -d --wait

echo "==> Starting tests"

REPORT_DIR="$ROOT_DIR/build/reports/tests"
REPORT_PATH="$REPORT_DIR/test-report.html"

mkdir -p "$REPORT_DIR"

docker run \
    --rm \
    --name "$ORCHESTRATOR_CONTAINER" \
    --network "$NETWORK_NAME" \
    --env-file "$INFRA_CONFIG_DIR/.env" \
    --env PROXY_HOST=proxy \
    --env PROXY_PORT=25565 \
    --env RABBITMQ_HOST=rabbitmq \
    --env RABBITMQ_PORT=5672 \
    --env REPORT_DIR=/app/reports \
    --volume "$INFRA_DIR:$INFRA_DIR" \
    --volume "$INFRA_CONFIG_DIR:$ROOT_DIR/infra-config" \
    --volume "$REPORT_DIR:/app/reports" \
    "$IMAGE_NAME" \
    run

echo
echo "==> Tests completed successfully"
echo "Test report is available at: file://$REPORT_PATH"
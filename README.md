## Test Environment Setup

The test orchestrator starts a complete PlanetRealms test environment, restores the required MongoDB state, waits for the infrastructure to become ready, and then runs the automated tests.

### 1. Initialize submodules

```bash
git submodule update --init --recursive
```

### 2. Add local dependency JARs

Place the following PlanetRealms dependencies in:

```text
libs/
```

Required dependencies:

```text
PRBots
PREvents (new RabbitMessageBus / RPCRequest API)
PRProtocol-all
PRTestEvents-proxy (new shared request contracts)
```

Build and publish PREvents, PRProtocol, and PRTestEvents first, then copy their
latest JARs to `libs/`. Remove old versions: all `*.jar` files in `libs/`
are automatically added to the classpath, and duplicate old/new classes will
cause unpredictable results. The orchestrator uses the shared requests directly
and does not need PRTestEvents-backend for its current probes.

The orchestrator's dedicated test RabbitMQ exchange is separate from the
production PRCommunication exchange.

### 3. Configure the test infrastructure

The test infrastructure configuration is stored in:

```text
infra-config/
├── config.json
├── .env
├── disabled-plugins.json
└── mongodb.archive.gz
```

`config.json` and `.env` come from the infrastructure project. Place the test versions in `infra-config/`; `run-tests.sh` automatically copies them into the `infra/` submodule before building the infrastructure.

`disabled-plugins.json` lists plugin JARs omitted only in the test build. The default test manifest removes Sonar and Maintenance from Velocity, rather than changing their runtime configuration. The infrastructure builder validates patterns and leaves source JARs untouched.

Make sure `app-config.json` contains the absolute path to the infrastructure directory:

```json
"paths": {
  "infraDirectory": "/absolute/path/to/PRTestOrchestrator/infra"
}
```

### 4. Create the MongoDB snapshot

The MongoDB snapshot provides the default planet worlds required for the infrastructure to function correctly during tests.

To create or update the snapshot from a running PlanetRealms MongoDB instance:

```bash
docker exec pr_mongodb sh -c '
    mongodump \
        --username "$MONGO_INITDB_ROOT_USERNAME" \
        --password "$MONGO_INITDB_ROOT_PASSWORD" \
        --authenticationDatabase admin \
        --archive \
        --db planetrealms \
        --gzip
' > ../PRTestOrchestrator/infra-config/mongodb.archive.gz
```

### 5. Run the tests

```bash
./run-tests.sh
```

The script automatically:

1. Builds the test orchestrator.
2. Exports the test infrastructure variables and stages the plugin exclusion manifest.
3. Builds and starts a fresh infrastructure environment.
4. Restores the MongoDB snapshot.
5. Waits for the infrastructure to become healthy.
6. Runs the automated tests.
7. Removes the test containers and volumes after completion.

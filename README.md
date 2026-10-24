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
PREvents
PRProtocol
PRTestEvents-backend
PRTestEvents-proxy
```

The exact JAR filenames do not matter. All `*.jar` files in `libs/` are automatically added to the orchestrator classpath.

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

### 6. Expanded integration suite (46 cases)

The orchestrator now runs the six original connection/registration/queue cases (including
reconnection) and **40 additional isolated scenarios** covering:

- Proxy registry discovery, server-type filtering, availability, unique IDs and population consistency.
- Unknown/offline players, routing to NETHER and LOBBY, and `/nether` / `/spawn` transfers.
- Social-server load distribution, queue position/target, queue compaction, queue admission,
  and disconnect cleanup.
- Backend player snapshots and test fixtures, money, health and hunger.
- `/togglepay`, rejected payments, valid payment debit/credit, cross-backend payments,
  `/bal`, and `/ranks` GUI opening.
- Player-data isolation and economy/preferences surviving backend switches.

**Prerequisites:** Build and publish `PRTestEvents` first, then build the updated
`PRProxy` and `PRSkyblock` jars and stage those jars in the PRInfra test
server files. Include `PRTestEvents-proxy` in PRProxy and `PRTestEvents-backend`
in PRSkyblock at build time. Build `PRBots` and place updated local dependency jars
in `PRTestOrchestrator/libs/`. Use the PRInfra test configuration change that
renders `test.enabled` and `test.exchange` for PRSkyblock. Without these
steps the new RPC probes will time out.

The Skyblock test-only RabbitMQ consumer is **disabled in production**. Its
`SetPlayerTestStateEvent` is deliberately powerful and must never be activated on
a live server. Test players use distinct usernames, and the MongoDB test snapshot
is restored on every run.

Tests use an independent bot group per case, and all RPC probes have finite
timeouts. The orchestrator now returns non-zero if any case fails, so
`run-tests.sh` can be used by CI. A failure report is still written.

**Known issue exposed by the new tests:** The current `/pay` command appears to
credit recipients without debiting senders. The strict
`Skyblock_PAYMENT_DEBITS_AND_CREDITS` and `Skyblock_CROSS_BACKEND_PAYMENT`
cases intentionally assert the correct accounting invariant and can fail until
the gameplay command is fixed. The new test PR does not silently change that logic.

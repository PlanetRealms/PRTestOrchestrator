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

### Bot connection pacing

Bots are connected sequentially to avoid Mojang connection rate limits. Tests that
require registration now authenticate each bot immediately after it joins, before
the next bot is connected; the multi-bot assertions still run after all bots are ready.

Set `BOT_CONNECT_DELAY_MS` in `infra-config/.env` to adjust the pause **between**
bot connections (default: `10000` ms). This is passed to the orchestrator by
`run-tests.sh`. For example, use `BOT_CONNECT_DELAY_MS=20000` if Mojang is still
rate-limiting connections. No pause is added after the last bot.

When a bot connection fails with a recognizable rate-limit error (for example,
HTTP 429 or `Too Many Requests`), the orchestrator pauses and retries **that
bot** before connecting the next one. `BOT_CONNECT_MAX_ATTEMPTS` defaults to
`3` total connection attempts, and `BOT_RATE_LIMIT_RETRY_DELAY_MS` defaults to
`60000` (60 seconds) between retries. Both can be set in
`infra-config/.env`. Setting `BOT_CONNECT_MAX_ATTEMPTS=1` disables retries.

Unrelated connection errors and registration failures are not retried. After
exhausting its attempts, the affected test fails with the final connection
error and cleans up its already-connected bots.

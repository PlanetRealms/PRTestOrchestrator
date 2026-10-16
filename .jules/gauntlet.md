## 2026-03-02 - Queue state transitions and condition-based waiting

**Learning:** Queue slot transitions (moving a queued player to a newly freed lobby slot) occur asynchronously after a lobby player disconnects. Using fixed sleeps like `Thread.sleep(5000)` causes unnecessary test delay and flakiness if server load delays proxy routing. `ProxyProbeClient.awaitPlayerServer` or condition polling against queued player usernames provides predictable, fast wait behavior with finite timeouts.

**Action:** Future tests waiting for proxy/queue server transitions must use `ProxyProbeClient.awaitPlayerServer` with a finite timeout (e.g., 10 seconds) rather than arbitrary `Thread.sleep`.

## 2026-10-04 - Multi-instance network lobby capacity accounting

**Learning:** Queue tests that verify soft capacity must calculate total network lobby capacity across all running lobby instances (`softCap * LOBBY_INSTANCES`) rather than assuming a single lobby instance.

**Action:** When testing network-wide soft capacity or queue triggering, derive total capacity from the balancing soft cap multiplied by the number of configured lobby server instances.

## 2026-10-05 - Environment docker overlayfs limitation

**Learning:** The Docker daemon environment in this sandbox has containerd overlayfs snapshotter issues (`invalid argument` on docker build/run mounts). Gradle builds (`./gradlew test build`) using OpenJDK 25 compile and verify all orchestrator classes locally.

**Action:** When Docker runtime is unavailable due to sandbox storage overlayfs limitations, verify full compilation and test unit targets with `./gradlew test build`.

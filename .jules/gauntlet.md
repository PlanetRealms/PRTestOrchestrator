## 2026-03-02 - Queue state transitions and condition-based waiting

**Learning:** Queue slot transitions (moving a queued player to a newly freed lobby slot) occur asynchronously after a lobby player disconnects. Using fixed sleeps like `Thread.sleep(5000)` causes unnecessary test delay and flakiness if server load delays proxy routing. `ProxyProbeClient.awaitPlayerServer` or condition polling against queued player usernames provides predictable, fast wait behavior with finite timeouts.

**Action:** Future tests waiting for proxy/queue server transitions must use `ProxyProbeClient.awaitPlayerServer` with a finite timeout (e.g., 10 seconds) rather than arbitrary `Thread.sleep`.

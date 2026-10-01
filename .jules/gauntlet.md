## 2026-09-28 - Multi-Lobby Capacity Calculation & Queue Transition Polling

**Learning:** Total lobby capacity in PlanetRealms scales with the number of active lobby server instances (`softCap * lobbyServerCount`), rather than `softCap` alone. Additionally, waiting for a queued bot to transition to a lobby server after a spot opens up is best done using `ProxyProbeClient.awaitPlayerServer` with a predicate checking for `ProtocolServerType.LOBBY` instead of hardcoded `Thread.sleep` calls.

**Action:** Future network tests checking queue holding and release behavior must discover active lobby server IDs from connected bots / proxy state to determine aggregate lobby capacity, and use `awaitPlayerServer` polling with a finite timeout to avoid flaky timing in server transitions.

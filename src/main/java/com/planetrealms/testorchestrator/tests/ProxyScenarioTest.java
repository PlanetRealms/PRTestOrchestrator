package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.PlayerQueueSnapshot;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testevents.proxy.ServerSnapshot;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public final class ProxyScenarioTest implements TestExecution {

    public enum Scenario {
        REGISTERED_SERVERS,
        SERVER_TYPE_FILTER,
        AVAILABLE_BACKENDS,
        SERVER_ID_UNIQUENESS,
        UNKNOWN_PLAYER_LOOKUP,
        UNKNOWN_PLAYER_QUEUE,
        UNKNOWN_PLAYER_TRANSFER,
        PLAYER_MEMBERSHIP,
        PLAYER_NOT_QUEUED,
        SERVER_POPULATION,
        LOBBY_BALANCING,
        ROUTE_TO_NETHER,
        ROUTE_BACK_TO_LOBBY,
        ROUTE_WITHIN_LOBBY,
        NETHER_AND_SPAWN_COMMANDS,
        SPAWN_FROM_NETHER,
        QUEUE_POSITIONS,
        QUEUE_POSITION_COMPACTION,
        QUEUE_RELEASE_CLEARS_POSITION,
        DISCONNECT_CLEANUP
    }

    private final @NotNull Scenario scenario;

    @Override
    public @NotNull String getId() {
        return "Proxy_" + scenario.name();
    }

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext context) {
        final int capacity = context.appConfig().balancing().social().softCap()
                * context.infraConfig().getInstanceCount(ProtocolServerType.LOBBY);
        final int count = switch (scenario) {
            case REGISTERED_SERVERS, SERVER_TYPE_FILTER, AVAILABLE_BACKENDS, SERVER_ID_UNIQUENESS,
                    UNKNOWN_PLAYER_LOOKUP, UNKNOWN_PLAYER_QUEUE, UNKNOWN_PLAYER_TRANSFER -> 0;
            case QUEUE_POSITIONS, QUEUE_POSITION_COMPACTION -> capacity + 2;
            case QUEUE_RELEASE_CLEARS_POSITION -> capacity + 1;
            case LOBBY_BALANCING -> capacity;
            default -> 1;
        };
        return new TestRequirements(count);
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext context,
            @NotNull List<@NotNull MinecraftBot> bots) throws Exception {
        final var proxy = context.proxyProbeClient();
        final MinecraftBot first = bots.isEmpty() ? null : bots.getFirst();
        final String missing = "PR_TEST_MISSING_987";
        switch (scenario) {
            case REGISTERED_SERVERS -> {
                final List<ServerSnapshot> servers = proxy.getServerSnapshots(null).join();
                for (ProtocolServerType type : List.of(ProtocolServerType.LOBBY, ProtocolServerType.NETHER,
                        ProtocolServerType.PLANETS)) {
                    final long actual = servers.stream().filter(server -> server.serverType() == type).count();
                    final long expected = context.infraConfig().getInstanceCount(type);
                    if (actual != expected)
                        return fail(type + " has " + actual + " registered servers, expected " + expected);
                }
                return pass("All lobby, nether and planet backend instances are registered");
            }
            case SERVER_TYPE_FILTER -> {
                final Set<String> all = proxy.getRegisteredServerIds(null).join();
                final Set<String> union = new HashSet<>();
                for (ProtocolServerType type : List.of(ProtocolServerType.LOBBY, ProtocolServerType.NETHER,
                        ProtocolServerType.PLANETS)) {
                    final Set<String> filtered = proxy.getRegisteredServerIds(List.of(type)).join();
                    final Set<String> snapshots = proxy.getServerSnapshots(type).join().stream()
                            .map(ServerSnapshot::serverId).collect(Collectors.toSet());
                    if (!filtered.equals(snapshots))
                        return fail("Server filter for " + type + " returned " + filtered + ", expected " + snapshots);
                    union.addAll(filtered);
                }
                return union.equals(all) ? pass("Typed registry filters match all game servers")
                        : fail("Unfiltered registry differs from typed union: " + all + " / " + union);
            }
            case AVAILABLE_BACKENDS -> {
                final List<ServerSnapshot> snapshots = proxy.getServerSnapshots(null).join();
                return !snapshots.isEmpty() && snapshots.stream().allMatch(s -> s.status().equals("AVAILABLE"))
                        ? pass("All " + snapshots.size() + " registered backends report AVAILABLE")
                        : fail("Unexpected backend availability: " + snapshots);
            }
            case SERVER_ID_UNIQUENESS -> {
                final List<ServerSnapshot> snapshots = proxy.getServerSnapshots(null).join();
                final Set<String> ids = snapshots.stream().map(ServerSnapshot::serverId).collect(Collectors.toSet());
                return !snapshots.isEmpty() && ids.size() == snapshots.size()
                        ? pass("Every registered backend has a unique server ID")
                        : fail("Empty or duplicate backend IDs");
            }
            case UNKNOWN_PLAYER_LOOKUP -> {
                return proxy.findPlayerServer(missing).join() == null
                        ? pass("Unknown player is not mapped to a backend")
                        : fail("Unknown player unexpectedly has a backend");
            }
            case UNKNOWN_PLAYER_QUEUE -> {
                final PlayerQueueSnapshot queue = proxy.getPlayerQueueState(missing).join();
                return queue != null && queue.position() == -1 && queue.targetServerType() == null
                        ? pass("Unknown player has no queue entry")
                        : fail("Unknown player queue state: " + queue);
            }
            case UNKNOWN_PLAYER_TRANSFER -> {
                return proxy.sendPlayerToServer(missing, ProtocolServerType.LOBBY).join() == null
                        ? pass("Routing an offline player is safely rejected")
                        : fail("Routing an offline player unexpectedly succeeded");
            }
            case DISCONNECT_CLEANUP -> {
                first.disconnect("Test disconnect cleanup").join();
                final long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
                while (System.nanoTime() < deadline) {
                    if (proxy.findPlayerServer(first.getUsername()).join() == null
                            && proxy.getPlayerQueueState(first.getUsername()).join().position() == -1
                            && !first.isLoggedIn())
                        return pass("Disconnected player is removed from proxy and queues");
                    Thread.sleep(250);
                }
                return fail("Disconnected player remains tracked");
            }
            default -> {}
        }

        if (scenario == Scenario.QUEUE_POSITIONS || scenario == Scenario.QUEUE_POSITION_COMPACTION
                || scenario == Scenario.QUEUE_RELEASE_CLEARS_POSITION) {
            final TestResult prepared = new QueueHoldsPlayersTest().run(context, bots);
            if (!prepared.success()) return prepared;

            final List<MinecraftBot> queued = new ArrayList<>();
            final List<MinecraftBot> lobby = new ArrayList<>();
            for (MinecraftBot bot : bots) {
                final ProxyServer server = proxy.findPlayerServer(bot.getUsername()).join();
                if (server.serverType() == ProtocolServerType.QUEUE) queued.add(bot);
                else lobby.add(bot);
            }
            if (scenario == Scenario.QUEUE_POSITIONS) {
                final Set<Integer> positions = new HashSet<>();
                for (MinecraftBot bot : queued) {
                    final PlayerQueueSnapshot state = proxy.getPlayerQueueState(bot.getUsername()).join();
                    if (state == null || state.targetServerType() != ProtocolServerType.LOBBY
                            || state.position() <= 0 || !positions.add(state.position()))
                        return fail("Incorrect queue position/target for " + bot.getUsername() + ": " + state);
                }
                for (MinecraftBot bot : lobby)
                    if (proxy.getPlayerQueueState(bot.getUsername()).join().position() != -1)
                        return fail("Lobby player " + bot.getUsername() + " is still queued");
                return pass("Queued players have distinct positive positions and LOBBY targets");
            }
            if (scenario == Scenario.QUEUE_POSITION_COMPACTION) {
                queued.sort(Comparator.comparingInt(bot ->
                        proxy.getPlayerQueueState(bot.getUsername()).join().position()));
                if (queued.size() < 2) return fail("Expected two queued players");
                queued.getFirst().disconnect().join();
                final MinecraftBot remaining = queued.get(1);
                final long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
                while (System.nanoTime() < deadline) {
                    if (proxy.getPlayerQueueState(remaining.getUsername()).join().position() == 1)
                        return pass("Queue position compacted from 2 to 1 after disconnect");
                    Thread.sleep(250);
                }
                return fail("Remaining queued player did not move to position 1");
            }
            if (queued.isEmpty() || lobby.isEmpty()) return fail("Queue and lobby bots required");
            final MinecraftBot waiting = queued.getFirst();
            lobby.getFirst().disconnect().join();
            if (!proxy.awaitPlayerServer(waiting.getUsername(),
                    s -> s.serverType() == ProtocolServerType.LOBBY, Duration.ofSeconds(15)).join())
                return fail("Queued player did not enter lobby after capacity became available");
            final long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (System.nanoTime() < deadline) {
                if (proxy.getPlayerQueueState(waiting.getUsername()).join().position() == -1)
                    return pass("Queue entry cleared after admission");
                Thread.sleep(250);
            }
            return fail("Admitted player still has a queue position");
        }

        final TestResult registration = new RegisterTest().run(context, bots);
        if (!registration.success()) return registration;

        switch (scenario) {
            case PLAYER_MEMBERSHIP -> {
                final ProxyServer server = proxy.findPlayerServer(first.getUsername()).join();
                final var snapshots = proxy.getServerSnapshots(server.serverType()).join();
                return server.players().contains(first.getUsername()) && snapshots.stream()
                        .anyMatch(s -> s.serverId().equals(server.serverId())
                                && s.players().contains(first.getUsername()))
                        ? pass("Player is present in proxy membership and backend snapshot")
                        : fail("Inconsistent server membership for " + first.getUsername());
            }
            case PLAYER_NOT_QUEUED -> {
                final PlayerQueueSnapshot state = proxy.getPlayerQueueState(first.getUsername()).join();
                return state.position() == -1 && state.targetServerType() == null
                        ? pass("Registered lobby player has no queue entry")
                        : fail("Registered lobby player still queued: " + state);
            }
            case SERVER_POPULATION -> {
                final ProxyServer server = proxy.findPlayerServer(first.getUsername()).join();
                final var snapshots = proxy.getServerSnapshots(server.serverType()).join();
                final ServerSnapshot snapshot = snapshots.stream().filter(s -> s.serverId().equals(server.serverId()))
                        .findFirst().orElse(null);
                return snapshot != null && snapshot.players().equals(server.players())
                        ? pass("Player memberships agree between proxy probes")
                        : fail("Server populations disagree between probes");
            }
            case LOBBY_BALANCING -> {
                final int cap = context.appConfig().balancing().social().softCap();
                final List<ServerSnapshot> snapshots = proxy.getServerSnapshots(ProtocolServerType.LOBBY).join();
                final int total = snapshots.stream().mapToInt(s -> s.players().size()).sum();
                return total == bots.size() && snapshots.stream().allMatch(s -> s.players().size() <= cap)
                        ? pass("All " + total + " bots balanced within per-instance soft cap " + cap)
                        : fail("Lobby distribution exceeds cap or loses players: " + snapshots);
            }
            case ROUTE_TO_NETHER, ROUTE_BACK_TO_LOBBY, ROUTE_WITHIN_LOBBY,
                    NETHER_AND_SPAWN_COMMANDS, SPAWN_FROM_NETHER -> {
                if (scenario == Scenario.NETHER_AND_SPAWN_COMMANDS) {
                    first.sendCommand("nether");
                    if (!waitFor(context, first, ProtocolServerType.NETHER, 20))
                        return fail("/nether did not transfer bot to NETHER");
                    first.sendCommand("spawn");
                    return waitFor(context, first, ProtocolServerType.LOBBY, 20)
                            ? pass("/nether and /spawn both completed their server transfers")
                            : fail("/spawn did not transfer bot back to LOBBY");
                }
                final ProtocolServerType requested = scenario == Scenario.ROUTE_WITHIN_LOBBY
                        ? ProtocolServerType.LOBBY : ProtocolServerType.NETHER;
                if (proxy.sendPlayerToServer(first.getUsername(), requested).join() == null
                        || !waitFor(context, first, requested, 15))
                    return fail("Proxy failed to route bot to " + requested);
                if (scenario == Scenario.SPAWN_FROM_NETHER) {
                    first.sendCommand("spawn");
                    return waitFor(context, first, ProtocolServerType.LOBBY, 20)
                            ? pass("/spawn returned bot from NETHER to LOBBY")
                            : fail("/spawn did not return bot from NETHER");
                }
                if (scenario == Scenario.ROUTE_BACK_TO_LOBBY) {
                    if (proxy.sendPlayerToServer(first.getUsername(), ProtocolServerType.LOBBY).join() == null
                            || !waitFor(context, first, ProtocolServerType.LOBBY, 15))
                        return fail("Proxy could not return bot to LOBBY");
                }
                return pass("Proxy routing completed for " + scenario);
            }
            default -> {
                return fail("Missing implementation for " + scenario);
            }
        }
    }

    private static boolean waitFor(TestContext context, MinecraftBot bot, ProtocolServerType type, int seconds) {
        return context.proxyProbeClient().awaitPlayerServer(bot.getUsername(),
                server -> server.serverType() == type, Duration.ofSeconds(seconds)).join();
    }

    private static TestResult pass(String message) { return TestResult.success(message); }
    private static TestResult fail(String message) { return TestResult.failure(message); }
}

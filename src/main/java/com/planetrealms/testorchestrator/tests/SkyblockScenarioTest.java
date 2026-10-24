package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.backend.PlayerSnapshot;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

@RequiredArgsConstructor
public final class SkyblockScenarioTest implements TestExecution {

    public enum Scenario {
        OFFLINE_PLAYER_SNAPSHOT,
        ONLINE_PLAYER_SNAPSHOT,
        TEST_MONEY_INITIALIZATION,
        TEST_VITALS_INITIALIZATION,
        PLAYER_DATA_ISOLATION,
        TOGGLE_PAYMENTS,
        TOGGLE_PAYMENTS_TWICE,
        ENABLE_PAYMENTS,
        REJECT_DISABLED_PAYMENT,
        REJECT_INSUFFICIENT_PAYMENT,
        REJECT_ZERO_PAYMENT,
        REJECT_NEGATIVE_PAYMENT,
        REJECT_UNKNOWN_RECIPIENT,
        PAYMENT_DEBITS_AND_CREDITS,
        CROSS_BACKEND_PAYMENT,
        BALANCE_COMMAND_NO_MUTATION,
        RANKS_GUI_OPEN,
        NETHER_BACKEND_PLAYER_STATE,
        MONEY_SURVIVES_BACKEND_TRANSFER,
        PAYMENTS_SURVIVE_BACKEND_TRANSFER
    }

    private final @NotNull Scenario scenario;

    @Override
    public @NotNull String getId() {
        return "Skyblock_" + scenario.name();
    }

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext context) {
        return new TestRequirements(switch (scenario) {
            case OFFLINE_PLAYER_SNAPSHOT -> 0;
            case PLAYER_DATA_ISOLATION, REJECT_DISABLED_PAYMENT, REJECT_INSUFFICIENT_PAYMENT,
                    REJECT_ZERO_PAYMENT, REJECT_NEGATIVE_PAYMENT, REJECT_UNKNOWN_RECIPIENT,
                    PAYMENT_DEBITS_AND_CREDITS, CROSS_BACKEND_PAYMENT -> 2;
            default -> 1;
        });
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext context,
            @NotNull List<@NotNull MinecraftBot> bots) throws Exception {
        if (scenario == Scenario.OFFLINE_PLAYER_SNAPSHOT) {
            final var servers = context.proxyProbeClient().getServerSnapshots(ProtocolServerType.LOBBY).join();
            if (servers.isEmpty()) return fail("No lobby backend for offline lookup");
            final PlayerSnapshot result = context.backendProbeClient().getPlayerSnapshot(
                    "PR_BOT_NOT_ONLINE", servers.getFirst().serverId()).join();
            return result == null ? pass("Offline players do not have a live backend snapshot")
                    : fail("Offline player unexpectedly had a live state");
        }

        final TestResult registration = new RegisterTest().run(context, bots);
        if (!registration.success()) return registration;

        final MinecraftBot sender = bots.getFirst();
        final PlayerSnapshot initial = waitFor(context, sender, Objects::nonNull, 15);
        if (initial == null) return fail("No backend player snapshot after registration");

        switch (scenario) {
            case ONLINE_PLAYER_SNAPSHOT -> {
                final ProxyServer proxyServer = context.proxyProbeClient().findPlayerServer(sender.getUsername()).join();
                return initial.playerName().equals(sender.getUsername())
                        && initial.playerId().equals(sender.getPlayerId())
                        && initial.serverId().equals(proxyServer.serverId())
                        && initial.health() > 0 && initial.maxHealth() >= initial.health()
                        && !initial.worldName().isBlank()
                        ? pass("Live player data matches the bot UUID, name, server and health")
                        : fail("Player snapshot does not match the connected bot: " + initial);
            }
            case TEST_MONEY_INITIALIZATION -> {
                final PlayerSnapshot seeded = seed(context, sender, 123456L, true, null, null);
                return seeded != null && seeded.money() == 123456
                        ? pass("Backend test fixtures initialize balances predictably")
                        : fail("Could not initialize backend money");
            }
            case TEST_VITALS_INITIALIZATION -> {
                final PlayerSnapshot seeded = seed(context, sender, null, null, 7, 8.0);
                return seeded != null && seeded.foodLevel() == 7 && seeded.health() == 8.0
                        ? pass("Backend test fixtures initialize health and hunger")
                        : fail("Could not initialize player vitals: " + seeded);
            }
            case TOGGLE_PAYMENTS, TOGGLE_PAYMENTS_TWICE, ENABLE_PAYMENTS -> {
                final boolean starting = scenario != Scenario.ENABLE_PAYMENTS;
                seed(context, sender, null, starting, null, null);
                sender.sendCommand("togglepay");
                PlayerSnapshot toggled = waitFor(context, sender, state -> state.paymentsEnabled() != starting, 8);
                if (toggled == null) return fail("First /togglepay did not change paymentsEnabled");
                if (scenario == Scenario.TOGGLE_PAYMENTS_TWICE) {
                    sender.sendCommand("togglepay");
                    toggled = waitFor(context, sender, state -> state.paymentsEnabled() == starting, 8);
                    if (toggled == null) return fail("Second /togglepay did not restore previous state");
                }
                return pass("/togglepay updated persisted player state as expected");
            }
            case BALANCE_COMMAND_NO_MUTATION -> {
                seed(context, sender, 97123L, true, null, null);
                sender.sendCommand("bal");
                Thread.sleep(500);
                final PlayerSnapshot state = snapshot(context, sender);
                return state != null && state.money() == 97123
                        ? pass("/bal did not change player economy state")
                        : fail("/bal unexpectedly changed player balance");
            }
            case RANKS_GUI_OPEN -> {
                sender.sendCommand("ranks");
                final PlayerSnapshot opened = waitFor(context, sender,
                        state -> "CHEST".equals(state.inventoryType()), 10);
                return opened != null ? pass("/ranks opened a chest GUI: " + opened.inventoryTitle())
                        : fail("/ranks did not open an inventory GUI");
            }
            case NETHER_BACKEND_PLAYER_STATE -> {
                return route(context, sender, ProtocolServerType.NETHER)
                        ? pass("Backend player state is readable after switching to NETHER")
                        : fail("Backend player state unavailable on NETHER");
            }
            case MONEY_SURVIVES_BACKEND_TRANSFER, PAYMENTS_SURVIVE_BACKEND_TRANSFER -> {
                seed(context, sender, 47291L, false, null, null);
                if (!route(context, sender, ProtocolServerType.NETHER)
                        || !route(context, sender, ProtocolServerType.LOBBY))
                    return fail("Could not round-trip between backends");
                final PlayerSnapshot moved = snapshot(context, sender);
                if (moved == null) return fail("Lost player snapshot during backend move");
                if (scenario == Scenario.MONEY_SURVIVES_BACKEND_TRANSFER)
                    return moved.money() == 47291 ? pass("Money survived NETHER-to-LOBBY transfer")
                            : fail("Money was lost during backend transfer: " + moved.money());
                return !moved.paymentsEnabled() ? pass("Payment preferences survived backend transfer")
                        : fail("Payment preferences were reset during backend transfer");
            }
            default -> {}
        }

        if (bots.size() < 2) return fail("Two bots required for economy scenario");
        final MinecraftBot recipient = bots.get(1);
        if (waitFor(context, recipient, Objects::nonNull, 15) == null)
            return fail("Second bot has no backend snapshot");

        if (scenario == Scenario.PLAYER_DATA_ISOLATION) {
            seed(context, sender, 500L, false, null, null);
            seed(context, recipient, 800L, true, null, null);
            final PlayerSnapshot a = snapshot(context, sender);
            final PlayerSnapshot b = snapshot(context, recipient);
            return a != null && b != null && a.money() == 500 && b.money() == 800
                    && !a.paymentsEnabled() && b.paymentsEnabled()
                    ? pass("Player state is isolated between two bot accounts")
                    : fail("Player state leaked between accounts");
        }

        seed(context, sender, 1000L, true, null, null);
        seed(context, recipient, 0L, scenario != Scenario.REJECT_DISABLED_PAYMENT, null, null);
        Thread.sleep(500);

        switch (scenario) {
            case REJECT_DISABLED_PAYMENT -> sender.sendCommand("pay " + recipient.getUsername() + " 250");
            case REJECT_INSUFFICIENT_PAYMENT -> sender.sendCommand("pay " + recipient.getUsername() + " 2000");
            case REJECT_ZERO_PAYMENT -> sender.sendCommand("pay " + recipient.getUsername() + " 0");
            case REJECT_NEGATIVE_PAYMENT -> sender.sendCommand("pay " + recipient.getUsername() + " -20");
            case REJECT_UNKNOWN_RECIPIENT -> sender.sendCommand("pay PR_NOT_REGISTERED 50");
            case PAYMENT_DEBITS_AND_CREDITS -> sender.sendCommand("pay " + recipient.getUsername() + " 250");
            case CROSS_BACKEND_PAYMENT -> {
                if (!route(context, recipient, ProtocolServerType.NETHER))
                    return fail("Cannot place recipient on a different backend");
                Thread.sleep(500);
                sender.sendCommand("pay " + recipient.getUsername() + " 250");
            }
            default -> { return fail("Missing payment scenario " + scenario); }
        }

        if (scenario == Scenario.PAYMENT_DEBITS_AND_CREDITS
                || scenario == Scenario.CROSS_BACKEND_PAYMENT) {
            final PlayerSnapshot receiver = waitFor(context, recipient, state -> state.money() == 250, 12);
            final PlayerSnapshot payer = waitFor(context, sender, state -> state.money() == 750, 8);
            return receiver != null && payer != null
                    ? pass("Payment credited recipient and debited sender by exactly 250")
                    : fail("Payment was not balanced. Sender="
                            + summary(snapshot(context, sender)) + ", recipient=" + summary(snapshot(context, recipient)));
        }

        Thread.sleep(800);
        final PlayerSnapshot afterSender = snapshot(context, sender);
        final PlayerSnapshot afterRecipient = snapshot(context, recipient);
        return afterSender != null && afterRecipient != null
                && afterSender.money() == 1000 && afterRecipient.money() == 0
                ? pass("Invalid or disabled payment left both balances unchanged")
                : fail("Rejected payment mutated funds. Sender=" + summary(afterSender)
                        + ", recipient=" + summary(afterRecipient));
    }

    private static String summary(PlayerSnapshot snapshot) {
        return snapshot == null ? "null" : Long.toString(snapshot.money());
    }

    private static PlayerSnapshot snapshot(TestContext context, MinecraftBot bot) {
        final ProxyServer server = context.proxyProbeClient().findPlayerServer(bot.getUsername()).join();
        if (server == null || server.serverType() == ProtocolServerType.AUTH
                || server.serverType() == ProtocolServerType.QUEUE) return null;
        return context.backendProbeClient().getPlayerSnapshot(bot.getUsername(), server.serverId()).join();
    }

    private static PlayerSnapshot seed(TestContext context, MinecraftBot bot,
            Long money, Boolean payments, Integer food, Double health) {
        final ProxyServer server = context.proxyProbeClient().findPlayerServer(bot.getUsername()).join();
        if (server == null) throw new IllegalStateException("Bot has no backend");
        return context.backendProbeClient().setPlayerTestState(
                bot.getUsername(), server.serverId(), money, payments, food, health).join();
    }

    private static PlayerSnapshot waitFor(TestContext context, MinecraftBot bot,
            Predicate<PlayerSnapshot> predicate, int seconds) throws InterruptedException {
        final long deadline = System.nanoTime() + Duration.ofSeconds(seconds).toNanos();
        do {
            try {
                final PlayerSnapshot state = snapshot(context, bot);
                if (state != null && predicate.test(state)) return state;
            } catch (Exception ignored) {
                // The proxy may already have switched while the target backend is still loading.
            }
            Thread.sleep(250);
        } while (System.nanoTime() < deadline);
        return null;
    }

    private static boolean route(TestContext context, MinecraftBot bot, ProtocolServerType type)
            throws InterruptedException {
        if (context.proxyProbeClient().sendPlayerToServer(bot.getUsername(), type).join() == null)
            return false;
        if (!context.proxyProbeClient().awaitPlayerServer(bot.getUsername(),
                server -> server.serverType() == type, Duration.ofSeconds(15)).join()) return false;
        return waitFor(context, bot, state -> true, 15) != null;
    }

    private static TestResult pass(String message) { return TestResult.success(message); }
    private static TestResult fail(String message) { return TestResult.failure(message); }
}

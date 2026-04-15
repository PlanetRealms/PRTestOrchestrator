package gg.mylittleplanet.testorchestrator.bot;

import org.jetbrains.annotations.NotNull;

import java.util.List;

public interface BotManager {
    @NotNull List<@NotNull BotHandle> allocateBots(int count);

    void connectBot(@NotNull BotHandle botHandle, @NotNull String host, int port);

    void disconnectBot(@NotNull BotHandle botHandle);

    void releaseBots(@NotNull List<@NotNull BotHandle> botHandles);
}
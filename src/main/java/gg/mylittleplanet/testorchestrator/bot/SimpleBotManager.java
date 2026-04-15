package gg.mylittleplanet.testorchestrator.bot;

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

// FIXME hook into Bot library
@RequiredArgsConstructor
public class SimpleBotManager implements BotManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(SimpleBotManager.class);
    
    @Override
    public @NotNull List<@NotNull BotHandle> allocateBots(final int count) {
        final List<BotHandle> bots = new ArrayList<>();

        for (int index = 1; index <= count; index++) {
            final String username = "BOT_" + index;
            final BotHandle botHandle = BotHandle.builder()
                    .botId(index)
                    .username(username)
                    .state(BotSessionState.CREATED)
                    .build();

            bots.add(botHandle);
        }

        return bots;
    }

    @Override
    public void connectBot(@NotNull final BotHandle botHandle, @NotNull final String host, final int port) {
        LOGGER.info("Connecting bot '{}' to {}:{}", botHandle.getUsername(), host, port);
        botHandle.setState(BotSessionState.CONNECTED);
    }

    @Override
    public void disconnectBot(@NotNull final BotHandle botHandle) {
        LOGGER.info("Disconnecting bot '{}'", botHandle.getUsername());
        botHandle.setState(BotSessionState.DISCONNECTED);
    }

    @Override
    public void releaseBots(@NotNull final List<@NotNull BotHandle> botHandles) {
        botHandles.forEach(botHandle -> {
            LOGGER.info("Releasing bot '{}'", botHandle.getUsername());
            botHandle.setState(BotSessionState.DISCONNECTED);
            this.disconnectBot(botHandle);
        });
    }
}
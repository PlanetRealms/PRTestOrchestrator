package gg.mylittleplanet.testorchestrator.bot;

import lombok.Builder;
import lombok.Data;
import org.jetbrains.annotations.NotNull;

@Data
@Builder
public class BotHandle {
    private int botId;
    private @NotNull String username;
    private @NotNull BotSessionState state;
}
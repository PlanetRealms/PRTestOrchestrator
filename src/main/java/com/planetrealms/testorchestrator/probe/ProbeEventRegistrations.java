package com.planetrealms.testorchestrator.probe;


import com.planetrealms.event.impl.rabbitmq.RabbitEvent;
import com.planetrealms.event.registry.EventRegistry;
import org.jetbrains.annotations.NotNull;

public final class ProbeEventRegistrations {

    private ProbeEventRegistrations() {
    }

    public static void registerAll(@NotNull EventRegistry<RabbitEvent> registry) {
        // Register local RPC handlers here if the orchestrator ever needs to answer requests.
    }
}
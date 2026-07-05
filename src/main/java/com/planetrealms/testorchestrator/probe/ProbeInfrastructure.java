package com.planetrealms.testorchestrator.probe;

import com.rabbitmq.client.Channel;
import com.planetrealms.event.EventSubscription;
import com.planetrealms.event.bus.EventBus;
import com.planetrealms.event.bus.SimpleEventBus;
import com.planetrealms.event.impl.rabbitmq.RabbitEvent;
import com.planetrealms.event.impl.rabbitmq.RabbitEventBus;
import com.planetrealms.event.impl.rabbitmq.RabbitManager;
import com.planetrealms.event.registry.EventRegistry;
import com.planetrealms.event.registry.SimpleEventRegistry;
import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.util.JsonUtils;
import org.jetbrains.annotations.NotNull;

public final class ProbeInfrastructure implements AutoCloseable {
    private final @NotNull AppConfig appConfig;

    private RabbitManager rabbitManager;
    private EventRegistry<RabbitEvent> localEventRegistry;
    private EventBus<RabbitEvent> localEventBus;

    private RabbitEventBus<RabbitEvent> backendEventBus;
    private RabbitEventBus<RabbitEvent> proxyEventBus;

    public ProbeInfrastructure(@NotNull AppConfig appConfig) {
        this.appConfig = appConfig;
    }

    public void initialize() throws Exception {
        final AppConfig.RabbitMqConfig rabbitMq = appConfig.rabbitMq();
        final AppConfig.OrchestratorConfig orchestrator = rabbitMq.orchestrator();

        this.rabbitManager = new RabbitManager(
                rabbitMq.username(),
                rabbitMq.password(),
                rabbitMq.host(),
                rabbitMq.port(),
                () -> System.err.println("RabbitMQ connection for test orchestrator was shut down")
        );
        this.rabbitManager.initializeConnection();

        this.localEventRegistry = new SimpleEventRegistry<>(RabbitEvent.class);
        this.localEventBus = new SimpleEventBus<>(
                localEventRegistry,
                new EventBus.EventExceptionHandler() {
                    @Override
                    public <E> void eventExceptionCaught(
                            @NotNull EventBus<? super E> bus,
                            @NotNull EventSubscription<? super E, ?> subscription,
                            @NotNull E event,
                            @NotNull Throwable throwable
                    ) {
                        System.err.println("Error dispatching event " + event.getClass().getName()
                                + " to subscriber " + subscription.subscriber().getClass().getName());
                        throwable.printStackTrace(System.err);
                    }
                }
        );

        ProbeEventRegistrations.registerAll(localEventRegistry);

        final Channel backendChannel = rabbitManager.createChannel();
        final Channel proxyChannel = rabbitManager.createChannel();

        final String instanceId = orchestrator.instanceId();

        this.backendEventBus = new RabbitEventBus<>(
                rabbitMq.exchanges().backendEventsExchange(),
                JsonUtils.GSON,
                backendChannel,
                instanceId,
                localEventBus,
                localEventRegistry
        );

        this.proxyEventBus = new RabbitEventBus<>(
                rabbitMq.exchanges().proxyEventsExchange(),
                JsonUtils.GSON,
                proxyChannel,
                instanceId,
                localEventBus,
                localEventRegistry
        );

        final String backendQueue = instanceId + "." + orchestrator.backendQueueSuffix();
        final String proxyQueue = instanceId + "." + orchestrator.proxyQueueSuffix();

        rabbitManager.declareAndBindEphemeralQueue(
                backendQueue,
                rabbitMq.exchanges().backendEventsExchange(),
                orchestrator.queueTtlMillis(),
                RabbitEventBus.BROADCAST_KEY,
                instanceId,
                "backend",
                "skyblock"
        );

        rabbitManager.declareAndBindEphemeralQueue(
                proxyQueue,
                rabbitMq.exchanges().proxyEventsExchange(),
                orchestrator.queueTtlMillis(),
                RabbitEventBus.BROADCAST_KEY,
                instanceId,
                "proxy"
        );

        backendEventBus.startListening(backendQueue);
        proxyEventBus.startListening(proxyQueue);
    }

    public @NotNull RabbitEventBus<RabbitEvent> backendEventBus() {
        return backendEventBus;
    }

    public @NotNull RabbitEventBus<RabbitEvent> proxyEventBus() {
        return proxyEventBus;
    }

    public @NotNull EventRegistry<RabbitEvent> localEventRegistry() {
        return localEventRegistry;
    }

    public @NotNull EventBus<RabbitEvent> localEventBus() {
        return localEventBus;
    }

    @Override
    public void close() throws Exception {
        if (rabbitManager != null) {
            rabbitManager.shutdown();
        }
    }
}
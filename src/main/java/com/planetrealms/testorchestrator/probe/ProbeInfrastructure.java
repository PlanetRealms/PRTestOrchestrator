package com.planetrealms.testorchestrator.probe;

import com.planetrealms.testorchestrator.config.RuntimeConfig;
import com.rabbitmq.client.Channel;
import com.planetrealms.event.EventSubscription;
import com.planetrealms.event.bus.EventBus;
import com.planetrealms.event.bus.SimpleEventBus;
import com.planetrealms.event.impl.rabbitmq.RabbitMessage;
import com.planetrealms.event.impl.rabbitmq.RabbitMessageBus;
import com.planetrealms.event.impl.rabbitmq.RabbitManager;
import com.planetrealms.event.registry.EventRegistry;
import com.planetrealms.event.registry.SimpleEventRegistry;
import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.util.JsonUtils;
import lombok.AccessLevel;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

@Getter
public final class ProbeInfrastructure implements AutoCloseable {
    private final @NotNull AppConfig appConfig;

    @Getter(AccessLevel.NONE)
    private RabbitManager rabbitManager;
    private EventRegistry<RabbitMessage> localMessageRegistry;
    private EventBus<RabbitMessage> localMessageBus;
    private RabbitMessageBus<RabbitMessage> backendMessageBus;
    private RabbitMessageBus<RabbitMessage> proxyMessageBus;

    public ProbeInfrastructure(@NotNull AppConfig appConfig) {
        this.appConfig = appConfig;
    }

    public void initialize() throws Exception {
        final AppConfig.RabbitMqConfig rabbitMqConf = appConfig.rabbitMq();

        final RuntimeConfig runtimeConfig = RuntimeConfig.fromEnvironment();
        
        this.rabbitManager = new RabbitManager(
                runtimeConfig.rabbitMqUsername(),
                runtimeConfig.rabbitMqPassword(),
                runtimeConfig.rabbitMqHost(),
                runtimeConfig.rabbitMqPort(),
                () -> System.err.println("RabbitMQ connection for test orchestrator was shut down")
        );
        this.rabbitManager.initializeConnection();

        this.localMessageRegistry = new SimpleEventRegistry<>(RabbitMessage.class);
        this.localMessageBus = new SimpleEventBus<>(
                localMessageRegistry,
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


        final Channel backendChannel = rabbitManager.createChannel();
        final Channel proxyChannel = rabbitManager.createChannel();

        final AppConfig.OrchestratorConfig orchestrator = rabbitMqConf.orchestrator();
        final String instanceId = orchestrator.instanceId();

        this.backendMessageBus = new RabbitMessageBus<>(
                RabbitMessage.class,
                rabbitMqConf.exchanges().backendEventsExchange(),
                JsonUtils.GSON,
                backendChannel,
                instanceId,
                localMessageBus
        );

        this.proxyMessageBus = new RabbitMessageBus<>(
                RabbitMessage.class,
                rabbitMqConf.exchanges().proxyEventsExchange(),
                JsonUtils.GSON,
                proxyChannel,
                instanceId,
                localMessageBus
        );

        final String backendQueue = instanceId + "." + orchestrator.backendQueueSuffix();
        final String proxyQueue = instanceId + "." + orchestrator.proxyQueueSuffix();

        rabbitManager.declareAndBindEphemeralQueue(
                backendQueue,
                rabbitMqConf.exchanges().backendEventsExchange(),
                orchestrator.queueTtlMillis(),
                RabbitMessageBus.BROADCAST_KEY,
                instanceId,
                "backend",
                "skyblock"
        );

        rabbitManager.declareAndBindEphemeralQueue(
                proxyQueue,
                rabbitMqConf.exchanges().proxyEventsExchange(),
                orchestrator.queueTtlMillis(),
                RabbitMessageBus.BROADCAST_KEY,
                instanceId,
                "proxy"
        );

        backendMessageBus.startListening(backendQueue);
        proxyMessageBus.startListening(proxyQueue);
    }

    @Override
    public void close() throws Exception {
        if (rabbitManager != null) {
            rabbitManager.shutdown();
        }
    }
}
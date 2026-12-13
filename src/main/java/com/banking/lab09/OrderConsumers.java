package com.banking.lab09;

import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Outgoing;

@ApplicationScoped
public class OrderConsumers {

    private final OrderCodec codec;
    private final OrderEffects effects;

    public OrderConsumers(OrderCodec codec, OrderEffects effects) {
        this.codec = codec;
        this.effects = effects;
    }

    @Incoming("orders-notification")
    @Blocking
    public void notify(String payload) {
        effects.record(codec.decode(payload), EffectRole.NOTIFICATION);
    }

    @Incoming("orders-statistics")
    @Blocking
    public void statistics(String payload) {
        effects.record(codec.decode(payload), EffectRole.STATISTICS);
    }

    @Incoming("orders-audit")
    @Outgoing("audit-work")
    public OrderCreated auditPayload(String payload) {
        return codec.decode(payload);
    }

    @Incoming("audit-work")
    @Blocking
    public void audit(OrderCreated event) {
        effects.record(event, EffectRole.AUDIT);
    }
}

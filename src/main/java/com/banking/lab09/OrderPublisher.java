package com.banking.lab09;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import io.smallrye.reactive.messaging.kafka.Record;
import java.util.concurrent.CompletionStage;

@ApplicationScoped
public class OrderPublisher {
    private final Emitter<Record<String, String>> emitter;
    private final OrderCodec codec;

    public OrderPublisher(@Channel("orders-out") Emitter<Record<String, String>> emitter, OrderCodec codec) {
        this.emitter = emitter;
        this.codec = codec;
    }

    public CompletionStage<Void> publish(OrderCreated event) {
        return emitter.send(Record.of(event.orderId().toString(), codec.encode(event)));
    }
}

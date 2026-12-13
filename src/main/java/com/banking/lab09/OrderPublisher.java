package com.banking.lab09;

import io.smallrye.reactive.messaging.kafka.Record;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.concurrent.CompletionStage;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;

@ApplicationScoped
public class OrderPublisher {

    private final Emitter<Record<String, String>> emitter;
    private final OrderCodec codec;

    public OrderPublisher(
        @Channel("orders-out") Emitter<Record<String, String>> emitter,
        OrderCodec codec
    ) {
        this.emitter = emitter;
        this.codec = codec;
    }

    public CompletionStage<Void> publish(OrderCreated event) {
        return emitter.send(
            Record.of(event.orderId().toString(), codec.encode(event))
        );
    }
}

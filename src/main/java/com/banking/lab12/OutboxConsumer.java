package com.banking.lab12;

import com.banking.shared.EventCodec;
import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.reactive.messaging.*;

@ApplicationScoped
public class OutboxConsumer {

    private final EventCodec codec;
    private final OutboxInbox inbox;

    public OutboxConsumer(EventCodec codec, OutboxInbox inbox) {
        this.codec = codec;
        this.inbox = inbox;
    }

    @Incoming("outbox-effects")
    @Blocking
    @Acknowledgment(Acknowledgment.Strategy.POST_PROCESSING)
    public void consume(String body) {
        var event = codec.decode(body);
        if (
            !"SaleCompleted".equals(event.type())
        ) throw new EventCodec.InvalidEvent("UNSUPPORTED_TYPE", null);
        inbox.apply(event);
    }
}

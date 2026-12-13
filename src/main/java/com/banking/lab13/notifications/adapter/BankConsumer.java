package com.banking.lab13.notifications.adapter;

import com.banking.lab13.notifications.application.RecordNotification;
import com.banking.shared.EventCodec;
import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Set;
import org.eclipse.microprofile.reactive.messaging.*;

@ApplicationScoped
public class BankConsumer {

    private static final Set<String> TYPES = Set.of(
        "DepositCompleted",
        "WithdrawalCompleted",
        "TransferCompleted"
    );
    private final EventCodec codec;
    private final RecordNotification notifications;

    public BankConsumer(EventCodec codec, RecordNotification notifications) {
        this.codec = codec;
        this.notifications = notifications;
    }

    @Incoming("bank-notifications")
    @Blocking
    @Acknowledgment(Acknowledgment.Strategy.POST_PROCESSING)
    public void consume(String body) {
        var event = codec.decode(body);
        if (
            !TYPES.contains(event.type()) || event.amount().signum() <= 0
        ) throw new EventCodec.InvalidEvent("UNSUPPORTED_BANK_EVENT", null);
        notifications.accept(event);
    }
}

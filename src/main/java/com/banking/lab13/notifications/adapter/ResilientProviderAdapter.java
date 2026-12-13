package com.banking.lab13.notifications.adapter;

import com.banking.lab13.notifications.port.NotificationProvider;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.UUID;
import org.eclipse.microprofile.faulttolerance.exceptions.FaultToleranceException;

@ApplicationScoped
public class ResilientProviderAdapter implements NotificationProvider {

    private final SimulatedProvider provider;

    public ResilientProviderAdapter(SimulatedProvider provider) {
        this.provider = provider;
    }

    @Override
    public void deliver(UUID eventId) {
        try {
            provider.deliver(eventId);
        } catch (FaultToleranceException exception) {
            throw new Unavailable(
                "Notification provider failed or delivery is uncertain",
                exception
            );
        }
    }
}

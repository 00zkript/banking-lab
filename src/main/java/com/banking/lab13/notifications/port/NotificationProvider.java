package com.banking.lab13.notifications.port;

import java.util.UUID;

public interface NotificationProvider {
    void deliver(UUID eventId);

    class Unavailable extends RuntimeException {

        public Unavailable(String message) {
            super(message);
        }

        public Unavailable(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

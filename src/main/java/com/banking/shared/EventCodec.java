package com.banking.shared;

import jakarta.enterprise.context.ApplicationScoped;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@ApplicationScoped
public class EventCodec {

    private final JsonMapper json;

    public EventCodec(JsonMapper json) {
        this.json = json;
    }

    public String encode(IntegrationEvent event) {
        return json.writeValueAsString(event);
    }

    public IntegrationEvent decode(String body) {
        IntegrationEvent event;
        try {
            event = json.readValue(body, IntegrationEvent.class);
        } catch (JacksonException exception) {
            throw new InvalidEvent("INVALID_JSON", exception);
        }
        if (
            event == null ||
            event.eventId() == null ||
            event.aggregateId() == null ||
            event.correlationId() == null ||
            event.occurredAt() == null ||
            event.type() == null ||
            event.type().isBlank() ||
            event.type().length() > 64 ||
            event.version() != 1 ||
            !"PEN".equals(event.currency()) ||
            event.amount() == null ||
            event.amount().signum() < 0 ||
            event.amount().scale() > 2 ||
            event.amount().precision() - event.amount().scale() > 20
        ) {
            throw new InvalidEvent("UNSUPPORTED_SCHEMA", null);
        }
        return event;
    }

    public static class InvalidEvent extends RuntimeException {

        public InvalidEvent(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

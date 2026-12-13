package com.banking.lab09;

import jakarta.enterprise.context.ApplicationScoped;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@ApplicationScoped
public class OrderCodec {

    private final JsonMapper json;

    public OrderCodec(JsonMapper json) {
        this.json = json;
    }

    public String encode(OrderCreated event) {
        return json.writeValueAsString(event);
    }

    public OrderCreated decode(String value) {
        try {
            return json.readValue(value, OrderCreated.class);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException(
                "Invalid OrderCreated JSON",
                exception
            );
        }
    }
}

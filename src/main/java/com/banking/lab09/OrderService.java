package com.banking.lab09;

import com.banking.shared.ApiException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.concurrent.*;

@ApplicationScoped
public class OrderService {

    private final OrderTransactions transactions;
    private final OrderPublisher publisher;
    private final OrderEffects effects;

    public OrderService(
        OrderTransactions transactions,
        OrderPublisher publisher,
        OrderEffects effects
    ) {
        this.transactions = transactions;
        this.publisher = publisher;
        this.effects = effects;
    }

    public OrderCreated create(
        @NotNull @Valid OrderRequest request,
        String mode
    ) {
        if (
            !"SYNC".equals(mode) && !"KAFKA".equals(mode)
        ) throw new ApiException(400, "Unknown order mode");
        OrderCreated event = transactions.create(request);
        // Deliberate dual write: the order transaction has committed before this point.
        if ("SYNC".equals(mode)) {
            for (EffectRole role : EffectRole.values())
                effects.record(event, role);
        } else {
            try {
                publisher
                    .publish(event)
                    .toCompletableFuture()
                    .get(6, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new ApiException(503, "Publish interrupted");
            } catch (ExecutionException | TimeoutException exception) {
                throw new ApiException(
                    503,
                    "Order saved; publication failed or uncertain"
                );
            }
        }
        return event;
    }
}

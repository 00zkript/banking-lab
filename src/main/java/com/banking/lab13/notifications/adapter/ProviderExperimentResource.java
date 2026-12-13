package com.banking.lab13.notifications.adapter;

import com.banking.lab13.notifications.port.NotificationProvider;
import com.banking.shared.ApiException;
import io.quarkus.runtime.LaunchMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.util.UUID;
import org.eclipse.microprofile.faulttolerance.exceptions.FaultToleranceException;

@Path("/api/lab13/experiments/provider")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ProviderExperimentResource {

    private final SimulatedProvider provider;

    public ProviderExperimentResource(SimulatedProvider provider) {
        this.provider = provider;
    }

    @POST
    public Response probe(@NotNull @Valid Probe request) {
        if (LaunchMode.current() == LaunchMode.NORMAL) throw new ApiException(
            404,
            "Provider experiments disabled"
        );
        provider.arm(request.eventId(), request.delayMs(), request.failures());
        boolean delivered;
        try {
            provider.deliver(request.eventId());
            delivered = true;
        } catch (
            NotificationProvider.Unavailable
            | FaultToleranceException exception
        ) {
            delivered = false;
        }
        int attempts = provider.attempts(request.eventId());
        provider.clear(request.eventId());
        return Response.status(delivered ? 200 : 503)
            .entity(new ProbeResult(request.eventId(), delivered, attempts))
            .build();
    }

    public record Probe(
        @NotNull UUID eventId,
        @Min(0) @Max(2000) int delayMs,
        @Min(0) @Max(3) int failures
    ) {}

    public record ProbeResult(UUID eventId, boolean delivered, int attempts) {}
}

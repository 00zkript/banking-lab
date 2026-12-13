package com.banking.lab07;

import com.banking.shared.ApiException;
import io.quarkus.runtime.LaunchMode;
import io.smallrye.common.annotation.RunOnVirtualThread;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import java.util.concurrent.Semaphore;

@ApplicationScoped
@Path("/api/lab07/run")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class ShipmentResource {

    private final Semaphore admission = new Semaphore(1);

    @POST
    @RunOnVirtualThread
    public ShipmentResult run(@NotNull @Valid ShipmentRequest request) {
        if (LaunchMode.current() == LaunchMode.NORMAL) throw new ApiException(
            404,
            "Dev experiment disabled"
        );
        if (!admission.tryAcquire()) throw new ApiException(
            503,
            "Experiment already running"
        );
        try {
            return ShipmentExperiment.run(request);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(503, "Experiment interrupted");
        } finally {
            admission.release();
        }
    }
}

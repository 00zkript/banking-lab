package com.banking.lab02;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

@Path("/api/lab02/run")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class InventoryResource {

    private final InventoryRunner runner;

    public InventoryResource(InventoryRunner runner) {
        this.runner = runner;
    }

    @POST
    public RunResult run(@NotNull @Valid RunRequest request) {
        return runner.run(request);
    }
}

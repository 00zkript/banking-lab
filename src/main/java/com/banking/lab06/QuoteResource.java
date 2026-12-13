package com.banking.lab06;

import io.smallrye.common.annotation.Blocking;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;

@Path("/api/lab06/quotes")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Blocking
public class QuoteResource {

    private final QuoteService service;

    public QuoteResource(QuoteService service) {
        this.service = service;
    }

    @POST
    public Response quote(@NotNull @Valid QuoteRequest request) {
        QuoteRun result = service.run(request);
        return Response.status(result.bestPrice() == null ? 503 : 200)
            .entity(result)
            .build();
    }
}

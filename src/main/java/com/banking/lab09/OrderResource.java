package com.banking.lab09;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;

@Path("/api/lab09/orders")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class OrderResource {

    private final OrderService service;

    public OrderResource(OrderService service) {
        this.service = service;
    }

    @POST
    public Response create(
        @NotNull @Valid OrderRequest request,
        @QueryParam("mode") @DefaultValue("KAFKA") String mode
    ) {
        return Response.status("SYNC".equals(mode) ? 201 : 202)
            .entity(service.create(request, mode))
            .build();
    }
}

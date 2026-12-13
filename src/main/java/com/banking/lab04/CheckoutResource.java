package com.banking.lab04;

import com.banking.lab03.SaleRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;

@Path("/api/lab04/sales")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class CheckoutResource {

    private final CheckoutService service;

    public CheckoutResource(CheckoutService service) {
        this.service = service;
    }

    @POST
    public Response checkout(
        @HeaderParam("X-Client-Id") @NotNull @Pattern(
            regexp = "[A-Za-z0-9_-]{1,64}"
        ) String client,
        @HeaderParam("Idempotency-Key") @NotNull @Pattern(
            regexp = "[A-Za-z0-9_.:-]{1,128}"
        ) String key,
        @NotNull @Valid SaleRequest request
    ) {
        CheckoutResult result = service.checkout(client, key, request);
        return Response.status(201)
            .header("Location", "/api/lab03/sales/" + result.saleId())
            .header("Idempotency-Replayed", result.replayed())
            .entity(result.response())
            .build();
    }
}

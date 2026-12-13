package com.banking.lab03;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.util.UUID;

@Path("/api/lab03")
@Produces(MediaType.APPLICATION_JSON)
public class SaleResource {

    private final SaleService service;

    public SaleResource(SaleService service) {
        this.service = service;
    }

    @POST
    @Path("/products/{id}/import")
    public Response importProduct(@PathParam("id") UUID id) {
        return Response.status(201).entity(service.importProduct(id)).build();
    }

    @GET
    @Path("/products/{id}")
    public StockView product(@PathParam("id") UUID id) {
        return service.product(id);
    }

    @POST
    @Path("/sales")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(
        @NotNull @Valid SaleRequest request,
        @Context UriInfo uri
    ) {
        SaleView sale = service.create(request);
        return Response.created(
            uri.getAbsolutePathBuilder().path(sale.id().toString()).build()
        )
            .entity(sale)
            .build();
    }

    @GET
    @Path("/sales/{id}")
    public SaleView get(@PathParam("id") UUID id) {
        return service.get(id);
    }

    @POST
    @Path("/sales/{id}/cancel")
    public SaleView cancel(@PathParam("id") UUID id) {
        return service.cancel(id);
    }
}

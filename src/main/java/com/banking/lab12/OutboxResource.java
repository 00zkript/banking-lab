package com.banking.lab12;

import com.banking.lab03.SaleRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.util.UUID;

@Path("/api/lab12")
@Produces(MediaType.APPLICATION_JSON)
public class OutboxResource {

    private final OutboxSales sales;
    private final OutboxStore store;

    public OutboxResource(OutboxSales sales, OutboxStore store) {
        this.sales = sales;
        this.store = store;
    }

    @POST
    @Path("/products/{id}/import")
    public Response importProduct(@PathParam("id") UUID id) {
        return Response.status(201).entity(sales.importProduct(id)).build();
    }

    @GET
    @Path("/products/{id}")
    public OutboxSales.ProductView product(@PathParam("id") UUID id) {
        return sales.product(id);
    }

    @POST
    @Path("/sales")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(
        @NotNull @Valid SaleRequest request,
        @Context UriInfo uri
    ) {
        var created = sales.create(request);
        return Response.created(
            uri
                .getAbsolutePathBuilder()
                .path(created.sale().id().toString())
                .build()
        )
            .entity(created)
            .build();
    }

    @GET
    @Path("/sales/{id}")
    public OutboxSales.SaleView sale(@PathParam("id") UUID id) {
        return sales.get(id);
    }

    @GET
    @Path("/outbox/{id}")
    public OutboxStore.View outbox(@PathParam("id") UUID id) {
        return store.get(id);
    }
}

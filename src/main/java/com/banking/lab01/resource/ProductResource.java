package com.banking.lab01.resource;

import com.banking.lab01.dto.*;
import com.banking.lab01.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.math.BigDecimal;
import java.util.UUID;

@Path("/api/lab01/products")
@Produces(MediaType.APPLICATION_JSON)
public class ProductResource {

    private final ProductService service;

    public ProductResource(ProductService service) {
        this.service = service;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(
        @NotNull @Valid CreateProduct request,
        @Context UriInfo uri
    ) {
        ProductView product = service.create(request);
        return Response.created(
            uri.getAbsolutePathBuilder().path(product.id().toString()).build()
        )
            .entity(product)
            .build();
    }

    @GET
    @Path("/{id}")
    public ProductView get(@PathParam("id") UUID id) {
        return service.get(id);
    }

    @PATCH
    @Consumes(MediaType.APPLICATION_JSON)
    @Path("/{id}")
    public ProductView patch(
        @PathParam("id") UUID id,
        @NotNull @Valid PatchProduct request
    ) {
        return service.patch(id, request);
    }

    @POST
    @Path("/{id}/deactivate")
    public ProductView deactivate(@PathParam("id") UUID id) {
        return service.deactivate(id);
    }

    @GET
    public ProductPage list(
        @QueryParam("name") String name,
        @QueryParam("status") String status,
        @QueryParam("minPrice") BigDecimal minPrice,
        @QueryParam("maxPrice") BigDecimal maxPrice,
        @QueryParam("page") @DefaultValue("0") int page,
        @QueryParam("size") @DefaultValue("20") int size
    ) {
        return service.list(name, status, minPrice, maxPrice, page, size);
    }
}

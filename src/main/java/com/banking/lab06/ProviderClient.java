package com.banking.lab06;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@ApplicationScoped
@RegisterRestClient(configKey = "lab06-provider")
@Path("/api/lab06/providers")
@Produces(MediaType.APPLICATION_JSON)
public interface ProviderClient {
    @GET
    @Path("/{name}")
    ProviderQuote quote(
        @PathParam("name") ProviderName name,
        @QueryParam("delayMs") int delayMs,
        @QueryParam("fail") boolean fail
    );
}

package com.banking.lab06;

import com.banking.shared.ApiException;
import io.smallrye.common.annotation.Blocking;
import jakarta.validation.constraints.*;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import java.math.BigDecimal;

@Path("/api/lab06/providers/{name}")
@Produces(MediaType.APPLICATION_JSON)
@Blocking
public class ProviderResource {

    @GET
    public ProviderQuote quote(
        @PathParam("name") ProviderName name,
        @QueryParam("delayMs") @DefaultValue("0") @Min(0) @Max(1000) int delay,
        @QueryParam("fail") @DefaultValue("false") boolean fail
    ) {
        try {
            DelaySimulator.waitForIo(delay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApiException(503, "Provider interrupted");
        }
        if (fail) throw new ApiException(503, "Simulated provider failure");
        return new ProviderQuote(
            name,
            new BigDecimal("10.00").add(BigDecimal.valueOf(name.ordinal())),
            "PEN",
            Thread.currentThread().getName()
        );
    }
}

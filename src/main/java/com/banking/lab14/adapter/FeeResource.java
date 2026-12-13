package com.banking.lab14.adapter;

import com.banking.lab14.application.FeeQuoteService;
import com.banking.shared.ApiException;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import java.math.BigDecimal;

@Path("/api/lab14/fees")
@Produces(MediaType.APPLICATION_JSON)
public class FeeResource {

    private final FeeQuoteService fees;

    public FeeResource(FeeQuoteService fees) {
        this.fees = fees;
    }

    @GET
    public FeeQuoteService.Quote quote(
        @QueryParam("amount") String amount,
        @QueryParam("plan") @DefaultValue("STANDARD") String plan
    ) {
        if (amount != null && amount.length() > 64) throw new ApiException(
            400,
            "Amount is too long"
        );
        BigDecimal parsed;
        try {
            parsed = amount == null ? null : new BigDecimal(amount);
        } catch (NumberFormatException exception) {
            throw new ApiException(400, "Invalid PEN amount");
        }
        return fees.quote(parsed, plan);
    }
}

package com.banking.lab13.ledger.adapter;

import com.banking.lab13.ledger.domain.BankingProblem;
import com.banking.shared.ApiError;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.*;

@Provider
public class BankingProblemMapper implements ExceptionMapper<BankingProblem> {

    public Response toResponse(BankingProblem exception) {
        int status = switch (exception.reason()) {
            case INVALID -> 400;
            case MISSING -> 404;
            case CONFLICT -> 409;
        };
        return Response.status(status)
            .entity(new ApiError("HTTP_" + status, exception.getMessage()))
            .build();
    }
}

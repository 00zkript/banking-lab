package com.banking.shared;

import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class ValidationExceptionMapper
    implements ExceptionMapper<ConstraintViolationException>
{

    @Override
    public Response toResponse(ConstraintViolationException exception) {
        return Response.status(400)
            .entity(new ApiError("VALIDATION", "Invalid request fields"))
            .build();
    }
}

package com.banking.shared;

import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.*;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.util.*;
import org.jboss.logging.*;

@Provider
@PreMatching
@Priority(Priorities.AUTHENTICATION - 100)
public class CorrelationFilter
    implements ContainerRequestFilter, ContainerResponseFilter
{

    private static final Logger LOG = Logger.getLogger(CorrelationFilter.class);
    private static final String HEADER = "X-Correlation-Id";
    private static final String PROPERTY = CorrelationFilter.class.getName();

    @Override
    public void filter(ContainerRequestContext request) {
        List<String> supplied = request.getHeaders().get(HEADER);
        boolean valid =
            supplied == null ||
            (supplied.size() == 1 &&
                supplied
                    .getFirst()
                    .matches(
                        "[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}"
                    ));
        String id =
            supplied == null || !valid
                ? UUID.randomUUID().toString()
                : supplied.getFirst().toLowerCase(Locale.ROOT);
        request.setProperty(PROPERTY, id);
        MDC.put("correlationId", id);
        if (!valid) request.abortWith(
            Response.status(400)
                .entity(
                    new ApiError(
                        "CORRELATION",
                        "One UUID X-Correlation-Id required"
                    )
                )
                .build()
        );
    }

    @Override
    public void filter(
        ContainerRequestContext request,
        ContainerResponseContext response
    ) {
        Object id = request.getProperty(PROPERTY);
        if (id != null) response.getHeaders().putSingle(HEADER, id);
        MDC.put("correlationId", id);
        MDC.put("httpMethod", request.getMethod());
        MDC.put("httpStatus", response.getStatus());
        try {
            LOG.info("http_request_completed");
        } finally {
            MDC.remove("correlationId");
            MDC.remove("httpMethod");
            MDC.remove("httpStatus");
        }
    }
}

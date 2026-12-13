package com.banking.shared;

import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.*;

@Provider
public class KafkaPublishExceptionMapper
    implements ExceptionMapper<KafkaGateway.PublishFailed>
{

    @Override
    public Response toResponse(KafkaGateway.PublishFailed exception) {
        return Response.status(503)
            .entity(
                new ApiError(
                    "PUBLISH_FAILED",
                    "Publication failed or uncertain"
                )
            )
            .build();
    }
}

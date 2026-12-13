package com.banking.lab11;

import com.banking.shared.*;
import io.quarkus.runtime.LaunchMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Path("/api/lab11")
@Produces(MediaType.APPLICATION_JSON)
public class ReliabilityResource {

    private final KafkaGateway gateway;
    private final EventCodec codec;
    private final ReplayAudit audit;
    private final String topic;

    public ReliabilityResource(
        KafkaGateway gateway,
        EventCodec codec,
        ReplayAudit audit,
        @ConfigProperty(
            name = "lab11.topic",
            defaultValue = "lab11.events"
        ) String topic
    ) {
        this.gateway = gateway;
        this.codec = codec;
        this.audit = audit;
        this.topic = topic;
    }

    @POST
    @Path("/events")
    @Consumes(MediaType.TEXT_PLAIN)
    public Response publish(
        @HeaderParam("X-Event-Key") @NotBlank @Size(max = 128) String key,
        @NotBlank @Size(max = 10000) String body
    ) {
        if (LaunchMode.current() == LaunchMode.NORMAL) throw new ApiException(
            404,
            "Raw experiment disabled"
        );
        var ack = gateway.publish(topic, key, body);
        return Response.accepted(
            new Published(ack.partition(), ack.offset())
        ).build();
    }

    @POST
    @Path("/replay")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response replay(@NotNull @Valid Replay request) {
        if (LaunchMode.current() == LaunchMode.NORMAL) throw new ApiException(
            404,
            "Replay experiment disabled"
        );
        IntegrationEvent event;
        try {
            event = codec.decode(codec.encode(request.event()));
        } catch (EventCodec.InvalidEvent exception) {
            throw new ApiException(400, exception.getMessage());
        }
        audit.record(event.eventId(), request.reason());
        var ack = gateway.publish(
            topic,
            event.aggregateId().toString(),
            codec.encode(event)
        );
        return Response.accepted(
            new Published(ack.partition(), ack.offset())
        ).build();
    }

    public record Replay(
        @NotNull IntegrationEvent event,
        @NotBlank @Size(max = 256) String reason
    ) {}

    public record Published(int partition, long offset) {}
}

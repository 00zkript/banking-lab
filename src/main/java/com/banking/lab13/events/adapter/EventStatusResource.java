package com.banking.lab13.events.adapter;

import com.banking.lab13.events.port.PublicationQueue;
import com.banking.lab13.notifications.port.NotificationQueue;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import java.util.UUID;

@Path("/api/lab13/events")
@Produces(MediaType.APPLICATION_JSON)
public class EventStatusResource {

    private final PublicationQueue events;
    private final NotificationQueue notifications;

    public EventStatusResource(
        PublicationQueue events,
        NotificationQueue notifications
    ) {
        this.events = events;
        this.notifications = notifications;
    }

    @GET
    @Path("/{id}")
    public PublicationQueue.View event(@PathParam("id") UUID id) {
        return events.get(id);
    }

    @GET
    @Path("/{id}/notification")
    public NotificationQueue.View notification(@PathParam("id") UUID id) {
        return notifications.get(id);
    }
}

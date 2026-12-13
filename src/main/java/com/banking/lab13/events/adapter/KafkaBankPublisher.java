package com.banking.lab13.events.adapter;

import com.banking.lab13.events.port.*;
import com.banking.shared.KafkaGateway;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class KafkaBankPublisher implements EventPublisher {

    private static final Logger LOG = Logger.getLogger(
        KafkaBankPublisher.class
    );
    private final KafkaGateway gateway;
    private final String topic;

    public KafkaBankPublisher(
        KafkaGateway gateway,
        @ConfigProperty(
            name = "lab13.topic",
            defaultValue = "lab13.operations"
        ) String topic
    ) {
        this.gateway = gateway;
        this.topic = topic;
    }

    @Override
    public boolean publish(PublicationQueue.Claim claim) {
        try {
            gateway.publish(topic, claim.key(), claim.payload());
            return true;
        } catch (KafkaGateway.PublishFailed exception) {
            LOG.warnf(
                "Bank publication failed or uncertain: event=%s attempt=%d",
                claim.eventId(),
                claim.attempt()
            );
            return false;
        }
    }
}

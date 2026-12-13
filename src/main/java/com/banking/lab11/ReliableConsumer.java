package com.banking.lab11;

import com.banking.shared.*;
import io.quarkus.runtime.*;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.LockSupport;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.WakeupException;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class ReliableConsumer {

    public enum Fault {
        BEFORE_SQL_TWICE,
        BEFORE_SQL_ALWAYS,
        AFTER_COMMIT_CRASH,
        EARLY_ACK_CRASH,
    }

    private final InboxService inbox;
    private final KafkaGateway gateway;
    private final EventCodec codec;
    private final String topic, dlq, group, brokers;
    private final List<String> topics;
    private final Map<UUID, Plan> faults = new ConcurrentHashMap<>();
    private final Map<TopicPartition, Long> committed =
        new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean ready = new AtomicBoolean();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private volatile KafkaConsumer<String, String> consumer;
    private volatile Thread thread;

    public ReliableConsumer(
        InboxService inbox,
        KafkaGateway gateway,
        EventCodec codec,
        @ConfigProperty(
            name = "lab11.topic",
            defaultValue = "lab11.events"
        ) String topic,
        @ConfigProperty(
            name = "lab11.dlq",
            defaultValue = "lab11.dlq"
        ) String dlq,
        @ConfigProperty(
            name = "lab11.group",
            defaultValue = "lab11-inbox"
        ) String group,
        @ConfigProperty(
            name = "kafka.bootstrap.servers",
            defaultValue = "localhost:9092"
        ) String brokers,
        @ConfigProperty(name = "lab11.extra-topics") Optional<String> extra
    ) {
        this.inbox = inbox;
        this.gateway = gateway;
        this.codec = codec;
        this.topic = topic;
        this.dlq = dlq;
        this.group = group;
        this.brokers = brokers;
        topics = new ArrayList<>(List.of(topic));
        for (String value : extra.orElse("").split(","))
            if (!value.isBlank()) topics.add(value.strip());
    }

    void startup(@Observes StartupEvent event) {
        start();
    }

    public synchronized void start() {
        if (thread != null && thread.isAlive()) return;
        failure.set(null);
        ready.set(false);
        running.set(true);
        thread = Thread.ofPlatform()
            .name("lab11-reliable-" + group)
            .unstarted(this::loop);
        thread.setUncaughtExceptionHandler((owner, error) -> {
            failure.set(error);
            running.set(false);
        });
        thread.start();
    }

    public void arm(UUID id, Fault fault) {
        if (LaunchMode.current() == LaunchMode.NORMAL) throw new ApiException(
            404,
            "Experiment disabled"
        );
        if (faults.size() >= 100) throw new ApiException(
            503,
            "Fault fixture limit"
        );
        faults.put(id, new Plan(fault));
    }

    public void clear(UUID id) {
        faults.remove(id);
    }

    public int attempts(UUID id) {
        Plan plan = faults.get(id);
        return plan == null ? 0 : plan.attempts.get();
    }

    public boolean alive() {
        return thread != null && thread.isAlive();
    }

    public boolean ready() {
        if (failure.get() != null) throw new IllegalStateException(
            "Reliable consumer failed",
            failure.get()
        );
        return ready.get();
    }

    public long committed(String name, int partition) {
        return committed.getOrDefault(new TopicPartition(name, partition), -1L);
    }

    private void loop() {
        Map<String, Object> config = new HashMap<>();
        config.put("bootstrap.servers", brokers);
        config.put("group.id", group);
        config.put("group.protocol", "classic");
        config.put("enable.auto.commit", false);
        config.put("auto.offset.reset", "earliest");
        config.put("max.poll.records", 1);
        config.put("max.poll.interval.ms", 30000);
        config.put("session.timeout.ms", 6000);
        config.put("heartbeat.interval.ms", 2000);
        config.put(
            "key.deserializer",
            "org.apache.kafka.common.serialization.StringDeserializer"
        );
        config.put(
            "value.deserializer",
            "org.apache.kafka.common.serialization.StringDeserializer"
        );
        KafkaConsumer<String, String> owned = null;
        try {
            owned = new KafkaConsumer<>(config);
            consumer = owned;
            owned.subscribe(topics);
            while (running.get()) {
                var records = owned.poll(Duration.ofMillis(100));
                ready.set(!owned.assignment().isEmpty());
                for (ConsumerRecord<String, String> record : records)
                    if (!process(owned, record)) return;
            }
        } catch (WakeupException exception) {
            if (running.get()) failure.set(exception);
        } catch (RuntimeException exception) {
            failure.set(exception);
        } finally {
            ready.set(false);
            running.set(false);
            consumer = null;
            if (owned != null) owned.close(Duration.ofSeconds(3));
        }
    }

    private boolean process(
        KafkaConsumer<String, String> owned,
        ConsumerRecord<String, String> record
    ) {
        IntegrationEvent event;
        try {
            event = codec.decode(record.value());
        } catch (EventCodec.InvalidEvent exception) {
            gateway.publish(
                dlq,
                record.key(),
                record.value(),
                exception.getMessage()
            );
            commit(owned, record);
            return true;
        }
        Plan plan = faults.get(event.eventId());
        if (
            plan != null &&
            plan.fault == Fault.EARLY_ACK_CRASH &&
            plan.once.getAndSet(false)
        ) {
            commit(owned, record);
            running.set(false);
            return false;
        }
        for (int attempt = 1; attempt <= 3; attempt++) {
            if (plan != null) plan.attempts.incrementAndGet();
            try {
                if (
                    plan != null &&
                    plan.transientFailures.getAndUpdate(value ->
                        Math.max(0, value - 1)
                    ) > 0
                ) {
                    throw new TransientProcessingFailure();
                }
                inbox.apply(event); // CDI returns after SQL commit; the offset is still uncommitted.
                if (
                    plan != null &&
                    plan.fault == Fault.AFTER_COMMIT_CRASH &&
                    plan.once.getAndSet(false)
                ) {
                    running.set(false);
                    return false;
                }
                commit(owned, record);
                return true;
            } catch (RuntimeException exception) {
                if (!isTransient(exception)) throw exception;
                if (attempt < 3) LockSupport.parkNanos(
                    TimeUnit.MILLISECONDS.toNanos(10L * attempt)
                );
                if (
                    Thread.currentThread().isInterrupted()
                ) throw new IllegalStateException(
                    "Retry interrupted",
                    exception
                );
            }
        }
        gateway.publish(dlq, record.key(), record.value(), "RETRIES_EXHAUSTED");
        commit(owned, record);
        return true;
    }

    private void commit(
        KafkaConsumer<String, String> owned,
        ConsumerRecord<String, String> record
    ) {
        TopicPartition partition = new TopicPartition(
            record.topic(),
            record.partition()
        );
        owned.commitSync(
            Map.of(partition, new OffsetAndMetadata(record.offset() + 1)),
            Duration.ofSeconds(5)
        );
        committed.put(partition, record.offset() + 1);
    }

    @PreDestroy
    public synchronized void stop() {
        running.set(false);
        KafkaConsumer<String, String> current = consumer;
        if (current != null) current.wakeup();
        if (thread != null && thread != Thread.currentThread()) {
            try {
                thread.join(10000);
                if (thread.isAlive()) throw new IllegalStateException(
                    "Reliable consumer still active"
                );
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
        }
    }

    private static boolean isTransient(Throwable exception) {
        for (
            Throwable cause = exception;
            cause != null;
            cause = cause.getCause()
        ) {
            if (cause instanceof TransientProcessingFailure) return true;
            if (
                cause instanceof java.sql.SQLException sql &&
                sql.getSQLState() != null &&
                (sql.getSQLState().startsWith("08") ||
                    sql.getSQLState().startsWith("40"))
            ) return true;
        }
        return false;
    }

    private static final class TransientProcessingFailure
        extends RuntimeException {}

    private static final class Plan {

        final Fault fault;
        final AtomicBoolean once = new AtomicBoolean(true);
        final AtomicInteger transientFailures;
        final AtomicInteger attempts = new AtomicInteger();

        Plan(Fault fault) {
            this.fault = fault;
            transientFailures = new AtomicInteger(
                fault == Fault.BEFORE_SQL_TWICE
                    ? 2
                    : fault == Fault.BEFORE_SQL_ALWAYS
                      ? 3
                      : 0
            );
        }
    }
}

package com.banking.lab10;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.GroupIdNotFoundException;
import org.apache.kafka.common.errors.RebalanceInProgressException;
import org.apache.kafka.common.errors.WakeupException;

/** Lightweight consumers, one owner thread per KafkaConsumer; no extra broker/JVM per member. */
public final class KafkaCluster implements AutoCloseable {

    private final String topic;
    private final String group;
    private final Admin admin;
    private final List<Worker> workers = new ArrayList<>();
    private final ConcurrentLinkedQueue<Seen> seen =
        new ConcurrentLinkedQueue<>();
    private final AtomicBoolean paused = new AtomicBoolean();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();

    public KafkaCluster(String topic, String group) {
        this.topic = topic;
        this.group = group;
        admin = Admin.create(
            Map.of(
                "bootstrap.servers",
                "localhost:9092",
                "request.timeout.ms",
                5000,
                "default.api.timeout.ms",
                10000
            )
        );
    }

    public void add() {
        Worker worker = new Worker(workers.size());
        workers.add(worker);
        worker.thread.start();
    }

    public void stop(int index) {
        workers.get(index).close();
    }

    public void pause(boolean value) {
        paused.set(value);
    }

    public boolean allPaused() {
        return workers
            .stream()
            .filter(worker -> worker.running.get())
            .allMatch(worker -> worker.observedPause.get());
    }

    public Snapshot snapshot() {
        checkFailure();
        try {
            var description = admin
                .describeConsumerGroups(List.of(group))
                .describedGroups()
                .get(group)
                .get(5, TimeUnit.SECONDS);
            Map<String, List<Integer>> assignments = new TreeMap<>();
            for (MemberDescription member : description.members()) {
                assignments.put(
                    member.consumerId(),
                    member
                        .assignment()
                        .topicPartitions()
                        .stream()
                        .map(TopicPartition::partition)
                        .sorted()
                        .toList()
                );
            }
            return new Snapshot(
                description.state().toString(),
                Map.copyOf(assignments)
            );
        } catch (ExecutionException exception) {
            if (
                exception.getCause() instanceof GroupIdNotFoundException
            ) return new Snapshot("MISSING", Map.of());
            throw new IllegalStateException(exception.getCause());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (TimeoutException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public long lag() {
        checkFailure();
        try {
            Map<TopicPartition, OffsetAndMetadata> committed = admin
                .listConsumerGroupOffsets(group)
                .partitionsToOffsetAndMetadata()
                .get(5, TimeUnit.SECONDS);
            Map<TopicPartition, OffsetSpec> latest = new HashMap<>();
            for (int partition = 0; partition < 3; partition++) latest.put(
                new TopicPartition(topic, partition),
                OffsetSpec.latest()
            );
            var ends = admin.listOffsets(latest).all().get(5, TimeUnit.SECONDS);
            long lag = 0;
            for (var entry : ends.entrySet()) {
                OffsetAndMetadata offset = committed.get(entry.getKey());
                lag +=
                    entry.getValue().offset() -
                    (offset == null ? 0 : offset.offset());
            }
            return lag;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public List<Seen> records(String prefix) {
        checkFailure();
        return seen
            .stream()
            .filter(record -> record.value().startsWith(prefix + ":"))
            .toList();
    }

    public Map<Integer, Integer> publish(
        String prefix,
        String key,
        boolean explicitPartitions,
        int count
    ) {
        Map<String, Object> config = new HashMap<>();
        config.put("bootstrap.servers", "localhost:9092");
        config.put(
            "key.serializer",
            "org.apache.kafka.common.serialization.StringSerializer"
        );
        config.put(
            "value.serializer",
            "org.apache.kafka.common.serialization.StringSerializer"
        );
        config.put("acks", "all");
        config.put("max.block.ms", 5000);
        config.put("request.timeout.ms", 2000);
        config.put("delivery.timeout.ms", 5000);
        Map<Integer, Integer> distribution = new TreeMap<>();
        try (
            KafkaProducer<String, String> producer = new KafkaProducer<>(config)
        ) {
            for (int index = 0; index < count; index++) {
                ProducerRecord<String, String> record = explicitPartitions
                    ? new ProducerRecord<>(
                          topic,
                          index % 3,
                          key,
                          prefix + ":" + index
                      )
                    : new ProducerRecord<>(topic, key, prefix + ":" + index);
                var metadata = producer.send(record).get(6, TimeUnit.SECONDS);
                distribution.merge(metadata.partition(), 1, Integer::sum);
            }
            return Map.copyOf(distribution);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void checkFailure() {
        if (failure.get() != null) throw new IllegalStateException(
            "Consumer worker failed",
            failure.get()
        );
    }

    @Override
    public void close() {
        try {
            for (Worker worker : workers) worker.close();
        } finally {
            admin.close(Duration.ofSeconds(5));
        }
        checkFailure();
    }

    public record Snapshot(String state, Map<String, List<Integer>> members) {
        public long idle() {
            return members.values().stream().filter(List::isEmpty).count();
        }

        public int partitions() {
            return members.values().stream().mapToInt(List::size).sum();
        }
    }

    public record Seen(
        String consumer,
        int partition,
        long offset,
        String key,
        String value
    ) {}

    private final class Worker implements AutoCloseable {

        private final AtomicBoolean running = new AtomicBoolean(true);
        private final AtomicBoolean observedPause = new AtomicBoolean();
        private volatile KafkaConsumer<String, String> consumer;
        private final Thread thread;

        Worker(int index) {
            thread = Thread.ofPlatform()
                .name("lab10-" + group + "-" + index)
                .unstarted(this::run);
            thread.setUncaughtExceptionHandler((owner, error) -> {
                failure.compareAndSet(null, error);
                error.printStackTrace(System.err);
            });
        }

        void run() {
            Map<String, Object> config = new HashMap<>();
            config.put("bootstrap.servers", "localhost:9092");
            config.put("group.id", group);
            config.put("client.id", thread.getName());
            config.put("group.protocol", "classic");
            config.put(
                "partition.assignment.strategy",
                "org.apache.kafka.clients.consumer.RangeAssignor"
            );
            config.put("enable.auto.commit", false);
            config.put("auto.offset.reset", "earliest");
            config.put("session.timeout.ms", 6000);
            config.put("heartbeat.interval.ms", 2000);
            config.put("max.poll.interval.ms", 30000);
            config.put(
                "key.deserializer",
                "org.apache.kafka.common.serialization.StringDeserializer"
            );
            config.put(
                "value.deserializer",
                "org.apache.kafka.common.serialization.StringDeserializer"
            );
            try (
                KafkaConsumer<String, String> owned = new KafkaConsumer<>(
                    config
                )
            ) {
                consumer = owned;
                owned.subscribe(List.of(topic));
                while (running.get()) {
                    boolean shouldPause = paused.get();
                    if (shouldPause) owned.pause(owned.assignment());
                    else owned.resume(owned.assignment());
                    observedPause.set(shouldPause);
                    var batch = owned.poll(Duration.ofMillis(100));
                    for (ConsumerRecord<String, String> record : batch)
                        seen.add(
                            new Seen(
                                thread.getName(),
                                record.partition(),
                                record.offset(),
                                record.key(),
                                record.value()
                            )
                        );
                    if (!batch.isEmpty()) {
                        try {
                            owned.commitSync(Duration.ofSeconds(5));
                        } catch (
                            CommitFailedException
                            | RebalanceInProgressException exception
                        ) {
                            // Membership changed: do not claim an offset commit; a subsequent poll rejoins.
                            System.out.println(
                                "UNCOMMITTED_REBALANCE " + thread.getName()
                            );
                        }
                    }
                }
            } catch (WakeupException exception) {
                if (running.get()) failure.compareAndSet(null, exception);
            } catch (RuntimeException exception) {
                failure.compareAndSet(null, exception);
            }
        }

        @Override
        public void close() {
            if (!running.getAndSet(false)) return;
            KafkaConsumer<String, String> current = consumer;
            if (current != null) current.wakeup();
            try {
                thread.join(7000);
                if (thread.isAlive()) throw new IllegalStateException(
                    "Consumer thread still active"
                );
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
        }
    }

    /** Poll state on a scheduler instead of synchronizing experiments with sleeps. */
    public static <T> T await(Supplier<T> observation, Predicate<T> ready) {
        ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor();
        CompletableFuture<T> result = new CompletableFuture<>();
        try {
            scheduler.scheduleWithFixedDelay(
                () -> {
                    try {
                        T value = observation.get();
                        if (ready.test(value)) result.complete(value);
                    } catch (RuntimeException exception) {
                        result.completeExceptionally(exception);
                    }
                },
                0,
                100,
                TimeUnit.MILLISECONDS
            );
            return result.get(25, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException(exception);
        } finally {
            scheduler.shutdownNow();
            try {
                if (
                    !scheduler.awaitTermination(3, TimeUnit.SECONDS)
                ) throw new IllegalStateException("Observer still running");
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }
}

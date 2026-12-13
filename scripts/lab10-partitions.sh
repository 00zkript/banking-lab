#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
./mvnw -B -DskipTests compile dependency:build-classpath -Dmdep.outputFile=target/lab10-classpath.txt > /tmp/banking-lab10-build.log 2>&1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic lab10.orders --partitions 3 --replication-factor 1
prefix="lab10-demo-$(date +%s)-$RANDOM"
out="$(mktemp -d "$(pwd)/target/lab10-XXXXXXXX")"
echo "ARTIFACTS=$out GROUP_PREFIX=$prefix"
coproc PARTITIONS {
    exec timeout 120s java -Xms32m -Xmx192m -Djava.util.logging.manager=org.jboss.logmanager.LogManager \
        -cp "target/classes:$(cat target/lab10-classpath.txt)" com.banking.lab10.PartitionExperiment \
        lab10.orders "$prefix" 2>"$out/consumer-stderr.log"
}
probe_pid="$PARTITIONS_PID" input_fd="${PARTITIONS[1]}" output_fd="${PARTITIONS[0]}"
ready=false
while IFS= read -r -t 40 line <&"$output_fd"; do
    echo "$line" | tee -a "$out/probe.log"
    if [[ "$line" == "PAUSED $prefix" ]]; then
        docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
            --describe --group "$prefix-3" | tee "$out/paused-lag.txt"
        echo resume >&"$input_fd"
    elif [[ "$line" == "READY $prefix" ]]; then ready=true; break; fi
done
[[ "$ready" == true ]]
for count in 1 3 5; do
    docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
        --describe --members --verbose --group "$prefix-$count" | tee "$out/members-$count.txt"
    docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
        --describe --group "$prefix-$count" | tee "$out/lag-$count.txt"
done
echo close >&"$input_fd"
wait "$probe_pid"
# Only our generated lab group, after all of its consumers have stopped.
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
    --group "$prefix-3" --topic lab10.orders --reset-offsets --to-earliest --execute | tee "$out/reset.txt"
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 \
    --describe --group "$prefix-3" | tee "$out/reset-lag.txt"
echo "PASS lab10: assignment/order/lag/rebalance; reset only stopped $prefix-3"

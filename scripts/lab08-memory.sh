#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
for tool in java jcmd jstat jfr timeout; do command -v "$tool" >/dev/null; done
./mvnw -B -DskipTests compile dependency:build-classpath -Dmdep.outputFile=target/lab08-classpath.txt > /tmp/banking-lab08-build.log 2>&1
classpath="target/classes:$(cat target/lab08-classpath.txt)"
# A unique directory avoids overwriting previously collected dumps.
out="$(mktemp -d "$(pwd)/target/lab08-XXXXXXXX")"
echo "ARTIFACTS=$out"
# Record only GC/allocation/thread data from synthetic children, never host process/env metadata.
jfr configure --input none --output "$out/synthetic.jfc" \
    '+jdk.GarbageCollection#enabled=true' '+jdk.GCHeapSummary#enabled=true' \
    '+jdk.GCPhasePause#enabled=true' '+jdk.ThreadAllocationStatistics#enabled=true' \
    '+jdk.ObjectCountAfterGC#enabled=true' '+jdk.ThreadPark#enabled=true' \
    '+jdk.ExecutionSample#enabled=true' '+jdk.ExecutionSample#period=20ms' > "$out/jfr-config.txt"
run_diagnostic() {
    local mode="$1" collector="$2"
    local -a gc_options=(-XX:+UseG1GC)
    if [[ "$collector" == ZGC ]]; then gc_options=(-XX:+UseZGC -XX:+ZGenerational); fi
    local prefix="$out/$collector-$mode"
    coproc MEMORY {
        exec env -i PATH="$PATH" LANG=C.UTF-8 timeout 35s java -Xms32m -Xmx64m -XX:MaxMetaspaceSize=64m -XX:ReservedCodeCacheSize=32m \
            "${gc_options[@]}" "-Xlog:gc*:file=$prefix-gc.log:time,level,tags" \
            -cp "$classpath" com.banking.lab08.MemoryExperiment "$mode" 2>"$prefix-stderr.log"
    }
    local coprocess_pid="$MEMORY_PID" input_fd="${MEMORY[1]}" output_fd="${MEMORY[0]}"
    local line child_pid=''
    while IFS= read -r -t 15 line <&"$output_fd"; do
        echo "$line" | tee -a "$prefix-stdout.log"
        if [[ "$line" == READY\ * ]]; then read -r _ child_pid _ <<< "$line"; break; fi
    done
    if [[ -z "$child_pid" ]]; then
        cat "$prefix-stderr.log"
        wait "$coprocess_pid" || true
        echo "FAIL: no child readiness for $mode" >&2
        return 1
    fi
    # Every attach targets the child PID reported by the synthetic probe itself.
    jcmd "$child_pid" JFR.start name=lab08 "settings=$out/synthetic.jfc" > "$prefix-jfr-start.txt"
    jcmd "$child_pid" GC.heap_info > "$prefix-heap.txt"
    jcmd "$child_pid" GC.class_histogram > "$prefix-histogram.txt"
    jcmd "$child_pid" Thread.print > "$prefix-threads.txt"
    jstat -gc "$child_pid" 100 3 > "$prefix-jstat.txt"
    if [[ "$collector" == G1 && "$mode" == BOUNDED ]]; then
        jcmd "$child_pid" GC.heap_dump "$prefix.hprof" > "$prefix-dump.txt"
    fi
    jcmd "$child_pid" JFR.dump name=lab08 filename="$prefix.jfr" > "$prefix-jfr-dump.txt"
    jcmd "$child_pid" JFR.stop name=lab08 > "$prefix-jfr-stop.txt"
    echo release >&"$input_fd"
    wait "$coprocess_pid"
    jfr summary "$prefix.jfr" > "$prefix-jfr-summary.txt"
    if rg -q 'jdk\.(SystemProcess|InitialEnvironmentVariable|InitialSystemProperty)[[:space:]]+[1-9]' "$prefix-jfr-summary.txt"; then
        echo 'FAIL: unexpected host metadata in recording' >&2
        return 1
    fi
    echo "PASS $collector/$mode"
}
run_diagnostic TEMPORARY G1
run_diagnostic BOUNDED G1
run_diagnostic THREAD_LOCAL G1
run_diagnostic THREAD_LOCAL_CLEANED G1
run_diagnostic BOUNDED ZGC
set +e
env -i PATH="$PATH" LANG=C.UTF-8 timeout 25s java -Xms32m -Xmx64m -XX:MaxMetaspaceSize=64m -XX:ReservedCodeCacheSize=32m \
    -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError "-Xlog:gc*:file=$out/G1-UNBOUNDED-gc.log:time,level,tags" \
    -cp "$classpath" com.banking.lab08.MemoryExperiment UNBOUNDED > "$out/G1-UNBOUNDED.log" 2>&1
status=$?
set -e
[[ "$status" == 3 ]]
rg -q 'OutOfMemoryError: Java heap space' "$out/G1-UNBOUNDED.log"
echo 'PASS G1/UNBOUNDED: expected OOM confined to child (exit 3)'
echo "PASS lab08; synthetic artifacts retained at $out"

package com.appendly;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

public class BenchmarkRunner {
    private static final int KEY_COUNT = 5_000;

    public static void main(String[] args) throws Exception {
        Path benchDir = Files.createTempDirectory("appendly-bench-");
        Path userDir = benchDir.resolve("bench-user");
        Path logFile = userDir.resolve("data.log");

        try {
            AppendlyStore store = new AppendlyStore(userDir);

            // 1. Write initial keys
            long t0 = System.nanoTime();
            for (int i = 0; i < KEY_COUNT; i++) {
                store.put("key-" + i, "initial-value-" + i);
            }
            long writeMs = (System.nanoTime() - t0) / 1_000_000;

            // 2. Overwrite half and delete a quarter to create dead bytes
            for (int i = 0; i < KEY_COUNT / 2; i++) {
                store.put("key-" + i, "updated-value-" + i + "-longer");
            }
            for (int i = 0; i < KEY_COUNT / 4; i++) {
                store.delete("key-" + i);
            }

            long beforeBytes = Files.size(logFile);
            double beforeGetMicros = avgGetMicros(store, KEY_COUNT);

            // 3. Compact and measure again
            long c0 = System.nanoTime();
            store = compactStore(userDir, logFile);
            long compactMs = (System.nanoTime() - c0) / 1_000_000;

            long afterBytes = Files.size(logFile);
            double afterGetMicros = avgGetMicros(store, KEY_COUNT);

            // 4. Measure cold recovery time from disk
            long r0 = System.nanoTime();
            new AppendlyStore(userDir);
            long recoverMs = (System.nanoTime() - r0) / 1_000_000;

            System.out.printf("Initial writes (%d keys): %d ms%n", KEY_COUNT, writeMs);
            System.out.printf("Log size before compact:   %d bytes%n", beforeBytes);
            System.out.printf("Log size after compact:    %d bytes%n", afterBytes);
            System.out.printf("Compaction time:           %d ms%n", compactMs);
            System.out.printf("Avg get before compact:    %.2f us%n", beforeGetMicros);
            System.out.printf("Avg get after compact:     %.2f us%n", afterGetMicros);
            System.out.printf("Recovery time:             %d ms%n", recoverMs);
        } finally {
            try (Stream<Path> walk = Files.walk(benchDir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }

    private static double avgGetMicros(AppendlyStore store, int count) throws Exception {
        // Quick warmup so the first few calls don't skew the average
        for (int i = 0; i < Math.min(count, 500); i++) {
            store.get("key-" + i);
        }
        long start = System.nanoTime();
        for (int i = 0; i < count; i++) {
            store.get("key-" + i);
        }
        return (System.nanoTime() - start) / 1_000.0 / count;
    }

    private static AppendlyStore compactStore(Path userDir, Path logFile) throws Exception {
        AppendlyStore current = new AppendlyStore(userDir);
        var live = current.readLiveEntries();
        Path stagedDir = userDir.getParent().resolve("staged-" + userDir.getFileName());
        Files.createDirectories(stagedDir);
        AppendlyStore staged = new AppendlyStore(stagedDir);
        for (var e : live.entrySet()) {
            staged.put(e.getKey(), e.getValue());
        }
        Path stagedLog = stagedDir.resolve("data.log");
        Files.move(stagedLog, logFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        try (Stream<Path> walk = Files.walk(stagedDir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
        return new AppendlyStore(userDir);
    }
}
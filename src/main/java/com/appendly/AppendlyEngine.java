package com.appendly;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class AppendlyEngine {
    private static final String DEFAULT_USER = "comp";
    private final Map<String, AppendlyStore> stores = new HashMap<>();

    private String resolveUser(String user) {
        if (user == null || user.isBlank()) {
            return DEFAULT_USER;
        }
        return user;
    }

    private AppendlyStore storeFor(String user) throws IOException {
        String resolvedUser = resolveUser(user);
        AppendlyStore existing = stores.get(resolvedUser);

        if (existing != null) {
            return existing;
        }

        Path userDir = InitDirectory.init(resolvedUser);
        AppendlyStore created = new AppendlyStore(userDir);
        stores.put(resolvedUser, created);
        return created;
    }

    public void put(String user, String key, String value) throws IOException {
        storeFor(user).put(key, value);
    }

    public void put(String key, String value) throws IOException {
        String user = DEFAULT_USER;
        storeFor(user).put(key, value);
    }

    public String get(String user, String key) throws IOException {
        return storeFor(user).get(key);
    }

    public String get(String key) throws IOException {
        String user = DEFAULT_USER;
        return storeFor(user).get(key);
    }

    public void delete(String user, String key) throws IOException {
        storeFor(user).delete(key);
    }

    public void delete(String key) throws IOException {
        String user = DEFAULT_USER;
        storeFor(user).delete(key);
    }

    public void compact(String user) throws IOException {
        String resolvedUser = resolveUser(user);
        Path userDir = InitDirectory.init(resolvedUser);
        Path currLog = userDir.resolve("data.log");

        if (!Files.exists(currLog)) {
            return;
        }

        Map<String, String> liveEntries = new LinkedHashMap<>();
        for (String line : Files.readAllLines(currLog)) {
            if (line.startsWith("PUT\t")) {
                int secondTab = line.indexOf('\t', 4);
                if (secondTab >= 0) {
                    String key = line.substring(4, secondTab);
                    String value = line.substring(secondTab + 1);
                    liveEntries.put(key, value);
                }
            } else if (line.startsWith("DEL\t")) {
                String key = line.substring(4);
                liveEntries.remove(key);
            }
        }

        Path compDir = InitDirectory.init(); // workspace//logs//comp
        Path stagedDir = compDir.resolve(resolvedUser); // workspace//logs//comp//user
        Files.createDirectories(stagedDir);

        AppendlyStore compactedStore = new AppendlyStore(stagedDir);
        for (Map.Entry<String, String> entry : liveEntries.entrySet()) {
            compactedStore.put(entry.getKey(), entry.getValue());
        }

        Path stagedLog = stagedDir.resolve("data.log");
        if (Files.exists(stagedLog)) {
            Files.move(stagedLog, currLog, StandardCopyOption.REPLACE_EXISTING);
        }
        deleteDirectoryIfExists(stagedDir);
        stores.remove(resolvedUser);
    }

    public void compact() throws IOException {
        compact(DEFAULT_USER);
    }

    private void deleteDirectoryIfExists(Path dir) throws IOException {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}

package com.appendly;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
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

        AppendlyStore currStore = storeFor(resolvedUser);
        Map<String, String> liveEntries = currStore.readLiveEntries();

        Path compRoot = InitDirectory.init();
        Path stagedDir = compRoot.resolve(resolvedUser);
        Path stagedLog = stagedDir.resolve("data.log");

        Files.createDirectories(stagedDir);

        AppendlyStore compactedStore = new AppendlyStore(stagedDir);
        for (Map.Entry<String, String> entry : liveEntries.entrySet()) {
            compactedStore.put(entry.getKey(), entry.getValue());
        }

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

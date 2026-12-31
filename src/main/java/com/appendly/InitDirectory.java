package com.appendly;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class InitDirectory {
    private static final Path BASE_DIR = Path.of("C:\\AppendlyWorkspace\\logs");
    public static Path init(String user) throws IOException {
        Objects.requireNonNull(user, "user must not be null");

        String safeUser = user.replaceAll("[^a-zA-Z0-9_-]", "_");
        Path dir = BASE_DIR.resolve(safeUser);
        Files.createDirectories(dir);
        return dir;
    }

    public static Path init() throws IOException {
        Path dir = BASE_DIR.resolve("comp");
        Files.createDirectories(dir);
        return dir;
    }
}

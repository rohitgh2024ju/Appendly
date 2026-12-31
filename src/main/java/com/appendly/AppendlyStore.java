package com.appendly;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class AppendlyStore {
    private final Path path;
    private final Map<String, Long> index = new HashMap<>();
    private long nextOffset = 0L;

    AppendlyStore(Path folderPath) throws IOException {
        Objects.requireNonNull(folderPath, "folderPath must not be null");
        this.path = folderPath.resolve("data.log");
        recover();
    }

    private long appendLine(String line) throws IOException {
        long startOffset = this.nextOffset;
        String fullLine = line + System.lineSeparator();
        byte[] bytes = fullLine.getBytes(StandardCharsets.UTF_8);
        try (BufferedWriter writer = Files.newBufferedWriter(
                path,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            writer.write(fullLine);
        }

        this.nextOffset = startOffset + bytes.length;
        return startOffset;
    }

    public void put(String key, String value) throws IOException {
        long startOffset = appendLine("PUT\t" + key + "\t" + value);
        index.put(key, startOffset);

    }

    public String get(String key) throws IOException {
        Long offset = index.get(key);
        if (offset == null || !Files.exists(path)) {
            return null;
        }
        try (RandomAccessFile raf = new RandomAccessFile(path.toFile(), "r")) {
            raf.seek(offset);
            String line = raf.readLine();
            if (line == null || !line.startsWith("PUT\t")) {
                return null;
            }
            int secondTab = line.indexOf('\t', 4);
            return secondTab >= 0 ? line.substring(secondTab + 1) : null;
        }
    }

    private void recover() throws IOException {
        index.clear();
        this.nextOffset = 0L;
        if (!Files.exists(path)) {
            return;
        }
        try (RandomAccessFile raf = new RandomAccessFile(path.toFile(), "r")) {
            while (true) {
                long lineStart = raf.getFilePointer();
                String line = raf.readLine();
                if (line == null) {
                    break;
                }

                if (line.startsWith("PUT\t")) {
                    int secondTab = line.indexOf('\t', 4);
                    if (secondTab >= 0) {
                        String key = line.substring(4, secondTab);
                        index.put(key, lineStart);
                    }
                } else if (line.startsWith("DEL\t")) {
                    String key = line.substring(4);
                    index.remove(key);
                }

                nextOffset = raf.getFilePointer();
            }
        }
    }

    public void delete(String key) throws IOException {
        appendLine("DEL\t" + key);
        index.remove(key);
    }
}

package com.appendly;

import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public class AppendlyStore {
    public static final byte OP_PUT = 1;
    public static final byte OP_DEL = 2;
    private static final int HEADER_BYTES = 1 + Integer.BYTES + Integer.BYTES;

    private final Path logFile;
    private final Map<String, Long> index = new HashMap<>();
    private long nextOffset = 0L;

    public record Record(byte op, String key, String value) {
    }

    AppendlyStore(Path userDir) throws IOException {
        Objects.requireNonNull(userDir, "folderPath must not be null");
        Files.createDirectories(userDir);
        this.logFile = userDir.resolve("data.log");
        if (!Files.exists(this.logFile)) {
            Files.createFile(this.logFile);
        }
        recover();
    }

    private long appendRecord(byte op, String key, String value) throws IOException {
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        byte[] valBytes = (op == OP_PUT) ? value.getBytes(StandardCharsets.UTF_8) : new byte[0];

        long startOffset = this.nextOffset;

        try (RandomAccessFile raf = new RandomAccessFile(logFile.toFile(), "rw")) {
            raf.seek(startOffset);
            raf.writeByte(op);
            raf.writeInt(keyBytes.length);
            raf.writeInt(valBytes.length);
            raf.write(keyBytes);

            if (op == OP_PUT) {
                raf.write(valBytes);
            }
            this.nextOffset = raf.getFilePointer();
        }

        return startOffset;
    }

    private static Record readRecord(RandomAccessFile raf) throws IOException {
        long remaining = raf.length() - raf.getFilePointer();
        if (remaining < HEADER_BYTES) {
            return null;
        }

        byte op = raf.readByte();
        if (op != OP_PUT && op != OP_DEL) {
            return null;
        }

        int keyLen = raf.readInt();
        int valLen = raf.readInt();

        if (keyLen < 0 || valLen < 0) {
            return null;
        }

        long payloadBytes = (long) keyLen + (long) valLen;
        if (payloadBytes > raf.length() - raf.getFilePointer()) {
            return null;
        }

        byte[] keyBytes = new byte[keyLen];
        byte[] valBytes = new byte[valLen];

        try {
            raf.readFully(keyBytes);
            if (valLen > 0) {
                raf.readFully(valBytes);
            }
        } catch (EOFException eof) {
            return null;
        }

        String key = new String(keyBytes, StandardCharsets.UTF_8);
        String value = (op == OP_PUT) ? new String(valBytes, StandardCharsets.UTF_8) : null;
        return new Record(op, key, value);
    }

    public synchronized void put(String key, String value) throws IOException {
        if (key == null) {
            throw new IllegalArgumentException("key can not be null");
        }
        long recordOffset = appendRecord(OP_PUT, key, value == null ? "" : value);
        index.put(key, recordOffset);
    }

    public synchronized String get(String key) throws IOException {
        if (key == null) {
            throw new IllegalArgumentException("key can not be null");
        }

        Long offset = index.get(key);
        if (offset == null) {
            return null;
        }
        try (RandomAccessFile raf = new RandomAccessFile(logFile.toFile(), "r")) {
            raf.seek(offset);
            Record record = readRecord(raf);
            if (record == null || record.op() != OP_PUT) {
                return null;
            }
            return record.value();
        }
    }

    private void recover() throws IOException {
        index.clear();
        this.nextOffset = 0L;

        try (RandomAccessFile raf = new RandomAccessFile(logFile.toFile(), "r")) {
            while (raf.getFilePointer() < raf.length()) {
                long recordStart = raf.getFilePointer();
                Record record = readRecord(raf);
                if (record == null) {
                    this.nextOffset = recordStart;
                    break;
                }
                if (record.op() == OP_PUT) {
                    index.put(record.key(), recordStart);
                } else if (record.op() == OP_DEL) {
                    index.remove(record.key());
                }
                this.nextOffset = raf.getFilePointer();
            }
        }
    }

    public synchronized void delete(String key) throws IOException {
        if (key == null) {
            return;
        }

        appendRecord(OP_DEL, key, "");
        index.remove(key);
    }

    public synchronized Map<String, String> readLiveEntries() throws IOException {
        Map<String, String> liveEntries = new LinkedHashMap<>();
        try (RandomAccessFile raf = new RandomAccessFile(logFile.toFile(), "r")) {
            while (raf.getFilePointer() < raf.length()) {
                Record record = readRecord(raf);
                if (record == null) {
                    break;
                }
                if (record.op() == OP_PUT) {
                    liveEntries.put(record.key(), record.value());
                } else if (record.op() == OP_DEL) {
                    liveEntries.remove(record.key());
                }
            }
        }

        return liveEntries;
    }
}
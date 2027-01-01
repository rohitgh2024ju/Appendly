# Appendly

**Appendly** is a lightweight, multi-user, append-only key-value storage engine built in Java. Inspired by log-structured storage designs (such as Bitcask), it trades in-place edits for sequential disk appends, an in-memory byte-offset index for fast lookups, tombstone-based deletes, and staged log compaction.

> **Version:** `1.0.0` (MVP)

---


## Key Features (v1.0.0)

* **Append-only persistence:** Every write and delete is appended sequentially to `data.log` rather than modifying records in place.
* **Fast point lookups:** An in-memory `Map<String, Long>` maps each live key to its byte offset in `data.log`, enabling direct `RandomAccessFile` seeks instead of full-file scans.
* **Tombstone deletion:** Deletes append a `DEL` record and remove the key from the in-memory index while preserving log integrity until compaction.
* **Startup recovery:** Replaying `data.log` from byte `0` rebuilds the in-memory index and end-of-file offset (`nextOffset`) after restarts.
* **Multi-user isolation:** `AppendlyEngine` routes operations to isolated per-user directories via `InitDirectory` and lazily caches one `AppendlyStore` per user. Unspecified (`null`/blank) users default to `"comp"`.
* **Staged log compaction:** `compact()` replays the live log into a staging directory, drops stale overwrites and tombstones, replaces `data.log`, cleans up the staging folder, and evicts the cached store so stale offsets are never reused.

---


## Architecture

```
Caller (App.java)
   │
   ▼
AppendlyEngine  ──(default user: "comp")──▶ InitDirectory (paths & staging)
   │
   ├── Map<String, AppendlyStore> stores (per-user cache)
   │
   ▼
AppendlyStore
   ├── RAM: Map<String, Long> index  (key -> byte offset in data.log)
   ├── RAM: long nextOffset          (end-of-file byte cursor)
   └── Disk: data.log                (PUT\tkey\tvalue  |  DEL\tkey)
```

## Project Structure


```
   Appendly/
├── src/
│   ├── main/java/com/appendly/
│   │   ├── App.java              # Entry point / usage demo
│   │   ├── AppendlyEngine.java   # Multi-user orchestrator & compaction
│   │   ├── AppendlyStore.java    # Append-only log, RAM index & recover()
│   │   └── InitDirectory.java    # Per-user & compaction staging paths
│   └── test/java/com/appendly/   # Unit & recovery tests (planned)
├── pom.xml
└── README.md
```

## Log format

```
Operation   Format  Example
Write / Overwrite   PUT\t<key>\t<value>     PUT	city Kolkata
Delete (tombstone)  DEL\t<key>     DEL	city
```

## Quick Start (Build & Run)

```
mvn compile
mvn exec:java -Dexec.mainClass="com.appendly.App"
```

## Quick Example

```
package com.appendly;

import java.io.IOException;

public class App {
    public static void main(String[] args) throws IOException {
        AppendlyEngine engine = new AppendlyEngine();

        // Default user ("comp")
        engine.put("city", "Kolkata");
        engine.put("city", "Srinagar");
        System.out.println(engine.get("city")); // Srinagar
        engine.delete("city");
        engine.compact();

        // Explicit user
        engine.put("rohit", "role", "engineer");
        System.out.println(engine.get("rohit", "role")); // engineer
        engine.compact("rohit");
    }
}
```

## Key Limitations
- Encoding & framing: Log writes use UTF-8, while compaction/recovery reads rely on default-charset / RandomAccessFile.readLine() semantics. Keys or values containing tabs (\t) or newlines can break record parsing.

- Single-writer assumption: There is no file locking or thread synchronization yet for concurrent writes.

- Full replay on recovery/compaction: Startup and compaction scan the entire data.log; there are no snapshots or segment files yet.

- OS path defaults: InitDirectory currently targets Windows-style base paths (C:\Appendly\...), and REPLACE_EXISTING file moves are only guaranteed atomic on the same filesystem.


## Roadmap (v1.1 - v1.4)
[x] Enforce explicit UTF-8 across all read/write paths and migrate to length-prefixed record framing.

[x] Add JUnit 5 tests covering overwrites, tombstones, restart recovery, and post-compaction file-size reduction.

[x] Add a simple CLI benchmark comparing log size and lookup latency before vs. after compact().

[ ] Externalize the base data directory via configuration for cross-platform support.

## result
On 5,000 keys (2,500 overwrites, 1,250 deletes), compact() cut data.log from 295.7 KB to 140.0 KB (-52.6%) while keeping average get() latency around ~252–264 µs and cold recovery at 95 ms.
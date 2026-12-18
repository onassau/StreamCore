#!/usr/bin/env python3
"""Local synthetic microbenchmark; not Android, provider, Room or end-to-end performance."""
import sqlite3
import time
import statistics

N = 100_000
BATCH = 256
for cadence in (1, 8):
    totals, counts = [], []
    for _ in range(3):
        db = sqlite3.connect(":memory:")
        db.execute("CREATE TABLE catalog(source TEXT,generation TEXT,id TEXT,kind TEXT,PRIMARY KEY(source,generation,id))")
        db.execute("CREATE INDEX idx ON catalog(source,kind,generation)")
        queries = 0
        count_time = 0.0
        start = time.perf_counter()
        for i in range(0, N, BATCH):
            db.executemany("INSERT OR REPLACE INTO catalog VALUES(?,?,?,?)",
                           [("s", "g", str(j), "MOVIE") for j in range(i, min(i + BATCH, N))])
            if (i // BATCH + 1) % cadence == 0 or i + BATCH >= N:
                t = time.perf_counter()
                count = db.execute("SELECT COUNT(*) FROM catalog WHERE source='s' AND generation='g' AND kind='MOVIE'").fetchone()[0]
                count_time += time.perf_counter() - t
                queries += 1
        assert count == N
        totals.append((time.perf_counter() - start) * 1000)
        counts.append(count_time * 1000)
        db.close()
    print(f"cadence={cadence} queries={queries} count_ms={counts} median={statistics.median(counts):.1f} total_ms={totals}")

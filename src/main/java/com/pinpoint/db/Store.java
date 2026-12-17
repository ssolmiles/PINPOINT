package com.pinpoint.db;

import java.io.IOException;
import java.util.Map;

/**
 * Where the database is kept between runs: the JSON file (default) or MySQL. The {@link Database} keeps everything
 * in memory and hands the store one snapshot after each change, so services never deal with storage.
 *
 * The snapshot is a map: "counters" (next ids) plus one list per collection (users, reports, comments, reactions,
 * notifications, officials, audit), each record as its model's toMap().
 */
public interface Store {
    /** The saved snapshot, or null when nothing has been saved yet. */
    Map<String, Object> load() throws IOException;

    /** Saves the snapshot; all of it or none of it. Throws IllegalStateException when it cannot. */
    void save(Map<String, Object> snapshot);

    /** Called once after loading, with the snapshot as the models re-create it (lets a store skip unchanged rows). */
    default void baseline(Map<String, Object> snapshot) { }

    /** For the start-up log: "JSON file data/pinpoint-db.json" or "MySQL jdbc:mysql://…". */
    String describe();
}

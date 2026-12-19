package sh.pcx.packmerger.merge;

import com.google.gson.JsonObject;
import sh.pcx.packmerger.merge.strategy.MergeContext;
import sh.pcx.packmerger.merge.strategy.MergeStrategy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The in-memory state of one merge pass: every pack file is fed in with
 * {@link #add}, lowest-priority pack first, and {@link #toFiles()} returns the
 * merged result.
 *
 * <p>Rule for one path: the file of the higher-priority pack wins. Paths a
 * {@link MergeStrategy} understands are merged format-aware instead, with the
 * higher-priority pack taking precedence on conflicts. A file in such a path that
 * is not a JSON object cannot be merged; it then replaces everything below it
 * whole, like a plain file, and a valid file above it starts the merge again.</p>
 *
 * <p>Each path lives in exactly one of the two maps, so the outcome does not
 * depend on which map is written out last.</p>
 */
final class MergeAccumulator {

    private final List<MergeStrategy> strategies;
    private final MergeProvenance.Builder provenance;
    private final Consumer<String> warning;
    private final Consumer<String> debug;

    /** Plain files and unparseable files in mergeable paths. */
    private final Map<String, byte[]> rawFiles = new LinkedHashMap<>();
    /** Parsed JSON for paths a merge strategy handles. */
    private final Map<String, JsonObject> jsonFiles = new LinkedHashMap<>();
    /** Mergeable paths whose current top layer is malformed, with the pack it came from. */
    private final Map<String, String> invalidFrom = new LinkedHashMap<>();

    /**
     * @param strategies JSON merge strategies in match order (first match wins)
     * @param provenance receives who contributed and won each path
     * @param warning    console warnings (collisions, invalid JSON)
     * @param debug      debug-level messages
     */
    MergeAccumulator(List<MergeStrategy> strategies, MergeProvenance.Builder provenance,
                     Consumer<String> warning, Consumer<String> debug) {
        this.strategies = strategies;
        this.provenance = provenance;
        this.warning = warning;
        this.debug = debug;
    }

    /**
     * Adds one file of {@code packName}. Call it for every file of a pack before
     * the next pack, and for packs from the lowest to the highest priority.
     *
     * @param path the normalized pack-relative path
     */
    void add(String path, byte[] data, String packName) {
        MergeStrategy strategy = strategyFor(path);
        if (strategy == null) {
            putRaw(path, data, packName);
            return;
        }

        JsonObject incoming = JsonMerger.parseJson(new String(data, StandardCharsets.UTF_8));
        if (incoming == null) {
            boolean hadLower = jsonFiles.remove(path) != null || rawFiles.containsKey(path);
            String msg = "Malformed JSON in mergeable file " + path + " from " + packName
                    + ": it cannot be merged and is used as-is"
                    + (hadLower ? ", replacing the lower-priority versions whole" : "")
                    + "; the client may fail to load it";
            warning.accept(msg);
            putRaw(path, data, packName);
            invalidFrom.put(path, packName);
            provenance.warn(path, msg);
            return;
        }

        // A valid file above an unparseable one starts the merge again from here:
        // what was below the malformed layer stays dropped.
        rawFiles.remove(path);
        String malformedPack = invalidFrom.remove(path);
        if (malformedPack != null) {
            String msg = "Valid " + path + " from " + packName + " replaces the malformed version from "
                    + malformedPack + "; versions below " + malformedPack + " are not merged back in";
            warning.accept(msg);
            provenance.warn(path, msg);
        }
        JsonObject existing = jsonFiles.get(path);
        if (existing == null) {
            jsonFiles.put(path, incoming);
            provenance.record(path, packName, strategy.name(), false);
            return;
        }

        MergeContext ctx = new MergeContext(path, packName, provenance.winnerOf(path),
                msg -> {
                    warning.accept(msg);
                    provenance.warn(path, msg);
                },
                msg -> {
                    debug.accept("Merge note for " + path + ": " + msg);
                    provenance.note(path, msg);
                });
        jsonFiles.put(path, strategy.merge(incoming, existing, ctx));
        provenance.record(path, packName, strategy.name(), true);
        debug.accept("JSON merged (" + strategy.name() + "): " + path);
    }

    /** @return how many distinct paths have been added so far */
    int size() {
        return rawFiles.size() + jsonFiles.size();
    }

    /** @return every merged path with its bytes, merged JSON serialized */
    Map<String, byte[]> toFiles() {
        Map<String, byte[]> out = new LinkedHashMap<>(rawFiles);
        for (Map.Entry<String, JsonObject> e : jsonFiles.entrySet()) {
            out.put(e.getKey(), JsonMerger.toJson(e.getValue()).getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private void putRaw(String path, byte[] data, String packName) {
        // Byte-identical copies are flagged so /pm conflicts does not list them.
        byte[] previous = rawFiles.put(path, data);
        provenance.record(path, packName, null, false, previous != null && Arrays.equals(previous, data));
    }

    private MergeStrategy strategyFor(String path) {
        for (MergeStrategy s : strategies) {
            if (s.matches(path)) return s;
        }
        return null;
    }
}

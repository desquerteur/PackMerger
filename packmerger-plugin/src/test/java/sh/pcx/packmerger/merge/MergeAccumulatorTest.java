package sh.pcx.packmerger.merge;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import sh.pcx.packmerger.merge.strategy.ModelPolicy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Conflict handling and reproducibility of one merge pass, with synthetic packs and
 * the engine's real strategy list: the higher-priority pack wins every path,
 * provenance names the same winner as the output, and identical inputs give an
 * identical zip regardless of the order a pack's files are read in.
 */
class MergeAccumulatorTest {

    private static final String TEXTURE = "assets/minecraft/textures/item/stick.png";
    private static final String LANG = "assets/minecraft/lang/en_us.json";
    private static final String MODEL = "assets/minecraft/models/item/stick.json";

    /** One synthetic pack: name and its files in the order they are read. */
    private record Pack(String name, Map<String, String> files) {
        static Pack of(String name, String... pathsAndContents) {
            Map<String, String> files = new LinkedHashMap<>();
            for (int i = 0; i < pathsAndContents.length; i += 2) files.put(pathsAndContents[i], pathsAndContents[i + 1]);
            return new Pack(name, files);
        }

        Pack shuffled(long seed) {
            List<Map.Entry<String, String>> entries = new ArrayList<>(files.entrySet());
            Collections.shuffle(entries, new Random(seed));
            Map<String, String> out = new LinkedHashMap<>();
            entries.forEach(e -> out.put(e.getKey(), e.getValue()));
            return new Pack(name, out);
        }
    }

    /** Result of a merge: output files, provenance and the console warnings. */
    private record Result(Map<String, byte[]> files, MergeProvenance provenance, List<String> warnings) {
        String text(String path) {
            byte[] b = files.get(path);
            return b == null ? null : new String(b, StandardCharsets.UTF_8);
        }

        JsonObject json(String path) {
            return JsonMerger.parseJson(text(path));
        }

        MergeProvenance.FileRecord record(String path) {
            return provenance.files().get(path);
        }
    }

    /** Merges {@code packs}, given lowest priority first, the way the engine does. */
    private static Result merge(Pack... packs) {
        MergeProvenance.Builder provenance = new MergeProvenance.Builder();
        List<String> warnings = new ArrayList<>();
        MergeAccumulator acc = new MergeAccumulator(
                PackMergeEngine.defaultStrategies(() -> ModelPolicy.WHOLE_FILE), provenance, warnings::add, m -> {});
        List<String> order = new ArrayList<>();
        for (Pack p : packs) {
            order.add(0, p.name());
            p.files().forEach((path, content) -> acc.add(path, content.getBytes(StandardCharsets.UTF_8), p.name()));
        }
        return new Result(acc.toFiles(), provenance.build(order, Instant.EPOCH), warnings);
    }

    private static String zipSha256(Map<String, byte[]> files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        DeterministicZip.write(out, files, 6);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(out.toByteArray()));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    // --- plain files -----------------------------------------------------------

    @Test
    void plainFile_higherPriorityWins_andIsReportedAsConflict() {
        Result r = merge(Pack.of("low", TEXTURE, "low-bytes"), Pack.of("high", TEXTURE, "high-bytes"));

        assertEquals("high-bytes", r.text(TEXTURE));
        assertEquals("high", r.record(TEXTURE).winner());
        assertEquals(List.of("low", "high"), r.record(TEXTURE).contributors());
        assertTrue(r.record(TEXTURE).isConflict());
    }

    @Test
    void plainFile_threePacks_topWins_andAllAreListed() {
        Result r = merge(Pack.of("a", TEXTURE, "a"), Pack.of("b", TEXTURE, "b"), Pack.of("c", TEXTURE, "c"));

        assertEquals("c", r.text(TEXTURE));
        assertEquals("c", r.record(TEXTURE).winner());
        assertEquals(List.of("a", "b", "c"), r.record(TEXTURE).contributors());
    }

    @Test
    void identicalPlainFile_isNotAConflict() {
        Result r = merge(Pack.of("low", TEXTURE, "same"), Pack.of("high", TEXTURE, "same"));

        assertEquals("same", r.text(TEXTURE));
        assertTrue(r.record(TEXTURE).identical());
        assertFalse(r.record(TEXTURE).isConflict());
    }

    // --- mergeable JSON --------------------------------------------------------

    @Test
    void lang_keysAreUnioned_higherPriorityWinsSharedKey() {
        Result r = merge(
                Pack.of("low", LANG, "{\"a\":\"low-a\",\"shared\":\"low\"}"),
                Pack.of("high", LANG, "{\"b\":\"high-b\",\"shared\":\"high\"}"));

        JsonObject lang = r.json(LANG);
        assertEquals("low-a", lang.get("a").getAsString());
        assertEquals("high-b", lang.get("b").getAsString());
        assertEquals("high", lang.get("shared").getAsString());
        assertEquals("high", r.record(LANG).winner());
        assertTrue(r.record(LANG).wasMerged());
    }

    @Test
    void modelCustomModelDataCollision_higherWins_andWarningNamesBothPacks() {
        String low = "{\"parent\":\"item/generated\",\"overrides\":[{\"predicate\":{\"custom_model_data\":1},\"model\":\"low:a\"}]}";
        String high = "{\"parent\":\"item/generated\",\"overrides\":[{\"predicate\":{\"custom_model_data\":1},\"model\":\"high:a\"}]}";
        Result r = merge(Pack.of("low", MODEL, low), Pack.of("high", MODEL, high));

        var overrides = r.json(MODEL).getAsJsonArray("overrides");
        assertEquals(1, overrides.size());
        assertEquals("high:a", overrides.get(0).getAsJsonObject().get("model").getAsString());
        assertTrue(r.record(MODEL).warned());
        assertTrue(r.record(MODEL).isConflict());
        assertEquals(1, r.warnings().size());
        assertTrue(r.warnings().get(0).contains("high") && r.warnings().get(0).contains("low"), r.warnings().get(0));
    }

    // --- unparseable JSON in a mergeable path (regression) ---------------------

    @Test
    void invalidHigherPriorityJson_winsOverValidLowerJson() {
        // Before the fix the lower pack's parsed JSON was written over the higher
        // pack's raw file after the loop, so the lower pack won while provenance
        // named the higher one.
        Result r = merge(Pack.of("low", LANG, "{\"a\":\"low\"}"), Pack.of("high", LANG, "{ broken"));

        assertEquals("{ broken", r.text(LANG));
        assertEquals("high", r.record(LANG).winner());
        assertTrue(r.record(LANG).isConflict());
        assertEquals(1, r.warnings().size(), r.warnings().toString());
        String w = r.warnings().get(0);
        assertTrue(w.contains(LANG) && w.contains("high") && w.contains("Malformed")
                && w.contains("replacing the lower-priority versions"), w);
        assertTrue(r.record(LANG).warned());
    }

    @Test
    void validHigherPriorityJson_winsOverInvalidLowerJson() {
        Result r = merge(Pack.of("low", LANG, "[not an object]"), Pack.of("high", LANG, "{\"a\":\"high\"}"));

        assertEquals("high", r.json(LANG).get("a").getAsString());
        assertEquals("high", r.record(LANG).winner());
        assertEquals(1, r.files().size());
        // The malformed warning is followed by one saying the valid file replaced it.
        assertEquals(2, r.warnings().size(), r.warnings().toString());
        assertTrue(r.warnings().get(1).contains("replaces the malformed version from low"), r.warnings().get(1));
    }

    @Test
    void validJsonAboveInvalidOne_doesNotResurrectContentBelowTheBreak_modelOverrides() {
        String bottom = "{\"parent\":\"item/generated\",\"overrides\":[{\"predicate\":{\"custom_model_data\":1},\"model\":\"bottom:a\"}]}";
        String top = "{\"parent\":\"item/generated\",\"overrides\":[{\"predicate\":{\"custom_model_data\":2},\"model\":\"top:b\"}]}";
        Result r = merge(Pack.of("bottom", MODEL, bottom), Pack.of("middle", MODEL, "not json"), Pack.of("top", MODEL, top));

        var overrides = r.json(MODEL).getAsJsonArray("overrides");
        assertEquals(1, overrides.size(), overrides.toString());
        assertEquals("top:b", overrides.get(0).getAsJsonObject().get("model").getAsString());
        assertEquals("top", r.record(MODEL).winner());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("versions below middle are not merged back in")),
                r.warnings().toString());
    }

    @Test
    void twoMalformedLayers_topMalformedWins() {
        Result r = merge(Pack.of("a", LANG, "{\"a\":1}"), Pack.of("b", LANG, "{ b"), Pack.of("c", LANG, "{ c"));

        assertEquals("{ c", r.text(LANG));
        assertEquals("c", r.record(LANG).winner());
        assertTrue(r.warnings().get(r.warnings().size() - 1).contains("from c"), r.warnings().toString());
    }

    @Test
    void validJsonAboveInvalidOne_startsTheMergeAgain() {
        // The broken middle file replaced everything below it; the top file merges
        // only with what is above the break.
        Result r = merge(
                Pack.of("bottom", LANG, "{\"bottom\":\"x\"}"),
                Pack.of("middle", LANG, "{ broken"),
                Pack.of("top", LANG, "{\"top\":\"y\"}"));

        JsonObject lang = r.json(LANG);
        assertEquals("y", lang.get("top").getAsString());
        assertFalse(lang.has("bottom"));
        assertEquals("top", r.record(LANG).winner());
        assertEquals(List.of("bottom", "middle", "top"), r.record(LANG).contributors());
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("versions below middle are not merged back in")),
                r.warnings().toString());
    }

    // --- reproducibility --------------------------------------------------------

    private static Pack[] samplePacks() {
        return new Pack[] {
                Pack.of("low",
                        TEXTURE, "low-texture",
                        LANG, "{\"a\":\"low\",\"shared\":\"low\"}",
                        MODEL, "{\"parent\":\"item/generated\",\"overrides\":[{\"predicate\":{\"custom_model_data\":1},\"model\":\"low:a\"}]}",
                        "assets/low/textures/only-low.png", "l",
                        "pack.mcmeta", "{\"pack\":{\"pack_format\":104,\"description\":\"low\"}}"),
                Pack.of("high",
                        TEXTURE, "high-texture",
                        LANG, "{\"b\":\"high\",\"shared\":\"high\"}",
                        MODEL, "{\"parent\":\"item/generated\",\"overrides\":[{\"predicate\":{\"custom_model_data\":2},\"model\":\"high:b\"}]}",
                        "assets/high/textures/only-high.png", "h",
                        "pack.mcmeta", "{\"pack\":{\"pack_format\":104,\"description\":\"high\"}}")
        };
    }

    @Test
    void repeatedMerge_ofTheSameInputs_givesTheSameZipBytes() throws IOException {
        String first = zipSha256(merge(samplePacks()).files());
        for (int i = 0; i < 5; i++) {
            assertEquals(first, zipSha256(merge(samplePacks()).files()));
        }
    }

    @Test
    void fileReadOrderInsideAPack_doesNotChangeTheZip() throws IOException {
        // Directory walks have no fixed order; only pack priority may decide a winner.
        Pack[] packs = samplePacks();
        String expected = zipSha256(merge(packs).files());
        for (long seed = 1; seed <= 20; seed++) {
            Result r = merge(packs[0].shuffled(seed), packs[1].shuffled(seed * 31));
            assertEquals(expected, zipSha256(r.files()), "seed " + seed);
            assertEquals("high-texture", r.text(TEXTURE));
        }
    }

    @Test
    void swappingPackPriority_swapsTheWinner() {
        Pack[] packs = samplePacks();
        Result swapped = merge(packs[1], packs[0]);

        assertEquals("low-texture", swapped.text(TEXTURE));
        assertEquals("low", swapped.json(LANG).get("shared").getAsString());
        assertEquals("low", swapped.record(TEXTURE).winner());
    }
}

package io.github.dwwlsm.ticktrim;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.InMemoryCommentedFormat;
import com.electronwill.nightconfig.core.concurrent.SynchronizedConfig;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlWriter;
import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.config.TickTrimConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TickTrimConfigSpecTest {

    @Test
    void commonConfigDefaultsAndRoundTripsWithoutCorrection(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("ticktrim-common.toml");
        CommentedConfig parsed = assertCleanRoundTrip(TickTrimConfig.SPEC, file);

        assertEquals(Boolean.TRUE, parsed.get("dab.enable_dab"));
        assertEquals(Boolean.TRUE, parsed.get("async_separation.enable_async_entity_separation"));
        assertEquals(Boolean.FALSE, parsed.get("diagnostics.debug_log"));
    }

    @Test
    void clientConfigDefaultsAndRoundTripsWithoutCorrection(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("ticktrim-client.toml");
        CommentedConfig parsed = assertCleanRoundTrip(TickTrimClientConfig.SPEC, file);

        assertEquals(Boolean.TRUE, parsed.get("iris_shadow_culling.enable_iris_shadow_culling"));
        assertEquals(Boolean.TRUE, parsed.get("particle_light_cache.enable_particle_light_cache"));
        assertEquals(4, ((Number) parsed.get("particle_light_cache.particle_light_cache_ttl_ticks")).intValue());
    }

    private static CommentedConfig assertCleanRoundTrip(ModConfigSpec spec, Path file) throws IOException {
        SynchronizedConfig generated = new SynchronizedConfig(
                InMemoryCommentedFormat.defaultInstance(),
                LinkedHashMap::new
        );
        generated.bulkCommentedUpdate((Consumer<CommentedConfig>) spec::correct);
        new TomlWriter().write(generated, file, WritingMode.REPLACE_ATOMIC);

        CommentedConfig parsed1 = readToml(file);
        List<String> issues = new ArrayList<>();
        boolean correct1 = spec.isCorrect(parsed1);
        if (!correct1) {
            spec.correct(
                    parsed1,
                    (action, path, oldVal, newVal) -> issues.add("VAL " + action + " " + path + ": " + oldVal + " -> " + newVal),
                    (action, path, oldC, newC) -> issues.add("CMT " + action + " " + path + ": [" + oldC + "] -> [" + newC + "]")
            );
        }
        assertTrue(correct1, "Freshly generated config failed isCorrect(): " + issues);

        // Second write/read pass mimics subsequent NeoForge restarts
        new TomlWriter().write(parsed1, file, WritingMode.REPLACE_ATOMIC);
        CommentedConfig parsed2 = readToml(file);
        assertTrue(spec.isCorrect(parsed2), "Second-boot config read failed isCorrect()");
        return parsed2;
    }

    private static CommentedConfig readToml(Path file) throws IOException {
        SynchronizedConfig parsed = new SynchronizedConfig(TomlFormat.instance(), LinkedHashMap::new);
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            parsed.bulkCommentedUpdate((Consumer<CommentedConfig>) c ->
                    TomlFormat.instance().createParser().parse(reader, c, ParsingMode.REPLACE));
        }
        return parsed;
    }
}

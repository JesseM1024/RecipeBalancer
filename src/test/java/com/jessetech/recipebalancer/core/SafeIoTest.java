package com.jessetech.recipebalancer.core;

import com.jessetech.recipebalancer.core.io.AtomicFiles;
import com.jessetech.recipebalancer.core.io.PropertiesFile;
import com.jessetech.recipebalancer.core.io.ScenarioStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 原子写、损坏 autosave 备份、properties 安全读取的回归测试。 */
class SafeIoTest {

    @TempDir
    Path directory;

    @Test
    void atomicWriteReplacesFileWithoutLeftoverTemp() throws Exception {
        Path target = directory.resolve("a.json");
        AtomicFiles.writeString(target, "first");
        AtomicFiles.writeString(target, "second");

        assertEquals("second", read(target));
        try (java.util.stream.Stream<Path> listing = Files.list(directory)) {
            List<Path> files = listing.collect(java.util.stream.Collectors.toList());
            assertEquals(1, files.size());
            assertEquals("a.json", files.get(0).getFileName().toString());
        }
    }

    @Test
    void atomicWriteCreatesParentDirectories() throws Exception {
        Path target = directory.resolve("deep").resolve("b.txt");
        AtomicFiles.writeString(target, "内容");
        assertEquals("内容", read(target));
    }

    @Test
    void atomicCopyReplacesExistingFile() throws Exception {
        Path source = directory.resolve("source.txt");
        Path target = directory.resolve("target.txt");
        AtomicFiles.writeString(source, "new");
        AtomicFiles.writeString(target, "old");

        AtomicFiles.copy(source, target);
        assertEquals("new", read(target));
        assertEquals("new", read(source));
    }

    @Test
    void quarantineMovesCorruptAutosaveOutOfWorkspaceList() throws Exception {
        ScenarioStore store = new ScenarioStore(directory);
        Path autosave = store.pathFor("autosave");
        byte[] corrupt = "{broken".getBytes(StandardCharsets.UTF_8);
        Files.write(autosave, corrupt);

        Path backup = store.quarantine("autosave");

        assertNotNull(backup);
        assertTrue(Files.isRegularFile(backup));
        String backupName = backup.getFileName().toString();
        assertTrue(backupName.startsWith("autosave.corrupt-"));
        assertTrue(backupName.endsWith(".json.bak"));
        assertArrayEquals(corrupt, Files.readAllBytes(backup));
        assertFalse(store.exists("autosave"));
        assertEquals(0, store.names().size());
    }

    @Test
    void quarantineReturnsNullWhenFileMissing() {
        ScenarioStore store = new ScenarioStore(directory);
        assertNull(store.quarantine("autosave"));
    }

    @Test
    void propertyLoadValid() throws Exception {
        Path file = directory.resolve("ok.properties");
        Files.write(file, "factor_1=1/9/10\n".getBytes(StandardCharsets.UTF_8));

        PropertiesFile.Result result = PropertiesFile.load(file);
        assertNull(result.error());
        assertEquals("1/9/10", result.properties().getProperty("factor_1"));
    }

    @Test
    void propertyLoadMalformedEscapeReportsErrorAndFallsBack() throws Exception {
        Path file = directory.resolve("bad.properties");
        Files.write(file, "factor_1=\\u12\n".getBytes(StandardCharsets.UTF_8));

        PropertiesFile.Result result = PropertiesFile.load(file);
        assertNotNull(result.error());
        assertTrue(result.properties().isEmpty());
    }

    @Test
    void propertyLoadPartialContentIsDiscardedOnFailure() throws Exception {
        Path file = directory.resolve("partial.properties");
        Files.write(file, "factor_1=ok\nfactor_2=\\u12\n".getBytes(StandardCharsets.UTF_8));

        PropertiesFile.Result result = PropertiesFile.load(file);
        assertNotNull(result.error());
        assertTrue(result.properties().isEmpty());
    }

    @Test
    void propertyLoadMissingReturnsEmptyWithoutError() {
        PropertiesFile.Result result = PropertiesFile.load(directory.resolve("missing.properties"));
        assertNull(result.error());
        assertTrue(result.properties().isEmpty());
    }

    private static String read(Path path) throws Exception {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }
}

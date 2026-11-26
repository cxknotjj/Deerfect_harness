package com.dark.javaHarness.memory.mem0;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 旧数据迁移：legacy_id 幂等、空正文跳过、画像文件仅在 mem0 画像为空时导入。
 * spec:002
 */
@ExtendWith(MockitoExtension.class)
class Mem0LegacyMemoryImporterTest {

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private Mem0UserMemoryStore store;
    @Mock
    private Mem0ProfileStore profileStore;

    @TempDir
    Path tempDir;

    private Path profileFile;
    private Mem0LegacyMemoryImporter importer;

    @BeforeEach
    void setUp() {
        profileFile = tempDir.resolve("user-profile.md");
        importer = new Mem0LegacyMemoryImporter(jdbc, store, profileStore, Runnable::run,
                profileFile.toString());
    }

    @Test
    void migrate_writesRowsOnce() {
        when(store.enabled()).thenReturn(true);
        when(store.legacyIds()).thenReturn(Set.of());
        when(profileStore.renderProfile()).thenReturn("");
        when(jdbc.queryForList(anyString())).thenReturn(List.of(
                Map.of("id", 42L, "memory_key", "车牌", "content", "沪A12345",
                        "source", "user", "session_id", "s1",
                        "created_at", Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 0, 0)),
                        "updated_at", Timestamp.valueOf(LocalDateTime.of(2026, 1, 2, 0, 0)))));
        when(store.createExplicitFromLegacy(any(), anyString(), any(), any(), any(), any(),
                any(), any(), eq(42L))).thenReturn("m1");

        int migrated = importer.migrate();

        assertEquals(1, migrated);
        verify(store).createExplicitFromLegacy(eq("车牌"), eq("沪A12345"), eq("user"), eq("s1"),
                any(), any(), any(), any(), eq(42L));
    }

    @Test
    void migrate_skipsAlreadyMigratedLegacyId() {
        when(store.enabled()).thenReturn(true);
        when(store.legacyIds()).thenReturn(Set.of("42"));
        when(profileStore.renderProfile()).thenReturn("");
        when(jdbc.queryForList(anyString())).thenReturn(List.of(
                Map.of("id", 42L, "content", "已迁移")));

        assertEquals(0, importer.migrate());
        verify(store, never()).createExplicitFromLegacy(any(), any(), any(), any(), any(), any(),
                any(), any(), anyLong());
    }

    @Test
    void migrate_skipsBlankContent() {
        when(store.enabled()).thenReturn(true);
        when(store.legacyIds()).thenReturn(Set.of());
        when(profileStore.renderProfile()).thenReturn("");
        when(jdbc.queryForList(anyString())).thenReturn(List.of(Map.of("id", 43L, "content", " ")));

        assertEquals(0, importer.migrate());
    }

    @Test
    void migrate_importsProfileFileOnlyWhenMem0ProfileEmpty() throws Exception {
        when(store.enabled()).thenReturn(true);
        when(store.legacyIds()).thenReturn(Set.of());
        when(profileStore.renderProfile()).thenReturn("");
        when(jdbc.queryForList(anyString())).thenReturn(List.of());
        Files.writeString(profileFile, "- [语言] 中文\n");
        when(profileStore.replaceProfile("- [语言] 中文\n")).thenReturn(true);

        assertEquals(0, importer.migrate());
        verify(profileStore).replaceProfile("- [语言] 中文\n");
    }

    @Test
    void migrate_doesNotOverwriteNonEmptyMem0Profile() {
        when(store.enabled()).thenReturn(true);
        when(store.legacyIds()).thenReturn(Set.of());
        when(profileStore.renderProfile()).thenReturn("- [语言] 英文");
        when(jdbc.queryForList(anyString())).thenReturn(List.of());

        importer.migrate();

        verify(profileStore, never()).replaceProfile(anyString());
    }
}

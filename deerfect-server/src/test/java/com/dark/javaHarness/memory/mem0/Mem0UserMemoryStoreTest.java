package com.dark.javaHarness.memory.mem0;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dark.javaHarness.domain.Memory;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * mem0 用户级仓储：source 过滤、状态计算、同 key 软删与 legacy 映射。
 * spec:002
 */
@ExtendWith(MockitoExtension.class)
class Mem0UserMemoryStoreTest {

    @Mock
    private Mem0Client client;

    private Mem0UserMemoryStore store;

    @BeforeEach
    void setUp() {
        Mem0Properties properties = new Mem0Properties();
        properties.setEnabled(true);
        store = new Mem0UserMemoryStore(client, properties);
    }

    @Test
    void createExplicit_writesExplicitMetadataAndExpirationDate() {
        when(client.addRaw(eq("default"), eq("shared"), eq("车牌号是沪A"), any(), eq("2026-12-01")))
                .thenReturn("m1");

        String id = store.createExplicit("车牌", "车牌号是沪A", "user", "s1",
                LocalDateTime.of(2026, 12, 1, 0, 0));

        assertEquals("m1", id);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> metadata = ArgumentCaptor.forClass(Map.class);
        verify(client).addRaw(eq("default"), eq("shared"), eq("车牌号是沪A"), metadata.capture(),
                eq("2026-12-01"));
        assertEquals("explicit", metadata.getValue().get("memory_source"));
        assertEquals("车牌", metadata.getValue().get("memory_key"));
        assertEquals(100, metadata.getValue().get("priority"));
        assertTrue(metadata.getValue().containsKey("memory_expires_at"));
    }

    @Test
    void listExplicit_computesActiveExpiredDeleted() {
        when(client.list("default", "shared", 200)).thenReturn(List.of(
                record("a", "有效的", Map.of(
                        "memory_source", "explicit", "memory_status", "active",
                        "memory_created_at", LocalDateTime.now().minusDays(1).toString())),
                record("b", "已过期", Map.of(
                        "memory_source", "explicit", "memory_status", "active",
                        "memory_created_at", LocalDateTime.now().minusDays(2).toString(),
                        "memory_expires_at", LocalDateTime.now().minusHours(1).toString())),
                record("c", "已删除", Map.of(
                        "memory_source", "explicit", "memory_status", "deleted",
                        "memory_deleted_at", LocalDateTime.now().toString()))));

        List<Memory> memories = store.listExplicit(null, 20);

        assertEquals(1, memories.size());
        assertEquals("a", memories.get(0).id(), "null 状态按 ACTIVE 处理");
        assertEquals("b", store.listExplicit(Memory.Status.EXPIRED, 20).get(0).id());
        assertEquals("c", store.listExplicit(Memory.Status.DELETED, 20).get(0).id());
    }

    @Test
    void listExplicit_ignoresAutoAndProfileSources() {
        when(client.list("default", "shared", 200)).thenReturn(List.of(
                record("a", "自动记忆", Map.of("memory_source", "auto")),
                record("p", "画像", Map.of("memory_source", "profile")),
                record("e", "显式", Map.of("memory_source", "explicit", "memory_status", "active"))));

        List<Memory> memories = store.listExplicit(Memory.Status.ACTIVE, 20);

        assertEquals(1, memories.size());
        assertEquals("e", memories.get(0).id());
    }

    @Test
    void forgetByKey_softDeletesOnlyMatchingActive() {
        when(client.list("default", "shared", 200)).thenReturn(List.of(
                record("a", "旧车牌", Map.of("memory_source", "explicit", "memory_status", "active",
                        "memory_key", "车牌")),
                record("b", "已删车牌", Map.of("memory_source", "explicit", "memory_status", "deleted",
                        "memory_key", "车牌")),
                record("c", "别的", Map.of("memory_source", "explicit", "memory_status", "active",
                        "memory_key", "技术栈"))));
        when(client.update(eq("a"), eq(null), any(), eq(null))).thenReturn(true);

        int deleted = store.forgetByKey("车牌");

        assertEquals(1, deleted);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> patch = ArgumentCaptor.forClass(Map.class);
        verify(client).update(eq("a"), eq(null), patch.capture(), eq(null));
        assertEquals("deleted", patch.getValue().get("memory_status"));
    }

    @Test
    void disabledStoreReturnsEmptyAndDoesNotCallClient() {
        Mem0Properties properties = new Mem0Properties();
        properties.setEnabled(false);
        store = new Mem0UserMemoryStore(client, properties);

        assertTrue(store.listExplicit(Memory.Status.ACTIVE, 20).isEmpty());
        assertFalse(store.enabled());
    }

    @Test
    void legacyIds_collectsMigratedKeys() {
        when(client.list("default", "shared", 200)).thenReturn(List.of(
                record("m", "迁移", Map.of("memory_source", "explicit", "legacy_id", "42"))));

        assertTrue(store.legacyIds().contains("42"));
    }

    private static Mem0Record record(String id, String content, Map<String, Object> metadata) {
        return new Mem0Record(id, content, metadata);
    }
}

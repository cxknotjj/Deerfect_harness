package com.dark.javaHarness.memory.mem0;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Web 记忆页读取服务：共享作用域、状态判定、时间解析、上限与截断。
 * spec:003
 */
@ExtendWith(MockitoExtension.class)
class Mem0PluginMemoryServiceTest {

    @Mock
    private Mem0Client client;

    private Mem0Properties properties;
    private Mem0PluginMemoryService service;

    @BeforeEach
    void setUp() {
        properties = new Mem0Properties();
        properties.setEnabled(true);
        service = new Mem0PluginMemoryService(client, properties);
    }

    @Test
    void list_disabled_doesNotCallPlugin() {
        properties.setEnabled(false);

        var view = service.list(200);

        assertFalse(view.enabled());
        assertFalse(view.reachable());
        assertTrue(view.items().isEmpty());
        verify(client, org.mockito.Mockito.never())
                .listResult(Mem0UserMemoryStore.SCOPE_USER_ID, Mem0UserMemoryStore.SCOPE_AGENT_ID, 200);
    }

    @Test
    void list_unreachableExposesEmptyState() {
        when(client.listResult(Mem0UserMemoryStore.SCOPE_USER_ID, Mem0UserMemoryStore.SCOPE_AGENT_ID, 200))
                .thenReturn(new Mem0Client.ListResult(false, List.of()));

        var view = service.list(200);

        assertTrue(view.enabled());
        assertFalse(view.reachable());
        assertTrue(view.items().isEmpty());
    }

    @Test
    void list_mapsSourcesStatusesAndMetadata() {
        LocalDateTime now = LocalDateTime.now();
        when(client.listResult(Mem0UserMemoryStore.SCOPE_USER_ID, Mem0UserMemoryStore.SCOPE_AGENT_ID, 200))
                .thenReturn(new Mem0Client.ListResult(true, List.of(
                        new Mem0Record("explicit-1", "车牌沪A", Map.of(
                                "memory_source", "explicit",
                                "memory_key", "车牌",
                                "memory_status", "active",
                                "memory_created_at", now.minusDays(2).toString(),
                                "memory_expires_at", now.plusDays(1).toString(),
                                "session_id", "268")),
                        new Mem0Record("profile-1", "偏好简洁回答", Map.of(
                                "memory_source", "profile",
                                "memory_created_at", now.minusDays(3).toString())),
                        new Mem0Record("expired-1", "过期测试", Map.of(
                                "memory_source", "explicit",
                                "memory_created_at", now.minusDays(1).toString(),
                                "memory_expires_at", now.minusMinutes(1).toString())),
                        new Mem0Record("deleted-1", "已删测试", Map.of(
                                "memory_source", "explicit",
                                "memory_status", "deleted",
                                "memory_deleted_at", now.minusHours(1).toString(),
                                "memory_created_at", now.minusHours(2).toString())))));

        var view = service.list(200);

        assertEquals(4, view.items().size());
        var explicit = view.items().stream().filter(item -> "explicit-1".equals(item.id())).findFirst().orElseThrow();
        var profile = view.items().stream().filter(item -> "profile-1".equals(item.id())).findFirst().orElseThrow();
        var deleted = view.items().stream().filter(item -> "deleted-1".equals(item.id())).findFirst().orElseThrow();
        assertEquals("ACTIVE", explicit.status());
        assertEquals("explicit", explicit.source());
        assertEquals("车牌", explicit.key());
        assertEquals("268", explicit.sessionId());
        assertEquals("profile", profile.source());
        assertEquals("DELETED", deleted.status());
        assertEquals("已删测试", deleted.content());
        assertTrue(view.items().stream().anyMatch(item -> "EXPIRED".equals(item.status())));
        assertNull(profile.expiresAt());
    }

    @Test
    void list_clampsLimitAndFlagsTruncated() {
        List<Mem0Record> many = java.util.stream.IntStream.range(0, 200)
                .mapToObj(i -> new Mem0Record("m" + i, "x", Map.of()))
                .toList();
        when(client.listResult(Mem0UserMemoryStore.SCOPE_USER_ID, Mem0UserMemoryStore.SCOPE_AGENT_ID, 200))
                .thenReturn(new Mem0Client.ListResult(true, many));

        var view = service.list(500);

        assertEquals(200, view.limit());
        assertEquals(200, view.items().size());
        assertTrue(view.truncated());
    }
}

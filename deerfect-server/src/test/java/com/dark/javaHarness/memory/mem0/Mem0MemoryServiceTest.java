package com.dark.javaHarness.memory.mem0;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dark.javaHarness.domain.Memory;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 显式记忆唯一实现：mem0 关闭时明确不可用、同 key 覆盖、参数校验。
 * spec:002
 */
@ExtendWith(MockitoExtension.class)
class Mem0MemoryServiceTest {

    @Mock
    private Mem0UserMemoryStore store;

    private Mem0MemoryService service;

    @BeforeEach
    void setUp() {
        service = new Mem0MemoryService(store);
    }

    @Test
    void remember_disabled_rejectsWithReadableMessage() {
        when(store.enabled()).thenReturn(false);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.remember("车牌号是沪A", "车牌", "user", "s1", null));

        assertTrue(error.getMessage().contains("mem0 未启用"));
        verify(store, never()).createExplicit(any(), any(), any(), any(), any());
    }

    @Test
    void remember_sameKey_softDeletesOldAndCreatesNew() {
        when(store.enabled()).thenReturn(true);
        when(store.countActiveByKey("车牌")).thenReturn(1);
        when(store.forgetByKey("车牌")).thenReturn(1);
        when(store.createExplicit(eq("车牌"), eq("新车牌沪B"), eq("user"), eq("s1"), eq(null)))
                .thenReturn("m-new");

        Memory memory = service.remember("新车牌沪B", "车牌", "user", "s1", null);

        assertEquals("m-new", memory.id());
        assertEquals("车牌", memory.key());
        assertEquals(Memory.Status.ACTIVE, memory.status());
        verify(store).forgetByKey("车牌");
        verify(store).createExplicit("车牌", "新车牌沪B", "user", "s1", null);
    }

    @Test
    void remember_sameKey_softDeleteFailure_abortsWrite() {
        when(store.enabled()).thenReturn(true);
        when(store.countActiveByKey("车牌")).thenReturn(2);
        when(store.forgetByKey("车牌")).thenReturn(1);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.remember("新车牌沪B", "车牌", "user", "s1", null));

        assertTrue(error.getMessage().contains("软删失败"));
        verify(store, never()).createExplicit(any(), any(), any(), any(), any());
    }

    @Test
    void remember_writeFailure_rejects() {
        when(store.enabled()).thenReturn(true);
        when(store.createExplicit(any(), any(), any(), any(), any())).thenReturn(null);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.remember("内容", null, "user", null, null));

        assertTrue(error.getMessage().contains("mem0 写入失败"));
    }

    @Test
    void remember_blankContentOrBadSource_rejected() {
        when(store.enabled()).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> service.remember("  ", null, "user", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.remember("内容", null, "bogus", null, null));
    }

    @Test
    void remember_expiredStatusComputed() {
        when(store.enabled()).thenReturn(true);
        when(store.createExplicit(any(), any(), any(), any(), any())).thenReturn("m1");

        Memory memory = service.remember("临时", null, "cli", null,
                LocalDateTime.now().minusMinutes(1));

        assertEquals(Memory.Status.EXPIRED, memory.status());
    }

    @Test
    void readsDisabled_returnEmptyAndZero() {
        when(store.enabled()).thenReturn(false);

        assertTrue(service.list(Memory.Status.ACTIVE, 20).isEmpty());
        assertTrue(service.activeForInjection().isEmpty());
        assertTrue(service.findActive("m1").isEmpty());
        assertTrue(service.findActiveByKeyword("车牌").isEmpty());
        assertEquals(0, service.countActiveByKey("车牌"));
        assertFalse(service.forget("m1"));
        assertEquals(0, service.forgetByKey("车牌"));
    }

    @Test
    void list_capsAtInjectionLimit() {
        when(store.enabled()).thenReturn(true);
        when(store.listExplicit(Memory.Status.ACTIVE, 20)).thenReturn(List.of());

        service.list(null, 0);

        verify(store).listExplicit(Memory.Status.ACTIVE, 20);
    }
}

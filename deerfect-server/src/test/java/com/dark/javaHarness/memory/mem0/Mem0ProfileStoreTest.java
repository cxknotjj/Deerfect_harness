package com.dark.javaHarness.memory.mem0;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 画像视图渲染与确定性 diff：同 key 更新、缺失新增、消失删除、无 key 旧条目按内容去重。
 * spec:002
 */
@ExtendWith(MockitoExtension.class)
class Mem0ProfileStoreTest {

    @Mock
    private Mem0UserMemoryStore store;

    private Mem0ProfileStore profileStore;

    @BeforeEach
    void setUp() {
        profileStore = new Mem0ProfileStore(store);
    }

    @Test
    void renderProfile_isStableMarkdownView() {
        when(store.listProfile()).thenReturn(List.of(
                record("a", "语言", "中文"),
                record("b", null, "偏好简洁回复"),
                record("c", "技术栈", "Java")));

        String view = profileStore.renderProfile();

        assertEquals("- [语言] 中文\n- 偏好简洁回复\n- [技术栈] Java", view);
    }

    @Test
    void renderProfile_emptyReturnsBlank() {
        when(store.listProfile()).thenReturn(List.of());
        assertEquals("", profileStore.renderProfile());
    }

    @Test
    void replaceProfile_updatesAddsDeletesByKey() {
        when(store.enabled()).thenReturn(true);
        when(store.listProfile()).thenReturn(List.of(
                record("a", "语言", "中文"),
                record("b", "沟通风格", "详细"),
                record("c", null, "无key旧")));
        when(store.updateProfile(eq("a"), eq("语言"), eq("英文"))).thenReturn(true);
        when(store.delete("b")).thenReturn(true);
        when(store.createProfile(eq("城市"), eq("郑州"))).thenReturn("d");
        when(store.createProfile(eq(null), eq("新无key"))).thenReturn("e");

        boolean ok = profileStore.replaceProfile("""
                - [语言] 英文
                - [城市] 郑州
                - 无key旧
                - 新无key
                """);

        assertTrue(ok);
        verify(store).updateProfile("a", "语言", "英文");
        verify(store).delete("b");
        verify(store).createProfile("城市", "郑州");
        verify(store).createProfile(null, "新无key");
        verify(store, never()).delete("c");
    }

    @Test
    void sameKeyDifferentCase_updatesInsteadOfAppending() {
        when(store.enabled()).thenReturn(true);
        when(store.listProfile()).thenReturn(List.of(record("a", "Language", "中文")));
        when(store.updateProfile(eq("a"), eq("language"), eq("英文"))).thenReturn(true);

        assertTrue(profileStore.replaceProfile("- [language] 英文"));
        verify(store).updateProfile("a", "language", "英文");
        verify(store, never()).createProfile(any(), anyString());
    }

    @Test
    void blankProfile_doesNotEraseExisting() {
        when(store.enabled()).thenReturn(true);

        assertFalse(profileStore.replaceProfile("  \n "));
        verify(store, never()).listProfile();
    }

    @Test
    void disabledStore_returnsFalse() {
        when(store.enabled()).thenReturn(false);

        assertFalse(profileStore.replaceProfile("- [语言] 中文"));
        verify(store, never()).createProfile(any(), anyString());
    }

    @Test
    void partialFailure_returnsFalseButKeepsGoing() {
        when(store.enabled()).thenReturn(true);
        when(store.listProfile()).thenReturn(List.of(record("b", "沟通风格", "详细")));
        when(store.delete("b")).thenReturn(false);
        when(store.createProfile(eq("城市"), eq("郑州"))).thenReturn("d");

        boolean ok = profileStore.replaceProfile("- [城市] 郑州");

        assertFalse(ok);
        verify(store).createProfile("城市", "郑州");
    }

    private static Mem0UserMemoryStore.ProfileRecord record(String id, String key, String content) {
        return new Mem0UserMemoryStore.ProfileRecord(id, key, content, LocalDateTime.now());
    }
}

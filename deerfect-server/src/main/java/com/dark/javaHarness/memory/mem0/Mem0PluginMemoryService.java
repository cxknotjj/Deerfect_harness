package com.dark.javaHarness.memory.mem0;

import com.dark.javaHarness.view.Mem0MemoriesView;
import com.dark.javaHarness.view.Mem0MemoryView;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Web「mem0 记忆」页的只读查询：直接读取插件共享作用域原始记录。
 *
 * <p>与显式记忆服务共用 {@link Mem0UserMemoryStore} 的 metadata 键和状态判定，
 * 避免页面与注入链路对「过期/已删除」出现两套口径。
 */
@Service
public class Mem0PluginMemoryService {

    private final Mem0Client client;
    private final Mem0Properties properties;

    public Mem0PluginMemoryService(Mem0Client client, Mem0Properties properties) {
        this.client = client;
        this.properties = properties;
    }

    public Mem0MemoriesView list(int requestedLimit) {
        int limit = Math.min(Math.max(requestedLimit, 1), Mem0UserMemoryStore.MAX_FETCH);
        if (!properties.isEnabled()) {
            return new Mem0MemoriesView(false, false, List.of(), limit, false);
        }
        Mem0Client.ListResult result = client.listResult(
                Mem0UserMemoryStore.SCOPE_USER_ID, Mem0UserMemoryStore.SCOPE_AGENT_ID, limit);
        if (!result.ok()) {
            return new Mem0MemoriesView(true, false, List.of(), limit, false);
        }
        List<Mem0MemoryView> items = result.records().stream()
                .map(this::toView)
                .sorted(Comparator.comparing(Mem0MemoryView::createdAt).reversed()
                        .thenComparing(Mem0MemoryView::id))
                .toList();
        return new Mem0MemoriesView(true, true, items, limit, items.size() >= limit);
    }

    private Mem0MemoryView toView(Mem0Record record) {
        Map<String, Object> metadata = record.metadata() == null ? Map.of() : record.metadata();
        LocalDateTime createdAt = Mem0UserMemoryStore.parseTime(
                metadata.get(Mem0UserMemoryStore.META_CREATED)).orElse(Mem0UserMemoryStore.UNKNOWN_TIME);
        LocalDateTime updatedAt = Mem0UserMemoryStore.parseTime(
                metadata.get(Mem0UserMemoryStore.META_UPDATED)).orElse(null);
        LocalDateTime expiresAt = Mem0UserMemoryStore.parseTime(
                metadata.get(Mem0UserMemoryStore.META_EXPIRES)).orElse(null);
        LocalDateTime deletedAt = Mem0UserMemoryStore.parseTime(
                metadata.get(Mem0UserMemoryStore.META_DELETED)).orElse(null);
        return new Mem0MemoryView(
                record.id(),
                record.content(),
                Mem0UserMemoryStore.text(metadata.get(Mem0UserMemoryStore.META_SOURCE)),
                Mem0UserMemoryStore.text(metadata.get(Mem0UserMemoryStore.META_KEY)),
                Mem0UserMemoryStore.text(metadata.get(Mem0UserMemoryStore.META_ORIGIN)),
                Mem0UserMemoryStore.status(metadata).name(),
                Mem0UserMemoryStore.text(metadata.get(Mem0UserMemoryStore.META_SESSION)),
                createdAt,
                updatedAt,
                expiresAt,
                deletedAt,
                priority(metadata.get(Mem0UserMemoryStore.META_PRIORITY)),
                metadata);
    }

    private static Integer priority(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }
}

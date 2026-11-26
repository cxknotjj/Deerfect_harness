package com.dark.javaHarness.view;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * mem0 插件原始记录在 Web 记忆页上的视图。
 *
 * <p>时间字段来自应用写入的 {@code memory_*} metadata；缺失时为稳定的 1970 占位，
 * 不代表真实创建时间。{@code metadata} 原样透出，供排障查看迁移标识、来源与优先级。
 */
public record Mem0MemoryView(String id, String content, String source, String key, String origin,
                             String status, String sessionId,
                             LocalDateTime createdAt, LocalDateTime updatedAt,
                             LocalDateTime expiresAt, LocalDateTime deletedAt,
                             Integer priority, Map<String, Object> metadata) {
}

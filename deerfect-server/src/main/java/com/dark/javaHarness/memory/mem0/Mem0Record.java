package com.dark.javaHarness.memory.mem0;

import java.util.Map;

/**
 * mem0 原始记录：正文与 metadata 都来自外部服务，字段缺失由 {@link Mem0Client} 在边界归一化。
 */
public record Mem0Record(String id, String content, Map<String, Object> metadata) {
}

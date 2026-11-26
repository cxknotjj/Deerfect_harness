package com.dark.javaHarness.memory.plugin;

/**
 * 记忆检索请求：query 为当前用户消息，memorySource 为可选的来源过滤（explicit/profile/auto）。
 */
public record MemoryQuery(String query, MemoryScope scope, int topK, String memorySource) {
}

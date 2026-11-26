package com.dark.javaHarness.view;

import java.util.List;

/**
 * Web 记忆页读取 mem0 插件的结果。
 *
 * @param enabled   mem0 插件是否启用
 * @param reachable 本次读取是否成功（false 表示插件不可达/响应异常）
 * @param items     记录列表
 * @param limit     本次请求上限（最大 200）
 * @param truncated 返回条数达到上限
 */
public record Mem0MemoriesView(boolean enabled, boolean reachable, List<Mem0MemoryView> items,
                               int limit, boolean truncated) {
}

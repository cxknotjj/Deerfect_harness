package com.dark.javaHarness.controller;

import com.dark.javaHarness.domain.Memory;
import com.dark.javaHarness.memory.mem0.Mem0PluginMemoryService;
import com.dark.javaHarness.service.MemoryService;
import com.dark.javaHarness.view.Mem0MemoriesView;
import com.dark.javaHarness.view.MemoriesView;
import com.dark.javaHarness.view.MemoryCreateRequest;
import com.dark.javaHarness.view.MemoryView;
import java.util.Locale;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 记忆接口（表现层，纯转发）：
 *
 * <p>「记住 / 忘掉 / 查看显式记忆」给 CLI 与管理页使用；`/plugin` 是 Web「mem0 记忆」页
 * 的只读检查入口，直接回显插件共享作用域原始记录。
 *
 * <p>对话内的写入走 {@code remember} 工具（source=user），这里写入的记为 source=manual，
 * 便于在 list 里区分「用户当面说的」与「命令行补录的」。
 */
@RestController
@RequestMapping("/api/memories")
public class MemoryController {

    private final MemoryService memoryService;
    private final Mem0PluginMemoryService pluginMemoryService;

    public MemoryController(MemoryService memoryService, Mem0PluginMemoryService pluginMemoryService) {
        this.memoryService = memoryService;
        this.pluginMemoryService = pluginMemoryService;
    }

    /** mem0 插件记录只读视图：显式+画像、状态与原始 metadata；limit 最大 200 */
    @GetMapping("/plugin")
    public Mem0MemoriesView plugin(@RequestParam(defaultValue = "200") int limit) {
        return pluginMemoryService.list(limit);
    }

    /** 列出记忆：status=active（默认）/ expired / deleted；limit 默认 50 */
    @GetMapping
    public MemoriesView list(@RequestParam(defaultValue = "active") String status,
                             @RequestParam(defaultValue = "50") int limit) {
        Memory.Status target = parseStatus(status);
        return new MemoriesView(memoryService.list(target, limit).stream()
                .map(MemoryController::toView)
                .toList());
    }

    /** 新增一条记忆（content 必填；同 key 软删旧记录后再新增） */
    @PostMapping
    public MemoryView create(@RequestBody MemoryCreateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        Memory memory = memoryService.remember(request.content(), request.key(), "manual", null,
                request.expiresAt());
        return toView(memory);
    }

    /** 软删一条记忆（保留审计，不再注入）；id 为 mem0 字符串标识 */
    @DeleteMapping("/{id}")
    public void delete(@PathVariable String id) {
        if (!memoryService.forget(id)) {
            throw new IllegalArgumentException("记忆不存在或已删除: " + id);
        }
    }

    private static Memory.Status parseStatus(String status) {
        return switch (status == null ? "active" : status.strip().toLowerCase(Locale.ROOT)) {
            case "active", "" -> Memory.Status.ACTIVE;
            case "expired" -> Memory.Status.EXPIRED;
            case "deleted" -> Memory.Status.DELETED;
            default -> throw new IllegalArgumentException("status 只支持 active / expired / deleted");
        };
    }

    private static MemoryView toView(Memory memory) {
        return new MemoryView(memory.id(), memory.key(), memory.content(), memory.source(),
                memory.sessionId(), memory.createdAt(), memory.expiresAt(), memory.status().name());
    }
}

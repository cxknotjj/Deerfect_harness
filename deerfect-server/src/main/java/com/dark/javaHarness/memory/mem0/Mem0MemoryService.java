package com.dark.javaHarness.memory.mem0;

import com.dark.javaHarness.domain.Memory;
import com.dark.javaHarness.service.MemoryService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 显式记忆的 mem0 实现（唯一实现）。
 *
 * <p>mem0 是用户级长期记忆的唯一存储；关闭时 remember 抛可读的
 * {@link IllegalArgumentException}，读方法返回空，不回退 MySQL 或本地文件。
 *
 * <p>同 key 覆盖仍由应用层保证：先软删同 key 的 active 记录，再写新记录；
 * 旧记录留 deleted 审计，不依赖 mem0 的语义去重。
 */
@Service
public class Mem0MemoryService implements MemoryService {

    private static final Logger log = LoggerFactory.getLogger(Mem0MemoryService.class);

    private static final Set<String> SOURCES = Set.of("user", "cli", "manual");

    private final Mem0UserMemoryStore store;

    public Mem0MemoryService(Mem0UserMemoryStore store) {
        this.store = store;
    }

    @Override
    public Memory remember(String content, String key, String source, String sessionId, LocalDateTime expiresAt) {
        if (!store.enabled()) {
            throw new IllegalArgumentException("mem0 未启用，显式记忆不可用；请先开启 app.memory.mem0.enabled");
        }
        String text = normalizeContent(content);
        String normalizedKey = normalizeKey(key);
        String normalizedSource = normalizeSource(source);
        LocalDateTime now = LocalDateTime.now();

        if (normalizedKey != null) {
            int existing = store.countActiveByKey(normalizedKey);
            int replaced = existing == 0 ? 0 : store.forgetByKey(normalizedKey);
            if (replaced < existing) {
                throw new IllegalArgumentException(
                        "同 key 旧记忆软删失败（" + replaced + "/" + existing + "），已中止写入，请检查 mem0 服务");
            }
            if (replaced > 0) {
                log.info("[memory] key='{}' 已有 {} 条有效记忆，按最新覆盖", normalizedKey, replaced);
            }
        }
        String id = store.createExplicit(normalizedKey, text, normalizedSource, sessionId, expiresAt);
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("mem0 写入失败，请检查 mem0 服务与配置");
        }
        log.info("[memory] 已记住 id={} key={} source={}", id, normalizedKey, normalizedSource);
        Memory.Status status = expiresAt != null && !expiresAt.isAfter(now)
                ? Memory.Status.EXPIRED : Memory.Status.ACTIVE;
        return new Memory(id, normalizedKey, text, normalizedSource, sessionId, now, expiresAt, status);
    }

    @Override
    public List<Memory> list(Memory.Status status, int limit) {
        if (!store.enabled()) {
            return List.of();
        }
        Memory.Status target = status == null ? Memory.Status.ACTIVE : status;
        int cap = limit <= 0 ? MAX_INJECTION_ITEMS : Math.min(limit, 200);
        return store.listExplicit(target, cap);
    }

    @Override
    public List<Memory> activeForInjection() {
        return list(Memory.Status.ACTIVE, MAX_INJECTION_ITEMS);
    }

    @Override
    public Optional<Memory> findActive(String id) {
        if (!store.enabled() || id == null || id.isBlank()) {
            return Optional.empty();
        }
        return store.findExplicit(id).filter(memory -> memory.status() == Memory.Status.ACTIVE);
    }

    @Override
    public List<Memory> findActiveByKeyword(String keyword) {
        if (!store.enabled()) {
            return List.of();
        }
        return store.findExplicitByKeyword(keyword);
    }

    @Override
    public int countActiveByKey(String key) {
        return store.enabled() ? store.countActiveByKey(key) : 0;
    }

    @Override
    public boolean forget(String id) {
        return store.enabled() && id != null && !id.isBlank() && store.forget(id);
    }

    @Override
    public int forgetByKey(String key) {
        return store.enabled() ? store.forgetByKey(key) : 0;
    }

    private static String normalizeContent(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("记忆内容不能为空");
        }
        String text = content.strip();
        if (text.length() > MAX_CONTENT_CHARS) {
            throw new IllegalArgumentException(
                    "记忆内容不能超过 " + MAX_CONTENT_CHARS + " 字（当前 " + text.length() + " 字）");
        }
        return text;
    }

    private static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String text = key.strip();
        if (text.length() > MAX_KEY_CHARS) {
            throw new IllegalArgumentException("记忆标签不能超过 " + MAX_KEY_CHARS + " 字（当前 " + text.length() + " 字）");
        }
        return text;
    }

    private static String normalizeSource(String source) {
        if (source == null || source.isBlank()) {
            return "user";
        }
        String text = source.strip().toLowerCase(Locale.ROOT);
        if (!SOURCES.contains(text)) {
            throw new IllegalArgumentException("记忆来源只支持 user / cli / manual");
        }
        return text;
    }
}

package com.dark.javaHarness.memory.mem0;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 旧用户级记忆一次性迁移：MySQL {@code memory} 表 → mem0 explicit；本地画像文件 → mem0 profile。
 *
 * <p>启动就绪后异步执行，不阻塞端口。迁移用 MySQL 主键作为 metadata {@code legacy_id}
 * 去重，重复启动只补缺失；失败只告警，下次启动重试。MySQL 旧行不删除。
 */
@Component
@ConditionalOnProperty(prefix = "app.memory.mem0", name = "enabled", havingValue = "true")
public class Mem0LegacyMemoryImporter {

    private static final Logger log = LoggerFactory.getLogger(Mem0LegacyMemoryImporter.class);

    private final JdbcTemplate jdbc;
    private final Mem0UserMemoryStore store;
    private final Mem0ProfileStore profileStore;
    private final TaskExecutor executor;
    private final String profileFile;

    public Mem0LegacyMemoryImporter(@Qualifier("primaryJdbcTemplate") JdbcTemplate jdbc,
                                    Mem0UserMemoryStore store,
                                    Mem0ProfileStore profileStore,
                                    @Qualifier("applicationTaskExecutor") TaskExecutor executor,
                                    @Value("${app.memory.profile-file:user-profile/user-profile.md}") String profileFile) {
        this.jdbc = jdbc;
        this.store = store;
        this.profileStore = profileStore;
        this.executor = executor;
        this.profileFile = profileFile;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void schedule() {
        executor.execute(this::migrateSafely);
    }

    private void migrateSafely() {
        try {
            int migrated = migrate();
            log.info("[memory-migration] 完成：新增 explicit {} 条", migrated);
        } catch (Exception e) {
            log.warn("[memory-migration] 失败（下次启动重试）：{}: {}",
                    e.getClass().getSimpleName(), e.getMessage());
        }
    }

    /**
     * 同步迁移入口（测试直接调用）。
     *
     * @return 新写入的 explicit 条数
     */
    public int migrate() {
        if (!store.enabled()) {
            return 0;
        }
        Set<String> existing = store.legacyIds();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, memory_key, content, source, session_id, created_at, updated_at,"
                        + " expires_at, deleted_at FROM memory ORDER BY id");
        int migrated = 0;
        for (Map<String, Object> row : rows) {
            String legacyId = text(row.get("id"));
            if (legacyId == null || existing.contains(legacyId)) {
                continue;
            }
            String content = text(row.get("content"));
            if (content == null || content.isBlank()) {
                continue;
            }
            String id = store.createExplicitFromLegacy(
                    text(row.get("memory_key")), content, text(row.get("source")),
                    text(row.get("session_id")), time(row.get("created_at")), time(row.get("updated_at")),
                    time(row.get("expires_at")), time(row.get("deleted_at")), Long.parseLong(legacyId));
            if (id != null) {
                migrated++;
            }
        }
        importProfileIfEmpty();
        return migrated;
    }

    private void importProfileIfEmpty() {
        if (!profileStore.renderProfile().isBlank()) {
            return;
        }
        Path file = Path.of(profileFile);
        if (!Files.exists(file)) {
            return;
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (!text.isBlank() && !profileStore.replaceProfile(text)) {
                log.warn("[memory-migration] 画像文件导入 mem0 失败，保留原文件等待下次重试");
            }
        } catch (Exception e) {
            log.warn("[memory-migration] 读取旧画像文件失败：{}", e.getClass().getSimpleName());
        }
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static LocalDateTime time(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        return null;
    }
}

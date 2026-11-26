package com.dark.javaHarness.memory.mem0;

import com.dark.javaHarness.domain.Memory;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 用户级长期记忆的 mem0 仓储。
 *
 * <p>显式记忆与画像都落在同一组 mem0 记录上，用 metadata 的 {@code memory_source}
 * 区分来源；当前部署是单租户，所以 scope 固定为 {@code default/shared}。
 * 自动对话记忆继续使用会话 creator + Agent，不经过本类。
 *
 * <p>所有状态（active/expired/deleted）都在读取时按 {@code expires_at} 与
 * {@code memory_status} 计算，不维护第三份状态表。
 */
@Component
public class Mem0UserMemoryStore {

    /** 显式记忆来源 */
    public static final String SOURCE_EXPLICIT = "explicit";
    /** 画像偏好来源 */
    public static final String SOURCE_PROFILE = "profile";
    /** 自动对话抽取来源（order 145 只召回这个） */
    public static final String SOURCE_AUTO = "auto";

    static final String SCOPE_USER_ID = "default";
    static final String SCOPE_AGENT_ID = "shared";

    static final String META_SOURCE = "memory_source";
    static final String META_STATUS = "memory_status";
    static final String META_KEY = "memory_key";
    static final String META_ORIGIN = "origin";
    static final String META_PRIORITY = "priority";
    static final String META_EXPIRES = "memory_expires_at";
    static final String META_CREATED = "memory_created_at";
    static final String META_UPDATED = "memory_updated_at";
    static final String META_DELETED = "memory_deleted_at";
    static final String META_SESSION = "session_id";
    static final String META_LEGACY_ID = "legacy_id";

    private static final String STATUS_ACTIVE = "active";
    private static final String STATUS_DELETED = "deleted";

    private static final int PRIORITY_EXPLICIT = 100;
    private static final int PRIORITY_PROFILE = 50;
    static final int MAX_FETCH = 200;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    /** 旧记录被 mem0 丢掉时间字段时的稳定占位，避免每次读取生成新的“当前时间”导致排序漂移 */
    static final LocalDateTime UNKNOWN_TIME = LocalDateTime.of(1970, 1, 1, 0, 0);

    private final Mem0Client client;
    private final Mem0Properties properties;

    public Mem0UserMemoryStore(Mem0Client client, Mem0Properties properties) {
        this.client = client;
        this.properties = properties;
    }

    /** mem0 总开关；关闭时上层返回明确不可用结果 */
    public boolean enabled() {
        return properties.isEnabled();
    }

    // ---------------------------------------------------------------- explicit

    public String createExplicit(String key, String content, String origin, String sessionId,
                                 LocalDateTime expiresAt) {
        return createExplicit(key, content, origin, sessionId, LocalDateTime.now(), LocalDateTime.now(),
                expiresAt, null, null);
    }

    /**
     * 迁移专用：保留旧记录的创建时间、删除状态与 legacy_id。
     */
    public String createExplicitFromLegacy(String key, String content, String origin, String sessionId,
                                           LocalDateTime createdAt, LocalDateTime updatedAt,
                                           LocalDateTime expiresAt, LocalDateTime deletedAt, long legacyId) {
        return createExplicit(key, content, origin, sessionId,
                createdAt == null ? LocalDateTime.now() : createdAt,
                updatedAt == null ? LocalDateTime.now() : updatedAt,
                expiresAt, deletedAt, String.valueOf(legacyId));
    }

    private String createExplicit(String key, String content, String origin, String sessionId,
                                  LocalDateTime createdAt, LocalDateTime updatedAt,
                                  LocalDateTime expiresAt, LocalDateTime deletedAt, String legacyId) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("app", "java-harness");
        metadata.put(META_SOURCE, SOURCE_EXPLICIT);
        metadata.put(META_STATUS, deletedAt == null ? STATUS_ACTIVE : STATUS_DELETED);
        putIfNotNull(metadata, META_KEY, key);
        putIfNotNull(metadata, META_ORIGIN, origin);
        metadata.put(META_PRIORITY, PRIORITY_EXPLICIT);
        putIfNotNull(metadata, META_EXPIRES, formatTime(expiresAt));
        putIfNotNull(metadata, META_CREATED, formatTime(createdAt));
        putIfNotNull(metadata, META_UPDATED, formatTime(updatedAt));
        putIfNotNull(metadata, META_DELETED, formatTime(deletedAt));
        putIfNotNull(metadata, META_SESSION, sessionId);
        putIfNotNull(metadata, META_LEGACY_ID, legacyId);
        return client.addRaw(SCOPE_USER_ID, SCOPE_AGENT_ID, content, metadata, expirationDate(expiresAt));
    }

    public List<Memory> listExplicit(Memory.Status status, int limit) {
        int cap = limit <= 0 ? 20 : Math.min(limit, MAX_FETCH);
        return allExplicit().stream()
                .filter(memory -> targetStatus(memory, status))
                .sorted(Comparator.comparing(Memory::createdAt).reversed()
                        .thenComparing(Memory::id))
                .limit(cap)
                .toList();
    }

    public List<Memory> allExplicit() {
        return records(SOURCE_EXPLICIT).stream()
                .map(this::toMemory)
                .flatMap(Optional::stream)
                .toList();
    }

    /** 已迁移的 MySQL 行 id 集合，用于启动迁移幂等 */
    public Set<String> legacyIds() {
        return records(SOURCE_EXPLICIT).stream()
                .map(record -> metadata(record).get(META_LEGACY_ID))
                .filter(java.util.Objects::nonNull)
                .map(Object::toString)
                .collect(Collectors.toUnmodifiableSet());
    }

    public Optional<Memory> findExplicit(String id) {
        Mem0Record record = client.get(id);
        if (record == null || !SOURCE_EXPLICIT.equals(metadata(record).get(META_SOURCE))) {
            return Optional.empty();
        }
        return toMemory(record);
    }

    public List<Memory> findExplicitByKeyword(String keyword) {
        String kw = keyword == null ? "" : keyword.strip();
        if (kw.isEmpty()) {
            return List.of();
        }
        return allExplicit().stream()
                .filter(memory -> memory.status() == Memory.Status.ACTIVE)
                .filter(memory -> contains(memory.key(), kw) || contains(memory.content(), kw))
                .sorted(Comparator.comparing(Memory::createdAt).reversed()
                        .thenComparing(Memory::id))
                .limit(20)
                .toList();
    }

    public int countActiveByKey(String key) {
        String normalized = key == null ? "" : key.strip();
        if (normalized.isEmpty()) {
            return 0;
        }
        return (int) allExplicit().stream()
                .filter(memory -> memory.status() == Memory.Status.ACTIVE)
                .filter(memory -> normalized.equals(memory.key()))
                .count();
    }

    public boolean forget(String id) {
        if (id == null || id.isBlank() || findExplicit(id).isEmpty()) {
            return false;
        }
        return softDelete(id);
    }

    private boolean softDelete(String id) {
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put(META_STATUS, STATUS_DELETED);
        patch.put(META_DELETED, formatTime(LocalDateTime.now()));
        patch.put(META_UPDATED, formatTime(LocalDateTime.now()));
        return client.update(id, null, patch, null);
    }

    public int forgetByKey(String key) {
        String normalized = key == null ? "" : key.strip();
        if (normalized.isEmpty()) {
            return 0;
        }
        int deleted = 0;
        for (Memory memory : allExplicit()) {
            if (memory.status() == Memory.Status.ACTIVE && normalized.equals(memory.key())
                    && softDelete(memory.id())) {
                deleted++;
            }
        }
        return deleted;
    }

    // ----------------------------------------------------------------- profile

    public List<ProfileRecord> listProfile() {
        return records(SOURCE_PROFILE).stream()
                .map(this::toProfile)
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(ProfileRecord::createdAt)
                        .thenComparing(record -> record.key() == null ? "" : record.key())
                        .thenComparing(ProfileRecord::id))
                .toList();
    }

    public String createProfile(String key, String content) {
        Map<String, Object> metadata = profileMetadata(key);
        return client.addRaw(SCOPE_USER_ID, SCOPE_AGENT_ID, content, metadata, null);
    }

    public boolean updateProfile(String id, String key, String content) {
        Map<String, Object> patch = new LinkedHashMap<>();
        putIfNotNull(patch, META_KEY, key);
        patch.put(META_UPDATED, formatTime(LocalDateTime.now()));
        return client.update(id, content, patch, null);
    }

    public boolean delete(String id) {
        return client.delete(id);
    }

    private Map<String, Object> profileMetadata(String key) {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("app", "java-harness");
        metadata.put(META_SOURCE, SOURCE_PROFILE);
        metadata.put(META_STATUS, STATUS_ACTIVE);
        putIfNotNull(metadata, META_KEY, key);
        metadata.put(META_ORIGIN, SOURCE_PROFILE);
        metadata.put(META_PRIORITY, PRIORITY_PROFILE);
        metadata.put(META_CREATED, formatTime(now));
        metadata.put(META_UPDATED, formatTime(now));
        return metadata;
    }

    // ------------------------------------------------------------------ helper

    private List<Mem0Record> records(String source) {
        if (!enabled()) {
            return List.of();
        }
        return client.list(SCOPE_USER_ID, SCOPE_AGENT_ID, MAX_FETCH).stream()
                .filter(record -> source.equals(metadata(record).get(META_SOURCE)))
                .toList();
    }

    private Optional<Memory> toMemory(Mem0Record record) {
        Map<String, Object> metadata = metadata(record);
        Object source = metadata.get(META_SOURCE);
        if (!SOURCE_EXPLICIT.equals(source) || record.id() == null) {
            return Optional.empty();
        }
        LocalDateTime createdAt = parseTime(metadata.get(META_CREATED)).orElse(UNKNOWN_TIME);
        LocalDateTime expiresAt = parseTime(metadata.get(META_EXPIRES)).orElse(null);
        LocalDateTime deletedAt = parseTime(metadata.get(META_DELETED)).orElse(null);
        String key = text(metadata.get(META_KEY));
        String origin = text(metadata.get(META_ORIGIN));
        String sessionId = text(metadata.get(META_SESSION));
        Memory.Status status = status(metadata);
        return Optional.of(new Memory(record.id(), key, record.content(),
                origin == null ? "user" : origin, sessionId, createdAt, expiresAt, status));
    }

    private Optional<ProfileRecord> toProfile(Mem0Record record) {
        Map<String, Object> metadata = metadata(record);
        if (!SOURCE_PROFILE.equals(metadata.get(META_SOURCE)) || record.id() == null
                || STATUS_DELETED.equals(metadata.get(META_STATUS))) {
            return Optional.empty();
        }
        LocalDateTime createdAt = parseTime(metadata.get(META_CREATED)).orElse(UNKNOWN_TIME);
        return Optional.of(new ProfileRecord(record.id(), text(metadata.get(META_KEY)),
                record.content(), createdAt));
    }

    /** 读取时统一判定状态：删除优先于过期，过期按精确时间而不是日期。 */
    static Memory.Status status(Map<String, Object> metadata) {
        LocalDateTime expiresAt = parseTime(metadata.get(META_EXPIRES)).orElse(null);
        LocalDateTime deletedAt = parseTime(metadata.get(META_DELETED)).orElse(null);
        return deletedAt != null || STATUS_DELETED.equals(metadata.get(META_STATUS))
                ? Memory.Status.DELETED
                : expiresAt != null && !expiresAt.isAfter(LocalDateTime.now())
                ? Memory.Status.EXPIRED : Memory.Status.ACTIVE;
    }

    private static boolean targetStatus(Memory memory, Memory.Status target) {
        return target == null ? memory.status() == Memory.Status.ACTIVE : memory.status() == target;
    }

    private static Map<String, Object> metadata(Mem0Record record) {
        return record.metadata() == null ? Map.of() : record.metadata();
    }

    private static boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    private static void putIfNotNull(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

    private static String formatTime(LocalDateTime time) {
        return time == null ? null : time.toString();
    }

    private static String expirationDate(LocalDateTime time) {
        return time == null ? null : DATE.format(time.toLocalDate());
    }

    static String text(Object value) {
        return value == null ? null : value.toString();
    }

    static Optional<LocalDateTime> parseTime(Object value) {
        if (value == null || value.toString().isBlank()) {
            return Optional.empty();
        }
        String text = value.toString();
        try {
            return Optional.of(LocalDateTime.parse(text));
        } catch (DateTimeParseException ignored) {
            try {
                return Optional.of(OffsetDateTime.parse(text).toLocalDateTime());
            } catch (DateTimeParseException again) {
                return Optional.empty();
            }
        }
    }

    /** 画像条目：key 为空表示旧版无 key 条目 */
    public record ProfileRecord(String id, String key, String content, LocalDateTime createdAt) {
    }
}

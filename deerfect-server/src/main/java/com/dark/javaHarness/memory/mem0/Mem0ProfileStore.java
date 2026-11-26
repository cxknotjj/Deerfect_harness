package com.dark.javaHarness.memory.mem0;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 画像条目的 mem0 持久化与确定性视图渲染。
 *
 * <p>画像仍由 {@code UserProfileService} 用 key 合并；本类只负责把合并结果同步为
 * {@code source=profile} 的 mem0 记录，并按 created_at 升序渲染成稳定的 Markdown 视图。
 * 本地画像文件不再参与运行时读写。
 */
@Component
public class Mem0ProfileStore {

    private static final Pattern ENTRY = Pattern.compile("^-\\s*\\[([^\\]]{1,40})]\\s*(.+)$");

    private final Mem0UserMemoryStore store;

    public Mem0ProfileStore(Mem0UserMemoryStore store) {
        this.store = store;
    }

    /** 从 mem0 profile 条目渲染 Markdown；空画像返回空串 */
    public String renderProfile() {
        List<Mem0UserMemoryStore.ProfileRecord> records = store.listProfile();
        if (records.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Mem0UserMemoryStore.ProfileRecord record : records) {
            if (record.key() == null || record.key().isBlank()) {
                sb.append("- ").append(record.content());
            } else {
                sb.append("- [").append(record.key()).append("] ").append(record.content());
            }
            sb.append('\n');
        }
        return sb.toString().stripTrailing();
    }

    /**
     * 用合并后的画像文本替换 mem0 中的 profile 条目。
     *
     * <p>同 key 更新、缺失新增、消失删除；无 key 旧条目按内容去重。
     * 返回 false 表示至少一个 mem0 操作失败，调用方不推进提炼游标，下轮重试。
     */
    public boolean replaceProfile(String profileText) {
        if (!store.enabled()) {
            return false;
        }
        if (profileText == null || profileText.isBlank()) {
            return false;
        }
        List<Entry> entries = parse(profileText);
        if (entries.isEmpty()) {
            return false;
        }

        Map<String, Mem0UserMemoryStore.ProfileRecord> keyed = new LinkedHashMap<>();
        Map<String, Mem0UserMemoryStore.ProfileRecord> legacy = new LinkedHashMap<>();
        for (Mem0UserMemoryStore.ProfileRecord record : store.listProfile()) {
            if (record.key() == null || record.key().isBlank()) {
                legacy.put(record.content(), record);
            } else {
                keyed.put(normalizeKey(record.key()), record);
            }
        }

        boolean ok = true;
        for (Entry entry : entries) {
            if (entry.key() == null) {
                Mem0UserMemoryStore.ProfileRecord existing = legacy.remove(entry.content());
                if (existing == null && store.createProfile(null, entry.content()) == null) {
                    ok = false;
                }
                continue;
            }
            Mem0UserMemoryStore.ProfileRecord existing = keyed.remove(normalizeKey(entry.key()));
            if (existing == null) {
                if (store.createProfile(entry.key(), entry.content()) == null) {
                    ok = false;
                }
            } else if (!entry.content().equals(existing.content())
                    || !entry.key().equals(existing.key())) {
                if (!store.updateProfile(existing.id(), entry.key(), entry.content())) {
                    ok = false;
                }
            }
        }

        for (Mem0UserMemoryStore.ProfileRecord stale : keyed.values()) {
            if (!store.delete(stale.id())) {
                ok = false;
            }
        }
        for (Mem0UserMemoryStore.ProfileRecord stale : legacy.values()) {
            if (!store.delete(stale.id())) {
                ok = false;
            }
        }
        return ok;
    }

    private static List<Entry> parse(String text) {
        List<Entry> entries = new ArrayList<>();
        for (String raw : text.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            Matcher matcher = ENTRY.matcher(line);
            if (matcher.matches()) {
                entries.add(new Entry(matcher.group(1).trim(), matcher.group(2).trim()));
            } else if (line.startsWith("-")) {
                String content = line.substring(1).trim();
                if (!content.isEmpty()) {
                    entries.add(new Entry(null, content));
                }
            }
        }
        return entries;
    }

    private static String normalizeKey(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }

    private record Entry(String key, String content) {
    }
}

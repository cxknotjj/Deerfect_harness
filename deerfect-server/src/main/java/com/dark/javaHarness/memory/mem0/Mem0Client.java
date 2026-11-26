package com.dark.javaHarness.memory.mem0;

import com.dark.javaHarness.memory.plugin.MemoryHit;
import com.dark.javaHarness.memory.plugin.MemoryQuery;
import com.dark.javaHarness.memory.plugin.MemoryTurn;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * mem0 本地服务的 HTTP 契约与响应归一化。
 *
 * <p>所有外部故障都在本类边界消化：读操作返回空/null，写操作返回 null/false，
 * 由上层决定如何转成用户可读错误。日志不输出记忆正文与 API Key。
 *
 * <p>本类同时承担「mem0 REST 形状」和「应用 metadata 归一化」两件事；如果后续继续膨胀，
 * 先把 REST 传输与 record 解析拆开。
 */
public class Mem0Client {

    private static final Logger log = LoggerFactory.getLogger(Mem0Client.class);

    private static final String PLUGIN = "mem0";

    private final RestClient restClient;
    private final MeterRegistry meters;

    public Mem0Client(RestClient restClient, MeterRegistry meters) {
        this.restClient = restClient;
        this.meters = meters;
    }

    /** 检索相关记忆；失败返回空列表 */
    public List<MemoryHit> search(MemoryQuery query) {
        long start = System.nanoTime();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("query", query.query());
            body.put("user_id", query.scope().userId());
            body.put("agent_id", query.scope().agentName());
            body.put("limit", query.topK());
            if (query.memorySource() != null && !query.memorySource().isBlank()) {
                body.put("memory_source", query.memorySource());
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> root = restClient.post()
                    .uri("/search")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            List<MemoryHit> hits = parseHits(root);
            record("search", hits.isEmpty() ? "empty" : "ok", start);
            log.info("[memory] plugin={} op=search result={} hits={} costMs={}",
                    PLUGIN, hits.isEmpty() ? "empty" : "ok", hits.size(), costMs(start));
            return hits;
        } catch (Exception e) {
            record("search", "error", start);
            log.warn("[memory] plugin={} op=search result=error errorClass={} costMs={}",
                    PLUGIN, e.getClass().getSimpleName(), costMs(start));
            return List.of();
        }
    }

    /** 写入一轮自动对话；失败只记录 */
    public void add(MemoryTurn turn) {
        long start = System.nanoTime();
        try {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("app", "java-harness");
            metadata.put("memory_source", Mem0UserMemoryStore.SOURCE_AUTO);
            metadata.put("turn_id", turn.turnId());
            if (turn.channel() != null && !turn.channel().isBlank()) {
                metadata.put("channel", turn.channel());
            }
            addMessages(turn.scope(), List.of(
                    Map.of("role", "user", "content", turn.userMessage()),
                    Map.of("role", "assistant", "content", turn.assistantReply())),
                    metadata, true, null);
            record("remember", "ok", start);
            log.info("[memory] plugin={} op=remember result=ok turnId={} costMs={}",
                    PLUGIN, turn.turnId(), costMs(start));
        } catch (Exception e) {
            record("remember", "error", start);
            log.warn("[memory] plugin={} op=remember result=error errorClass={} turnId={} costMs={}",
                    PLUGIN, e.getClass().getSimpleName(), turn.turnId(), costMs(start));
        }
    }

    /**
     * 写入一条由代码控制的事实（显式记忆 / 画像），不经过 mem0 二次抽取。
     *
     * @return mem0 id；失败返回 null
     */
    public String addRaw(String userId, String agentId, String content, Map<String, Object> metadata,
                         String expirationDate) {
        long start = System.nanoTime();
        try {
            String id = addMessages(new com.dark.javaHarness.memory.plugin.MemoryScope(userId, agentId, null),
                    List.of(Map.of("role", "user", "content", content)), metadata, false, expirationDate);
            record("rememberRaw", id == null ? "error" : "ok", start);
            log.info("[memory] plugin={} op=rememberRaw result={} costMs={}",
                    PLUGIN, id == null ? "error" : "ok", costMs(start));
            return id;
        } catch (Exception e) {
            record("rememberRaw", "error", start);
            log.warn("[memory] plugin={} op=rememberRaw result=error errorClass={} costMs={}",
                    PLUGIN, e.getClass().getSimpleName(), costMs(start));
            return null;
        }
    }

    /** 列出指定用户/Agent 的记录；失败返回空列表 */
    public List<Mem0Record> list(String userId, String agentId, int limit) {
        return listResult(userId, agentId, limit).records();
    }

    /** 列出记录并保留成功/失败状态，供需要区分「空」与「不可达」的调用方使用 */
    public ListResult listResult(String userId, String agentId, int limit) {
        long start = System.nanoTime();
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> root = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/memories")
                            .queryParam("user_id", userId)
                            .queryParamIfPresent("agent_id", java.util.Optional.ofNullable(agentId))
                            .queryParam("limit", limit)
                            .queryParam("show_expired", true)
                            .build())
                    .retrieve()
                    .body(Map.class);
            List<Mem0Record> records = parseRecords(root);
            record("list", records.isEmpty() ? "empty" : "ok", start);
            log.info("[memory] plugin={} op=list result={} hits={} costMs={}",
                    PLUGIN, records.isEmpty() ? "empty" : "ok", records.size(), costMs(start));
            return new ListResult(true, records);
        } catch (Exception e) {
            record("list", "error", start);
            log.warn("[memory] plugin={} op=list result=error errorClass={} costMs={}",
                    PLUGIN, e.getClass().getSimpleName(), costMs(start));
            return new ListResult(false, List.of());
        }
    }

    /** list 的边界结果：ok=false 表示插件不可达/响应异常，而不是真的没有记录 */
    public record ListResult(boolean ok, List<Mem0Record> records) {
    }

    /** 按 id 取一条；失败或不存在返回 null */
    public Mem0Record get(String id) {
        long start = System.nanoTime();
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> root = restClient.get()
                    .uri("/memories/{id}", id)
                    .retrieve()
                    .body(Map.class);
            Object raw = root == null ? null : root.get("result");
            Mem0Record record = raw instanceof Map<?, ?> row ? parseRecord(row) : null;
            record("get", record == null ? "empty" : "ok", start);
            return record;
        } catch (Exception e) {
            record("get", "error", start);
            log.warn("[memory] plugin={} op=get result=error errorClass={} costMs={}",
                    PLUGIN, e.getClass().getSimpleName(), costMs(start));
            return null;
        }
    }

    /** 更新正文 / metadata / 过期日期；失败返回 false */
    public boolean update(String id, String text, Map<String, Object> metadata, String expirationDate) {
        long start = System.nanoTime();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            if (text != null) {
                body.put("text", text);
            }
            if (metadata != null && !metadata.isEmpty()) {
                body.put("metadata", metadata);
            }
            if (expirationDate != null && !expirationDate.isBlank()) {
                body.put("expiration_date", expirationDate);
            }
            if (body.isEmpty()) {
                return true;
            }
            restClient.patch()
                    .uri("/memories/{id}", id)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            record("update", "ok", start);
            return true;
        } catch (Exception e) {
            record("update", "error", start);
            log.warn("[memory] plugin={} op=update result=error errorClass={} costMs={}",
                    PLUGIN, e.getClass().getSimpleName(), costMs(start));
            return false;
        }
    }

    /** 物理删除；失败返回 false */
    public boolean delete(String id) {
        long start = System.nanoTime();
        try {
            restClient.delete()
                    .uri("/memories/{id}", id)
                    .retrieve()
                    .toBodilessEntity();
            record("delete", "ok", start);
            return true;
        } catch (Exception e) {
            record("delete", "error", start);
            log.warn("[memory] plugin={} op=delete result=error errorClass={} costMs={}",
                    PLUGIN, e.getClass().getSimpleName(), costMs(start));
            return false;
        }
    }

    private String addMessages(com.dark.javaHarness.memory.plugin.MemoryScope scope,
                               List<Map<String, Object>> messages, Map<String, Object> metadata,
                               boolean infer, String expirationDate) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messages", messages);
        body.put("user_id", scope.userId());
        body.put("agent_id", scope.agentName());
        if (scope.sessionId() != null && !scope.sessionId().isBlank()) {
            body.put("run_id", scope.sessionId());
        }
        body.put("metadata", metadata);
        body.put("infer", infer);
        if (expirationDate != null && !expirationDate.isBlank()) {
            body.put("expiration_date", expirationDate);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> root = restClient.post()
                .uri("/memories")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);
        List<Mem0Record> records = parseRecords(root);
        return records.isEmpty() ? null : records.get(0).id();
    }

    private static List<MemoryHit> parseHits(Map<String, Object> root) {
        if (root == null || !(root.get("results") instanceof List<?> results)) {
            return List.of();
        }
        List<MemoryHit> hits = new ArrayList<>();
        for (Object item : results) {
            if (!(item instanceof Map<?, ?> row)) {
                continue;
            }
            Mem0Record record = parseRecord(row);
            if (record == null) {
                continue;
            }
            Double score = row.get("score") instanceof Number number ? number.doubleValue() : null;
            hits.add(new MemoryHit(record.id(), record.content(), score, record.metadata()));
        }
        return List.copyOf(hits);
    }

    private static List<Mem0Record> parseRecords(Map<String, Object> root) {
        if (root == null || !(root.get("results") instanceof List<?> results)) {
            return List.of();
        }
        List<Mem0Record> records = new ArrayList<>();
        for (Object item : results) {
            if (item instanceof Map<?, ?> row) {
                Mem0Record record = parseRecord(row);
                if (record != null) {
                    records.add(record);
                }
            }
        }
        return List.copyOf(records);
    }

    private static Mem0Record parseRecord(Map<?, ?> row) {
        Object memory = row.get("memory");
        if (memory == null || memory.toString().isBlank()) {
            return null;
        }
        Object id = row.get("id");
        Map<String, Object> metadata = new LinkedHashMap<>();
        if (row.get("metadata") instanceof Map<?, ?> raw) {
            for (Map.Entry<?, ?> entry : raw.entrySet()) {
                if (entry.getKey() != null) {
                    metadata.put(entry.getKey().toString(), entry.getValue());
                }
            }
        }
        return new Mem0Record(id == null ? null : id.toString(), memory.toString(),
                java.util.Collections.unmodifiableMap(new LinkedHashMap<>(metadata)));
    }

    /** 指标：调用次数与耗时按 op/result 维度打标签（不携带记忆内容） */
    private void record(String op, String result, long startNanos) {
        meters.counter("harness.memory.plugin.calls", "plugin", PLUGIN, "op", op, "result", result)
                .increment();
        Timer.builder("harness.memory.plugin.latency")
                .tag("plugin", PLUGIN)
                .tag("op", op)
                .register(meters)
                .record(Duration.ofNanos(System.nanoTime() - startNanos));
    }

    private static long costMs(long startNanos) {
        return Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
    }
}

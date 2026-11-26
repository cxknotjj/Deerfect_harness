package com.dark.javaHarness.memory.mem0;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.dark.javaHarness.memory.plugin.MemoryHit;
import com.dark.javaHarness.memory.plugin.MemoryQuery;
import com.dark.javaHarness.memory.plugin.MemoryScope;
import com.dark.javaHarness.memory.plugin.MemoryTurn;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * mem0 OSS REST 契约：路径、鉴权头、请求体、响应解析与失败降级。
 * spec:001
 */
class Mem0ClientTest {

    private static final String BASE = "http://mem0.test";

    private MockRestServiceServer server;
    private SimpleMeterRegistry meters;
    private Mem0Client client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(BASE)
                .defaultHeader("X-API-Key", "m0sk_test");
        server = MockRestServiceServer.bindTo(builder).build();
        meters = new SimpleMeterRegistry();
        client = new Mem0Client(builder.build(), meters);
    }

    @Test
    void searchParsesResults() {
        server.expect(requestTo(BASE + "/search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-API-Key", "m0sk_test"))
                .andExpect(content().json("""
                        {"query":"我叫什么","user_id":"cli","agent_id":"general","limit":5}
                        """))
                .andRespond(withSuccess("""
                        {"results":[{"id":"m1","memory":"用户叫小林","score":0.82}]}
                        """, MediaType.APPLICATION_JSON));

        List<MemoryHit> hits = client.search(query());

        assertEquals(1, hits.size());
        assertEquals("m1", hits.get(0).id());
        assertEquals("用户叫小林", hits.get(0).text());
        assertEquals(0.82, hits.get(0).score());
        assertEquals(1.0, meters.counter("harness.memory.plugin.calls",
                "plugin", "mem0", "op", "search", "result", "ok").count());
        server.verify();
    }

    @Test
    void searchReturnsEmptyOnServerError() {
        server.expect(requestTo(BASE + "/search"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertTrue(client.search(query()).isEmpty());
        server.verify();
    }

    @Test
    void searchReturnsEmptyOnInvalidBody() {
        server.expect(requestTo(BASE + "/search"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        assertTrue(client.search(query()).isEmpty());
        server.verify();
    }

    @Test
    void addPostsTurnMessagesAndMetadata() {
        server.expect(requestTo(BASE + "/memories"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-API-Key", "m0sk_test"))
                .andExpect(content().json("""
                        {
                          "messages":[
                            {"role":"user","content":"我叫小林"},
                            {"role":"assistant","content":"记住了"}
                          ],
                          "user_id":"cli",
                          "agent_id":"general",
                          "run_id":"s1",
                          "metadata":{"app":"java-harness","memory_source":"auto","turn_id":"t1","channel":"cli"}
                        }
                        """))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        client.add(turn());

        server.verify();
    }

    @Test
    void addSwallowsServerError() {
        server.expect(requestTo(BASE + "/memories"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        client.add(turn());

        server.verify();
    }

    @Test
    void searchWithSourceAddsFilter() {
        server.expect(requestTo(BASE + "/search"))
                .andExpect(content().json("""
                        {"query":"我叫什么","user_id":"cli","agent_id":"general","limit":5,"memory_source":"auto"}
                        """))
                .andRespond(withSuccess("""
                        {"results":[]}
                        """, MediaType.APPLICATION_JSON));

        client.search(new MemoryQuery("我叫什么", new MemoryScope("cli", "general", "s1"), 5, "auto"));

        server.verify();
    }

    @Test
    void addRawPostsInferFalseAndExpirationDate() {
        server.expect(requestTo(BASE + "/memories"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "messages":[{"role":"user","content":"车牌号是沪A"}],
                          "user_id":"default",
                          "agent_id":"shared",
                          "metadata":{"memory_source":"explicit","memory_key":"车牌"},
                          "infer":false,
                          "expiration_date":"2026-12-01"
                        }
                        """))
                .andRespond(withSuccess("""
                        {"results":[{"id":"m1","memory":"车牌号是沪A"}]}
                        """, MediaType.APPLICATION_JSON));

        String id = client.addRaw("default", "shared", "车牌号是沪A",
                java.util.Map.of("memory_source", "explicit", "memory_key", "车牌"), "2026-12-01");

        assertEquals("m1", id);
        server.verify();
    }

    @Test
    void listRequestsExpiredRecords() {
        server.expect(requestTo(BASE + "/memories?user_id=default&agent_id=shared&limit=2&show_expired=true"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"results":[{"id":"m1","memory":"x","metadata":{"memory_source":"explicit"}}]}
                        """, MediaType.APPLICATION_JSON));

        List<Mem0Record> records = client.list("default", "shared", 2);

        assertEquals(1, records.size());
        assertEquals("m1", records.get(0).id());
        assertEquals("explicit", records.get(0).metadata().get("memory_source"));
        server.verify();
    }

    @Test
    void getReadsSingleRecord() {
        server.expect(requestTo(BASE + "/memories/m1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"result":{"id":"m1","memory":"x","metadata":{"memory_source":"explicit"}}}
                        """, MediaType.APPLICATION_JSON));

        Mem0Record record = client.get("m1");

        assertEquals("m1", record.id());
        assertEquals("x", record.content());
    }

    @Test
    void updatePatchesTextMetadataAndExpiration() {
        server.expect(requestTo(BASE + "/memories/m1"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(content().json("""
                        {"text":"新内容","metadata":{"memory_key":"车牌"},"expiration_date":"2026-12-01"}
                        """))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertTrue(client.update("m1", "新内容", java.util.Map.of("memory_key", "车牌"), "2026-12-01"));
        server.verify();
    }

    @Test
    void deleteRemovesRecord() {
        server.expect(requestTo(BASE + "/memories/m1"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess());

        assertTrue(client.delete("m1"));
        server.verify();
    }

    private static MemoryQuery query() {
        return new MemoryQuery("我叫什么", new MemoryScope("cli", "general", "s1"), 5, null);
    }

    private static MemoryTurn turn() {
        return new MemoryTurn(new MemoryScope("cli", "general", "s1"),
                "我叫小林", "记住了", "t1", "cli", System.currentTimeMillis());
    }
}

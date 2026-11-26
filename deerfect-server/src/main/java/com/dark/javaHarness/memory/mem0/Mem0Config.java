package com.dark.javaHarness.memory.mem0;

import io.micrometer.core.instrument.MeterRegistry;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * mem0 插件装配：始终创建客户端，保证显式记忆服务有稳定的依赖。
 *
 * <p>是否真正调用由 {@link Mem0Properties#isEnabled()} 控制：关闭时显式记忆服务返回
 * 明确不可用结果，但应用仍能启动。连接/读超时在这里落到 RestClient 的请求工厂。
 *
 * <p>必须使用 JDK HttpClient：默认 {@code SimpleClientHttpRequestFactory} 基于
 * {@code HttpURLConnection}，不支持 PATCH，会让 mem0 的软删（PATCH /memories/{id}）
 * 在客户端直接失败。
 */
@Configuration
public class Mem0Config {

    @Bean
    public Mem0Client mem0Client(Mem0Properties properties, RestClient.Builder builder, MeterRegistry meters) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        RestClient restClient = builder
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader("X-API-Key", properties.getApiKey())
                .build();
        return new Mem0Client(restClient, meters);
    }
}

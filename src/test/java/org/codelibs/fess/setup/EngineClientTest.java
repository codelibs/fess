/*
 * Copyright 2012-2025 CodeLibs Project and the Others.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND,
 * either express or implied. See the License for the specific language
 * governing permissions and limitations under the License.
 */
package org.codelibs.fess.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

public class EngineClientTest {

    private record Answer(int status, String body) {
    }

    private final Deque<Answer> answers = new ArrayDeque<>();

    private final List<String> requests = new ArrayList<>();

    private String authorization;

    private HttpServer server;

    private EngineClient client;

    @BeforeEach
    public void startServer() throws IOException, SetupException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                    + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            final Answer answer = answers.removeFirst();
            final byte[] body = answer.body().getBytes(StandardCharsets.UTF_8);
            final boolean head = "HEAD".equals(exchange.getRequestMethod());
            exchange.sendResponseHeaders(answer.status(), head ? -1 : body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                if (!head) {
                    out.write(body);
                }
            }
        });
        server.start();
        client = new EngineClient("http://127.0.0.1:" + server.getAddress().getPort(), "admin", "pa:ss", null);
    }

    @AfterEach
    public void stopServer() {
        server.stop(0);
    }

    private static String hit(final String id, final String source) {
        return "{\"_id\":\"" + id + "\",\"_seq_no\":7,\"_primary_term\":2,\"_source\":" + source + "}";
    }

    @Test
    public void test_readsEveryPageAndSendsTheCredentials() throws Exception {
        answers.add(new Answer(200, "{\"_scroll_id\":\"s1\",\"hits\":{\"hits\":[" + hit("a", "{\"password\":\"x\\ny\"}") + "]}}"));
        answers.add(new Answer(200, "{\"_scroll_id\":\"s1\",\"hits\":{\"hits\":[" + hit("b", "{}") + "]}}"));
        answers.add(new Answer(200, "{\"_scroll_id\":\"s1\",\"hits\":{\"hits\":[]}}"));
        answers.add(new Answer(200, "{}"));
        final List<Engine.Document> documents = client.documents("fess_config.web_config");
        assertEquals(List.of("a", "b"), documents.stream().map(Engine.Document::id).toList());
        assertEquals("x\ny", documents.get(0).source().get("password"));
        assertEquals("7", documents.get(0).seqNo());
        assertEquals("Basic " + Base64.getEncoder().encodeToString("admin:pa:ss".getBytes(StandardCharsets.UTF_8)), authorization);
        assertTrue(requests.get(0).startsWith("POST /fess_config.web_config/_search?scroll=5m "), requests.get(0));
        assertTrue(requests.get(3).startsWith("DELETE /_search/scroll "), requests.get(3));
    }

    @Test
    public void test_tellsWhetherAnIndexExists() throws Exception {
        answers.add(new Answer(200, ""));
        answers.add(new Answer(404, ""));
        assertTrue(client.exists("fess_config.web_config"));
        assertFalse(client.exists("my_config.web_config"));
        assertTrue(requests.get(0).startsWith("HEAD /fess_config.web_config "), requests.get(0));
    }

    @Test
    public void test_aMissingIndexHasNoDocuments() throws Exception {
        answers.add(new Answer(404, "{\"error\":{\"type\":\"index_not_found_exception\"}}"));
        assertTrue(client.documents("fess_log.favorite_log").isEmpty());
    }

    @Test
    public void test_anUpdateIsConditionalAndEscaped() throws Exception {
        answers.add(new Answer(200, "{}"));
        answers.add(new Answer(409, "{}"));
        final Engine.Document document = new Engine.Document("a/b c", "7", "2", Map.of());
        assertTrue(client.update("i", document, Map.of("handlerParameter", "a=\"1\"\nb=\\")));
        assertFalse(client.update("i", document, Map.of("handlerParameter", "x")));
        assertEquals("POST /i/_update/a%2Fb%20c?if_seq_no=7&if_primary_term=2 {\"doc\":{\"handlerParameter\":\"a=\\\"1\\\"\\nb=\\\\\"}}",
                requests.get(0));
    }

    @Test
    public void test_distinctValuesAreReadPageByPage() throws Exception {
        answers.add(new Answer(200,
                "{\"aggregations\":{\"v\":{\"after_key\":{\"v\":\"b\"},\"buckets\":[{\"key\":{\"v\":\"a\"}},{\"key\":{\"v\":\"b\"}}]}}}"));
        answers.add(new Answer(200, "{\"aggregations\":{\"v\":{\"buckets\":[]}}}"));
        assertEquals(List.of("a", "b"), client.values("i", "userInfoId"));
        assertTrue(requests.get(1).contains("\"after\":{\"v\":\"b\"}"), requests.get(1));
    }

    @Test
    public void test_aRefusedRequestIsAnErrorWithoutTheBody() {
        answers.add(new Answer(401, "secret detail"));
        final SetupException e = assertThrows(SetupException.class, () -> client.documents("i"));
        assertTrue(e.getMessage().contains("HTTP 401"), e.getMessage());
        assertFalse(e.getMessage().contains("secret detail"), e.getMessage());
    }
}

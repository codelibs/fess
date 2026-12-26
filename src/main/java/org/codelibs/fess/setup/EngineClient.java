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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * {@link Engine} over HTTP, with the JDK only.
 *
 * <p>A failure names the request and the status, not the answer, which can quote a stored value.</p>
 */
final class EngineClient implements Engine {

    private static final int PAGE_SIZE = 1000;

    private static final String SCROLL = "5m";

    private final HttpClient client;

    private final String url;

    private final String authorization;

    private record Answer(int status, String body) {
    }

    /**
     * @param url the engine URL, without a trailing slash
     * @param username the user name, empty for an engine that asks for none
     * @param password the password
     * @param certificateAuthorities a PEM file of the certificates to trust, or null for those of the JDK
     * @param err the stream for warnings
     * @throws SetupException if the certificates cannot be read
     */
    EngineClient(final String url, final String username, final String password, final Path certificateAuthorities, final PrintStream err)
            throws SetupException {
        this.url = url;
        this.authorization = username.isEmpty() ? null
                : "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
        final HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10));
        if (certificateAuthorities != null) {
            builder.sslContext(trusting(certificateAuthorities, err));
        }
        this.client = builder.build();
    }

    private static SSLContext trusting(final Path certificateAuthorities, final PrintStream err) throws SetupException {
        try {
            final KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
            store.load(null, null);
            int number = 0;
            for (final Certificate certificate : readCertificates(certificateAuthorities, err)) {
                store.setCertificateEntry("ca" + number++, certificate);
            }
            final TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(store);
            final SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, factory.getTrustManagers(), null);
            return context;
        } catch (final IOException | GeneralSecurityException e) {
            throw new SetupException("Failed to read the certificates in " + certificateAuthorities, e);
        }
    }

    /**
     * Reads the certificates as Fess does: if the file also has other data, such as a private key, the certificates before it are used and
     * a warning says so.
     */
    static Collection<? extends Certificate> readCertificates(final Path file, final PrintStream err)
            throws IOException, CertificateException {
        final byte[] content = Files.readAllBytes(file);
        final CertificateFactory factory = CertificateFactory.getInstance("X.509");
        try {
            return factory.generateCertificates(new ByteArrayInputStream(content));
        } catch (final CertificateException e) {
            final List<Certificate> certificates = new ArrayList<>();
            final InputStream in = new ByteArrayInputStream(content);
            try {
                while (true) {
                    certificates.add(factory.generateCertificate(in));
                }
            } catch (final CertificateException ignored) {
                if (certificates.isEmpty()) {
                    throw e;
                }
            }
            err.println("warning: " + file + " has data other than valid certificates. Only the " + certificates.size()
                    + " certificate(s) before it are used.");
            return certificates;
        }
    }

    /**
     * @throws SetupException if the engine cannot be reached or refuses the user
     */
    void ping() throws SetupException {
        send("GET", "/", null, 200);
    }

    /**
     * @param path the path and query of the request
     * @return the body of the answer
     * @throws SetupException if the engine does not answer with HTTP 200
     */
    String get(final String path) throws SetupException {
        return send("GET", path, null, 200).body();
    }

    @Override
    public boolean exists(final String index) throws SetupException {
        return send("HEAD", "/" + index, null, 200, 404).status() == 200;
    }

    @Override
    public List<Document> documents(final String index) throws SetupException {
        return search(index, Map.of("match_all", Map.of()));
    }

    @Override
    public List<Document> documents(final String index, final String field, final String value) throws SetupException {
        return search(index, Map.of("term", Map.of(field, value)));
    }

    private List<Document> search(final String index, final Map<String, Object> query) throws SetupException {
        final Map<String, Object> request = new LinkedHashMap<>();
        request.put("size", PAGE_SIZE);
        request.put("seq_no_primary_term", Boolean.TRUE);
        request.put("query", query);
        final List<Document> documents = new ArrayList<>();
        Answer answer = send("POST", "/" + index + "/_search?scroll=" + SCROLL, request, 200, 404);
        if (answer.status() == 404) {
            return documents;
        }
        String scrollId = null;
        while (true) {
            final Map<?, ?> body = object(JsonReader.parse(answer.body()));
            scrollId = (String) body.get("_scroll_id");
            final List<?> hits = (List<?>) object(body.get("hits")).get("hits");
            if (hits.isEmpty()) {
                break;
            }
            hits.forEach(hit -> documents.add(document(object(hit))));
            answer = send("POST", "/_search/scroll", Map.of("scroll", SCROLL, "scroll_id", scrollId), 200);
        }
        send("DELETE", "/_search/scroll", Map.of("scroll_id", scrollId), 200, 404);
        return documents;
    }

    @Override
    public List<String> values(final String index, final String field) throws SetupException {
        final List<String> values = new ArrayList<>();
        Object after = null;
        do {
            final Map<String, Object> composite = new LinkedHashMap<>();
            composite.put("size", PAGE_SIZE);
            composite.put("sources", List.of(Map.of("v", Map.of("terms", Map.of("field", field)))));
            if (after != null) {
                composite.put("after", after);
            }
            final Answer answer = send("POST", "/" + index + "/_search",
                    Map.of("size", 0, "aggs", Map.of("v", Map.of("composite", composite))), 200, 404);
            if (answer.status() == 404) {
                break;
            }
            final Map<?, ?> aggregations = object(object(JsonReader.parse(answer.body())).get("aggregations"));
            if (aggregations == null) {
                break;
            }
            final Map<?, ?> result = object(aggregations.get("v"));
            final List<?> buckets = (List<?>) result.get("buckets");
            buckets.forEach(bucket -> values.add((String) object(object(bucket).get("key")).get("v")));
            after = buckets.isEmpty() ? null : result.get("after_key");
        } while (after != null);
        return values;
    }

    @Override
    public Optional<Document> get(final String index, final String id) throws SetupException {
        final Answer answer = send("GET", "/" + index + "/_doc/" + encode(id), null, 200, 404);
        return answer.status() == 404 ? Optional.empty() : Optional.of(document(object(JsonReader.parse(answer.body()))));
    }

    @Override
    public boolean create(final String index, final String id, final Map<String, Object> source) throws SetupException {
        return send("PUT", "/" + index + "/_create/" + encode(id), source, 200, 201, 409).status() != 409;
    }

    @Override
    public boolean update(final String index, final Document document, final Map<String, Object> fields) throws SetupException {
        final String path = "/" + index + "/_update/" + encode(document.id()) + "?if_seq_no=" + document.seqNo() + "&if_primary_term="
                + document.primaryTerm();
        return send("POST", path, Map.of("doc", fields), 200, 409).status() != 409;
    }

    @Override
    public void delete(final String index, final String id) throws SetupException {
        send("DELETE", "/" + index + "/_doc/" + encode(id), null, 200, 404);
    }

    @Override
    public void refresh(final String index) throws SetupException {
        send("POST", "/" + index + "/_refresh", null, 200, 404);
    }

    private Answer send(final String method, final String path, final Object body, final int... expected) throws SetupException {
        try {
            final HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url + path))
                    .method(method,
                            body == null ? HttpRequest.BodyPublishers.noBody()
                                    : HttpRequest.BodyPublishers.ofString(JsonWriter.write(body), StandardCharsets.UTF_8))
                    .header("Content-Type", "application/json");
            if (authorization != null) {
                request.header("Authorization", authorization);
            }
            final HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            for (final int status : expected) {
                if (response.statusCode() == status) {
                    return new Answer(status, response.body());
                }
            }
            throw new SetupException("The search engine answered HTTP " + response.statusCode() + " to " + method + " " + path);
        } catch (final IllegalArgumentException e) {
            throw new SetupException(url + " is not an HTTP URL", e);
        } catch (final IOException e) {
            throw new SetupException(
                    "Failed to reach the search engine at " + url + ". Give its address with --url or SEARCH_ENGINE_HTTP_URL.", e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SetupException("Interrupted while calling " + url, e);
        }
    }

    private static Document document(final Map<?, ?> hit) {
        final Map<String, Object> source = new LinkedHashMap<>();
        object(hit.get("_source")).forEach((key, value) -> source.put((String) key, value));
        return new Document((String) hit.get("_id"), (String) hit.get("_seq_no"), (String) hit.get("_primary_term"), source);
    }

    private static Map<?, ?> object(final Object value) {
        return (Map<?, ?>) value;
    }

    private static String encode(final String id) {
        return URLEncoder.encode(id, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

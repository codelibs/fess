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
package org.codelibs.fess.api.v2;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.curl.CurlException;
import org.codelibs.fesen.client.node.NodeUnavailableException;
import org.codelibs.fesen.opensearch.OpenSearchException;
import org.codelibs.fess.api.v2.handlers.InvalidRequestParameterException;
import org.codelibs.fess.exception.InvalidAccessTokenException;
import org.codelibs.fess.exception.SearchEngineUnavailableException;
import org.codelibs.fess.exception.EnvelopeException;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LocaleUtil;
import org.lastaflute.web.validation.VaMessenger;

import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Writes the unified {@code /api/v2} response envelope.
 *
 * <p>All responses share a common shape:</p>
 *
 * <pre>{@code
 * { "response": { "status": <int>, ...payload-or-error... } }
 * }</pre>
 *
 * <p>{@code status} follows the same convention as the v1 JSON API
 * ({@code 0} = success, {@code 1} = user error, {@code 9} = system error)
 * so existing client SDKs that already branch on this integer continue
 * to work. The {@code version} field is omitted from the envelope because
 * the API version is already encoded in the URL path ({@code /api/v2/...}).</p>
 */
public class V2EnvelopeWriter {

    /** Status value indicating a successful response. */
    public static final int STATUS_OK = 0;

    /** Status value indicating a client-side / user error. */
    public static final int STATUS_USER_ERROR = 1;

    /** Status value indicating an unexpected server-side failure. */
    public static final int STATUS_SYSTEM_ERROR = 9;

    private final ObjectMapper mapper = new ObjectMapper();
    private static final String CONTENT_TYPE = "application/json; charset=UTF-8";

    /**
     * Seconds after which a request the search engine could not take is worth repeating; the
     * {@code Retry-After} of a {@code 503}, which the error page sends as well.
     */
    public static final String RETRY_AFTER_SECONDS = "5";

    /** How many levels of a cause chain are searched for the failure of the search engine. */
    private static final int MAX_CAUSE_DEPTH = 10;

    /**
     * The message of the {@link IOException} that {@link java.net.HttpURLConnection} throws when the
     * connection fails while the request is written ({@code sun.net.www.protocol.http.HttpURLConnection#writeRequests}).
     */
    private static final String REQUEST_WRITE_FAILURE_MESSAGE = "Error writing to server";

    /**
     * The message of the {@link SocketTimeoutException} that the JDK throws when a connection is not made
     * within the connect timeout; a read timeout says "Read timed out".
     */
    private static final String CONNECT_TIMEOUT_MESSAGE = "Connect timed out";

    /**
     * Creates the v2 envelope writer. Registered as the DI component
     * {@code v2EnvelopeWriter} and obtained via
     * {@link org.codelibs.fess.util.ComponentUtil#getV2EnvelopeWriter()}.
     */
    public V2EnvelopeWriter() {
        // default constructor
    }

    /**
     * Reserved keys that the envelope always owns and that a caller-supplied payload must
     * not contain. If a payload map contains the {@code status} key the envelope's integer
     * would be silently overwritten, breaking the wire contract for every client that
     * branches on that field.
     *
     * <p>Call sites that accidentally include these keys represent a programming error, so
     * the method throws {@link IllegalStateException} rather than silently discarding or
     * overriding the value — this surfaces the mistake at development/test time rather than
     * in production.</p>
     */
    private static final java.util.Set<String> RESERVED_KEYS = java.util.Set.of("status");

    /**
     * Writes a successful v2 envelope wrapping the supplied payload.
     *
     * <p>Does not change the HTTP status (defaults to whatever the container set,
     * normally {@code 200 OK}). Sets the response content type to
     * {@code application/json; charset=UTF-8}.</p>
     *
     * <p><strong>Reserved keys:</strong> the payload must not contain the key
     * {@code "status"}; it is owned by the envelope itself. Passing a map that
     * contains that key will throw {@link IllegalStateException} so the mistake is
     * caught at development/test time.</p>
     *
     * @param res the HTTP response to write to
     * @param payload key/value fields to merge into the envelope; {@code null} is treated as empty
     * @throws IOException if writing to the response fails
     * @throws EnvelopeException if {@code payload} contains a reserved envelope key ({@code "status"})
     */
    public void writeSuccess(final HttpServletResponse res, final Map<String, Object> payload) throws IOException {
        if (res.isCommitted()) {
            return;
        }
        // Discard any partial body a handler may have buffered before calling writeSuccess —
        // mirrors the resetBuffer() contract in writeErrorWithDetails so both paths are
        // symmetric and a double-call or early-flush scenario cannot corrupt the envelope.
        res.resetBuffer();
        if (payload != null) {
            for (final String reserved : RESERVED_KEYS) {
                if (payload.containsKey(reserved)) {
                    throw new EnvelopeException(
                            "payload must not contain reserved envelope key '" + reserved + "': use a different key name");
                }
            }
        }
        res.setCharacterEncoding("UTF-8");
        res.setContentType(CONTENT_TYPE);
        final Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("status", STATUS_OK);
        if (payload != null) {
            envelope.putAll(payload);
        }
        final Map<String, Object> root = Map.of("response", envelope);
        mapper.writeValue(res.getWriter(), root);
    }

    /**
     * Writes an error v2 envelope and sets the HTTP status to the code's default.
     *
     * <p>The envelope's integer {@code status} is set to {@link #STATUS_SYSTEM_ERROR}
     * for {@link V2ErrorCode#INTERNAL_ERROR} and {@link #STATUS_USER_ERROR} otherwise.
     * A {@code null} message is normalised to the empty string so the wire shape stays
     * predictable.</p>
     *
     * <p><strong>Buffer reset contract:</strong> when the response is not yet committed,
     * this method calls {@link HttpServletResponse#resetBuffer()} before writing so that
     * any buffered partial body from a streaming handler (e.g. NDJSON, SSE) is discarded.
     * This guarantees the wire response contains ONLY the error envelope and a clean
     * {@code application/json} Content-Type — no hybrid responses.</p>
     *
     * @param res the HTTP response to write to
     * @param code the v2 error code; its default HTTP status is applied to the response
     * @param message a human-readable message safe to expose to API callers
     * @throws IOException if writing to the response fails
     */
    public void writeError(final HttpServletResponse res, final V2ErrorCode code, final String message) throws IOException {
        writeErrorWithDetails(res, code, message, null);
    }

    /**
     * Writes an error envelope whose message is resolved from the application message resources.
     *
     * <p>An exception's own {@code getMessage()} is written for the log, not for the wire.
     * {@code SearchEngineClient} used to put the whole {@code SearchRequestBuilder} dump there, and
     * a handler that forwarded it handed the role filter terms, the {@code _source} allow-list, the
     * internal field names and the per-field boosts to whoever issued the request. Handlers
     * therefore pass the message code the exception was raised with, and only the message a user is
     * meant to read reaches the caller.</p>
     *
     * @param res the HTTP response to write to
     * @param code the v2 error code; its default HTTP status is applied to the response
     * @param locale the caller's locale; {@code null} falls back to English
     * @param messageCode the message code to resolve against {@code fess_message}
     * @throws IOException if writing the envelope fails
     */
    public void writeUserMessageError(final HttpServletResponse res, final V2ErrorCode code, final Locale locale,
            final VaMessenger<FessMessages> messageCode) throws IOException {
        final FessMessages messages = new FessMessages();
        messageCode.message(messages);
        writeError(res, code,
                ComponentUtil.getMessageManager()
                        .toMessageList(locale != null ? LocaleUtil.toBundleLocale(locale) : Locale.ENGLISH, messages)
                        .stream()
                        .collect(Collectors.joining(" ")));
    }

    /**
     * Gets the locale to write the message of a refusal in: the locale of the request when it names one in
     * {@code Accept-Language}, and English otherwise. Without the header the servlet container answers its own
     * default locale, which would make the message depend on the server it runs on.
     *
     * @param request the request that is answered
     * @return the locale of the request, or {@link Locale#ENGLISH} when the request has no {@code Accept-Language}
     */
    public static Locale messageLocale(final HttpServletRequest request) {
        if (StringUtil.isBlank(request.getHeader("Accept-Language"))) {
            return Locale.ENGLISH;
        }
        return request.getLocale();
    }

    /**
     * Writes the {@code invalid_request} envelope for a request parameter that was refused.
     *
     * <p>A refusal that carries a message code is written in the caller's language; the English
     * message of the exception is for the log and is what a refusal without a code is written with.</p>
     *
     * @param res the HTTP response to write to
     * @param cause the refused parameter
     * @param locale the caller's locale; {@code null} falls back to English
     * @throws IOException if writing the envelope fails
     */
    public void writeInvalidRequest(final HttpServletResponse res, final InvalidRequestParameterException cause, final Locale locale)
            throws IOException {
        if (cause.getMessageCode() != null) {
            writeUserMessageError(res, V2ErrorCode.INVALID_REQUEST, locale, cause.getMessageCode());
        } else {
            writeError(res, V2ErrorCode.INVALID_REQUEST, cause.getMessage());
        }
    }

    /**
     * Writes an error v2 envelope with optional structured details.
     *
     * <p>Behaves exactly like {@link #writeError(HttpServletResponse, V2ErrorCode, String)}
     * except that, when {@code details} is non-null, the map is embedded as
     * {@code error.details} so callers can carry structured diagnostics (e.g. the
     * engine snapshot on a {@code service_unavailable} health check) without breaking
     * the canonical envelope shape.</p>
     *
     * <p><strong>Buffer reset contract:</strong> when the response is not yet committed,
     * this method calls {@link HttpServletResponse#resetBuffer()} before writing so any
     * buffered partial body from a streaming handler is discarded.</p>
     *
     * @param res the HTTP response to write to
     * @param code the v2 error code; its default HTTP status is applied to the response
     * @param message a human-readable message safe to expose to API callers
     * @param details optional structured details merged under {@code error.details}; {@code null} omits the key
     * @throws IOException if writing to the response fails
     */
    public void writeErrorWithDetails(final HttpServletResponse res, final V2ErrorCode code, final String message,
            final Map<String, Object> details) throws IOException {
        if (res.isCommitted()) {
            return;
        }
        // Discard any partial body a streaming handler may have buffered (NDJSON / SSE)
        // before failing — otherwise the wire frame becomes a hybrid of pre-error bytes
        // and the JSON envelope. Safe to call on an uncommitted response per servlet spec.
        res.resetBuffer();
        res.setStatus(code.defaultHttpStatus());
        res.setCharacterEncoding("UTF-8");
        res.setContentType(CONTENT_TYPE);
        // Override any Cache-Control that may have been set by an SSE/NDJSON handler before
        // it errored out. The SSE prelude uses `no-cache` which permits revalidation; for
        // an error envelope `no-store` is semantically correct (and equally correct for the
        // non-streaming error path) — the response carries a failure and must not be reused.
        res.setHeader("Cache-Control", "no-store");
        final Map<String, Object> err = new LinkedHashMap<>();
        err.put("code", code.code());
        err.put("message", message == null ? "" : message);
        if (details != null && !details.isEmpty()) {
            err.put("details", details);
        }
        final int statusValue = code.defaultHttpStatus() >= 500 ? STATUS_SYSTEM_ERROR : STATUS_USER_ERROR;
        final Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("status", statusValue);
        envelope.put("error", err);
        final Map<String, Object> root = Map.of("response", envelope);
        mapper.writeValue(res.getWriter(), root);
    }

    /**
     * Convenience method for internal error paths.
     *
     * <p>Safety policy: the cause message is never written to the wire. Instead,
     * it is logged via the caller-supplied logger so the detail is available in
     * server logs without leaking connection strings, stack fragments or other
     * server-internal information to API consumers. If the response is already
     * committed (e.g. SSE or NDJSON handlers that flushed before the failure),
     * the method returns silently to avoid corrupting the in-flight body.</p>
     *
     * <p>Every handler funnels its unexpected failures here, which makes this the one place that
     * can tell the caller's fault from ours. An {@link InvalidAccessTokenException} is the
     * caller's: the request presented an access token that is not registered or has expired.
     * Reporting that as a 500 both misleads the caller and writes a stack trace per request;
     * classifying it here rather than in each handler keeps a handler added later from
     * reintroducing it. The same goes for a search engine that cannot be reached or refuses the
     * request for lack of capacity: that is neither the caller's fault nor an unexpected failure of
     * ours, so it is answered {@code 503 service_unavailable} with {@code Retry-After}, as
     * {@code /api/v2/health} does. {@code /api/v2/search} answers a capacity refusal the same way,
     * but an unreachable engine usually does not reach this method from there: {@code RankFusionProcessor}
     * turns a failure of the main searcher into an empty result marked {@code partial}
     * ({@code createDegradedResponseList}), which is answered {@code 200}. The failure gets here, and
     * is answered {@code 503}, only where rank fusion lets it through, such as a page beyond the fusion
     * window while more than one searcher is registered.</p>
     *
     * @param res the HTTP response to write to
     * @param cause the cause to log (may be null; only logged, never written to wire)
     * @param logger the caller's logger to use for WARN-level logging
     * @param contextTag a brief tag identifying the call site (e.g. "/api/v2/health")
     * @throws IOException if writing the envelope fails
     */
    public void writeInternalError(final HttpServletResponse res, final Throwable cause, final Logger logger, final String contextTag)
            throws IOException {
        if (cause instanceof InvalidAccessTokenException) {
            if (logger.isDebugEnabled()) {
                logger.debug("v2 rejected the access token: {}", contextTag, cause);
            }
            if (res.isCommitted()) {
                return;
            }
            writeError(res, V2ErrorCode.AUTH_REQUIRED, "invalid access token");
            return;
        }
        if (isSearchEngineUnavailable(cause)) {
            // One line per request: the cause is a refused connection or an engine that said it is
            // busy, and a stack trace per request adds nothing to that. The innermost cause goes on the
            // line too, since the engine client's own message only names the URL it could not reach.
            logger.warn("v2 search engine unavailable: {}: {}{}", contextTag, cause, describeRootCause(cause));
            writeSearchEngineUnavailable(res);
            return;
        }
        if (cause != null) {
            logger.warn("v2 internal error: {}", contextTag, cause);
        } else {
            logger.warn("v2 internal error: {}", contextTag);
        }
        if (res.isCommitted()) {
            return;
        }
        writeError(res, V2ErrorCode.INTERNAL_ERROR, "internal error");
    }

    /**
     * Writes the {@code 503 service_unavailable} envelope for a request the search engine could not
     * take, with a {@code Retry-After} header. The message says nothing about the request.
     *
     * @param res the HTTP response to write to
     * @throws IOException if writing the envelope fails
     */
    public void writeSearchEngineUnavailable(final HttpServletResponse res) throws IOException {
        writeSearchEngineUnavailable(res, "search engine is temporarily unable to process the request", null);
    }

    /**
     * Writes the {@code 503 service_unavailable} envelope with a {@code Retry-After} header and the
     * given message and details, for an endpoint that reports the engine state to its caller.
     *
     * @param res the HTTP response to write to
     * @param message the message to write
     * @param details extra details for the envelope's {@code error.details}, or {@code null}
     * @throws IOException if writing the envelope fails
     */
    public void writeSearchEngineUnavailable(final HttpServletResponse res, final String message, final Map<String, Object> details)
            throws IOException {
        if (res.isCommitted()) {
            return;
        }
        res.setHeader("Retry-After", RETRY_AFTER_SECONDS);
        writeErrorWithDetails(res, V2ErrorCode.SERVICE_UNAVAILABLE, message, details);
    }

    /**
     * Tells whether a failure is the search engine being out of reach or out of capacity: all its
     * nodes are unavailable, a request to it could not connect (also within the connect timeout) or its
     * connection was reset or closed before an answer, or it answered 429 or 503.
     *
     * <p>A refused, timed out, reset or closed connection counts only below a {@link CurlException}, the failure
     * of a request through the engine client; the same {@link ConnectException} from another client,
     * such as the one of an LLM provider, says nothing about the search engine. A connection that is
     * accepted and then reset is what a client sees while the engine restarts behind a port that stays
     * open, for example a port published by a container runtime or a load balancer without a backend.</p>
     *
     * <p>When the reset hits while the request is being written, {@link java.net.HttpURLConnection} (the
     * transport of the engine client) does not throw the {@link SocketException}: it writes through a
     * {@link java.io.PrintStream}, which swallows it, and after one retry throws a plain
     * {@link IOException} with the message "Error writing to server". Only that exception and the connect
     * timeout of {@code search_engine.http.connection_timeout}, a {@link SocketTimeoutException} with the
     * message "Connect timed out", count below a {@link CurlException}; other {@link IOException}s, such as
     * a read timeout or a TLS handshake that the peer ends, stay internal errors.</p>
     *
     * @param cause the failure to classify, or {@code null}
     * @return {@code true} when the failure is the search engine being out of reach or out of capacity
     */
    public static boolean isSearchEngineUnavailable(final Throwable cause) {
        boolean inEngineRequest = false;
        Throwable t = cause;
        for (int depth = 0; t != null && depth < MAX_CAUSE_DEPTH; depth++, t = t.getCause()) {
            if (t instanceof SearchEngineUnavailableException || t instanceof NodeUnavailableException) {
                return true;
            }
            if (t instanceof final OpenSearchException e && SearchEngineClient.isCapacityRejection(e)) {
                return true;
            }
            if (t instanceof CurlException) {
                inEngineRequest = true;
            } else if (inEngineRequest && (t instanceof SocketException || t instanceof UnknownHostException || isConnectTimeout(t)
                    || isRequestWriteFailure(t))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Describes the innermost cause of a failure for a one-line log message.
     *
     * @param cause the failure
     * @return {@code " (cause: <innermost cause>)"}, or an empty string when the failure has no cause
     */
    private static String describeRootCause(final Throwable cause) {
        Throwable root = cause;
        for (int depth = 0; depth < MAX_CAUSE_DEPTH && root.getCause() != null && root.getCause() != root; depth++) {
            root = root.getCause();
        }
        return root == cause ? "" : " (cause: " + root + ")";
    }

    /**
     * Tells whether a failure is a connect timeout. The JDK throws the same class for a read timeout, so only
     * the message tells them apart.
     *
     * @param t the failure to check
     * @return {@code true} for a connect timeout
     */
    private static boolean isConnectTimeout(final Throwable t) {
        return t instanceof SocketTimeoutException && CONNECT_TIMEOUT_MESSAGE.equalsIgnoreCase(t.getMessage());
    }

    /**
     * Tells whether a failure is the one {@link java.net.HttpURLConnection} throws when it cannot write the
     * request to the connection: exactly an {@link IOException}, not a subclass, with the message
     * "Error writing to server".
     *
     * @param t the failure to check
     * @return {@code true} for the write failure of {@link java.net.HttpURLConnection}
     */
    private static boolean isRequestWriteFailure(final Throwable t) {
        return t.getClass() == IOException.class && REQUEST_WRITE_FAILURE_MESSAGE.equals(t.getMessage());
    }
}

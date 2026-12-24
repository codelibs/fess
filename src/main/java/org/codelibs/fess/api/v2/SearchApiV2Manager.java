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
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.api.BaseApiManager;
import org.codelibs.fess.api.v2.handlers.CacheHandler;
import org.codelibs.fess.api.v2.handlers.ChatHandler;
import org.codelibs.fess.api.v2.handlers.ChatSessionClearHandler;
import org.codelibs.fess.api.v2.handlers.ChatStreamHandler;
import org.codelibs.fess.api.v2.handlers.ClickHandler;
import org.codelibs.fess.api.v2.handlers.CsrfRequirement;
import org.codelibs.fess.api.v2.handlers.DocumentTagsHandler;
import org.codelibs.fess.api.v2.handlers.ExportSearchHandler;
import org.codelibs.fess.api.v2.handlers.FavoriteGetHandler;
import org.codelibs.fess.api.v2.handlers.FavoritePostHandler;
import org.codelibs.fess.api.v2.handlers.FavoritesListHandler;
import org.codelibs.fess.api.v2.handlers.HealthHandler;
import org.codelibs.fess.api.v2.handlers.LabelsHandler;
import org.codelibs.fess.api.v2.handlers.LoginHandler;
import org.codelibs.fess.api.v2.handlers.LogoutHandler;
import org.codelibs.fess.api.v2.handlers.MeHandler;
import org.codelibs.fess.api.v2.handlers.OriginValidator;
import org.codelibs.fess.api.v2.handlers.PasskeyAccountHandler;
import org.codelibs.fess.api.v2.handlers.PasskeyLoginHandler;
import org.codelibs.fess.api.v2.handlers.PasswordChangeHandler;
import org.codelibs.fess.api.v2.handlers.PopularWordsHandler;
import org.codelibs.fess.api.v2.handlers.RelatedContentHandler;
import org.codelibs.fess.api.v2.handlers.RelatedQueriesHandler;
import org.codelibs.fess.api.v2.handlers.ScrollSearchHandler;
import org.codelibs.fess.api.v2.handlers.SearchHandler;
import org.codelibs.fess.api.v2.handlers.SearchHistoryHandler;
import org.codelibs.fess.api.v2.handlers.SearchSummaryHandler;
import org.codelibs.fess.api.v2.handlers.SimilarDocumentsHandler;
import org.codelibs.fess.api.v2.handlers.SuggestWordsHandler;
import org.codelibs.fess.api.v2.handlers.TagsHandler;
import org.codelibs.fess.api.v2.handlers.UiConfigHandler;
import org.codelibs.fess.app.service.AccessTokenService;
import org.codelibs.fess.app.web.base.login.FessLoginAssist;
import org.codelibs.fess.exception.InvalidAccessTokenException;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.session.SessionStore;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Web API manager for the {@code /api/v2} surface.
 *
 * <p>This manager registers itself under the {@code /api/v2} path prefix and
 * dispatches by sub-path to DI-managed handlers.</p>
 *
 * <p>All responses use {@link V2EnvelopeWriter} so the wire shape stays uniform:
 * a top-level {@code {"response": {...}}} envelope with {@code status} plus
 * either a payload or an {@code error} object.</p>
 */
public class SearchApiV2Manager extends BaseApiManager {

    private static final Logger logger = LogManager.getLogger(SearchApiV2Manager.class);

    // v2 handlers are DI singletons (registered in fess_api.xml) injected by field name.
    // All handlers are stateless and safe to share across concurrent requests; they resolve
    // their per-request collaborators via ComponentUtil. The container injects these fields
    // after construction; unit tests that instantiate this manager directly (e.g.
    // {@code new SearchApiV2Manager()}) must set the handler fields they exercise.

    /** The paths whose unsafe methods change a password, a favorite, a tag or a passkey. */
    private static final Pattern SETTING_CHANGE_PATHS = Pattern.compile("/auth/password|/auth/passkey/register/[^/]+"
            + "|/auth/passkey/[^/]+|/documents/[^/]+/(favorite|tags(/[^/]+)?)|/tags(/[^/]+)?");

    /** Handles {@code GET /api/v2/search}. */
    @Resource
    protected SearchHandler searchHandler;

    /** Handles {@code POST /api/v2/search/summary} (server-sent-event AI summary of the search results). */
    @Resource
    protected SearchSummaryHandler searchSummaryHandler;

    /** Handles {@code GET /api/v2/documents/all} (scroll over all matching documents). */
    @Resource
    protected ScrollSearchHandler scrollSearchHandler;

    /** Handles {@code GET /api/v2/documents/export} (CSV/JSON download of the matching documents). */
    @Resource
    protected ExportSearchHandler exportSearchHandler;

    /** Handles {@code GET /api/v2/documents/{id}/similar} (documents whose content resembles a document). */
    @Resource
    protected SimilarDocumentsHandler similarDocumentsHandler;

    /** Handles {@code GET /api/v2/documents/{id}/favorite} (read favorite state). */
    @Resource
    protected FavoriteGetHandler favoriteGetHandler;

    /** Handles {@code POST /api/v2/documents/{id}/favorite} (toggle favorite state). */
    @Resource
    protected FavoritePostHandler favoritePostHandler;

    /** Handles {@code GET/POST /api/v2/tags} and {@code PUT/DELETE /api/v2/tags/{id}} (the caller's own tags). */
    @Resource
    protected TagsHandler tagsHandler;

    /** Handles {@code GET/POST /api/v2/documents/{id}/tags} and {@code DELETE /api/v2/documents/{id}/tags/{tagId}}. */
    @Resource
    protected DocumentTagsHandler documentTagsHandler;

    /** Handles {@code GET /api/v2/favorites} (list favorited doc ids in a previously issued search result). */
    @Resource
    protected FavoritesListHandler favoritesListHandler;

    /** Handles {@code GET /api/v2/search-history} (recent searches of the logged-in user). */
    @Resource
    protected SearchHistoryHandler searchHistoryHandler;

    /** Handles {@code GET /api/v2/auth/me} (current authenticated user). */
    @Resource
    protected MeHandler meHandler;

    /** Handles {@code POST /api/v2/auth/logout}. */
    @Resource
    protected LogoutHandler logoutHandler;

    /** Handles {@code POST /api/v2/auth/password} (change the current user's password). */
    @Resource
    protected PasswordChangeHandler passwordChangeHandler;

    /** Handles {@code GET /api/v2/ui/config} (SPA bootstrap configuration). */
    @Resource
    protected UiConfigHandler uiConfigHandler;

    /** Handles {@code POST /api/v2/click} (click-through logging). */
    @Resource
    protected ClickHandler clickHandler;

    /** Handles {@code POST /api/v2/chat} (single-shot chat completion). */
    @Resource
    protected ChatHandler chatHandler;

    /** Handles {@code POST /api/v2/chat/stream} (server-sent-event chat stream). */
    @Resource
    protected ChatStreamHandler chatStreamHandler;

    /** Handles {@code DELETE /api/v2/chat/sessions/{session_id}} (clear a chat session). */
    @Resource
    protected ChatSessionClearHandler chatSessionClearHandler;

    /** Handles {@code GET /api/v2/cache/{id}} (cached document content). */
    @Resource
    protected CacheHandler cacheHandler;

    /** Handles {@code GET /api/v2/health}. */
    @Resource
    protected HealthHandler healthHandler;

    /** Handles {@code GET /api/v2/suggest-words}. */
    @Resource
    protected SuggestWordsHandler suggestWordsHandler;

    /** Handles {@code GET /api/v2/labels}. */
    @Resource
    protected LabelsHandler labelsHandler;

    /** Handles {@code GET /api/v2/popular-words}. */
    @Resource
    protected PopularWordsHandler popularWordsHandler;

    /** Handles {@code POST /api/v2/auth/login}. */
    @Resource
    protected LoginHandler loginHandler;

    /** Handles {@code POST /api/v2/auth/passkey/login/options} and {@code POST /api/v2/auth/passkey/login/verify}. */
    @Resource
    protected PasskeyLoginHandler passkeyLoginHandler;

    /**
     * Handles the passkeys of the signed-in user: {@code POST /api/v2/auth/passkey/register/options},
     * {@code POST /api/v2/auth/passkey/register/verify}, {@code GET /api/v2/auth/passkey} and
     * {@code DELETE /api/v2/auth/passkey/{id}}.
     */
    @Resource
    protected PasskeyAccountHandler passkeyAccountHandler;

    /** Handles {@code GET /api/v2/related-queries} (related query suggestions). */
    @Resource
    protected RelatedQueriesHandler relatedQueriesHandler;

    /** Handles {@code GET /api/v2/related-content} (related HTML content). */
    @Resource
    protected RelatedContentHandler relatedContentHandler;

    /** Validates the request origin for the baseline CSRF Origin layer (unsafe methods). */
    @Resource
    protected OriginValidator originValidator;

    /**
     * Constructor — pins the path prefix to {@code /api/v2}.
     */
    public SearchApiV2Manager() {
        setPathPrefix("/api/v2");
    }

    /**
     * Registers this manager with the global {@link org.codelibs.fess.api.WebApiManagerFactory}
     * once Lasta DI finishes injecting dependencies.
     */
    @PostConstruct
    public void register() {
        if (logger.isInfoEnabled()) {
            logger.info("Loaded {}", this.getClass().getSimpleName());
        }
        ComponentUtil.getWebApiManagerFactory().add(this);
    }

    @Override
    public boolean matches(final HttpServletRequest request) {
        if (!ComponentUtil.getFessConfig().isWebApiJson()) {
            return false;
        }
        final String servletPath = request.getServletPath();
        return servletPath != null && (servletPath.equals(pathPrefix) || servletPath.startsWith(pathPrefix + "/"));
    }

    /**
     * {@inheritDoc}
     *
     * <p>Some endpoints stay open to a session that must change its password, the password change
     * among them, so {@link #process} decides per endpoint.</p>
     */
    @Override
    public boolean isPasswordChangeRequirementHandled() {
        return true;
    }

    @Override
    public void process(final HttpServletRequest request, final HttpServletResponse response, final FilterChain chain)
            throws IOException, ServletException {
        // Default every v2 response to `no-store`: success envelopes can carry the session
        // CSRF token (/ui/config), user identity (/auth/me, /auth/login) or role-filtered
        // hits (/search, /favorites), none of which a shared cache may ever store. Without
        // an explicit Cache-Control a 200 GET response is eligible for HTTP heuristic
        // caching. Set BEFORE writeHeaders so an operator-configured Cache-Control in
        // `api.json.response.headers` deliberately overrides this default; the error path
        // (ComponentUtil.getV2EnvelopeWriter().writeErrorWithDetails) re-asserts `no-store` independently.
        response.setHeader("Cache-Control", "no-store");
        // Apply the configured `api.json.response.headers` (e.g. Referrer-Policy) at the very
        // top of dispatch so EVERY v2 response carries the security-baseline headers —
        // including CSRF rejections, NDJSON / SSE streams, and error envelopes. Unlike v1
        // which routes through BaseApiManager.write(...) → writeHeaders(...), v2 writes
        // envelopes through V2EnvelopeWriter directly, so we must call writeHeaders here
        // ourselves. resetBuffer() in V2EnvelopeWriter only clears the body buffer per the
        // servlet spec; headers set here are preserved.
        writeHeaders(response);
        final String sub = subPath(request);
        // The branches below write sub to the application log, which is one event per line, and no
        // route has a control character or a line separator.
        if (sub.chars().anyMatch(c -> Character.isISOControl(c) || c == 0x2028 || c == 0x2029)) {
            ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.NOT_FOUND, "endpoint not found");
            return;
        }

        // Parameters Tomcat cannot decode (?q=%ff) make the first read of any parameter throw,
        // and the first read can come from any layer or handler below. Reading them here first
        // answers the caller's mistake as the 400 it is, instead of the 500 the generic catch
        // further down makes of it. The layers ahead of that try block (the login gate may read the
        // access token parameter) have no catch of their own at all.
        try {
            request.getParameterNames();
        } catch (final InvalidParameterException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("/api/v2 rejected undecodable parameters for {}", sub, e);
            }
            if (e.getErrorCode() == V2ErrorCode.PAYLOAD_TOO_LARGE.defaultHttpStatus()) {
                ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.PAYLOAD_TOO_LARGE, "request parameters are too large");
            } else {
                ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.INVALID_REQUEST, "malformed request parameters");
            }
            return;
        }

        // Layer 1: baseline Origin check (always applied). Rejects browser-driven
        // cross-site state-changing requests before any handler runs. A missing
        // Origin/Referer is allowed (non-browser API client compatibility); see
        // OriginValidator.
        if (CsrfRequirement.isUnsafeMethod(request.getMethod()) && !originValidator.isAllowed(request)) {
            ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.FORBIDDEN, "cross-site request blocked");
            return;
        }

        // Layer 2: session-bound CSRF token verification (always applied).
        if (ComponentUtil.getV2CsrfRequirement().requiresCsrf(sub, request.getMethod())) {
            final HttpSession session = request.getSession(false);
            final String header = request.getHeader("X-Fess-CSRF-Token");
            final SessionCsrfTokenManager csrf = ComponentUtil.getSessionCsrfTokenManager();
            if (session == null || !csrf.verify(session, header)) {
                if (session == null && "/auth/logout".equals(sub)) {
                    // The session may not have been read rather than be gone. The client keeps its ID then, so end it
                    // in the store as well; the Origin check above already refused another site.
                    SessionStore.endUnread(request);
                }
                ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.FORBIDDEN, "invalid csrf token");
                return;
            }
        }
        // Layer 3: honor app login.required. The v1 actions redirect an anonymous caller to
        // the login page; without this the v2 surface answered every request anonymously, so
        // the setting stopped short of the endpoint the single-page application searches with.
        // The policy table is default-deny, so an endpoint added later is gated until it is
        // explicitly listed as reachable before login.
        if (ComponentUtil.getV2LoginRequirement().requiresLogin(sub) && isLoginRequiredForAnonymous(sub, request, response)) {
            return;
        }
        // Layer 4: a session opened with a password on password.invalid.admin.passwords may only
        // change it. What stays open is what an anonymous caller reaches under login.required (so the
        // client can still log in again or out) and the password change itself.
        if (ComponentUtil.getV2LoginRequirement().requiresLogin(sub) && !"/auth/password".equals(sub)
                && isPasswordChangeRequired(sub, request, response)) {
            return;
        }

        try {
            // The chat answers from what it retrieves, and a retrieval with an unusable access token
            // fails without an error to the caller, so such a token is refused here. The result is not
            // needed: the refusal is thrown and answered below.
            if ("/chat".equals(sub) || "/chat/stream".equals(sub) || sub.startsWith("/chat/sessions/")) {
                hasValidAccessToken(request);
            }

            // Changes of the caller's password, favorites, tags and passkeys are refused while the indices that
            // hold the settings and users are rebuilt; search, chat and login go on.
            if (CsrfRequirement.isUnsafeMethod(request.getMethod()) && SETTING_CHANGE_PATHS.matcher(sub).matches()
                    && ComponentUtil.getComponent(MaintenanceHelper.class).isReadOnly()) {
                ComponentUtil.getV2EnvelopeWriter()
                        .writeErrorWithDetails(response, V2ErrorCode.SERVICE_UNAVAILABLE,
                                "changes are not accepted while the configuration indices are rebuilt",
                                Map.of("reason", "rebuild_in_progress"));
                return;
            }

            // Path components that vary (docId) are matched before the static switch so the
            // exhaustive switch below can keep its readable shape. Order is important:
            // /documents/all takes precedence over the generic /documents/{id}/favorite
            // pattern because "all" would otherwise be interpreted as a doc id.
            if ("/documents/all".equals(sub)) {
                scrollSearchHandler.handle(request, response);
                return;
            }
            // "/documents/export" is matched exactly for the same reason: it must not fall into
            // the unknown-action arm below.
            if ("/documents/export".equals(sub)) {
                exportSearchHandler.handle(request, response);
                return;
            }
            // "/documents/favorite" satisfies both ends of the pattern while leaving no doc id
            // between them, so the length is checked before the id is cut out. It falls through
            // to the not_found arm below with every other unknown path under /documents/.
            if (sub.startsWith("/documents/") && sub.endsWith("/favorite")
                    && sub.length() > "/documents/".length() + "/favorite".length()) {
                final String docId = sub.substring("/documents/".length(), sub.length() - "/favorite".length());
                if ("POST".equalsIgnoreCase(request.getMethod())) {
                    favoritePostHandler.handle(request, response, docId);
                } else {
                    favoriteGetHandler.handle(request, response, docId);
                }
                return;
            }
            // "/documents/{docId}/similar", "/documents/{docId}/tags" and "/documents/{docId}/tags/{tagId}".
            // The doc id and the tag id are single non-empty segments; anything else under /documents/
            // falls through to the not_found arm below.
            if (sub.startsWith("/documents/")) {
                final String[] segments = sub.substring("/documents/".length()).split("/", -1);
                if (segments.length == 2 && !segments[0].isEmpty() && "similar".equals(segments[1])) {
                    similarDocumentsHandler.handle(request, response, segments[0]);
                    return;
                }
                if ((segments.length == 2 || segments.length == 3) && !segments[0].isEmpty() && "tags".equals(segments[1])
                        && (segments.length == 2 || !segments[2].isEmpty())) {
                    documentTagsHandler.handle(request, response, segments[0], segments.length == 3 ? segments[2] : null);
                    return;
                }
            }
            if (sub.startsWith("/cache/")) {
                final String docId = sub.substring("/cache/".length());
                cacheHandler.handle(request, response, docId);
                return;
            }
            // DELETE /api/v2/chat/sessions/{session_id}
            if (sub.startsWith("/chat/sessions/")) {
                final String sessionId = sub.substring("/chat/sessions/".length());
                chatSessionClearHandler.handle(request, response, sessionId);
                return;
            }
            // Unknown sub-path under /documents/{id}/... — return a clearer not_found message
            // than the generic "endpoint not found" emitted by the switch default arm. This
            // closes the dispatch hole where /documents/abc/foo silently fell through.
            if (sub.startsWith("/documents/")) {
                ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.NOT_FOUND, "unknown action on document: " + sub);
                return;
            }
            // "/tags" and "/tags/{tagId}": the tag id is one non-empty segment.
            if ("/tags".equals(sub)) {
                tagsHandler.handle(request, response, null);
                return;
            }
            if (sub.startsWith("/tags/") && sub.indexOf('/', "/tags/".length()) < 0) {
                tagsHandler.handle(request, response, sub.substring("/tags/".length()));
                return;
            }
            // "/auth/passkey/{id}": the credential id is one non-empty segment, so the two-segment
            // login/* and register/* paths still reach the switch below.
            if (sub.startsWith("/auth/passkey/") && sub.length() > "/auth/passkey/".length()
                    && sub.indexOf('/', "/auth/passkey/".length()) < 0) {
                passkeyAccountHandler.delete(request, response, sub.substring("/auth/passkey/".length()));
                return;
            }
            switch (sub) {
            case "/health" -> healthHandler.handle(request, response);
            case "/search" -> searchHandler.handle(request, response);
            case "/search/summary" -> searchSummaryHandler.handle(request, response);
            case "/favorites" -> favoritesListHandler.handle(request, response);
            case "/search-history" -> searchHistoryHandler.handle(request, response);
            case "/suggest-words" -> suggestWordsHandler.handle(request, response);
            case "/labels" -> labelsHandler.handle(request, response);
            case "/popular-words" -> popularWordsHandler.handle(request, response);
            case "/auth/me" -> meHandler.handle(request, response);
            case "/auth/login" -> loginHandler.handle(request, response);
            case "/auth/passkey/login/options" -> passkeyLoginHandler.options(request, response);
            case "/auth/passkey/login/verify" -> passkeyLoginHandler.verify(request, response);
            case "/auth/passkey" -> passkeyAccountHandler.list(request, response);
            case "/auth/passkey/register/options" -> passkeyAccountHandler.registerOptions(request, response);
            case "/auth/passkey/register/verify" -> passkeyAccountHandler.registerVerify(request, response);
            case "/auth/logout" -> logoutHandler.handle(request, response);
            case "/auth/password" -> passwordChangeHandler.handle(request, response);
            case "/ui/config" -> uiConfigHandler.handle(request, response);
            case "/click" -> clickHandler.handle(request, response);
            case "/chat" -> chatHandler.handle(request, response);
            case "/chat/stream" -> chatStreamHandler.handle(request, response);
            case "/related-queries" -> relatedQueriesHandler.handle(request, response);
            case "/related-content" -> relatedContentHandler.handle(request, response);
            default -> ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.NOT_FOUND, "endpoint not found: " + sub);
            }
        } catch (final InvalidAccessTokenException e) {
            // The request presented a credential we could not accept: an access token that is not
            // registered or has expired. That is a refusal, not a server fault, and the generic
            // handler below turned it into a 500. The envelope carries no detail from the exception
            // because its message describes the caller's own credential.
            if (logger.isDebugEnabled()) {
                logger.debug("/api/v2 rejected the access token for {}", sub, e);
            }
            if (!response.isCommitted()) {
                ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.AUTH_REQUIRED, "invalid access token");
            }
        } catch (final IOException e) {
            // Streaming handlers can disconnect mid-write (broken pipe, client abort). Once
            // the response is committed there's no envelope to write — re-throw so the
            // container can terminate the connection cleanly. If we are NOT committed yet
            // the IOException came from somewhere before the first byte; log it like any
            // other failure and emit the standard internal-error envelope.
            if (response.isCommitted()) {
                if (logger.isDebugEnabled()) {
                    logger.debug("/api/v2 handler IO failure after commit for {}", sub, e);
                } else if (logger.isInfoEnabled()) {
                    logger.info("/api/v2 handler IO failure after commit for sub={}", sub);
                }
                throw e;
            }
            logger.warn("/api/v2 handler failed for {}", sub, e);
            ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.INTERNAL_ERROR, "internal error");
        } catch (final Exception e) {
            if (response.isCommitted()) {
                // SSE / NDJSON handlers have already started flushing; the v2 envelope can no
                // longer be written without producing a malformed wire frame. Do not attempt
                // a second write — log and return so the in-flight body is left intact.
                logger.warn("/api/v2 handler failed after commit for {}", sub, e);
                return;
            }
            logger.warn("/api/v2 handler failed for {}", sub, e);
            // Do not leak e.getMessage() to the wire — message content from upstream
            // libraries can include connection strings, stack-trace fragments, or other
            // information the SPA must not see.
            ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.INTERNAL_ERROR, "internal error");
        }
    }

    /**
     * Rejects an anonymous caller when {@code login.required} is enabled.
     *
     * <p>Mirrors the v1 actions, which redirect to the login page instead of answering. A
     * browser follows that redirect; an API client cannot, so the v2 surface reports the same
     * decision as {@code 401 auth_required}.</p>
     *
     * <p>A failure to resolve the caller is reported as an internal error rather than being
     * treated as "anonymous" or as "signed in": the former turns a broken dependency into a
     * misleading session-expired message for a user who is in fact signed in, and the latter
     * would open the very hole this gate closes.</p>
     *
     * <p>On the endpoints where an access token decides what the caller sees (see
     * {@link org.codelibs.fess.api.v2.handlers.LoginRequirement#acceptsAccessToken(String)}), a
     * registered, unexpired token stands in for the login, so an API client keeps the token's
     * permissions as it does without {@code login.required}. An unregistered or expired token is
     * refused exactly as the dispatcher refuses it when the gate is off.</p>
     *
     * @param sub the v2 sub-path
     * @param request the incoming request, read for its access token
     * @param response the response to write the error envelope to
     * @return {@code true} when an error envelope was written and dispatch must stop
     * @throws IOException if the error envelope cannot be written
     */
    protected boolean isLoginRequiredForAnonymous(final String sub, final HttpServletRequest request, final HttpServletResponse response)
            throws IOException {
        try {
            if (!ComponentUtil.getFessConfig().isLoginRequired()) {
                return false;
            }
        } catch (final RuntimeException e) {
            logger.warn("/api/v2{}: could not read login.required", sub, e);
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(response, e, logger, "/api/v2" + sub);
            return true;
        }
        final OptionalThing<FessUserBean> userBean;
        try {
            userBean = ComponentUtil.getFessLoginAssist().getSavedUserBean();
        } catch (final RuntimeException e) {
            logger.warn("/api/v2{}: could not resolve the current user", sub, e);
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(response, e, logger, "/api/v2" + sub);
            return true;
        }
        if (userBean.isPresent()) {
            return false;
        }
        if (ComponentUtil.getV2LoginRequirement().acceptsAccessToken(sub)) {
            try {
                if (hasValidAccessToken(request)) {
                    return false;
                }
            } catch (final InvalidAccessTokenException e) {
                if (logger.isDebugEnabled()) {
                    logger.debug("/api/v2 rejected the access token for {}", sub, e);
                }
                ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.AUTH_REQUIRED, "invalid access token");
                return true;
            } catch (final RuntimeException e) {
                logger.warn("/api/v2{}: could not resolve the access token", sub, e);
                ComponentUtil.getV2EnvelopeWriter().writeInternalError(response, e, logger, "/api/v2" + sub);
                return true;
            }
        }
        ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.AUTH_REQUIRED, "login required");
        return true;
    }

    /**
     * Refuses the request of a login session that must change its password first (see
     * {@link FessUserBean#isPasswordChangeRequired()}) with {@code 403 password_change_required}.
     *
     * <p>As in {@link #isLoginRequiredForAnonymous}, a failure to resolve the caller is an internal
     * error, not a pass: the session could be one that is held back.</p>
     *
     * @param sub the v2 sub-path
     * @param request the incoming request; one without a session has no login to hold back
     * @param response the response to write the error envelope to
     * @return {@code true} when an error envelope was written and dispatch must stop
     * @throws IOException if the error envelope cannot be written
     */
    protected boolean isPasswordChangeRequired(final String sub, final HttpServletRequest request, final HttpServletResponse response)
            throws IOException {
        if (request.getSession(false) == null) {
            return false;
        }
        final boolean required;
        try {
            required = ComponentUtil.getFessLoginAssist().getSavedUserBean().map(FessUserBean::isPasswordChangeRequired).orElse(false);
        } catch (final RuntimeException e) {
            logger.warn("/api/v2{}: could not resolve the current user", sub, e);
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(response, e, logger, "/api/v2" + sub);
            return true;
        }
        if (!required) {
            return false;
        }
        ComponentUtil.getV2EnvelopeWriter()
                .writeError(response, V2ErrorCode.PASSWORD_CHANGE_REQUIRED, "the password must be changed before this session can be used");
        return true;
    }

    /**
     * Returns whether the request carries a registered, unexpired access token.
     *
     * <p>Resolved through {@link AccessTokenService}, the same lookup {@code RoleQueryHelper} uses
     * to add the token's permissions, so a token accepted here is the token whose permissions the
     * handler later applies. A request that carries no token is answered without the lookup.</p>
     *
     * @param request the incoming request
     * @return {@code true} if a valid access token is present, {@code false} if none is present
     * @throws InvalidAccessTokenException if the token is malformed, not registered or expired
     */
    protected boolean hasValidAccessToken(final HttpServletRequest request) {
        if (StringUtil.isBlank(ComponentUtil.getAccessTokenHelper().getAccessTokenFromRequest(request))) {
            return false;
        }
        return ComponentUtil.getComponent(AccessTokenService.class).getTokenPermissions(request).isPresent();
    }

    /**
     * Extracts the portion of the servlet path after the {@code /api/v2} prefix.
     *
     * @param request the incoming HTTP request
     * @return the sub-path (e.g. {@code "/health"}) or an empty string when the
     *         request targets the prefix root itself
     */
    String subPath(final HttpServletRequest request) {
        final String p = request.getServletPath();
        if (p == null) {
            return "";
        }
        String sub = p.length() > pathPrefix.length() ? p.substring(pathPrefix.length()) : "";
        // Strip a trailing slash so that /api/v2/health/ and /api/v2/health dispatch to
        // the same switch arm. Preserve "/" alone (sub == "/") since that still maps to
        // the empty prefix root case in practice — the switch default handles it.
        if (sub.length() > 1 && sub.endsWith("/")) {
            sub = sub.substring(0, sub.length() - 1);
        }
        return sub;
    }

    @Override
    protected void writeHeaders(final HttpServletResponse response) {
        // Mirror v1 SearchApiManager.writeHeaders() so the configured
        // `api.json.response.headers` (default: Referrer-Policy: strict-origin-when-cross-origin)
        // apply uniformly across both v1 and v2 JSON responses. V2EnvelopeWriter only sets the
        // Content-Type / charset; security-baseline headers must be applied here so they reach
        // every response that flows through write(...) → writeHeaders(...).
        // Vary is merged (addHeader) so it does not clobber CorsFilter's `Vary: Origin`.
        ComponentUtil.getFessConfig().getApiJsonResponseHeaderList().forEach(e -> {
            if ("Vary".equalsIgnoreCase(e.getFirst())) {
                response.addHeader(e.getFirst(), e.getSecond());
            } else {
                response.setHeader(e.getFirst(), e.getSecond());
            }
        });
    }
}

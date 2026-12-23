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
package org.codelibs.fess.api.v2.handlers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.apache.commons.lang3.LocaleUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.stream.StreamUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.api.v2.SessionCsrfTokenManager;
import org.codelibs.fess.api.v2.V2ErrorCode;
import org.codelibs.fess.app.service.PasskeyService;
import org.codelibs.fess.chat.ChatClient;
import org.codelibs.fess.entity.FacetQueryView;
import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.helper.LabelTypeHelper;
import org.codelibs.fess.helper.OsddHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.helper.ViewHelper;
import org.codelibs.fess.helper.VirtualHostHelper;
import org.codelibs.fess.llm.LlmClientManager;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.query.QueryFieldConfig;
import org.codelibs.fess.sso.SsoManager;
import org.codelibs.fess.theme.Theme;
import org.codelibs.fess.theme.ThemeManifest;
import org.codelibs.fess.theme.ThemeRegistry;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LocaleUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.LastaWebKey;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Handles {@code GET /api/v2/ui/config}.
 *
 * <p>Returns the SPA bootstrap payload: site name, login requirement, supported
 * locales, the active theme descriptor, feature flags, paging defaults, and a
 * freshly-issued CSRF token. The endpoint is GET-only and CSRF-exempt because
 * it is the canonical way for an unauthenticated client to obtain a token in
 * the first place.</p>
 *
 * <p>The handler is defensive: a missing {@link ThemeRegistry} or any unexpected
 * exception during payload assembly is caught and emitted as a structured
 * envelope ({@code status:9, error.code:"internal_error"}) so the SPA always
 * sees a parseable response — never a leaked stack trace.</p>
 */
public class UiConfigHandler {

    private static final Logger logger = LogManager.getLogger(UiConfigHandler.class);

    /**
     * Default constructor. The handler is stateless and intended to be
     * instantiated once by the API manager and shared across concurrent requests.
     */
    public UiConfigHandler() {
        // no-op
    }

    /**
     * Builds the sort_options array. Entries for click_count are only included when
     * search logging is enabled; entries for favorite_count only when user favorites
     * are enabled. The caller controls both flags so this method stays pure / testable.
     *
     * @param searchLogEnabled whether search logging is on
     * @param userFavoriteEnabled whether user favorites are on
     * @return ordered list of sort option descriptor maps
     */
    List<Map<String, Object>> buildSortOptions(final boolean searchLogEnabled, final boolean userFavoriteEnabled) {
        final List<Map<String, Object>> list = new ArrayList<>();
        addSortOption(list, "", "labels.search_result_sort_score_desc");
        addSortOption(list, "score.desc", "labels.search_result_sort_score_desc");
        addSortOption(list, "filename.asc", "labels.search_result_sort_filename_asc");
        addSortOption(list, "filename.desc", "labels.search_result_sort_filename_desc");
        addSortOption(list, "created.asc", "labels.search_result_sort_created_asc");
        addSortOption(list, "created.desc", "labels.search_result_sort_created_desc");
        addSortOption(list, "content_length.asc", "labels.search_result_sort_content_length_asc");
        addSortOption(list, "content_length.desc", "labels.search_result_sort_content_length_desc");
        addSortOption(list, "last_modified.asc", "labels.search_result_sort_last_modified_asc");
        addSortOption(list, "last_modified.desc", "labels.search_result_sort_last_modified_desc");
        if (searchLogEnabled) {
            addSortOption(list, "click_count.asc", "labels.search_result_sort_click_count_asc");
            addSortOption(list, "click_count.desc", "labels.search_result_sort_click_count_desc");
        }
        if (userFavoriteEnabled) {
            addSortOption(list, "favorite_count.asc", "labels.search_result_sort_favorite_count_asc");
            addSortOption(list, "favorite_count.desc", "labels.search_result_sort_favorite_count_desc");
        }
        return list;
    }

    /**
     * Builds the filetype_options array. Values match the canonical {@code index.filetype}
     * field values and the {@code labels.facet_filetype_*} i18n keys used in the advance
     * search form (ADV-1 source).
     *
     * @return ordered list of filetype option descriptor maps, each with {@code value} and {@code label_key}
     */
    List<Map<String, Object>> buildFiletypeOptions() {
        final List<Map<String, Object>> list = new ArrayList<>();
        for (final String type : new String[] { "html", "word", "excel", "powerpoint", "odt", "ods", "odp", "pdf", "txt", "others" }) {
            final Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("value", type);
            entry.put("label_key", "labels.facet_filetype_" + type);
            list.add(entry);
        }
        return list;
    }

    private void addSortOption(final List<Map<String, Object>> list, final String value, final String labelKey) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("value", value);
        entry.put("label_key", labelKey);
        list.add(entry);
    }

    /**
     * Resolves {@code features.login_link}. When SSO is served the link goes to {@code sso/},
     * which signs the user in through the identity provider; otherwise it stays the plain flag
     * saying whether the local login link is shown.
     *
     * <p>The link is relative so it resolves against the page's base URL, which the theme
     * gets from {@code <base href>}; it works under any context path.</p>
     *
     * @param loginLinkEnabled whether {@code login.link.enabled} is on
     * @param ssoEnabled whether SSO login is served
     * @return {@code "sso/"}, or the boolean flag
     */
    Object resolveLoginLink(final boolean loginLinkEnabled, final boolean ssoEnabled) {
        if (loginLinkEnabled && ssoEnabled) {
            return "sso/";
        }
        return loginLinkEnabled;
    }

    /**
     * Lists the fields of {@code query.facet.fields} that a search request can facet on, so that a theme
     * can send each of them as {@code facet.field}. A field the search refuses (neither built in nor in
     * {@code query.additional.facet.fields}) is left out, and the list is no longer than one request may
     * carry ({@code api.param.max.array.size}).
     *
     * @param cfg the configuration
     * @return the field names in the configured order; empty when none or the field configuration is unavailable
     */
    List<String> buildFacetFields(final FessConfig cfg) {
        try {
            final QueryFieldConfig queryFieldConfig = ComponentUtil.getQueryFieldConfig();
            return StreamUtil.split(cfg.getQueryFacetFields(), ",")
                    .get(stream -> stream.map(String::trim)
                            .filter(queryFieldConfig::isFacetField)
                            .distinct()
                            .limit(cfg.getApiParamMaxArraySizeOrDefault())
                            .toList());
        } catch (final Exception e) {
            logger.debug("facet fields could not be resolved; reporting none", e);
            return List.of();
        }
    }

    /**
     * Tells whether SSO login is served. A seam so tests decide it without installing an
     * authenticator plugin.
     *
     * @return true if {@link SsoManager#isServed()} says so
     */
    protected boolean isSsoServed() {
        try {
            final SsoManager ssoManager = ComponentUtil.getSsoManager();
            return ssoManager != null && ssoManager.isServed();
        } catch (final Exception e) {
            logger.debug("SSO availability could not be resolved; reporting it as not served", e);
            return false;
        }
    }

    /**
     * Tells whether the OpenSearch description document is served, as {@link OsddHelper#hasOpenSearchFile()}
     * decides for the JSP pages.
     *
     * @return true if the OSDD link should be emitted
     */
    protected boolean hasOpenSearchFile() {
        try {
            final OsddHelper osddHelper = ComponentUtil.getComponent(OsddHelper.class);
            return osddHelper != null && osddHelper.hasOpenSearchFile();
        } catch (final Exception e) {
            logger.debug("OSDD availability could not be resolved; reporting it as not served", e);
            return false;
        }
    }

    /**
     * Tells whether the RAG chat client is available. A seam so tests decide it without wiring a
     * chat client; a failed lookup counts as unavailable.
     *
     * @return true if the chat client reports itself available
     */
    protected boolean isRagChatAvailable() {
        try {
            final ChatClient chatClient = ComponentUtil.getComponent(ChatClient.class);
            return chatClient != null && chatClient.isAvailable();
        } catch (final Exception e) {
            logger.debug("chat client lookup failed; reporting the chat as unavailable", e);
            return false;
        }
    }

    /**
     * Tells whether an LLM client is available for the AI summary, which does not depend on
     * {@code rag.chat.enabled}.
     *
     * @return true if the LLM client reports itself available
     */
    protected boolean isAiSummaryLlmAvailable() {
        try {
            return ComponentUtil.getComponent(LlmClientManager.class).availableForSummary();
        } catch (final Exception e) {
            logger.debug("LLM client manager lookup failed; reporting the AI summary as unavailable", e);
            return false;
        }
    }

    /**
     * Tells whether the AI summary above the search results is switched on ({@code rag.summary.enabled}).
     * A seam so tests decide it without changing the configuration.
     *
     * @return true if the AI summary is enabled
     */
    protected boolean isRagSummaryEnabled() {
        return ComponentUtil.getFessConfig().isRagSummaryEnabled();
    }

    /**
     * Tells whether a theme shows a notice for a rate limited AI summary ({@code rag.summary.rate.limit.notice.enabled}).
     * A seam so tests decide it without changing the configuration.
     *
     * @return true if the notice is shown
     */
    protected boolean isRagSummaryRateLimitNoticeEnabled() {
        return ComponentUtil.getFessConfig().isRagSummaryRateLimitNoticeEnabled();
    }

    /**
     * Tells whether passkey login is available, as {@link PasskeyService#isEnabled()} decides. A seam
     * so tests decide it without wiring the service; a failed lookup counts as disabled.
     *
     * @return true if passkeys can be used to sign in and be registered
     */
    protected boolean isPasskeyEnabled() {
        try {
            final PasskeyService passkeyService = ComponentUtil.getComponent(PasskeyService.class);
            return passkeyService != null && passkeyService.isEnabled();
        } catch (final Exception e) {
            logger.debug("passkey service lookup failed; reporting passkeys as disabled", e);
            return false;
        }
    }

    /**
     * Tells whether the current user may use the RAG chat ({@code rag.chat.permissions}). A seam so
     * tests decide it without resolving the caller's roles; a failed check counts as not permitted.
     *
     * @return true if the current user may use the chat
     */
    protected boolean isChatPermitted() {
        try {
            return ComponentUtil.getChatApiHelper().isChatPermitted();
        } catch (final Exception e) {
            logger.debug("chat permission check failed; reporting the chat as not permitted", e);
            return false;
        }
    }

    /**
     * Resolves the logged-in user. A seam so tests supply a user without the login subsystem;
     * a failed lookup counts as a guest.
     *
     * @return the saved user bean, or empty for a guest
     */
    protected OptionalThing<FessUserBean> getSavedUserBean() {
        try {
            return ComponentUtil.getFessLoginAssist().getSavedUserBean();
        } catch (final Exception e) {
            logger.debug("login subsystem lookup failed; treating the caller as a guest", e);
            return OptionalThing.empty();
        }
    }

    /**
     * Resolves the display locale the JSP pages use for this request: {@code ?browser_lang=}, then
     * the locale remembered in the session, then Accept-Language.
     *
     * <p>A valid {@code browser_lang} is remembered in the session under the key LastaFlute reads,
     * so the JSP pages and this endpoint agree afterwards. It is read as {@code FessUserLocaleProcessProvider}
     * reads it: a Chinese or Portuguese locale is read as simplified
     * or traditional Chinese or as Brazilian Portuguese ({@link LocaleUtil#toBundleLocale(Locale)}). This endpoint is not a LastaFlute
     * action, so the framework's own resolution ({@code FessUserLocaleProcessProvider}) does not
     * run for it.</p>
     *
     * @param req the request
     * @param cfg the configuration naming the {@code browser_lang} parameter
     * @return the locale; {@link Locale#ROOT} when nothing names one
     */
    Locale resolveUiLocale(final HttpServletRequest req, final FessConfig cfg) {
        final HttpSession session = req.getSession(true);
        final String paramName = cfg.getQueryBrowserLangParameterName();
        if (StringUtil.isNotBlank(paramName)) {
            final String value = req.getParameter(paramName);
            if (StringUtil.isNotBlank(value)) {
                try {
                    final Locale locale = LocaleUtil.toBundleLocale(LocaleUtils.toLocale(value));
                    if (session != null) {
                        session.setAttribute(LastaWebKey.USER_LOCALE_KEY, locale);
                    }
                    return locale;
                } catch (final IllegalArgumentException e) {
                    logger.debug("Ignoring an unparsable {} value", paramName, e);
                }
            }
        }
        if (session != null && session.getAttribute(LastaWebKey.USER_LOCALE_KEY) instanceof final Locale sessionLocale) {
            return sessionLocale;
        }
        return req.getLocale() == null ? Locale.ROOT : req.getLocale();
    }

    /**
     * Runs an action on the session of the request, and runs it once more when a login or a logout of the same
     * session has ended that session meanwhile. The action has to get the session with {@code getSession(true)},
     * which then starts a new one.
     */
    private <T> T retryIfSessionEnded(final Supplier<T> action) {
        try {
            return action.get();
        } catch (final IllegalStateException e) {
            logger.debug("The session ended while it was used. Trying again with a new one.", e);
            return action.get();
        }
    }

    /**
     * Renders a locale as the BCP 47 tag the SPA reads, e.g. {@code pt-BR}.
     *
     * @param locale the locale, may be null
     * @return the tag; empty for null or {@link Locale#ROOT}
     */
    static String toUiLocaleTag(final Locale locale) {
        if (locale == null || StringUtil.isBlank(locale.getLanguage())) {
            return "";
        }
        final String variant = locale.getVariant();
        if (locale.getScript().isEmpty() && variant.length() == 4 && variant.chars().allMatch(Character::isLetter)) {
            // Some Tomcat releases (11.0.27) put the script of "sr-Latn" into the variant of the
            // request locale; a real variant has at least five characters, so this is a script.
            return new Locale.Builder().setLanguage(locale.getLanguage())
                    .setRegion(locale.getCountry())
                    .setScript(variant)
                    .build()
                    .toLanguageTag();
        }
        return locale.toLanguageTag();
    }

    /**
     * Processes one {@code /api/v2/ui/config} GET request.
     *
     * <p>Rejects non-{@code GET} methods with {@link V2ErrorCode#METHOD_NOT_ALLOWED}.
     * Otherwise assembles the SPA bootstrap payload — site name, login
     * requirement, supported locales, active theme descriptor, feature flags,
     * paging defaults, and a freshly-issued CSRF token bound to the session
     * (always required now) — and writes it via the standard v2 envelope. Any
     * unexpected exception is caught and emitted as a structured
     * {@code internal_error} envelope.</p>
     *
     * @param req the incoming HTTP request
     * @param res the HTTP response to write to
     * @throws IOException if writing the envelope fails
     */
    public void handle(final HttpServletRequest req, final HttpServletResponse res) throws IOException {
        if (!"GET".equalsIgnoreCase(req.getMethod())) {
            res.setHeader("Allow", "GET");
            ComponentUtil.getV2EnvelopeWriter().writeError(res, V2ErrorCode.METHOD_NOT_ALLOWED, "method not allowed");
            return;
        }
        try {
            final FessConfig cfg = ComponentUtil.getFessConfig();

            // Resolve the active theme via the registry; the registry may be unregistered
            // in some environments (notably stripped-down unit harnesses), so absence is
            // treated as "no theme" rather than an error.
            final Map<String, Object> themePayload = new LinkedHashMap<>();
            Optional<Theme> activeTheme = Optional.empty();
            try {
                final VirtualHostHelper vhost = ComponentUtil.getVirtualHostHelper();
                final String vhostKey = vhost == null ? null : vhost.getVirtualHostKey();
                final ThemeRegistry registry = ComponentUtil.getComponent(ThemeRegistry.class);
                if (registry != null) {
                    activeTheme = registry.resolveActiveTheme(vhostKey);
                    activeTheme.ifPresent(t -> {
                        themePayload.put("name", t.getName());
                        t.getManifest().ifPresent(m -> {
                            themePayload.put("display_name", m.getDisplayName());
                            themePayload.put("version", m.getVersion());
                            themePayload.put("supported_locales", m.getSupportedLocales());
                        });
                    });
                }
            } catch (final Exception themeEx) {
                logger.warn("Theme resolution failed; emitting empty theme payload", themeEx);
                // fall through with empty themePayload — the "theme" key is always present.
            }

            // Site name resolution: prefer the active theme manifest's display_name when
            // a theme is bound to the current request; otherwise fall back to the literal
            // "Fess". We intentionally do not introduce a new fess_config key here.
            final String siteName = activeTheme.flatMap(Theme::getManifest).map(ThemeManifest::getDisplayName).orElse("Fess");

            // Feature flags mirror what the legacy JSPs branch on so the SPA can light up
            // the same set of UI affordances without round-tripping more endpoints.
            final boolean searchLogEnabled = cfg.isSearchLog();
            final boolean userFavoriteEnabled = cfg.isUserFavorite();
            final boolean thumbnailEnabled = cfg.isThumbnailEnabled();

            // eoled comes from SystemHelper, the same source as the JSP runtime data.
            boolean eoled = false;
            try {
                final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
                if (systemHelper != null) {
                    eoled = systemHelper.isEoled();
                }
            } catch (final Exception ignored) {
                // SystemHelper not wired in unit harness — default to false.
            }
            // development_mode reported whether Fess was running the embedded search engine, which
            // no longer exists: the search engine is always a separate server now. The field is
            // required by openapi-user.yaml and read by the bundled theme, so it stays and is false.
            final boolean developmentMode = false;

            // label_options: built from LabelTypeHelper; empty list when no labels configured.
            final List<Map<String, Object>> labelOptions = new ArrayList<>();
            try {
                final LabelTypeHelper labelTypeHelper = ComponentUtil.getLabelTypeHelper();
                if (labelTypeHelper != null) {
                    // Filtered by the request language like /api/v2/labels (LabelsHandler), so a
                    // label bound to a locale is offered only to that locale.
                    final Locale requestLocale = req.getLocale() == null ? Locale.ROOT : req.getLocale();
                    final List<Map<String, String>> items = labelTypeHelper.getLabelTypeItemList(SearchRequestType.JSON, requestLocale);
                    if (items != null) {
                        for (final Map<String, String> item : items) {
                            final Map<String, Object> entry = new LinkedHashMap<>();
                            entry.put("value", item.get(Constants.ITEM_VALUE));
                            entry.put("name", item.get(Constants.ITEM_LABEL));
                            labelOptions.add(entry);
                        }
                    }
                }
            } catch (final Exception ignored) {
                // LabelTypeHelper not wired — return empty list.
            }

            // eol_link / installation_link — surfaced as resolved URLs. Derivation mirrors
            // SystemHelper's own installation/EOL link resolution (also used to register
            // eolLink for the admin screens via setupAdminHtmlData): the installation link
            // resolves the online.help.installation template and the EOL link resolves the
            // online.help.eol template, both via the shared SystemHelper#getHelpUrl
            // locale/version substitution.
            // Falls back to empty string when SystemHelper / RequestManager are unavailable.
            String eolLink = "";
            String installationLink = "";
            try {
                final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
                if (systemHelper != null) {
                    try {
                        installationLink = systemHelper.getInstallationLink();
                    } catch (final Exception ignored) {
                        // RequestManager not bound in unit harness — leave empty.
                    }
                    if (eoled) {
                        try {
                            eolLink = systemHelper.getEolLink();
                        } catch (final Exception ignored) {
                            // RequestManager not bound in unit harness — leave empty.
                        }
                    }
                }
            } catch (final Exception ignored) {
                // SystemHelper not wired in unit harness — default to empty strings.
            }

            // login_link: mirrors fessConfig.isLoginLinkEnabled() used by JSP pageLoginLink.
            boolean loginLinkEnabled = true;
            try {
                loginLinkEnabled = cfg.isLoginLinkEnabled();
            } catch (final Exception ignored) {
                // FessProp system-property store not accessible — default to true.
            }
            final boolean ssoEnabled = isSsoServed();

            final Map<String, Object> features = new LinkedHashMap<>();
            features.put("user_favorite", userFavoriteEnabled);
            // search_history: whether GET /api/v2/search-history serves the logged-in user's recent searches.
            features.put("search_history", cfg.isSearchHistoryEnabled() && searchLogEnabled);
            // search_export: whether GET /api/v2/documents/export is available, so the theme shows the export links.
            features.put("search_export", cfg.isApiSearchExport());
            // similar_documents: whether GET /api/v2/documents/{doc_id}/similar is available.
            // A plugin-less engine computes no content signature, so the endpoint finds nothing there.
            features.put("similar_documents", cfg.isApiSearchSimilar() && !cfg.isFesenPluginless());
            // collapse_type: what the results are collapsed by (none, minhash or host), so the theme
            // words the link to the documents a hit stands for.
            features.put("collapse_type", cfg.getResultCollapseType().getValue());
            // user_tag: whether logged-in users can manage their tags and put them on documents
            // (/api/v2/tags and /api/v2/documents/{doc_id}/tags), and whether hits carry tags.
            features.put("user_tag", cfg.isUserTagEnabled());
            features.put("popular_word", cfg.isWebApiPopularWord());
            features.put("suggest_search_log", cfg.isSuggestSearchLog());
            features.put("suggest_documents", cfg.isSuggestDocuments());
            features.put("login_required", cfg.isLoginRequired());
            features.put("eoled", eoled);
            features.put("development_mode", developmentMode);
            features.put("search_log_enabled", searchLogEnabled);
            features.put("thumbnail_enabled", thumbnailEnabled);
            features.put("display_label_type", !labelOptions.isEmpty());
            // A.4: clipboard copy icon toggle (mirrors view.copy.icon.enabled / clipboard.copy.icon.enabled).
            features.put("clipboard_copy_icon", cfg.isClipboardCopyIconEnabled());
            // B.1: EOL and installation links (may be empty strings when not applicable).
            features.put("eol_link", eolLink);
            features.put("installation_link", installationLink);
            // B.2: login link availability flag.
            features.put("login_link", resolveLoginLink(loginLinkEnabled, ssoEnabled));
            features.put("sso_enabled", ssoEnabled);
            // passkey_enabled: whether passkey login is available (passkey.enabled with a usable rp.id and
            // origins), so the theme shows the passkey button and the passkey section of the profile.
            features.put("passkey_enabled", isPasskeyEnabled());
            // osdd_link: whether an OpenSearch description document is configured, so the
            // theme can render <link rel="search"> only when applicable.
            features.put("osdd_link", hasOpenSearchFile());
            // rag_chat_enabled: whether the RAG chat client is available and the current user may
            // use it (rag.chat.permissions), so the theme SPA can gate the chat entry point.
            features.put("rag_chat_enabled", isRagChatAvailable() && isChatPermitted());
            // ai_summary_enabled: whether POST /api/v2/search/summary can answer, so the theme shows the AI summary
            // above the search results only when rag.summary.enabled is on and an LLM is available (rag.chat.enabled is not needed).
            features.put("ai_summary_enabled", isRagSummaryEnabled() && isAiSummaryLlmAvailable());
            // ai_summary_rate_limit_notice: whether the theme says that the AI summary is unavailable when it is rate
            // limited (rag.summary.rate.limit.notice.enabled), instead of only hiding it.
            features.put("ai_summary_rate_limit_notice", isRagSummaryRateLimitNoticeEnabled());

            // Server-wide supported language list, surfaced as plain JSON array of codes.
            final String[] langs = cfg.getSupportedLanguagesAsArray();

            // The CSRF token is always required for v2 state-changing requests, so the SPA
            // MUST include the X-Fess-CSRF-Token header. The csrf_required/csrf_token fields
            // are retained for SPA backward compatibility; csrf_required is now always true
            // and a freshly-issued session-bound token is always returned. Using
            // getSession(true) ensures the session exists even on the very first request.
            final String uiLocale = toUiLocaleTag(retryIfSessionEnded(() -> resolveUiLocale(req, cfg)));
            final SessionCsrfTokenManager csrf = ComponentUtil.getComponent(SessionCsrfTokenManager.class);
            final String csrfToken = csrf == null ? "" : retryIfSessionEnded(() -> csrf.issue(req.getSession(true)));

            // sort_options: conditionally include click_count and favorite_count entries.
            final List<Map<String, Object>> sortOptions = buildSortOptions(searchLogEnabled, userFavoriteEnabled);

            // num_options: filter out values exceeding page_size_max.
            final int pageMax = cfg.getPagingSearchPageMaxSizeAsInteger();
            final List<Integer> numOptions = new ArrayList<>();
            for (final int n : new int[] { 10, 20, 30, 40, 50, 100 }) {
                if (n <= pageMax) {
                    numOptions.add(n);
                }
            }

            // lang_options: "all" sentinel + supported language codes.
            final List<Map<String, Object>> langOptions = new ArrayList<>();
            final Map<String, Object> allLang = new LinkedHashMap<>();
            allLang.put("value", "all");
            allLang.put("label_key", "labels.searchoptions_all_langs");
            langOptions.add(allLang);
            if (langs != null) {
                for (final String lang : langs) {
                    if (lang != null && !lang.isEmpty()) {
                        final Map<String, Object> langEntry = new LinkedHashMap<>();
                        langEntry.put("value", lang);
                        langEntry.put("label_key", "labels.lang_" + lang);
                        langOptions.add(langEntry);
                    }
                }
            }

            // notifications: HTML snippets shown at the top of specific views.
            // Values come from the system-property store (configurable via admin UI).
            // Empty string means "no notification for this view".
            final Map<String, Object> notifications = new LinkedHashMap<>();
            notifications.put("search_top", cfg.getNotificationSearchTop());
            notifications.put("advance_search", cfg.getNotificationAdvanceSearch());
            notifications.put("login", cfg.getNotificationLogin());

            // B.3: facet_views — ordered list of FacetQueryView group descriptors from ViewHelper.
            // Each entry: {group_name: String, queries: [{label_key: String, value: String}]}
            // Falls back to an empty list when ViewHelper is not wired (unit harness / stripped env).
            final List<Map<String, Object>> facetViews = new ArrayList<>();
            try {
                final ViewHelper viewHelper = ComponentUtil.getViewHelper();
                if (viewHelper != null) {
                    for (final FacetQueryView fqv : viewHelper.getFacetQueryViewList()) {
                        final Map<String, Object> group = new LinkedHashMap<>();
                        group.put("group_name", fqv.getTitle() != null ? fqv.getTitle() : "");
                        final List<Map<String, Object>> queries = new ArrayList<>();
                        if (fqv.getQueryMap() != null) {
                            fqv.getQueryMap().forEach((labelKey, queryValue) -> {
                                final Map<String, Object> q = new LinkedHashMap<>();
                                q.put("label_key", labelKey);
                                q.put("value", queryValue);
                                queries.add(q);
                            });
                        }
                        group.put("queries", queries);
                        facetViews.add(group);
                    }
                }
            } catch (final Exception ignored) {
                // ViewHelper not wired in stripped unit harness — emit empty list.
            }

            final Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("site_name", siteName);
            payload.put("login_required", cfg.isLoginRequired());
            payload.put("locales", langs == null ? java.util.List.of() : Arrays.asList(langs));
            payload.put("ui_locale", uiLocale);
            // A session that must change its password first is answered as a guest: this endpoint is open to it, and
            // what it may not do must not show in the defaults and settings kept for the user's roles.
            final OptionalThing<FessUserBean> userBean = getSavedUserBean().filter(user -> !user.isPasswordChangeRequired());
            // The label and sort the search UI pre-selects for this user (label.value /
            // sort.value). /api/v2/search does not apply them, so API clients see no change.
            // Only the default labels that label_options offers are sent, so a default for a label
            // the user cannot see is not sent either.
            final Set<Object> offeredLabels = labelOptions.stream().map(option -> option.get("value")).collect(Collectors.toSet());
            payload.put("default_label_values",
                    Arrays.stream(cfg.getDefaultLabelValues(userBean)).filter(offeredLabels::contains).toList());
            payload.put("default_sort", cfg.getDefaultSortForUser(userBean));
            payload.put("theme", themePayload);
            // /ui/config is exempt from login.required so that a caller who is not signed in can read login_required
            // and be sent to the login page. theme_settings is not part of what that page needs: when login.required
            // is on it goes only to a signed-in caller, and the key stays present as {} for anyone else.
            payload.put("theme_settings", !cfg.isLoginRequired() || userBean.isPresent() ? cfg.getThemeSettingsMap() : Map.of());
            payload.put("features", features);
            payload.put("result_link_schemes", cfg.getSearchResultLinkSchemesAsList());
            payload.put("page_size_default", cfg.getPagingSearchPageSizeAsInteger());
            payload.put("page_size_max", pageMax);
            payload.put("sort_options", sortOptions);
            payload.put("num_options", numOptions);
            payload.put("lang_options", langOptions);
            payload.put("label_options", labelOptions);
            payload.put("notifications", notifications);
            payload.put("facet_fields", buildFacetFields(cfg));
            payload.put("facet_views", facetViews);
            payload.put("filetype_options", buildFiletypeOptions());
            payload.put("csrf_required", true);
            payload.put("csrf_token", csrfToken);
            ComponentUtil.getV2EnvelopeWriter().writeSuccess(res, payload);
        } catch (final Exception e) {
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(res, e, logger, "/api/v2/ui/config");
        }
    }
}

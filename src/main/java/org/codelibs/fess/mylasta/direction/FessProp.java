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
package org.codelibs.fess.mylasta.direction;

import static org.codelibs.core.stream.StreamUtil.split;
import static org.codelibs.core.stream.StreamUtil.stream;

import java.net.Authenticator;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.Proxy.Type;
import java.net.SocketAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.naming.directory.Attribute;
import javax.naming.directory.BasicAttribute;

import org.apache.logging.log4j.LogManager;
import org.codelibs.core.exception.ClassNotFoundRuntimeException;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.Pair;
import org.codelibs.core.misc.Tuple3;
import org.codelibs.core.misc.Tuple4;
import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.CollapseType;
import org.codelibs.fess.helper.PermissionHelper;
import org.codelibs.fess.ldap.LdapUtil;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.rank.fusion.RankFusionMode;
import org.codelibs.fess.taglib.FessFunctions;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.ConfigEnvUtil;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fess.util.SecretKeyUtil;
import org.codelibs.fess.util.ThemeSettingsUtil;
import org.codelibs.fess.util.JvmUtil;
import org.codelibs.fess.util.LocaleUtil;
import org.codelibs.fess.util.PrunedTag;
import org.dbflute.optional.OptionalThing;
import org.dbflute.util.DfTypeUtil;
import org.lastaflute.job.LaJob;
import org.lastaflute.job.subsidiary.JobConcurrentExec;
import org.lastaflute.web.validation.RequiredValidator;
import org.lastaflute.web.validation.theme.typed.DoubleTypeValidator;
import org.lastaflute.web.validation.theme.typed.FloatTypeValidator;
import org.lastaflute.web.validation.theme.typed.IntegerTypeValidator;
import org.lastaflute.web.validation.theme.typed.LongTypeValidator;
import org.codelibs.fesen.opensearch.search.sort.SortBuilder;
import org.codelibs.fesen.opensearch.search.sort.SortBuilders;
import org.codelibs.fesen.opensearch.search.sort.SortOrder;

public interface FessProp {

    String API_PING_SEARCH_ENGINE_FIELD_SET = "apiPingSearchEngineFieldSet";

    String QUERY_HIGHLIGHT_TERMINAL_CHARS = "queryHighlightTerminalChars";

    String QUERY_HIGHLIGHT_BOUNDARY_CHARS = "queryHighlightBoundaryChars";

    String QUERY_TRACK_TOTAL_HITS_VALUE = "queryTrackTotalHitsValue";

    String CORS_ALLOW_ORIGIN = "CorsAllowOrigin";

    String API_DASHBOARD_RESPONSE_HEADER_LIST = "apiDashboardResponseHeaderList";

    String API_JSON_RESPONSE_HEADER_LIST = "apiJsonResponseHeaderList";

    String API_GSA_RESPONSE_HEADER_LIST = "apiGsaResponseHeaderList";

    String SMB_AVAILABLE_SID_TYPES = "smbAvailableSidTypes";

    String LOGGING_SEARCH_DOCS_FIELDS = "loggingSearchDocsFields";

    String API_SEARCH_ACCEPT_REFERERS = "apiSearchAcceptReferers";

    String QUERY_GSA_RESPONSE_FIELDS = "queryGsaResponseFields";

    String THUMBNAIL_HTML_IMAGE_EXCLUDE_EXTENSIONS = "ThumbnailHtmlImageExcludeExtensions";

    String VIRTUAL_HOST_VALUE = "VirtualHostValue";

    String QUERY_DEFAULT_LANGUAGES = "queryDefaultLanguages";

    String HTML_PROXY = "httpProxy";

    String CRAWLER_FAILURE_URL_STATUS_CODES = "crawlerFailureUrlStatusCodes";

    String VIRTUAL_HOST_HEADERS = "virtualHostHeaders";

    String QUERY_COLLAPSE_INNER_HITS_SORTS = "queryCollapseInnerHitsSorts";

    String USER_CODE_PATTERN = "userCodePattern";

    String API_ADMIN_ACCESS_PERMISSION_SET = "apiAdminAccessPermissionSet";

    String CRAWLER_DOCUMENT_SPACE_CHARS = "crawlerDocumentSpaceChars";

    String CRAWLER_DOCUMENT_SPACES = "crawlerDocumentSpaces";

    String CRAWLER_DOCUMENT_FULLSTOP_CHARS = "crawlerDocumentFullstopChars";

    String INDEX_ADMIN_ARRAY_FIELD_SET = "indexAdminArrayFieldSet";

    String INDEX_ADMIN_DATE_FIELD_SET = "indexAdminDateFieldSet";

    String INDEX_ADMIN_INTEGER_FIELD_SET = "indexAdminIntegerFieldSet";

    String INDEX_ADMIN_LONG_FIELD_SET = "indexAdminLongFieldSet";

    String INDEX_ADMIN_FLOAT_FIELD_SET = "indexAdminFloatFieldSet";

    String INDEX_ADMIN_DOUBLE_FIELD_SET = "indexAdminDoubleFieldSet";

    String AUTHENTICATION_ADMIN_ROLES = "authenticationAdminRoles";

    String SEARCH_RESULT_LINK_SCHEMES_LIST = "searchResultLinkSchemesList";

    /** The scheme at the start of a URL. */
    Pattern URL_SCHEME = Pattern.compile("^([A-Za-z][A-Za-z0-9+.-]*):");

    String SEARCH_GUEST_ROLE_LIST = "searchGuestPermissionList";

    String SUGGEST_SEARCH_LOG_PERMISSIONS = "suggestSearchLogPermissions";

    String GROUP_VALUE_PREFIX = "group:";

    String ROLE_VALUE_PREFIX = "role:";

    String APP_VALUES = "appValues";

    String DEFAULT_SORT_VALUES = "defaultSortValues";

    String DEFAULT_LABEL_VALUES = "defaultLabelValues";

    String RAG_CHAT_PERMISSION_SET = "ragChatPermissionSet";

    String RAG_CHAT_LABEL_VALUE_LIST = "ragChatLabelValueList";

    String THEME_SETTINGS_MAP = "themeSettingsMap";

    String VIRTUAL_HOST_VALUES = "virtualHostValues";

    String QUERY_LANGUAGE_MAPPING = "queryLanguageMapping";

    String CRAWLER_METADATA_NAME_MAPPING = "crawlerMetadataNameMapping";

    String CRAWLER_METADATA_CONTENT_EXCLUDES = "crawlerMetadataContentExcludes";

    String CRAWLER_METADATA_CONTENT_IMAGE_INCLUDES = "crawlerMetadataContentImageIncludes";

    Map<String, Object> propMap = new ConcurrentHashMap<>();

    /** The largest window a {@code fusion} block of a hybrid query accepts. */
    int MAX_FUSION_WINDOW_SIZE = 1023;

    String getOrDefault(String propertyKey, String defaultValue);

    //
    // system.properties
    //

    default void storeSystemProperties() {
        ComponentUtil.getSystemProperties().store();
    }

    default String getSystemProperty(final String key) {
        return ComponentUtil.getSystemProperties().getProperty(key, ConfigEnvUtil.getOverride(Constants.SYSTEM_PROP_PREFIX, key));
    }

    default String getSystemProperty(final String key, final String defaultValue) {
        return ComponentUtil.getSystemProperties().getProperty(key, getOverrideOrDefault(key, defaultValue));
    }

    private static String getOverrideOrDefault(final String key, final String defaultValue) {
        final String value = ConfigEnvUtil.getOverride(Constants.SYSTEM_PROP_PREFIX, key);
        return value != null ? value : defaultValue;
    }

    default void setSystemProperty(final String key, final String value) {
        if (value == null) {
            ComponentUtil.getSystemProperties().remove(key);
        } else if (!isOverrideValue(key, v -> isSameText(key, v, value))) {
            ComponentUtil.getSystemProperties().setProperty(key, value);
        }
    }

    /**
     * Trims a text and turns its CRLF and CR line breaks into LF, which is what the form mapping of Fess does to a
     * text field before a screen's action gets it.
     *
     * @param value the text, not null
     * @return the text as a form sends it
     */
    static String normalizeFormText(final String value) {
        return value.trim().replace("\r\n", "\n").replace('\r', '\n');
    }

    /**
     * Normalizes a comma-separated setting: trims every entry and drops empty and repeated ones.
     *
     * @param value the value, not null
     * @return the normalized value; empty when no entry is left
     */
    static String normalizeCommaSeparatedValue(final String value) {
        return stream(value.split(","))
                .get(stream -> stream.map(String::trim).filter(StringUtil::isNotBlank).distinct().collect(Collectors.joining(",")));
    }

    /**
     * Tells whether a text to be set is the one of {@code -Dfess.system.<key>} or {@code FESS_SYSTEM_<KEY>}, either
     * as it is or as a screen sends back the text it showed.
     *
     * @param key the key of the setting
     * @param override the value of the option or the variable
     * @param value the value to be set
     * @return true if both are the same setting
     */
    private static boolean isSameText(final String key, final String override, final String value) {
        return override.equals(value) || isShownAsText(key) && normalizeFormText(override).equals(value);
    }

    /**
     * Tells whether the screens show the value of a setting in a text field, so that it comes back unless edited.
     * A secret is never shown, and a list cannot show a value that is none of its choices, so what is set for those
     * was typed or chosen and is compared as it is: retyping or choosing it without a stray line break is stored.
     *
     * @param key the key of the setting
     * @return true if the value is shown in a text field
     */
    private static boolean isShownAsText(final String key) {
        if (SecretKeyUtil.isSsoClientCredential(key)) {
            return false;
        }
        return switch (key) {
        case "spnego.preauth.password", Constants.STORAGE_ACCESS_KEY, Constants.STORAGE_SECRET_KEY -> false;
        case Constants.SSO_TYPE_PROPERTY, Constants.STORAGE_TYPE, Constants.RAG_LLM_NAME, Constants.LOG_NOTIFICATION_LEVEL_PROPERTY, "entraid.response.mode" -> false;
        default -> true;
        };
    }

    /**
     * Stores a comma-separated setting unless it only is the normalized form of the option or the variable.
     *
     * @param key the key of the setting
     * @param value the normalized value, or the value as it is
     */
    private void setCommaSeparatedSystemProperty(final String key, final String value) {
        // An empty value over an empty one changes nothing, and once stored it would keep -Dfess.system.<key> and
        // FESS_SYSTEM_<KEY> from applying later. The admin screen and API send the empty value on every save.
        if (value != null && StringUtil.isBlank(value) && StringUtil.isBlank(getSystemProperty(key, StringUtil.EMPTY))) {
            return;
        }
        if (value == null || !isOverrideValue(key, v -> normalizeCommaSeparatedValue(v).equals(value))) {
            setSystemProperty(key, value);
        }
    }

    /**
     * Tells whether a value to be set is the one that a key not stored in system.properties already gets from
     * {@code -Dfess.system.<key>} or {@code FESS_SYSTEM_<KEY>}. The admin screens show that value and send it back on
     * every save, and a stored value wins over the option and the variable, so writing it would make a later change
     * of the option or the variable ignored.
     *
     * @param key the key of the setting
     * @param sameValue tells whether the value of the option or the variable is the value to be set
     * @return true if the value must not be stored
     */
    private static boolean isOverrideValue(final String key, final Predicate<String> sameValue) {
        if (ComponentUtil.getSystemProperties().getProperty(key) != null) {
            return false;
        }
        final String value = ConfigEnvUtil.getOverride(Constants.SYSTEM_PROP_PREFIX, key);
        return value != null && sameValue.test(value);
    }

    default boolean getSystemPropertyAsBoolean(final String key, final boolean defaultValue) {
        return Constants.TRUE.equalsIgnoreCase(getSystemProperty(key, defaultValue ? Constants.TRUE : Constants.FALSE));
    }

    default void setSystemPropertyAsBoolean(final String key, final boolean value) {
        if (!isOverrideValue(key, v -> Constants.TRUE.equalsIgnoreCase(v) == value)) {
            ComponentUtil.getSystemProperties().setProperty(key, value ? Constants.TRUE : Constants.FALSE);
        }
    }

    default int getSystemPropertyAsInt(final String key, final int defaultValue) {
        final String value = getSystemProperty(key);
        if (value != null) {
            try {
                return Integer.parseInt(value);
            } catch (final NumberFormatException e) {
                // ignore
            }
        }
        return defaultValue;
    }

    default void setSystemPropertyAsInt(final String key, final int value) {
        if (!isOverrideValue(key, v -> {
            try {
                return Integer.parseInt(v) == value;
            } catch (final NumberFormatException e) {
                return false;
            }
        })) {
            ComponentUtil.getSystemProperties().setProperty(key, Integer.toString(value));
        }
    }

    /**
     * Returns the form parsed from a system property value, parsing it again only when the value differs
     * from the one the cached form came from. A system property also changes without its setter (a hand edit
     * of system.properties picked up by its reload, or the admin screen's System Property field setting
     * {@code fess.system.*}), so the parsed form is kept with its value instead of being dropped by the setter.
     *
     * @param <T> the type of the parsed form
     * @param cacheKey the key in {@link #propMap}
     * @param value the current value, not null
     * @param parser makes the parsed form, not null, from the value
     * @return the parsed form of the value
     */
    private <T> T getParsedSystemPropertyValue(final String cacheKey, final String value, final Function<String, T> parser) {
        @SuppressWarnings("unchecked")
        final Map.Entry<String, T> cached = (Map.Entry<String, T>) propMap.get(cacheKey);
        if (cached != null && cached.getKey().equals(value)) {
            return cached.getValue();
        }
        final T parsed = parser.apply(value);
        propMap.put(cacheKey, Map.entry(value, parsed));
        return parsed;
    }

    default void setSearchFileProxy(final boolean value) {
        setSystemPropertyAsBoolean(Constants.SEARCH_FILE_PROXY_PROPERTY, value);
    }

    default boolean isSearchFileProxyEnabled() {
        return getSystemPropertyAsBoolean(Constants.SEARCH_FILE_PROXY_PROPERTY, true);
    }

    default void setUseBrowserLocaleForSearch(final boolean value) {
        setSystemPropertyAsBoolean(Constants.USE_BROWSER_LOCALE_FOR_SEARCH_PROPERTY, value);
    }

    default boolean isBrowserLocaleForSearchUsed() {
        return getSystemPropertyAsBoolean(Constants.USE_BROWSER_LOCALE_FOR_SEARCH_PROPERTY, true);
    }

    default String[] getDefaultSortValues(final OptionalThing<FessUserBean> userBean) {
        final List<Pair<String, String>> list = getParsedSystemPropertyValue(DEFAULT_SORT_VALUES, getDefaultSortValue(), value -> {
            if (StringUtil.isBlank(value)) {
                return Collections.emptyList();
            }
            final Set<String> keySet = new HashSet<>();
            return split(value, "\n").get(stream -> stream.filter(StringUtil::isNotBlank).map(s -> {
                final String[] pair = s.split("=");
                if (pair.length == 1) {
                    return new Pair<>(StringUtil.EMPTY, pair[0].trim());
                }
                if (pair.length == 2) {
                    String sortValue = pair[1].trim();
                    if (StringUtil.isBlank(sortValue) || "score".equals(sortValue)) {
                        sortValue = "score.desc";
                    }
                    return new Pair<>(pair[0].trim(), sortValue);
                }
                return null;
            }).filter(o -> o != null && keySet.add(o.getFirst())).collect(Collectors.toList()));
        });
        return list.stream().map(p -> {
            final String key = p.getFirst();
            if (StringUtil.isEmpty(key) || userBean
                    .map(user -> stream(user.getRoles()).get(stream -> stream.anyMatch(s -> (ROLE_VALUE_PREFIX + s).equals(key)))
                            || stream(user.getGroups()).get(stream -> stream.anyMatch(s -> (GROUP_VALUE_PREFIX + s).equals(key))))
                    .orElse(false)) {
                return p.getSecond();
            }
            return null;
        }).filter(StringUtil::isNotBlank).toArray(n -> new String[n]);
    }

    /**
     * Joins the default sort values that apply to the user into one sort parameter. When several
     * apply, the first value given for each field wins.
     *
     * @param userBean the logged-in user, or empty for a guest
     * @return the sort parameter, e.g. {@code last_modified.desc,score.desc}; empty when none applies
     */
    default String getDefaultSortForUser(final OptionalThing<FessUserBean> userBean) {
        final String[] defaultSortValues = getDefaultSortValues(userBean);
        if (defaultSortValues.length == 1) {
            return defaultSortValues[0];
        }
        final StringBuilder sortValueSb = new StringBuilder();
        final Set<String> sortFieldNames = new HashSet<>();
        for (final String defaultSortValue : defaultSortValues) {
            for (final String singleValue : defaultSortValue.split(",")) {
                final String sortFieldName = singleValue.split("\\.")[0];
                if (sortFieldNames.add(sortFieldName)) {
                    if (sortValueSb.length() > 0) {
                        sortValueSb.append(',');
                    }
                    sortValueSb.append(singleValue);
                }
            }
        }
        return sortValueSb.toString();
    }

    default void setDefaultSortValue(final String value) {
        setSystemProperty(Constants.DEFAULT_SORT_VALUE_PROPERTY, value);
    }

    default String getDefaultSortValue() {
        return getSystemProperty(Constants.DEFAULT_SORT_VALUE_PROPERTY, StringUtil.EMPTY);
    }

    default String[] getDefaultLabelValues(final OptionalThing<FessUserBean> userBean) {
        final Map<String, List<String>> map = getParsedSystemPropertyValue(DEFAULT_LABEL_VALUES, getDefaultLabelValue(), value -> {
            if (StringUtil.isBlank(value)) {
                return Collections.emptyMap();
            }
            final Set<String> keySet = new HashSet<>();
            return split(value, "\n").get(stream -> stream.filter(StringUtil::isNotBlank).map(s -> {
                final String[] pair = s.split("=");
                if (pair.length == 1) {
                    return new Pair<>(StringUtil.EMPTY, pair[0].trim());
                }
                if (pair.length == 2) {
                    return new Pair<>(pair[0].trim(), pair[1].trim());
                }
                return null;
            })
                    .filter(o -> o != null && keySet.add(o.getFirst()))
                    .collect(HashMap<String, List<String>>::new, (m, d) -> m.put(d.getFirst(), Arrays.asList(d.getSecond().split(","))),
                            HashMap::putAll));
        });
        return map.entrySet().stream().flatMap(e -> {
            final String key = e.getKey();
            if (StringUtil.isEmpty(key) || userBean
                    .map(user -> stream(user.getRoles()).get(stream -> stream.anyMatch(s -> (ROLE_VALUE_PREFIX + s).equals(key)))
                            || stream(user.getGroups()).get(stream -> stream.anyMatch(s -> (GROUP_VALUE_PREFIX + s).equals(key))))
                    .orElse(false)) {
                return e.getValue().stream();
            }
            return Stream.empty();
        }).filter(StringUtil::isNotBlank).toArray(n -> new String[n]);
    }

    default void setAppValue(final String value) {
        setSystemProperty(Constants.APP_VALUE_PROPERTY, value);
        propMap.remove(APP_VALUES);
    }

    default String getAppValue() {
        return getSystemProperty(Constants.APP_VALUE_PROPERTY, StringUtil.EMPTY);
    }

    default void setDefaultLabelValue(final String value) {
        setSystemProperty(Constants.DEFAULT_LABEL_VALUE_PROPERTY, value);
    }

    default String getDefaultLabelValue() {
        return getSystemProperty(Constants.DEFAULT_LABEL_VALUE_PROPERTY, StringUtil.EMPTY);
    }

    default void setVirtualHostValue(final String value) {
        setSystemProperty(Constants.VIRTUAL_HOST_VALUE_PROPERTY, value);
    }

    default String getVirtualHostValue() {
        return getSystemProperty(Constants.VIRTUAL_HOST_VALUE_PROPERTY, getVirtualHostHeaders());
    }

    default void setDefaultTheme(final String value) {
        setSystemProperty(Constants.DEFAULT_THEME_PROPERTY, value);
    }

    default String getDefaultTheme() {
        return getSystemProperty(Constants.DEFAULT_THEME_PROPERTY, StringUtil.EMPTY);
    }

    default void setLoginRequired(final boolean value) {
        setSystemPropertyAsBoolean(Constants.LOGIN_REQUIRED_PROPERTY, value);
    }

    default boolean isLoginRequired() {
        return getSystemPropertyAsBoolean(Constants.LOGIN_REQUIRED_PROPERTY, false);
    }

    default void setResultCollapsed(final String value) {
        setSystemProperty(Constants.RESULT_COLLAPSED_PROPERTY, value);
    }

    /**
     * Returns what the search results are collapsed by. The stored value of a search engine without
     * the CodeLibs plugins that asks for {@link CollapseType#MINHASH} reads as {@link CollapseType#NONE},
     * because the plugin-less index has no content signature to collapse by.
     *
     * @return the collapse type that applies
     */
    default CollapseType getResultCollapseType() {
        final CollapseType type = CollapseType.parse(getSystemProperty(Constants.RESULT_COLLAPSED_PROPERTY, CollapseType.NONE.getValue()));
        if (type == CollapseType.MINHASH && isFesenPluginless()) {
            return CollapseType.NONE;
        }
        return type;
    }

    default void setLoginLinkEnabled(final boolean value) {
        setSystemPropertyAsBoolean(Constants.LOGIN_LINK_ENALBED_PROPERTY, value);
    }

    default boolean isLoginLinkEnabled() {
        return getSystemPropertyAsBoolean(Constants.LOGIN_LINK_ENALBED_PROPERTY, true);
    }

    default void setThumbnailEnabled(final boolean value) {
        setSystemPropertyAsBoolean(Constants.THUMBNAIL_ENALBED_PROPERTY, value);
    }

    default boolean isThumbnailEnabled() {
        return getSystemPropertyAsBoolean(Constants.THUMBNAIL_ENALBED_PROPERTY, false);
    }

    default void setIncrementalCrawling(final boolean value) {
        setSystemPropertyAsBoolean(Constants.INCREMENTAL_CRAWLING_PROPERTY, value);
    }

    default boolean isIncrementalCrawling() {
        return getSystemPropertyAsBoolean(Constants.INCREMENTAL_CRAWLING_PROPERTY, true);
    }

    default void setDayForCleanup(final int value) {
        setSystemPropertyAsInt(Constants.DAY_FOR_CLEANUP_PROPERTY, value);
    }

    default int getDayForCleanup() {
        return getSystemPropertyAsInt(Constants.DAY_FOR_CLEANUP_PROPERTY, Constants.DEFAULT_DAY_FOR_CLEANUP);
    }

    default void setCrawlingThreadCount(final int value) {
        setSystemPropertyAsInt(Constants.CRAWLING_THREAD_COUNT_PROPERTY, value);
    }

    default int getCrawlingThreadCount() {
        return getSystemPropertyAsInt(Constants.CRAWLING_THREAD_COUNT_PROPERTY, 5);
    }

    default void setSearchLog(final boolean value) {
        setSystemPropertyAsBoolean(Constants.SEARCH_LOG_PROPERTY, value);
    }

    default boolean isSearchLog() {
        return getSystemPropertyAsBoolean(Constants.SEARCH_LOG_PROPERTY, true);
    }

    default void setUserInfo(final boolean value) {
        setSystemPropertyAsBoolean(Constants.USER_INFO_PROPERTY, value);
    }

    default boolean isUserInfo() {
        return getSystemPropertyAsBoolean(Constants.USER_INFO_PROPERTY, true);
    }

    default void setUserFavorite(final boolean value) {
        setSystemPropertyAsBoolean(Constants.USER_FAVORITE_PROPERTY, value);
    }

    default boolean isUserFavorite() {
        return getSystemPropertyAsBoolean(Constants.USER_FAVORITE_PROPERTY, false);
    }

    default void setWebApiJson(final boolean value) {
        setSystemPropertyAsBoolean(Constants.WEB_API_JSON_PROPERTY, value);
    }

    default boolean isWebApiJson() {
        return getSystemPropertyAsBoolean(Constants.WEB_API_JSON_PROPERTY, true);
    }

    default boolean isWebApiGsa() {
        return getSystemPropertyAsBoolean(Constants.WEB_API_GSA_PROPERTY, false);
    }

    default void setAppendQueryParameter(final boolean value) {
        setSystemPropertyAsBoolean(Constants.APPEND_QUERY_PARAMETER_PROPERTY, value);
    }

    default boolean isAppendQueryParameter() {
        return getSystemPropertyAsBoolean(Constants.APPEND_QUERY_PARAMETER_PROPERTY, false);
    }

    default void setIgnoreFailureType(final String value) {
        setSystemProperty(Constants.IGNORE_FAILURE_TYPE_PROPERTY, value);
    }

    default String getIgnoreFailureType() {
        return getSystemProperty(Constants.IGNORE_FAILURE_TYPE_PROPERTY, Constants.DEFAULT_IGNORE_FAILURE_TYPE);
    }

    default void setFailureCountThreshold(final int value) {
        setSystemPropertyAsInt(Constants.FAILURE_COUNT_THRESHOLD_PROPERTY, value);
    }

    default int getFailureCountThreshold() {
        return getSystemPropertyAsInt(Constants.FAILURE_COUNT_THRESHOLD_PROPERTY, Constants.DEFAULT_FAILURE_COUNT);
    }

    default void setWebApiPopularWord(final boolean value) {
        setSystemPropertyAsBoolean(Constants.WEB_API_POPULAR_WORD_PROPERTY, value);
    }

    default boolean isWebApiPopularWord() {
        return getSystemPropertyAsBoolean(Constants.WEB_API_POPULAR_WORD_PROPERTY, true);
    }

    default void setCsvFileEncoding(final String value) {
        setSystemProperty(Constants.CSV_FILE_ENCODING_PROPERTY, value);
    }

    default String getCsvFileEncoding() {
        return getSystemProperty(Constants.CSV_FILE_ENCODING_PROPERTY, Constants.UTF_8);
    }

    default void setPurgeSearchLogDay(final int value) {
        setSystemPropertyAsInt(Constants.PURGE_SEARCH_LOG_DAY_PROPERTY, value);
    }

    default int getPurgeSearchLogDay() {
        return getSystemPropertyAsInt(Constants.PURGE_SEARCH_LOG_DAY_PROPERTY, DfTypeUtil.toInteger(Constants.DEFAULT_PURGE_DAY));
    }

    default void setPurgeJobLogDay(final int value) {
        setSystemPropertyAsInt(Constants.PURGE_JOB_LOG_DAY_PROPERTY, value);
    }

    default int getPurgeJobLogDay() {
        return getSystemPropertyAsInt(Constants.PURGE_JOB_LOG_DAY_PROPERTY, DfTypeUtil.toInteger(Constants.DEFAULT_PURGE_DAY));
    }

    default void setPurgeUserInfoDay(final int value) {
        setSystemPropertyAsInt(Constants.PURGE_USER_INFO_DAY_PROPERTY, value);
    }

    default int getPurgeUserInfoDay() {
        return getSystemPropertyAsInt(Constants.PURGE_USER_INFO_DAY_PROPERTY, DfTypeUtil.toInteger(Constants.DEFAULT_PURGE_DAY));
    }

    default void setPurgeByBots(final String value) {
        setSystemProperty(Constants.PURGE_BY_BOTS_PROPERTY, value);
    }

    default String getPurgeByBots() {
        return getSystemProperty(Constants.PURGE_BY_BOTS_PROPERTY, Constants.DEFAULT_PURGE_BY_BOTS);
    }

    default boolean hasNotification() {
        return StringUtil.isNotBlank(getNotificationTo()) || StringUtil.isNotBlank(getSlackWebhookUrls())
                || StringUtil.isNotBlank(getGoogleChatWebhookUrls());
    }

    default void setSlackWebhookUrls(final String value) {
        setSystemProperty(Constants.SLACK_WEBHOOK_URLS_PROPERTY, value);
    }

    default String getSlackWebhookUrls() {
        return getSystemProperty(Constants.SLACK_WEBHOOK_URLS_PROPERTY, StringUtil.EMPTY);
    }

    default void setGoogleChatWebhookUrls(final String value) {
        setSystemProperty(Constants.GOOGLE_CHAT_WEBHOOK_URLS_PROPERTY, value);
    }

    default String getGoogleChatWebhookUrls() {
        return getSystemProperty(Constants.GOOGLE_CHAT_WEBHOOK_URLS_PROPERTY, StringUtil.EMPTY);
    }

    default void setAnalyticsGa4Id(final String value) {
        setSystemProperty(Constants.ANALYTICS_GA4_ID_PROPERTY, value);
    }

    default String getAnalyticsGa4Id() {
        return getSystemProperty(Constants.ANALYTICS_GA4_ID_PROPERTY, StringUtil.EMPTY).trim();
    }

    default void setAnalyticsGtmId(final String value) {
        setSystemProperty(Constants.ANALYTICS_GTM_ID_PROPERTY, value);
    }

    default String getAnalyticsGtmId() {
        return getSystemProperty(Constants.ANALYTICS_GTM_ID_PROPERTY, StringUtil.EMPTY).trim();
    }

    default void setNotificationTo(final String value) {
        setSystemProperty(Constants.NOTIFICATION_TO_PROPERTY, value);
    }

    default String getNotificationTo() {
        return getSystemProperty(Constants.NOTIFICATION_TO_PROPERTY, StringUtil.EMPTY);
    }

    default void setLogNotificationEnabled(final boolean value) {
        setSystemPropertyAsBoolean(Constants.LOG_NOTIFICATION_ENABLED_PROPERTY, value);
    }

    default boolean isLogNotificationEnabled() {
        return getSystemPropertyAsBoolean(Constants.LOG_NOTIFICATION_ENABLED_PROPERTY, false);
    }

    default void setLogNotificationLevel(final String value) {
        setSystemProperty(Constants.LOG_NOTIFICATION_LEVEL_PROPERTY, value);
    }

    default String getLogNotificationLevel() {
        return getSystemProperty(Constants.LOG_NOTIFICATION_LEVEL_PROPERTY, "ERROR");
    }

    default void setSuggestSearchLog(final boolean value) {
        setSystemPropertyAsBoolean(Constants.SUGGEST_SEARCH_LOG_PROPERTY, value);
    }

    default boolean isSuggestSearchLog() {
        return getSystemPropertyAsBoolean(Constants.SUGGEST_SEARCH_LOG_PROPERTY, true);
    }

    default void setSuggestDocuments(final boolean value) {
        setSystemPropertyAsBoolean(Constants.SUGGEST_DOCUMENTS_PROPERTY, value);
    }

    default boolean isSuggestDocuments() {
        return getSystemPropertyAsBoolean(Constants.SUGGEST_DOCUMENTS_PROPERTY, true);
    }

    default void setPurgeSuggestSearchLogDay(final int value) {
        setSystemPropertyAsInt(Constants.PURGE_SUGGEST_SEARCH_LOG_DAY_PROPERTY, value);
    }

    default int getPurgeSuggestSearchLogDay() {
        return getSystemPropertyAsInt(Constants.PURGE_SUGGEST_SEARCH_LOG_DAY_PROPERTY,
                DfTypeUtil.toInteger(Constants.DEFAULT_SUGGEST_PURGE_DAY));
    }

    default void setLdapInitialContextFactory(final String value) {
        setSystemProperty(Constants.LDAP_INITIAL_CONTEXT_FACTORY, value);
    }

    default String getLdapInitialContextFactory() {
        return getSystemProperty(Constants.LDAP_INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
    }

    default void setLdapSecurityAuthentication(final String value) {
        setSystemProperty(Constants.LDAP_SECURITY_AUTHENTICATION, value);
    }

    default String getLdapSecurityAuthentication() {
        return getSystemProperty(Constants.LDAP_SECURITY_AUTHENTICATION, "simple");
    }

    default void setLdapProviderUrl(final String value) {
        setSystemProperty(Constants.LDAP_PROVIDER_URL, value);
    }

    default String getLdapProviderUrl() {
        return getSystemProperty(Constants.LDAP_PROVIDER_URL);
    }

    default void setLdapSecurityPrincipal(final String value) {
        setSystemProperty(Constants.LDAP_SECURITY_PRINCIPAL, value);
    }

    default String getLdapMemberofAttribute() {
        return getSystemProperty(Constants.LDAP_MEMBEROF_ATTRIBUTE, "memberOf");
    }

    default void setLdapMemberofAttribute(final String value) {
        setSystemProperty(Constants.LDAP_MEMBEROF_ATTRIBUTE, value);
    }

    default void setStorageEndpoint(final String value) {
        setSystemProperty(Constants.STORAGE_ENDPOINT, value);
    }

    default String getStorageEndpoint() {
        return getSystemProperty(Constants.STORAGE_ENDPOINT, StringUtil.EMPTY);
    }

    default void setStorageAccessKey(final String value) {
        setSystemProperty(Constants.STORAGE_ACCESS_KEY, value);
    }

    default String getStorageAccessKey() {
        return getSystemProperty(Constants.STORAGE_ACCESS_KEY, StringUtil.EMPTY);
    }

    default void setStorageSecretKey(final String value) {
        setSystemProperty(Constants.STORAGE_SECRET_KEY, value);
    }

    default String getStorageSecretKey() {
        return getSystemProperty(Constants.STORAGE_SECRET_KEY, StringUtil.EMPTY);
    }

    default void setStorageBucket(final String value) {
        setSystemProperty(Constants.STORAGE_BUCKET, value);
    }

    default String getStorageBucket() {
        return getSystemProperty(Constants.STORAGE_BUCKET, StringUtil.EMPTY);
    }

    default void setStorageType(final String value) {
        setSystemProperty(Constants.STORAGE_TYPE, value);
    }

    default String getStorageType() {
        return getSystemProperty(Constants.STORAGE_TYPE, "auto");
    }

    default void setStorageRegion(final String value) {
        setSystemProperty(Constants.STORAGE_REGION, value);
    }

    default String getStorageRegion() {
        return getSystemProperty(Constants.STORAGE_REGION, "us-east-1");
    }

    default void setStorageProjectId(final String value) {
        setSystemProperty(Constants.STORAGE_PROJECT_ID, value);
    }

    default String getStorageProjectId() {
        return getSystemProperty(Constants.STORAGE_PROJECT_ID, StringUtil.EMPTY);
    }

    default void setStorageCredentialsPath(final String value) {
        setSystemProperty(Constants.STORAGE_CREDENTIALS_PATH, value);
    }

    default String getStorageCredentialsPath() {
        return getSystemProperty(Constants.STORAGE_CREDENTIALS_PATH, StringUtil.EMPTY);
    }

    default void setRagLlmName(final String value) {
        setSystemProperty(Constants.RAG_LLM_NAME, value);
    }

    default String getRagLlmName() {
        return getSystemProperty(Constants.RAG_LLM_NAME, "ollama");
    }

    /**
     * Stores the permissions allowed to use the RAG chat ({@code rag.chat.permissions}), as a
     * comma-separated list in the admin notation ({@code {role}name}, {@code {group}name},
     * {@code {user}name}). An empty value lets every user who can reach the chat use it.
     *
     * @param value the comma-separated permissions
     */
    default void setRagChatPermissions(final String value) {
        setCommaSeparatedSystemProperty(Constants.RAG_CHAT_PERMISSIONS, value);
    }

    /**
     * Returns the raw {@code rag.chat.permissions} value.
     *
     * @return the comma-separated permissions, empty when the chat is not restricted
     */
    default String getRagChatPermissions() {
        return getSystemProperty(Constants.RAG_CHAT_PERMISSIONS, StringUtil.EMPTY);
    }

    /**
     * Returns the encoded search roles allowed to use the RAG chat, parsed from
     * {@code rag.chat.permissions} with {@link PermissionHelper#encode(String)} so they compare
     * directly against the roles {@code RoleQueryHelper} resolves for a request.
     *
     * @return the encoded roles; empty when the chat is not restricted
     */
    default Set<String> getRagChatPermissionSet() {
        return getParsedSystemPropertyValue(RAG_CHAT_PERMISSION_SET, getRagChatPermissions(), value -> {
            if (StringUtil.isBlank(value)) {
                return Collections.<String> emptySet();
            }
            final PermissionHelper permissionHelper = ComponentUtil.getPermissionHelper();
            return split(value, ",").get(stream -> stream.filter(StringUtil::isNotBlank)
                    .map(s -> permissionHelper.encode(s))
                    .filter(StringUtil::isNotBlank)
                    .collect(Collectors.toUnmodifiableSet()));
        });
    }

    /**
     * Stores the label values the RAG chat may retrieve documents from ({@code rag.chat.labels}),
     * as a comma-separated list. An empty value lets the chat retrieve from every document the
     * user may see.
     *
     * @param value the comma-separated label values
     */
    default void setRagChatLabels(final String value) {
        setCommaSeparatedSystemProperty(Constants.RAG_CHAT_LABELS, value);
    }

    /**
     * Returns the raw {@code rag.chat.labels} value.
     *
     * @return the comma-separated label values, empty when the chat is not restricted
     */
    default String getRagChatLabels() {
        return getSystemProperty(Constants.RAG_CHAT_LABELS, StringUtil.EMPTY);
    }

    /**
     * Returns the label values the RAG chat may retrieve documents from, parsed from
     * {@code rag.chat.labels}.
     *
     * @return the trimmed, distinct label values; empty when the chat is not restricted
     */
    default List<String> getRagChatLabelValueList() {
        return getParsedSystemPropertyValue(RAG_CHAT_LABEL_VALUE_LIST, getRagChatLabels(),
                value -> split(value, ",").get(stream -> stream.map(String::trim).filter(StringUtil::isNotBlank).distinct().toList()));
    }

    Integer getLdapMaxUsernameLengthAsInteger();

    default String getLdapSecurityPrincipal(final String username) {
        final String template = getSystemProperty(Constants.LDAP_SECURITY_PRINCIPAL, StringUtil.EMPTY);
        final int maxLength = getLdapMaxUsernameLengthAsInteger();
        final String name;
        if (username == null) {
            name = StringUtil.EMPTY;
        } else if (maxLength >= 0 && username.length() > maxLength) {
            name = username.substring(0, maxLength);
        } else {
            name = username;
        }
        // A DN template (uid=%s,ou=...) needs DN escaping; a UPN (%s@example.com) or a down-level name (DOMAIN\%s) does not.
        final String value = template.contains("=") ? LdapUtil.escapeDnValue(name) : LdapUtil.escapeValue(name);
        return String.format(template, value);
    }

    default String getLdapSecurityPrincipal() {
        return getSystemProperty(Constants.LDAP_SECURITY_PRINCIPAL);
    }

    default void setLdapAdminSecurityPrincipal(final String value) {
        setSystemProperty(Constants.LDAP_ADMIN_SECURITY_PRINCIPAL, value);
    }

    default String getLdapAdminSecurityPrincipal() {
        return getSystemProperty(Constants.LDAP_ADMIN_SECURITY_PRINCIPAL);
    }

    default void setLdapAdminSecurityCredentials(final String value) {
        setSystemProperty(Constants.LDAP_ADMIN_SECURITY_CREDENTIALS,
                Constants.CIPHER_PREFIX + ComponentUtil.getPrimaryCipher().encrypt(value));
    }

    default String getLdapAdminSecurityCredentials() {
        final String value = getSystemProperty(Constants.LDAP_ADMIN_SECURITY_CREDENTIALS);
        if (StringUtil.isNotBlank(value) && value.startsWith(Constants.CIPHER_PREFIX)) {
            return ComponentUtil.getPrimaryCipher().decrypt(value.substring(Constants.CIPHER_PREFIX.length()));
        }
        return value;
    }

    default void setLdapBaseDn(final String value) {
        setSystemProperty(Constants.LDAP_BASE_DN, value);
    }

    default String getLdapBaseDn() {
        return getSystemProperty(Constants.LDAP_BASE_DN);
    }

    default void setLdapAccountFilter(final String value) {
        setSystemProperty(Constants.LDAP_ACCOUNT_FILTER, value);
    }

    default String getLdapAccountFilter() {
        return getSystemProperty(Constants.LDAP_ACCOUNT_FILTER);
    }

    default void setLdapGroupFilter(final String value) {
        setSystemProperty(Constants.LDAP_GROUP_FILTER, value);
    }

    default String getLdapGroupFilter() {
        return getSystemProperty(Constants.LDAP_GROUP_FILTER, StringUtil.EMPTY);
    }

    default void setNotificationLogin(final String value) {
        setSystemProperty(Constants.NOTIFICATION_LOGIN, value);
    }

    default String getNotificationLogin() {
        return getSystemProperty(Constants.NOTIFICATION_LOGIN, StringUtil.EMPTY);
    }

    default void setNotificationAdvanceSearch(final String value) {
        setSystemProperty(Constants.NOTIFICATION_ADVANCE_SEARCH, value);
    }

    default String getNotificationAdvanceSearch() {
        return getSystemProperty(Constants.NOTIFICATION_ADVANCE_SEARCH, StringUtil.EMPTY);
    }

    default void setNotificationSearchTop(final String value) {
        setSystemProperty(Constants.NOTIFICATION_SEARCH_TOP, value);
    }

    default String getNotificationSearchTop() {
        return getSystemProperty(Constants.NOTIFICATION_SEARCH_TOP, StringUtil.EMPTY);
    }

    /**
     * Stores the theme settings ({@code theme.settings}): key=value lines passed to the active theme.
     * A null value removes the property.
     *
     * @param value the settings, one key=value per line
     */
    default void setThemeSettings(final String value) {
        // The screen sends the settings of the option or the variable back as the lines to store, not as written.
        if (!isOverrideValue(Constants.THEME_SETTINGS_PROPERTY, v -> Objects.equals(ThemeSettingsUtil.toStoredValue(v), value))) {
            setSystemProperty(Constants.THEME_SETTINGS_PROPERTY, value);
        }
    }

    /**
     * Returns the raw {@code theme.settings} value, which may hold lines that a hand edit or a
     * backup import left unchecked; use {@link #getThemeSettingsMap()} to serve it.
     *
     * @return the settings, one key=value per line; empty when none is set
     */
    default String getThemeSettings() {
        return getSystemProperty(Constants.THEME_SETTINGS_PROPERTY, StringUtil.EMPTY);
    }

    /**
     * Returns the theme settings to serve, parsed from {@code theme.settings}. Lines that fail the
     * save-time rules are dropped here too, because a hand-edited system.properties or a backup
     * import runs no setter.
     *
     * @return the valid settings in order; empty when none is set
     */
    default Map<String, String> getThemeSettingsMap() {
        return getParsedSystemPropertyValue(THEME_SETTINGS_MAP, getThemeSettings(), ThemeSettingsUtil::sanitize);
    }

    default void setUserAgentName(final String value) {
        setSystemProperty(Constants.CRAWLING_USER_AGENT_PROPERTY, value);
    }

    default String getUserAgentName() {
        return getSystemProperty(Constants.CRAWLING_USER_AGENT_PROPERTY, Constants.CRAWLING_USER_AGENT_PREFIX
                + ComponentUtil.getSystemHelper().getProductVersion() + Constants.CRAWLING_USER_AGENT_SUFFIX);
    }

    default void setLtrModelName(final String value) {
        setSystemProperty(Constants.LTR_MODEL_NAME_PROPERTY, value);
    }

    default String getLtrModelName() {
        return getSystemProperty(Constants.LTR_MODEL_NAME_PROPERTY, StringUtil.EMPTY);
    }

    default void setLtrWindowSize(final int value) {
        setSystemPropertyAsInt(Constants.LTR_WINDOW_SIZE_PROPERTY, value);
    }

    default int getLtrWindowSize() {
        return getSystemPropertyAsInt(Constants.LTR_WINDOW_SIZE_PROPERTY, 100);
    }

    /**
     * Gets the permission fields for Entra ID authentication.
     * Uses new entraid.permission.fields key with fallback to legacy aad.permission.fields,
     * and to {@code mail} when neither key holds a value.
     * @return Array of permission field names.
     */
    default String[] getEntraIdPermissionFields() {
        String value = getSystemProperty("entraid.permission.fields", null);
        if (StringUtil.isBlank(value)) {
            value = getSystemProperty("aad.permission.fields", "mail");
        }
        if (StringUtil.isBlank(value)) {
            // getSystemProperty only substitutes the default when the key is absent, so a key
            // that is present but empty arrives here as "". Splitting it would leave no
            // permission field at all, and the only permissions the user would get are the raw
            // group object IDs -- every document ACL'd by group mail address turns invisible.
            value = "mail";
        }
        return split(value, ",").get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).toArray(n -> new String[n]));
    }

    /**
     * Checks if domain services are enabled for Entra ID authentication.
     * Uses new entraid.use.ds key with fallback to legacy aad.use.ds, and to {@code true} when
     * neither key holds a value.
     * @return true if domain services are enabled, false otherwise.
     */
    default boolean isEntraIdUseDomainServices() {
        String value = getSystemProperty("entraid.use.ds", null);
        if (StringUtil.isBlank(value)) {
            value = getSystemProperty("aad.use.ds", "true");
        }
        if (StringUtil.isBlank(value)) {
            // A present-but-empty key is not the default: getSystemProperty returns "" and the
            // comparison below would answer false, flipping the documented default of true.
            value = Constants.TRUE;
        }
        return Constants.TRUE.equalsIgnoreCase(value);
    }

    default void setSsoType(final String value) {
        setSystemProperty(Constants.SSO_TYPE_PROPERTY, value);
    }

    default String getSsoType() {
        return getSystemProperty(Constants.SSO_TYPE_PROPERTY, Constants.NONE);
    }

    //
    // fess_*.properties
    //

    String getAuthenticationAdminRoles();

    /**
     * The roles that make a user an administrator.
     *
     * <p>Each entry is trimmed and the blank ones are dropped, for the same reason
     * {@link #isAdminUser(String)} does it: a list written with a space after the comma compared its
     * second entry as " name", which no role name can equal. That direction is closed rather than
     * open -- the administrator simply stops being one, on every screen at once -- but it is just as
     * silent, and the two halves of authentication.admin.* should not disagree about what a list is.
     *
     * @return the role names
     */
    default String[] getAuthenticationAdminRolesAsArray() {
        String[] roles = (String[]) propMap.get(AUTHENTICATION_ADMIN_ROLES);
        if (roles == null) {
            roles = split(getAuthenticationAdminRoles(), ",")
                    .get(stream -> stream.map(String::trim).filter(StringUtil::isNotBlank).toArray(n -> new String[n]));
            propMap.put(AUTHENTICATION_ADMIN_ROLES, roles);
        }
        return roles;
    }

    String getSearchResultLinkSchemes();

    /**
     * Returns the schemes search.result.link.schemes allows for a search result link, lower-cased and
     * without the colon. A blank value gives an empty list, so no result link is allowed.
     *
     * @return the schemes
     */
    @SuppressWarnings("unchecked")
    default List<String> getSearchResultLinkSchemesAsList() {
        List<String> schemes = (List<String>) propMap.get(SEARCH_RESULT_LINK_SCHEMES_LIST);
        if (schemes == null) {
            schemes = split(getSearchResultLinkSchemes(), ",").get(stream -> stream.map(s -> s.trim().toLowerCase(Locale.ROOT))
                    .map(s -> s.endsWith(":") ? s.substring(0, s.length() - 1) : s)
                    .filter(StringUtil::isNotBlank)
                    .distinct()
                    .toList());
            propMap.put(SEARCH_RESULT_LINK_SCHEMES_LIST, schemes);
        }
        return schemes;
    }

    /**
     * Checks whether a search result may link to the URL: it has no scheme (a relative URL), or its
     * scheme is one of search.result.link.schemes. The scheme is read the way a browser reads it: tabs and line breaks
     * inside the URL and the spaces and control characters before it are ignored.
     *
     * @param url the URL of a document
     * @return true if a result may link to the URL
     */
    default boolean isSearchResultLinkAllowed(final String url) {
        final String cleaned = url.replaceAll("[\\t\\n\\r]", "");
        int start = 0;
        while (start < cleaned.length() && cleaned.charAt(start) <= ' ') {
            start++;
        }
        final Matcher matcher = URL_SCHEME.matcher(cleaned.substring(start));
        if (!matcher.find()) {
            return true;
        }
        final String scheme = matcher.group(1).toLowerCase(Locale.ROOT);
        return getSearchResultLinkSchemesAsList().contains(scheme);
    }

    String getJvmChunkOptions();

    default String[] getJvmChunkOptionsAsArray() {
        return JvmUtil.filterJvmOptions(getJvmChunkOptions().split("\n"));
    }

    String getJvmCrawlerOptions();

    default String[] getJvmCrawlerOptionsAsArray() {
        return JvmUtil.filterJvmOptions(getJvmCrawlerOptions().split("\n"));
    }

    String getJvmSuggestOptions();

    default String[] getJvmSuggestOptionsAsArray() {
        return JvmUtil.filterJvmOptions(getJvmSuggestOptions().split("\n"));
    }

    String getJvmThumbnailOptions();

    default String[] getJvmThumbnailOptionsAsArray() {
        return JvmUtil.filterJvmOptions(getJvmThumbnailOptions().split("\n"));
    }

    String getCrawlerDocumentHtmlPrunedTags();

    default PrunedTag[] getCrawlerDocumentHtmlPrunedTagsAsArray() {
        PrunedTag[] tags = (PrunedTag[]) propMap.get("crawlerDocumentHtmlPrunedTags");
        if (tags == null) {
            tags = PrunedTag.parse(getCrawlerDocumentHtmlPrunedTags());
            propMap.put("crawlerDocumentHtmlPrunedTags", tags);
        }
        return tags;
    }

    String getCrawlerDocumentCacheHtmlMimetypes();

    default boolean isHtmlMimetypeForCache(final String mimetype) {
        final String[] mimetypes = getCrawlerDocumentCacheHtmlMimetypes().split(",");
        if (mimetypes.length == 1 && StringUtil.isBlank(mimetypes[0])) {
            return true;
        }
        return stream(mimetypes).get(stream -> stream.anyMatch(s -> s.equalsIgnoreCase(mimetype)));
    }

    String getCrawlerDocumentCacheSupportedMimetypes();

    default boolean isSupportedDocumentCacheMimetypes(final String mimetype) {
        final String[] mimetypes = getCrawlerDocumentCacheSupportedMimetypes().split(",");
        if (mimetypes.length == 1 && StringUtil.isBlank(mimetypes[0])) {
            return true;
        }
        return stream(mimetypes).get(stream -> stream.anyMatch(s -> s.equalsIgnoreCase(mimetype)));
    }

    String getIndexerClickCountEnabled();

    default boolean getIndexerClickCountEnabledAsBoolean() {
        return Constants.TRUE.equalsIgnoreCase(getIndexerClickCountEnabled());
    }

    String getIndexerFavoriteCountEnabled();

    default boolean getIndexerFavoriteCountEnabledAsBoolean() {
        return Constants.TRUE.equalsIgnoreCase(getIndexerFavoriteCountEnabled());
    }

    String getIndexerThreadDumpEnabled();

    default boolean getIndexerThreadDumpEnabledAsBoolean() {
        return Constants.TRUE.equalsIgnoreCase(getIndexerThreadDumpEnabled());
    }

    String getIndexBackupTargets();

    String getIndexBackupLogTargets();

    default String[] getIndexBackupAllTargets() {
        return split(getIndexBackupTargets() + "," + getIndexBackupLogTargets(), ",")
                .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).toArray(n -> new String[n]));
    }

    String getJobSystemJobIds();

    default boolean isSystemJobId(final String id) {
        if (StringUtil.isBlank(getJobSystemJobIds())) {
            return false;
        }
        return split(getJobSystemJobIds(), ",").get(stream -> stream.anyMatch(s -> s.equals(id)));
    }

    String getSmbAvailableSidTypes();

    default Integer getAvailableSmbSidType(final int sidType) {
        @SuppressWarnings("unchecked")
        Map<Integer, Integer> params = (Map<Integer, Integer>) propMap.get(SMB_AVAILABLE_SID_TYPES);
        if (params == null) {
            params = split(getSmbAvailableSidTypes(), ",").get(stream -> stream.map(s -> {
                final String[] v = s.split(":");
                if (v.length == 1) {
                    final int x = DfTypeUtil.toInteger(v[0].trim());
                    return new Pair<>(x, x);
                }
                if (v.length == 2) {
                    final int x = DfTypeUtil.toInteger(v[0].trim());
                    final int y = DfTypeUtil.toInteger(v[1].trim());
                    return new Pair<>(x, y);
                }
                return null;
            }).filter(v -> v != null).collect(Collectors.toMap(Pair::getFirst, Pair::getSecond)));
            propMap.put(SMB_AVAILABLE_SID_TYPES, params);
        }
        return params.get(sidType);
    }

    String getSupportedLanguages();

    default String[] getSupportedLanguagesAsArray() {
        return split(getSupportedLanguages(), ",").get(stream -> stream.filter(StringUtil::isNotBlank).toArray(n -> new String[n]));
    }

    String getOnlineHelpSupportedLangs();

    default boolean isOnlineHelpSupportedLang(final String lang) {
        if (StringUtil.isBlank(getOnlineHelpSupportedLangs())) {
            return false;
        }
        return split(getOnlineHelpSupportedLangs(), ",").get(stream -> stream.filter(StringUtil::isNotBlank).anyMatch(s -> s.equals(lang)));
    }

    String getForumSupportedLangs();

    default boolean isForumSupportedLang(final String lang) {
        if (StringUtil.isBlank(getForumSupportedLangs())) {
            return false;
        }
        return split(getForumSupportedLangs(), ",").get(stream -> stream.filter(StringUtil::isNotBlank).anyMatch(s -> s.equals(lang)));
    }

    String getJobTemplateTitleWeb();

    String getJobTemplateTitleFile();

    String getJobTemplateTitleData();

    default String getJobTemplateTitle(final String type) {
        switch (type) {
        case Constants.WEB_CRAWLER_TYPE:
            return getJobTemplateTitleWeb();
        case Constants.FILE_CRAWLER_TYPE:
            return getJobTemplateTitleFile();
        case Constants.DATA_CRAWLER_TYPE:
            return getJobTemplateTitleData();
        case null:
        default:
            break;
        }
        return "None";
    }

    String getSchedulerJobClass();

    default Class<? extends LaJob> getSchedulerJobClassAsClass() {
        try {
            return (Class<? extends LaJob>) Class.forName(getSchedulerJobClass());
        } catch (final ClassNotFoundException e) {
            throw new ClassNotFoundRuntimeException(e);
        }
    }

    String getSchedulerConcurrentExecMode();

    default JobConcurrentExec getSchedulerConcurrentExecModeAsEnum() {
        return JobConcurrentExec.valueOf(getSchedulerConcurrentExecMode());
    }

    String getCrawlerMetadataContentExcludes();

    default boolean isCrawlerMetadataContentIncluded(final String name) {
        // Tika 4 keeps its own bookkeeping under tk: (X-TIKA: in Tika 3). Never fold it into the content, even when the
        // crawler.metadata.content.excludes of an upgraded installation does not list it.
        if (name.startsWith("tk:") || name.startsWith("X-TIKA:")) {
            return false;
        }
        // Content-Length is the size of the file in bytes. As a number in the content it makes a document match a search for
        // that number, so it stays out of the content whatever crawler.metadata.content.excludes says.
        if ("Content-Length".equals(name)) {
            return false;
        }
        Pattern[] patterns = (Pattern[]) propMap.get(CRAWLER_METADATA_CONTENT_EXCLUDES);
        if (patterns == null) {
            patterns = split(getCrawlerMetadataContentExcludes(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(Pattern::compile).toArray(n -> new Pattern[n]));
            propMap.put(CRAWLER_METADATA_CONTENT_EXCLUDES, patterns);
        }
        return !stream(patterns).get(stream -> stream.anyMatch(p -> p.matcher(name).matches()));
    }

    String getCrawlerMetadataContentImageIncludes();

    /**
     * Checks if a metadata field is added to the content of a document. The metadata of an image document (image/*)
     * is added only if it is in crawler.metadata.content.image.includes, as the other metadata of an image is
     * a long list of values about its pixels, its color profile and its camera settings, which is of no use for a search.
     *
     * @param mimeType the MIME type of the document
     * @param name the name of the metadata field
     * @return true if the metadata field is added to the content
     */
    default boolean isCrawlerMetadataContentIncluded(final String mimeType, final String name) {
        if (!isCrawlerMetadataContentIncluded(name)) {
            return false;
        }
        if (mimeType == null || !mimeType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return true;
        }
        Pattern[] patterns = (Pattern[]) propMap.get(CRAWLER_METADATA_CONTENT_IMAGE_INCLUDES);
        if (patterns == null) {
            patterns = split(getCrawlerMetadataContentImageIncludes(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(Pattern::compile).toArray(n -> new Pattern[n]));
            propMap.put(CRAWLER_METADATA_CONTENT_IMAGE_INCLUDES, patterns);
        }
        return stream(patterns).get(stream -> stream.anyMatch(p -> p.matcher(name).matches()));
    }

    String getCrawlerMetadataNameMapping();

    default Tuple3<String, String, String> getCrawlerMetadataNameMapping(final String name) {
        @SuppressWarnings("unchecked")
        Map<String, Tuple3<String, String, String>> params =
                (Map<String, Tuple3<String, String, String>>) propMap.get(CRAWLER_METADATA_NAME_MAPPING);
        if (params == null) {
            params = split(getCrawlerMetadataNameMapping(), "\n").get(stream -> stream.filter(StringUtil::isNotBlank).map(v -> {
                final String[] values = v.split("=");
                if (values.length == 2) {
                    final String[] subValues = values[1].split(":", 3);
                    if (subValues.length == 3) {
                        return new Tuple4<>(values[0], subValues[0], subValues[1], subValues[2]);
                    }
                    if (subValues.length == 2) {
                        return new Tuple4<>(values[0], subValues[0], subValues[1], StringUtil.EMPTY);
                    }
                    return new Tuple4<>(values[0], values[1], Constants.MAPPING_TYPE_ARRAY, StringUtil.EMPTY);
                }
                return null;
            }).collect(Collectors.toMap(Tuple4::getValue1, d -> new Tuple3<>(d.getValue2(), d.getValue3(), d.getValue4()))));
            propMap.put(CRAWLER_METADATA_NAME_MAPPING, params);
        }
        return params.get(name);
    }

    default void addCrawlerMetadataNameMapping(final String name, final String fieldName, final String mappingType,
            final String dateFormat) {
        if (getCrawlerMetadataNameMapping(name) != null) {
            return;
        }

        @SuppressWarnings("unchecked")
        final Map<String, Tuple3<String, String, String>> params =
                (Map<String, Tuple3<String, String, String>>) propMap.get(CRAWLER_METADATA_NAME_MAPPING);
        params.put(name, new Tuple3<>(fieldName, mappingType, dateFormat));
    }

    String getSuggestPopularWordFields();

    default String[] getSuggestPopularWordFieldsAsArray() {
        return split(getSuggestPopularWordFields(), "\n").get(stream -> stream.filter(StringUtil::isNotBlank).toArray(n -> new String[n]));
    }

    String getSuggestPopularWordTags();

    default String[] getSuggestPopularWordTagsAsArray() {
        return split(getSuggestPopularWordTags(), "\n").get(stream -> stream.filter(StringUtil::isNotBlank).toArray(n -> new String[n]));
    }

    String getSuggestPopularWordExcludes();

    default String[] getSuggestPopularWordExcludesAsArray() {
        return split(getSuggestPopularWordExcludes(), "\n")
                .get(stream -> stream.filter(StringUtil::isNotBlank).toArray(n -> new String[n]));
    }

    String getQueryReplaceTermWithPrefixQuery();

    default boolean getQueryReplaceTermWithPrefixQueryAsBoolean() {
        return Boolean.parseBoolean(getQueryReplaceTermWithPrefixQuery());
    }

    String getQueryDefaultLanguages();

    String getQueryLanguageMapping();

    default Map<String, String> getQueryLanguageMappingMap() {
        @SuppressWarnings("unchecked")
        Map<String, String> params = (Map<String, String>) propMap.get(QUERY_LANGUAGE_MAPPING);
        if (params == null) {
            params = stream(getQueryLanguageMapping().split("\n")).get(stream -> stream.filter(StringUtil::isNotBlank).map(v -> {
                final String[] values = v.split("=");
                if (values.length == 2) {
                    return new Pair<>(values[0], values[1]);
                }
                return null;
            }).collect(Collectors.toMap(Pair::getFirst, Pair::getSecond)));
            propMap.put(QUERY_LANGUAGE_MAPPING, params);
        }
        return params;
    }

    default String[] normalizeQueryLanguages(final String[] langs) {
        final Map<String, String> mapping = getQueryLanguageMappingMap();
        return stream(langs).get(stream -> stream.map(s -> {
            if (StringUtil.isBlank(s)) {
                return null;
            }
            final String lang1 = mapping.get(s);
            if (lang1 != null) {
                return lang1;
            }
            return mapping.get(s.split("[\\-_]")[0]);
        }).filter(StringUtil::isNotBlank).distinct().toArray(n -> new String[n]));
    }

    default String[] getQueryLanguages(final Enumeration<Locale> locales, final String[] requestLangs) {
        // default > requestLangs > browser (unless it is turned off)
        if (StringUtil.isNotBlank(getQueryDefaultLanguages())) {
            String[] langs = (String[]) propMap.get(QUERY_DEFAULT_LANGUAGES);
            if (langs == null) {
                langs = split(getQueryDefaultLanguages(), ",").get(stream -> stream.map(String::trim).toArray(n -> new String[n]));
                propMap.put(QUERY_DEFAULT_LANGUAGES, langs);

            }
            return normalizeQueryLanguages(langs);
        }

        if (requestLangs != null && requestLangs.length != 0) {
            return normalizeQueryLanguages(requestLangs);
        }

        if (locales == null || !isBrowserLocaleForSearchUsed()) {
            return StringUtil.EMPTY_STRINGS;
        }

        return normalizeQueryLanguages(Collections.list(locales).stream().map(LocaleUtil::toScriptLocale).map(locale -> {
            final String language = locale.getLanguage();
            final String country = locale.getCountry();
            if (StringUtil.isNotBlank(language)) {
                if (StringUtil.isNotBlank(country)) {
                    return language.toLowerCase(Locale.ROOT) + "-" + country.toLowerCase(Locale.ROOT);
                }
                return language.toLowerCase(Locale.ROOT);
            }
            return null;
        }).toArray(n -> new String[n]));
    }

    default Locale getQueryLocaleFromName(final String name) {
        if (name == null) {
            return Locale.ROOT;
        }
        final String value = name.toLowerCase(Locale.ROOT);
        final Map<String, String> mapping = getQueryLanguageMappingMap();
        for (final String key : mapping.keySet()) {
            if (value.endsWith("_" + key.toLowerCase(Locale.ROOT))) {
                final String[] values = key.split("_");
                switch (values.length) {
                case 1:
                    return new Locale(values[0]);
                case 2:
                    return new Locale(values[0], values[1]);
                case 3:
                    return new Locale(values[0], values[1], values[2]);
                default:
                    break;
                }
            }
        }
        return Locale.ROOT;
    }

    String getLdapAdminUserObjectClasses();

    default Attribute getLdapAdminUserObjectClassAttribute() {
        final Attribute oc = new BasicAttribute("objectClass");
        split(getLdapAdminUserObjectClasses(), ",").of(stream -> stream.filter(StringUtil::isNotBlank).forEach(s -> oc.add(s.trim())));
        return oc;
    }

    String getLdapAdminUserFilter();

    default String getLdapAdminUserFilter(final String name) {
        return String.format(getLdapAdminUserFilter(), LdapUtil.escapeValue(name));
    }

    String getLdapAdminUserBaseDn();

    default String getLdapAdminUserSecurityPrincipal(final String name) {
        final StringBuilder buf = new StringBuilder(100);
        buf.append(String.format(getLdapAdminUserFilter(), LdapUtil.escapeDnValue(name)));
        if (StringUtil.isNotBlank(getLdapAdminUserBaseDn())) {
            buf.append(',').append(getLdapAdminUserBaseDn());
        }
        return buf.toString();
    }

    String getLdapAdminRoleObjectClasses();

    default Attribute getLdapAdminRoleObjectClassAttribute() {
        final Attribute oc = new BasicAttribute("objectClass");
        split(getLdapAdminRoleObjectClasses(), ",").of(stream -> stream.filter(StringUtil::isNotBlank).forEach(s -> oc.add(s.trim())));
        return oc;
    }

    String getLdapAdminRoleFilter();

    default String getLdapAdminRoleFilter(final String name) {
        return String.format(getLdapAdminRoleFilter(), LdapUtil.escapeValue(name));
    }

    String getLdapAdminRoleBaseDn();

    default String getLdapAdminRoleSecurityPrincipal(final String name) {
        final StringBuilder buf = new StringBuilder(100);
        buf.append(String.format(getLdapAdminRoleFilter(), LdapUtil.escapeDnValue(name)));
        if (StringUtil.isNotBlank(getLdapAdminRoleBaseDn())) {
            buf.append(',').append(getLdapAdminRoleBaseDn());
        }
        return buf.toString();
    }

    String getLdapAdminGroupObjectClasses();

    default Attribute getLdapAdminGroupObjectClassAttribute() {
        final Attribute oc = new BasicAttribute("objectClass");
        split(getLdapAdminGroupObjectClasses(), ",").of(stream -> stream.filter(StringUtil::isNotBlank).forEach(s -> oc.add(s.trim())));
        return oc;
    }

    String getLdapAdminGroupFilter();

    default String getLdapAdminGroupFilter(final String name) {
        return String.format(getLdapAdminGroupFilter(), LdapUtil.escapeValue(name));
    }

    String getLdapAdminGroupBaseDn();

    default String getLdapAdminGroupSecurityPrincipal(final String name) {
        final StringBuilder buf = new StringBuilder(100);
        buf.append(String.format(getLdapAdminGroupFilter(), LdapUtil.escapeDnValue(name)));
        if (StringUtil.isNotBlank(getLdapAdminGroupBaseDn())) {
            buf.append(',').append(getLdapAdminGroupBaseDn());
        }
        return buf.toString();
    }

    String getAuthenticationAdminUsers();

    String getAuthenticationAdminUsersIgnoreCase();

    String getAuthenticationLocalUsernamePolicy();

    /**
     * Tells whether authentication.local.username.policy is {@code mapped}: creating or renaming a local
     * user is then refused when the name, once its width, case and Unicode composition are folded, equals
     * that of another user or of a reserved name. Nothing but that refusal changes.
     *
     * <p>{@code preserved} -- the shipped value -- and a blank value are the default, which compares names
     * exactly as typed. Any other value is treated the same way, with one WARN that names it, because an
     * operator who typed {@code Mapped } or {@code map} would otherwise believe the refusal is on.
     * The value is compared without regard to case and with the blanks around it dropped.</p>
     *
     * @return true when the policy is mapped
     */
    default boolean isLocalUsernameCaseMapped() {
        final String value = getAuthenticationLocalUsernamePolicy();
        final String policy = value == null ? "" : value.strip();
        if ("mapped".equalsIgnoreCase(policy)) {
            return true;
        }
        if (!policy.isEmpty() && !"preserved".equalsIgnoreCase(policy)) {
            LogUtil.warnOnce(LogManager.getLogger(FessProp.class), "username.policy",
                    "authentication.local.username.policy is {}, which is neither preserved nor mapped, so preserved is used.",
                    LogUtil.sanitize(policy));
        }
        return false;
    }

    /**
     * Tells whether the names authentication.admin.users reserves are compared without regard to case.
     *
     * <p>auto -- the shipped value -- answers that by whether this Fess resolves names through a
     * directory. With ldap.provider.url set, the reserved names are compared the way a directory
     * compares an account name: it does not distinguish case in one, and Active Directory issues a
     * ticket for any casing. Without it neither path that consults the reserved names can reach a
     * directory -- LdapManager#login returns nothing either way -- so the comparison stays exact, as it
     * always was. true and false decide it outright.
     *
     * @return true when the comparison ignores case
     */
    private boolean isAdminUserNameIgnoreCase() {
        final String value = getAuthenticationAdminUsersIgnoreCase();
        if (Constants.TRUE.equalsIgnoreCase(value)) {
            return true;
        }
        if (Constants.FALSE.equalsIgnoreCase(value)) {
            return false;
        }
        return StringUtil.isNotBlank(getLdapProviderUrl());
    }

    /**
     * Tells whether the given name is one of the names authentication.admin.users reserves.
     *
     * <p>For SSO the setting is a block list -- SpnegoAuthenticator resolves no credential for a name it
     * matches, and FessLoginAssist keeps such a name off the LDAP path -- so where the comparison
     * ignores case the same account cannot come back in under a different spelling.
     *
     * <p>Each entry is trimmed. A comma-separated list is ordinarily written with a space after the
     * comma, and the untrimmed entry is compared as " name", which no user name can equal: every
     * entry but the first would stop reserving anything, silently, in the direction that lets a
     * directory account of that name log in. Every other comma list this interface parses -- the LDAP
     * object classes, the additional sort fields, the trusted proxies -- already trims. Blank entries
     * are dropped for the same reason: a trailing comma cannot be allowed to reserve the empty name.
     *
     * @param username the name to test, as the user typed it or the provider asserted it
     * @return true when the name is reserved
     */
    default boolean isAdminUser(final String username) {
        final boolean ignoreCase = isAdminUserNameIgnoreCase();
        return split(getAuthenticationAdminUsers(), ",").get(stream -> stream.map(String::trim)
                .filter(StringUtil::isNotBlank)
                .anyMatch(s -> ignoreCase ? s.equalsIgnoreCase(username) : s.equals(username)));
    }

    /**
     * Normalizes a name typed at the login form into the name an LDAP account is known by: the blanks
     * around it are dropped and it is cut to {@code ldap.max.username.length} characters when that is not
     * negative. {@code LdapManager#normalizeLoginName} is the entry point for the login itself; it is here
     * so that the login attempt limit, which has no directory in reach, can use the very same rule.
     *
     * @param typedUsername the username as typed, may be null
     * @return the normalized name, or null if the given name is null
     */
    default String normalizeLdapLoginName(final String typedUsername) {
        if (typedUsername == null) {
            return null;
        }
        final String name = typedUsername.strip();
        final int maxLength = getLdapMaxUsernameLengthAsInteger();
        if (maxLength < 0 || name.length() <= maxLength) {
            return name;
        }
        return name.substring(0, maxLength).stripTrailing();
    }

    /**
     * Tells whether a name typed at the login form is reserved by authentication.admin.users, either as
     * typed or in the form the directory would be asked about ({@link #normalizeLdapLoginName(String)}):
     * padded or cut, it would otherwise get past the check and come back from the directory as the
     * reserved account.
     *
     * @param typedUsername the username as typed, may be null
     * @return true when the name is reserved in either form
     */
    default boolean isReservedLoginName(final String typedUsername) {
        return isAdminUser(typedUsername) || isAdminUser(normalizeLdapLoginName(typedUsername));
    }

    /**
     * Returns the name the login attempt limit counts a typed name under.
     *
     * <p>A name that may go to the directory -- one is configured and the name is not reserved -- is
     * counted under the name the directory answers to: with {@code ldap.max.username.length} 5, "alice1"
     * and "alice2" are guesses at one account, and have to share one allowance. Any other name is only
     * stripped: it is never cut, and a local user is known by the whole name. The case is left as typed;
     * the caller that builds the key folds it.</p>
     *
     * <p>The form login and the v2 login build their key from this method, so that both count an attempt
     * in the same bucket.</p>
     *
     * @param typedUsername the username as typed, must not be null
     * @return the name to build the attempt key from
     */
    default String getLoginAttemptName(final String typedUsername) {
        if (StringUtil.isBlank(getLdapProviderUrl()) || isReservedLoginName(typedUsername)) {
            return typedUsername.strip();
        }
        return normalizeLdapLoginName(typedUsername);
    }

    boolean isLdapAdminEnabled();

    default boolean isLdapAdminEnabled(final String username) {
        if (isAdminUser(username)) {
            return false;
        }
        return isLdapAdminEnabled();
    }

    String getRoleSearchDefaultPermissions();

    default String[] getSearchDefaultPermissionsAsArray() {
        final PermissionHelper permissionHelper = ComponentUtil.getPermissionHelper();
        return split(getRoleSearchDefaultPermissions(), ",").get(stream -> stream.map(p -> permissionHelper.encode(p))
                .filter(StringUtil::isNotBlank)
                .distinct()
                .toArray(n -> new String[n]));
    }

    String getRoleSearchDefaultDisplayPermissions();

    default String[] getSearchDefaultDisplayEncodedPermissions() {
        final PermissionHelper permissionHelper = ComponentUtil.getPermissionHelper();
        return split(getRoleSearchDefaultDisplayPermissions(), ",").get(stream -> stream.map(p -> permissionHelper.encode(p))
                .filter(StringUtil::isNotBlank)
                .distinct()
                .toArray(n -> new String[n]));
    }

    default String getSearchDefaultDisplayPermission() {
        return split(getRoleSearchDefaultDisplayPermissions(), ",")
                .get(stream -> stream.filter(StringUtil::isNotBlank).distinct().collect(Collectors.joining("\n")));
    }

    String getQueryGeoFields();

    default String[] getQueryGeoFieldsAsArray() {
        return split(getQueryGeoFields(), ",")
                .get(stream -> stream.map(String::trim).filter(StringUtil::isNotBlank).toArray(n -> new String[n]));
    }

    String getSuggestSearchLogPermissions();

    default boolean isValidSearchLogPermissions(final String[] permissions) {
        if (permissions == null) {
            return false;
        }
        @SuppressWarnings("unchecked")
        List<String> validPermissionList = (List<String>) propMap.get(SUGGEST_SEARCH_LOG_PERMISSIONS);
        if (validPermissionList == null) {
            final PermissionHelper permissionHelper = ComponentUtil.getPermissionHelper();
            validPermissionList = split(getSuggestSearchLogPermissions(), ",")
                    .get(stream -> stream.map(s -> permissionHelper.encode(s)).filter(StringUtil::isNotBlank).collect(Collectors.toList()));
            propMap.put(SUGGEST_SEARCH_LOG_PERMISSIONS, validPermissionList);
        }
        final List<String> list = validPermissionList;
        return stream(permissions).get(stream -> stream.allMatch(v -> list.contains(v)));
    }

    String getRoleSearchUserPrefix();

    String getRoleSearchGuestPermissions();

    default List<String> getSearchGuestRoleList() {
        @SuppressWarnings("unchecked")
        List<String> list = (List<String>) propMap.get(SEARCH_GUEST_ROLE_LIST);
        if (list == null) {
            final PermissionHelper permissionHelper = ComponentUtil.getPermissionHelper();
            list = split(getRoleSearchGuestPermissions(), ",")
                    .get(stream -> stream.map(s -> permissionHelper.encode(s)).filter(StringUtil::isNotBlank).collect(Collectors.toList()));
            list.add(getRoleSearchUserPrefix() + Constants.GUEST_USER);
            propMap.put(SEARCH_GUEST_ROLE_LIST, list);
        }
        return list;
    }

    String getIndexAdminArrayFields();

    default Set<String> getIndexAdminArrayFieldSet() {
        @SuppressWarnings("unchecked")
        Set<String> fieldSet = (Set<String>) propMap.get(INDEX_ADMIN_ARRAY_FIELD_SET);
        if (fieldSet == null) {
            fieldSet = split(getIndexAdminArrayFields(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(INDEX_ADMIN_ARRAY_FIELD_SET, fieldSet);
        }
        return fieldSet;
    }

    default boolean validateIndexArrayFields(final Map<String, Object> source) {
        return invalidIndexArrayFields(source).isEmpty();
    }

    default List<String> invalidIndexArrayFields(final Map<String, Object> source) {
        // TODO always returns empty list
        return split(getIndexAdminArrayFields(), ",").get(stream -> stream.filter(StringUtil::isNotBlank)
                .map(String::trim)
                .filter(s -> isNonEmptyValue(source.get(s)))
                .filter(s -> false) // TODO
                .collect(Collectors.toList()));
    }

    String getIndexAdminDateFields();

    default Set<String> getIndexAdminDateFieldSet() {
        @SuppressWarnings("unchecked")
        Set<String> fieldSet = (Set<String>) propMap.get(INDEX_ADMIN_DATE_FIELD_SET);
        if (fieldSet == null) {
            fieldSet = split(getIndexAdminDateFields(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(INDEX_ADMIN_DATE_FIELD_SET, fieldSet);
        }
        return fieldSet;
    }

    default boolean validateIndexDateFields(final Map<String, Object> source) {
        return invalidIndexDateFields(source).isEmpty();
    }

    default List<String> invalidIndexDateFields(final Map<String, Object> source) {
        return split(getIndexAdminDateFields(), ",").get(
                stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).filter(s -> isNonEmptyValue(source.get(s))).filter(s -> {
                    final Object obj = source.get(s);
                    if (obj instanceof Date) {
                        return false;
                    }
                    return !validateDateTimeString(source.get(s));
                }).collect(Collectors.toList()));
    }

    default boolean validateDateTimeString(final Object obj) {
        if (FessFunctions.parseDate(obj.toString()) != null) {
            return true;
        }
        return false;
    }

    String getIndexAdminIntegerFields();

    default Set<String> getIndexAdminIntegerFieldSet() {
        @SuppressWarnings("unchecked")
        Set<String> fieldSet = (Set<String>) propMap.get(INDEX_ADMIN_INTEGER_FIELD_SET);
        if (fieldSet == null) {
            fieldSet = split(getIndexAdminIntegerFields(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(INDEX_ADMIN_INTEGER_FIELD_SET, fieldSet);
        }
        return fieldSet;
    }

    default boolean validateIndexIntegerFields(final Map<String, Object> source) {
        return invalidIndexIntegerFields(source).isEmpty();
    }

    default List<String> invalidIndexIntegerFields(final Map<String, Object> source) {
        final IntegerTypeValidator integerValidator = new IntegerTypeValidator();
        return split(getIndexAdminIntegerFields(), ",").get(
                stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).filter(s -> isNonEmptyValue(source.get(s))).filter(s -> {
                    final Object obj = source.get(s);
                    if (obj instanceof Number) {
                        return false;
                    }
                    return !integerValidator.isValid(obj.toString(), null);
                }).collect(Collectors.toList()));
    }

    String getIndexAdminLongFields();

    default Set<String> getIndexAdminLongFieldSet() {
        @SuppressWarnings("unchecked")
        Set<String> fieldSet = (Set<String>) propMap.get(INDEX_ADMIN_LONG_FIELD_SET);
        if (fieldSet == null) {
            fieldSet = split(getIndexAdminLongFields(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(INDEX_ADMIN_LONG_FIELD_SET, fieldSet);
        }
        return fieldSet;
    }

    default boolean validateIndexLongFields(final Map<String, Object> source) {
        return invalidIndexLongFields(source).isEmpty();
    }

    default List<String> invalidIndexLongFields(final Map<String, Object> source) {
        final LongTypeValidator longValidator = new LongTypeValidator();
        return split(getIndexAdminLongFields(), ",").get(
                stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).filter(s -> isNonEmptyValue(source.get(s))).filter(s -> {
                    final Object obj = source.get(s);
                    if (obj instanceof Number) {
                        return false;
                    }
                    return !longValidator.isValid(obj.toString(), null);
                }).collect(Collectors.toList()));
    }

    String getIndexAdminFloatFields();

    default Set<String> getIndexAdminFloatFieldSet() {
        @SuppressWarnings("unchecked")
        Set<String> fieldSet = (Set<String>) propMap.get(INDEX_ADMIN_FLOAT_FIELD_SET);
        if (fieldSet == null) {
            fieldSet = split(getIndexAdminFloatFields(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(INDEX_ADMIN_FLOAT_FIELD_SET, fieldSet);
        }
        return fieldSet;
    }

    default boolean validateIndexFloatFields(final Map<String, Object> source) {
        return invalidIndexFloatFields(source).isEmpty();
    }

    default List<String> invalidIndexFloatFields(final Map<String, Object> source) {
        final FloatTypeValidator floatValidator = new FloatTypeValidator();
        return split(getIndexAdminFloatFields(), ",").get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).filter(s -> {
            final Object obj = source.get(s);
            if (obj instanceof Number) {
                return false;
            }
            return !floatValidator.isValid(obj.toString(), null);
        }).collect(Collectors.toList()));
    }

    String getIndexAdminDoubleFields();

    default Set<String> getIndexAdminDoubleFieldSet() {
        @SuppressWarnings("unchecked")
        Set<String> fieldSet = (Set<String>) propMap.get(INDEX_ADMIN_DOUBLE_FIELD_SET);
        if (fieldSet == null) {
            fieldSet = split(getIndexAdminDoubleFields(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(INDEX_ADMIN_DOUBLE_FIELD_SET, fieldSet);
        }
        return fieldSet;
    }

    default boolean validateIndexDoubleFields(final Map<String, Object> source) {
        return invalidIndexDoubleFields(source).isEmpty();
    }

    default List<String> invalidIndexDoubleFields(final Map<String, Object> source) {
        final DoubleTypeValidator doubleValidator = new DoubleTypeValidator();
        return split(getIndexAdminDoubleFields(), ",").get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).filter(s -> {
            final Object obj = source.get(s);
            if (obj instanceof Number) {
                return false;
            }
            return !doubleValidator.isValid(obj.toString(), null);
        }).collect(Collectors.toList()));
    }

    default Map<String, Object> convertToEditableDoc(final Map<String, Object> source) {

        final Set<String> arrayFieldSet = getIndexAdminArrayFieldSet();
        final Set<String> dateFieldSet = getIndexAdminDateFieldSet();
        final Set<String> integerFieldSet = getIndexAdminIntegerFieldSet();
        final Set<String> longFieldSet = getIndexAdminLongFieldSet();
        final Set<String> floatFieldSet = getIndexAdminFloatFieldSet();
        final Set<String> doubleFieldSet = getIndexAdminDoubleFieldSet();

        return source.entrySet().stream().map(e -> {
            final String key = e.getKey();
            Object value = e.getValue();
            if (value == null) {
                value = StringUtil.EMPTY;
            }
            if (value instanceof String || value == null) {
                return new Pair<>(key, value);
            }
            if (arrayFieldSet.contains(key)) {
                if (value instanceof String[]) {
                    value = stream((String[]) value).get(stream -> stream.collect(Collectors.joining("\n")));
                } else if (value instanceof List) {
                    @SuppressWarnings("unchecked")
                    final List<String> list = (List<String>) value;
                    value = list.stream().collect(Collectors.joining("\n"));
                }
            } else if (dateFieldSet.contains(key)) {
                value = FessFunctions.formatDate((Date) value);
            } else if (integerFieldSet.contains(key) || longFieldSet.contains(key) || floatFieldSet.contains(key)
                    || doubleFieldSet.contains(key)) {
                value = value.toString();
            }
            return new Pair<>(key, value);
        }).collect(Collectors.toMap(Pair::getFirst, Pair::getSecond));
    }

    default Map<String, Object> convertToStorableDoc(final Map<String, Object> source) {

        final Set<String> arrayFieldSet = getIndexAdminArrayFieldSet();
        final Set<String> dateFieldSet = getIndexAdminDateFieldSet();
        final Set<String> integerFieldSet = getIndexAdminIntegerFieldSet();
        final Set<String> longFieldSet = getIndexAdminLongFieldSet();
        final Set<String> floatFieldSet = getIndexAdminFloatFieldSet();
        final Set<String> doubleFieldSet = getIndexAdminDoubleFieldSet();

        return source.entrySet().stream().filter(e -> isNonEmptyValue(e.getValue())).map(e -> {
            final String key = e.getKey();
            Object value = e.getValue();
            if (arrayFieldSet.contains(key)) {
                if (value instanceof String[]) {
                    value = Arrays.stream((String[]) value).toList();
                } else if (value instanceof List<?>) {
                    // nothing
                } else {
                    value = split(value.toString(), "\n")
                            .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toList()));
                }
            } else if (dateFieldSet.contains(key)) {
                // TODO time zone
                if (value instanceof Date) {
                    // nothing
                } else {
                    value = FessFunctions.parseDate(value.toString());
                }
            } else if (integerFieldSet.contains(key)) {
                if (value instanceof final Number num) {
                    value = num.intValue();
                } else {
                    value = DfTypeUtil.toInteger(value.toString());
                }
            } else if (longFieldSet.contains(key)) {
                if (value instanceof final Number num) {
                    value = num.longValue();
                } else {
                    value = DfTypeUtil.toLong(value.toString());
                }
            } else if (floatFieldSet.contains(key)) {
                if (value instanceof final Number num) {
                    value = num.floatValue();
                } else {
                    value = DfTypeUtil.toFloat(value.toString());
                }
            } else if (doubleFieldSet.contains(key)) {
                if (value instanceof final Number num) {
                    value = num.doubleValue();
                } else {
                    value = DfTypeUtil.toDouble(value.toString());
                }
            }
            return new Pair<>(key, value);
        }).collect(Collectors.toMap(Pair::getFirst, Pair::getSecond));
    }

    String getIndexAdminRequiredFields();

    default boolean validateIndexRequiredFields(final Map<String, Object> source) {
        return invalidIndexRequiredFields(source).isEmpty();
    }

    default List<String> invalidIndexRequiredFields(final Map<String, Object> source) {
        final RequiredValidator requiredValidator = new RequiredValidator();
        return split(getIndexAdminRequiredFields(), ",").get(stream -> stream.filter(StringUtil::isNotBlank)
                .map(String::trim)
                .filter(s -> !requiredValidator.isValid(source.get(s), null))
                .collect(Collectors.toList()));
    }

    default boolean isNonEmptyValue(final Object value) {
        final RequiredValidator requiredValidator = new RequiredValidator();
        return requiredValidator.isValid(value, null);
    }

    String getCrawlerDocumentSpaceChars();

    default int[] getCrawlerDocumentSpaceCharsAsArray() {
        return getCrawlerDocumentCharsAsArray(CRAWLER_DOCUMENT_SPACE_CHARS, getCrawlerDocumentSpaceChars());
    }

    default String[] getCrawlerDocumentSpaces() {
        String[] spaces = (String[]) propMap.get(CRAWLER_DOCUMENT_SPACES);
        if (spaces == null) {
            spaces = Arrays.stream(getCrawlerDocumentSpaceCharsAsArray()).mapToObj(Character::toString).toArray(n -> new String[n]);
            propMap.put(CRAWLER_DOCUMENT_SPACES, spaces);
        }
        return spaces;
    }

    default int[] getCrawlerDocumentCharsAsArray(final String key, final String spaceStr) {
        int[] spaceChars = (int[]) propMap.get(key);
        if (spaceChars == null) {
            if (spaceStr.startsWith("u")) {
                spaceChars = split(spaceStr, "u")
                        .get(stream -> stream.filter(StringUtil::isNotBlank).mapToInt(s -> Integer.parseInt(s, 16)).toArray());
            } else {
                // backward compatibility
                final int length = spaceStr.length();
                spaceChars = new int[length];
                for (int i = 0; i < length; i++) {
                    spaceChars[i] = spaceStr.codePointAt(i);
                }
            }
            propMap.put(key, spaceChars);
        }
        return spaceChars;
    }

    String getCrawlerDocumentFullstopChars();

    default boolean endsWithFullstop(final String s) {
        if (StringUtil.isBlank(s)) {
            return false;
        }
        final int lastCodePoint = s.codePointBefore(s.length());
        for (final int fullstop : getCrawlerDocumentFullstopCharsAsArray()) {
            if (lastCodePoint == fullstop) {
                return true;
            }
        }
        return false;
    }

    default int[] getCrawlerDocumentFullstopCharsAsArray() {
        return getCrawlerDocumentCharsAsArray(CRAWLER_DOCUMENT_FULLSTOP_CHARS, getCrawlerDocumentFullstopChars());
    }

    String getQueryAdditionalResponseFields();

    default String[] getQueryAdditionalResponseFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalResponseFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalScrollResponseFields();

    default String[] getQueryAdditionalScrollResponseFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalScrollResponseFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalCacheResponseFields();

    default String[] getQueryAdditionalCacheResponseFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalCacheResponseFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalHighlightedFields();

    default String[] getQueryAdditionalHighlightedFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalHighlightedFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalSearchFields();

    default String[] getQueryAdditionalSearchFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalSearchFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalFacetFields();

    default String[] getQueryAdditionalFacetFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalFacetFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalSortFields();

    default String[] getQueryAdditionalSortFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalSortFields(), ",").of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalApiResponseFields();

    default String[] getQueryAdditionalApiResponseFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalApiResponseFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getQueryAdditionalNotAnalyzedFields();

    default String[] getQueryAdditionalNotAnalyzedFields(final String... fields) {
        final List<String> list = new ArrayList<>(fields.length + 10);
        stream(fields).of(stream -> stream.forEach(list::add));
        split(getQueryAdditionalNotAnalyzedFields(), ",")
                .of(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).forEach(list::add));
        return list.toArray(new String[list.size()]);
    }

    String getThumbnailGeneratorTargets();

    default String[] getThumbnailGeneratorTargetsAsArray() {
        return getThumbnailGeneratorTargets().split(",");

    }

    String getApiAdminAccessPermissions();

    default Set<String> getApiAdminAccessPermissionSet() {
        @SuppressWarnings("unchecked")
        Set<String> fieldSet = (Set<String>) propMap.get(API_ADMIN_ACCESS_PERMISSION_SET);
        if (fieldSet == null) {
            fieldSet = split(getApiAdminAccessPermissions(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(API_ADMIN_ACCESS_PERMISSION_SET, fieldSet);
        }
        return fieldSet;
    }

    default boolean isApiAdminAccessAllowed(final Set<String> accessPermissions) {
        return getApiAdminAccessPermissionSet().stream().anyMatch(s -> accessPermissions.contains(s));
    }

    String getUserCodePattern();

    Integer getUserCodeMinLengthAsInteger();

    Integer getUserCodeMaxLengthAsInteger();

    default boolean isValidUserCode(final String userCode) {
        if (userCode == null) {
            return false;
        }

        final int length = userCode.length();
        if (getUserCodeMinLengthAsInteger().intValue() > length || getUserCodeMaxLengthAsInteger().intValue() < length) {
            return false;
        }

        Pattern pattern = (Pattern) propMap.get(USER_CODE_PATTERN);
        if (pattern == null) {
            pattern = Pattern.compile(getUserCodePattern());
            propMap.put(USER_CODE_PATTERN, pattern);
        }
        return pattern.matcher(userCode).matches();
    }

    String getQueryCollapseInnerHitsSorts();

    @SuppressWarnings("rawtypes")
    default OptionalThing<SortBuilder[]> getQueryCollapseInnerHitsSortBuilders() {
        @SuppressWarnings("unchecked")
        OptionalThing<SortBuilder[]> ot = (OptionalThing<SortBuilder[]>) propMap.get(QUERY_COLLAPSE_INNER_HITS_SORTS);
        if (ot == null) {
            final String sorts = getQueryCollapseInnerHitsSorts();
            if (StringUtil.isBlank(sorts)) {
                ot = OptionalThing.empty();
            } else {
                final SortBuilder[] sortBuilders = split(sorts, ",").get(stream -> stream.filter(StringUtil::isNotBlank).map(s -> {
                    final String[] values = s.split(":");
                    if (values.length > 1) {
                        return SortBuilders.fieldSort(values[0]).order("desc".equalsIgnoreCase(values[1]) ? SortOrder.DESC : SortOrder.ASC);
                    }
                    return SortBuilders.fieldSort(values[0]).order(SortOrder.ASC);
                }).toArray(n -> new SortBuilder[n]));
                ot = OptionalThing.of(sortBuilders);
            }
            propMap.put(QUERY_COLLAPSE_INNER_HITS_SORTS, ot);
        }
        return ot;
    }

    String getVirtualHostHeaders();

    default String getVirtualHostHeaderValue() {
        final String value = getVirtualHostValue();
        if (StringUtil.isNotBlank(value)) {
            return value;
        }
        return getVirtualHostHeaders();
    }

    @SuppressWarnings("unchecked")
    default Tuple3<String, String, String>[] getVirtualHosts() {
        return getParsedSystemPropertyValue(VIRTUAL_HOST_HEADERS, getVirtualHostHeaderValue(),
                value -> split(value, "\n").get(stream -> stream.map(s -> {
                    final String[] v1 = s.split("=");
                    if (v1.length == 2) {
                        final String[] v2 = v1[0].split(":", 2);
                        if (v2.length == 2) {
                            return new Tuple3<>(v2[0].trim(), v2[1].trim(), v1[1].replaceAll("[^a-zA-Z0-9_]", StringUtil.EMPTY).trim());
                        }
                    }
                    return null;
                }).filter(v -> {
                    if (v == null) {
                        return false;
                    }
                    if ("admin".equalsIgnoreCase(v.getValue3()) || "common".equalsIgnoreCase(v.getValue3())
                            || "error".equalsIgnoreCase(v.getValue3()) || "login".equalsIgnoreCase(v.getValue3())
                            || "profile".equalsIgnoreCase(v.getValue3())) {
                        return false;
                    }
                    return true;
                }).toArray(n -> new Tuple3[n])));
    }

    String getCrawlerFailureUrlStatusCodes();

    default boolean isCrawlerFailureUrlStatusCodes(final int code) {
        int[] codes = (int[]) propMap.get(CRAWLER_FAILURE_URL_STATUS_CODES);
        if (codes == null) {
            codes = split(getCrawlerFailureUrlStatusCodes(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).flatMapToInt(FessProp::toStatusCodes).toArray());
            propMap.put(CRAWLER_FAILURE_URL_STATUS_CODES, codes);
        }
        for (final int v : codes) {
            if (v == code) {
                return true;
            }
        }
        return false;
    }

    /**
     * Converts an entry of crawler.failure.url.status.codes to HTTP status codes.
     * An entry is a status code such as 404, or a class such as 5xx that stands for 500 to 599.
     */
    private static java.util.stream.IntStream toStatusCodes(final String entry) {
        final String value = entry.trim();
        if (value.matches("[1-5][xX]{2}")) {
            final int first = (value.charAt(0) - '0') * 100;
            return java.util.stream.IntStream.rangeClosed(first, first + 99);
        }
        return java.util.stream.IntStream.of(Integer.parseInt(value));
    }

    Integer getThumbnailHtmlImageMinWidthAsInteger();

    Integer getThumbnailHtmlImageMinHeightAsInteger();

    java.math.BigDecimal getThumbnailHtmlImageMaxAspectRatioAsDecimal();

    default boolean validateThumbnailSize(final int width, final int height) {
        if (width <= 0 || height <= 0 || width < getThumbnailHtmlImageMinWidthAsInteger().intValue()
                || height < getThumbnailHtmlImageMinHeightAsInteger().intValue()) {
            return false;
        }

        final float ratio = getThumbnailHtmlImageMaxAspectRatioAsDecimal().floatValue();
        if ((float) width / (float) height > ratio || (float) height / (float) width > ratio) {
            return false;
        }

        return true;
    }

    String getHttpProxyHost();

    Integer getHttpProxyPortAsInteger();

    String getHttpProxyUsername();

    String getHttpProxyPassword();

    default Proxy getHttpProxy() {
        Proxy proxy = (Proxy) propMap.get(HTML_PROXY);
        if (proxy == null) {
            if (StringUtil.isNotBlank(getHttpProxyHost()) && getHttpProxyPortAsInteger() != null) {
                final SocketAddress addr = new InetSocketAddress(getHttpProxyHost(), getHttpProxyPortAsInteger());
                proxy = new Proxy(Type.HTTP, addr);
                if (StringUtil.isNotBlank(getHttpProxyUsername())) {
                    Authenticator.setDefault(new Authenticator() {
                        @Override
                        protected PasswordAuthentication getPasswordAuthentication() {
                            return new PasswordAuthentication(getHttpProxyUsername(), getHttpProxyPassword().toCharArray());
                        }
                    });
                }
            } else {
                proxy = Proxy.NO_PROXY;
            }
            propMap.put(HTML_PROXY, proxy);
        }
        return proxy;
    }

    String getThumbnailHtmlImageExcludeExtensions();

    default boolean isThumbnailHtmlImageUrl(final String url) {
        if (StringUtil.isBlank(url)) {
            return false;
        }

        String[] excludeExtensions = (String[]) propMap.get(THUMBNAIL_HTML_IMAGE_EXCLUDE_EXTENSIONS);
        if (excludeExtensions == null) {
            excludeExtensions =
                    split(getThumbnailHtmlImageExcludeExtensions(), ",").get(stream -> stream.map(s -> s.toLowerCase(Locale.ROOT).trim())
                            .filter(StringUtil::isNotBlank)
                            .toArray(n -> new String[n]));
            propMap.put(THUMBNAIL_HTML_IMAGE_EXCLUDE_EXTENSIONS, excludeExtensions);
        }

        final String u = url.toLowerCase(Locale.ROOT);
        return !stream(excludeExtensions).get(stream -> stream.anyMatch(s -> u.endsWith(s)));
    }

    String getQueryGsaResponseFields();

    default boolean isGsaResponseFields(final String name) {
        @SuppressWarnings("unchecked")
        Set<String> gsaResponseFieldSet = (Set<String>) propMap.get(QUERY_GSA_RESPONSE_FIELDS);
        if (gsaResponseFieldSet == null) {
            gsaResponseFieldSet = split(getQueryGsaResponseFields(), ",").get(stream -> stream.map(s -> s.toLowerCase(Locale.ROOT).trim())
                    .filter(StringUtil::isNotBlank)
                    .collect(Collectors.toSet()));
            propMap.put(QUERY_GSA_RESPONSE_FIELDS, gsaResponseFieldSet);
        }
        return gsaResponseFieldSet.contains(name.toLowerCase(Locale.ROOT));
    }

    String getApiSearchAcceptReferers();

    default boolean isAcceptedSearchReferer(final String referer) {
        Pattern[] patterns = (Pattern[]) propMap.get(API_SEARCH_ACCEPT_REFERERS);
        if (patterns == null) {
            final String refs = getApiSearchAcceptReferers();
            if (StringUtil.isBlank(refs)) {
                patterns = new Pattern[0];
            } else {
                patterns = split(refs, "\n").get(
                        stream -> stream.filter(StringUtil::isNotBlank).map(s -> Pattern.compile(s.trim())).toArray(n -> new Pattern[n]));
            }
            propMap.put(API_SEARCH_ACCEPT_REFERERS, patterns);
        }
        if (patterns.length == 0) {
            return true;
        }

        if (referer == null) {
            return false;
        }
        return Arrays.stream(patterns).anyMatch(p -> p.matcher(referer).matches());
    }

    String getQueryHighlightContentDescriptionFields();

    default String[] getQueryHighlightContentDescriptionFieldsAsArray() {
        return split(getQueryHighlightContentDescriptionFields(), ",")
                .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).toArray(n -> new String[n]));
    }

    boolean isLdapIgnoreNetbiosName();

    default String getCanonicalLdapName(final String name) {
        if (isLdapIgnoreNetbiosName()) {
            final String[] values = name.split("\\\\");
            if (values.length == 0) {
                // the name consists only of backslashes, so there is no part to extract
                return name;
            }
            if (values.length == 1) {
                return values[0];
            }
            return String.join("\\", Arrays.copyOfRange(values, 1, values.length));
        }
        return name;
    }

    String getLoggingSearchDocsFields();

    default String[] getLoggingSearchDocsFieldsAsArray() {
        String[] fields = (String[]) propMap.get(LOGGING_SEARCH_DOCS_FIELDS);
        if (fields == null) {
            fields = split(getLoggingSearchDocsFields(), ",").get(stream -> stream.map(String::trim).toArray(n -> new String[n]));
            propMap.put(LOGGING_SEARCH_DOCS_FIELDS, fields);
        }
        return fields;
    }

    String getSchedulerTargetName();

    default boolean isSchedulerTarget(final String target) {
        if (StringUtil.isBlank(target)) {
            return true;
        }

        final String myName = getSchedulerTargetName();

        final String[] targets = target.split(",");
        for (String name : targets) {
            name = name.trim();
            if (Constants.DEFAULT_JOB_TARGET.equalsIgnoreCase(name) || StringUtil.isNotBlank(myName) && myName.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    String getApiGsaResponseHeaders();

    /**
     * Parses a newline-separated {@code Name:Value} header configuration into pairs,
     * excluding headers that control CORS / cross-origin disclosure. Excluded (silently,
     * since an interface cannot hold a logger): any header whose name starts with
     * {@code "access-control-"} (case-insensitive) or {@code "timing-allow-origin"}.
     * CORS is controlled exclusively by {@code api.cors.*} / CorsFilter.
     *
     * @param value the raw configured header lines
     * @return the sanitized list of header name/value pairs
     */
    private static List<Pair<String, String>> parseResponseHeaderList(final String value) {
        return split(value, "\n").get(stream -> stream.filter(StringUtil::isNotBlank).map(s -> {
            final String[] values = s.split(":", 2);
            if (values.length == 2) {
                return new Pair<>(values[0], values[1]);
            }
            return new Pair<>(values[0], StringUtil.EMPTY);
        }).filter(pair -> {
            final String name = pair.getFirst().trim().toLowerCase(Locale.ROOT);
            return !name.startsWith("access-control-") && !"timing-allow-origin".equals(name);
        }).collect(Collectors.toList()));
    }

    default List<Pair<String, String>> getApiGsaResponseHeaderList() {
        @SuppressWarnings("unchecked")
        List<Pair<String, String>> list = (List<Pair<String, String>>) propMap.get(API_GSA_RESPONSE_HEADER_LIST);
        if (list == null) {
            list = parseResponseHeaderList(getApiGsaResponseHeaders());
            propMap.put(API_GSA_RESPONSE_HEADER_LIST, list);
        }
        return list;
    }

    String getApiJsonResponseHeaders();

    default List<Pair<String, String>> getApiJsonResponseHeaderList() {
        @SuppressWarnings("unchecked")
        List<Pair<String, String>> list = (List<Pair<String, String>>) propMap.get(API_JSON_RESPONSE_HEADER_LIST);
        if (list == null) {
            list = parseResponseHeaderList(getApiJsonResponseHeaders());
            propMap.put(API_JSON_RESPONSE_HEADER_LIST, list);
        }
        return list;
    }

    String getApiDashboardResponseHeaders();

    default List<Pair<String, String>> getApiDashboardResponseHeaderList() {
        @SuppressWarnings("unchecked")
        List<Pair<String, String>> list = (List<Pair<String, String>>) propMap.get(API_DASHBOARD_RESPONSE_HEADER_LIST);
        if (list == null) {
            list = parseResponseHeaderList(getApiDashboardResponseHeaders());
            propMap.put(API_DASHBOARD_RESPONSE_HEADER_LIST, list);
        }
        return list;
    }

    String getApiCorsAllowOrigin();

    default List<String> getApiCorsAllowOriginList() {
        @SuppressWarnings("unchecked")
        List<String> list = (List<String>) propMap.get(CORS_ALLOW_ORIGIN);
        if (list == null) {
            list = split(getApiCorsAllowOrigin(), "[\\n,]").get(stream -> stream.map(String::trim)
                    .filter(StringUtil::isNotEmpty)
                    .filter(s -> !"null".equalsIgnoreCase(s))
                    .collect(Collectors.toList()));
            propMap.put(CORS_ALLOW_ORIGIN, list);
        }
        return list;
    }

    String getIndexerLanguageFields();

    default String[] getIndexerLanguageFieldsAsArray() {
        return split(getIndexerLanguageFields(), ",").get(stream -> stream.map(String::trim).toArray(n -> new String[n]));

    }

    // session.tracking.modes and session.cookie.secure are no longer in fess_config.properties, which configures
    // Fess and not Tomcat. These read them for an installation that set them before tomcat_config.properties had them.

    default Set<String> getSessionTrackingModesAsSet() {
        return split(getOrDefault("session.tracking.modes", StringUtil.EMPTY), ",").get(stream -> stream.map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.toUpperCase(Locale.ENGLISH))
                .collect(Collectors.toSet()));
    }

    default boolean isSessionCookieSecureEnabled() {
        return Constants.TRUE.equalsIgnoreCase(getOrDefault("session.cookie.secure", StringUtil.EMPTY));
    }

    String getQueryTrackTotalHits();

    default Object getQueryTrackTotalHitsValue() {
        Object value = propMap.get(QUERY_TRACK_TOTAL_HITS_VALUE);
        if (value == null) {
            final String v = getQueryTrackTotalHits();
            if (Constants.TRUE.equalsIgnoreCase(v)) {
                value = Boolean.TRUE;
            } else if (Constants.FALSE.equalsIgnoreCase(v)) {
                value = Boolean.FALSE;
            } else {
                try {
                    value = DfTypeUtil.toInteger(v);
                } catch (final NumberFormatException e) {
                    value = StringUtil.EMPTY;
                }
            }
            propMap.put(QUERY_TRACK_TOTAL_HITS_VALUE, value);
        }
        return value;
    }

    Integer getProcessorsAsInteger();

    default int availableProcessors() {
        final int num = getProcessorsAsInteger();
        if (num > 0) {
            return num;
        }
        return Runtime.getRuntime().availableProcessors();
    }

    Integer getCrawlerHttpThreadPoolSizeAsInteger();

    default int getCrawlerHttpProcessors() {
        final int num = getCrawlerHttpThreadPoolSizeAsInteger();
        if (num > 0) {
            return num;
        }
        return Runtime.getRuntime().availableProcessors();
    }

    String getPluginVersionFilter();

    default boolean isTargetPluginVersion(final String version) {
        final Pattern pattern;
        if (StringUtil.isBlank(getPluginVersionFilter())) {
            pattern = Pattern.compile("^" + Pattern.quote(ComponentUtil.getSystemHelper().getProductVersion()) + ".*");
        } else {
            pattern = Pattern.compile(getPluginVersionFilter());
        }
        return pattern.matcher(version).matches();
    }

    String getQueryHighlightBoundaryChars();

    default char[] getQueryHighlightBoundaryCharsAsArray() {
        final int[] values = getCrawlerDocumentCharsAsArray(QUERY_HIGHLIGHT_BOUNDARY_CHARS, getQueryHighlightBoundaryChars());
        final char[] chars = new char[values.length];
        for (int i = 0; i < values.length; i++) {
            chars[i] = (char) values[i];
        }
        return chars;
    }

    String getQueryHighlightTerminalChars();

    default int[] getQueryHighlightTerminalCharsAsArray() {
        return getCrawlerDocumentCharsAsArray(QUERY_HIGHLIGHT_TERMINAL_CHARS, getQueryHighlightTerminalChars());
    }

    String getHttpFileuploadMaxSize();

    default Long getHttpFileuploadMaxSizeAsLong() {
        final String value = getHttpFileuploadMaxSize();
        return value != null ? DfTypeUtil.toLong(value) : null;
    }

    String getHttpFileuploadThresholdSize();

    default Long getHttpFileuploadThresholdSizeAsLong() {
        final String value = getHttpFileuploadThresholdSize();
        return value != null ? DfTypeUtil.toLong(value) : null;
    }

    String getPasswordInvalidAdminPasswords();

    /**
     * Gets the passwords of {@code password.invalid.admin.passwords}, one per line, without blanks around them.
     *
     * @return the passwords a session may not stay open with; empty when the setting lists none
     */
    default List<String> getPasswordInvalidAdminPasswordList() {
        return split(getPasswordInvalidAdminPasswords(), "\n")
                .get(stream -> stream.map(String::trim).filter(StringUtil::isNotEmpty).toList());
    }

    default boolean isValidAdminPassword(final String password) {
        return getPasswordInvalidAdminPasswordList().stream().noneMatch(s -> s.equals(password));
    }

    Integer getPasswordMinLengthAsInteger();

    boolean isPasswordRequireUppercase();

    boolean isPasswordRequireLowercase();

    boolean isPasswordRequireDigit();

    boolean isPasswordRequireSpecialChar();

    String getSearchlogRequestHeaders();

    default String[] getSearchlogRequestHeadersAsArray() {
        return split(getSearchlogRequestHeaders(), ",")
                .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).toArray(n -> new String[n]));
    }

    String getApiPingSearchEngineFields();

    default Set<String> getApiPingEsFieldSet() {
        Set<String> value = (Set<String>) propMap.get(API_PING_SEARCH_ENGINE_FIELD_SET);
        if (value == null) {
            value = split(getApiPingSearchEngineFields(), ",")
                    .get(stream -> stream.filter(StringUtil::isNotBlank).map(String::trim).collect(Collectors.toSet()));
            propMap.put(API_PING_SEARCH_ENGINE_FIELD_SET, value);
        }
        return value;
    }

    String get(String propertyKey);

    String getSearchEngineType();

    /**
     * Returns the canonical search engine type: the deprecated {@code cloud} is reported as
     * {@code vanilla} and every other value, including a custom one, is returned as configured.
     * Use {@link #getSearchEngineType()} for the raw configured value.
     *
     * @return the canonical search engine type
     */
    default String getFesenType() {
        return canonicalizeFesenType(getSearchEngineType());
    }

    /**
     * Maps the deprecated {@code cloud} search engine type to {@code vanilla}. Any other value,
     * including {@code null} and custom types, is returned unchanged.
     *
     * @param type the configured search engine type
     * @return the canonical search engine type
     */
    @SuppressWarnings("deprecation")
    static String canonicalizeFesenType(final String type) {
        return Constants.FESEN_TYPE_CLOUD.equals(type) ? Constants.FESEN_TYPE_VANILLA : type;
    }

    /**
     * Checks whether the search engine runs without the CodeLibs plugins ({@code vanilla} or {@code aws}).
     *
     * @return true if the CodeLibs plugins are not available
     */
    default boolean isFesenPluginless() {
        final String type = canonicalizeFesenType(getFesenType());
        return Constants.FESEN_TYPE_VANILLA.equals(type) || Constants.FESEN_TYPE_AWS.equals(type);
    }

    /**
     * Returns the name of the {@code _<type>} resource directory that holds the index and suggest
     * definitions: {@code vanilla} for both plugin-less types, otherwise the canonical type.
     *
     * @return the resource type
     */
    default String getFesenResourceType() {
        return isFesenPluginless() ? Constants.FESEN_TYPE_VANILLA : canonicalizeFesenType(getFesenType());
    }

    String getSearchEngineHttpUrl();

    default String getFesenHttpUrl() {
        return getSearchEngineHttpUrl();
    }

    String getSearchEngineHttpSslCertificateAuthorities();

    default String getFesenHttpSslCertificateAuthorities() {
        return getSearchEngineHttpSslCertificateAuthorities();
    }

    String getSearchEngineUsername();

    default String getFesenUsername() {
        return getSearchEngineUsername();
    }

    String getSearchEnginePassword();

    default String getFesenPassword() {
        return getSearchEnginePassword();
    }

    Integer getAsInteger(String propertyKey);

    Integer getSearchEngineHeartbeatIntervalAsInteger();

    default long getFesenHeartbeatInterval() {
        final Integer value = getSearchEngineHeartbeatIntervalAsInteger();
        if (value != null) {
            return value.longValue();
        }
        return 10000L;
    }

    Integer getSearchEngineHttpConnectionTimeoutAsInteger();

    default int getFesenHttpConnectionTimeout() {
        final Integer value = getSearchEngineHttpConnectionTimeoutAsInteger();
        if (value != null) {
            return value.intValue();
        }
        return 10000;
    }

    Integer getSearchEngineHttpSocketTimeoutAsInteger();

    default int getFesenHttpSocketTimeout() {
        final Integer value = getSearchEngineHttpSocketTimeoutAsInteger();
        if (value != null) {
            return value.intValue();
        }
        return 300000;
    }

    // ===================================================================================
    //                                                                         Rate Limit
    //                                                                         ==========
    String RATE_LIMIT_WHITELIST_IPS_SET = "rateLimitWhitelistIpsSet";

    String RATE_LIMIT_BLOCKED_IPS_SET = "rateLimitBlockedIpsSet";

    String getRateLimitWhitelistIps();

    default Set<String> getRateLimitWhitelistIpsAsSet() {
        @SuppressWarnings("unchecked")
        Set<String> set = (Set<String>) propMap.get(RATE_LIMIT_WHITELIST_IPS_SET);
        if (set == null) {
            set = split(getRateLimitWhitelistIps(), ",").get(stream -> stream.map(String::trim)
                    .filter(StringUtil::isNotEmpty)
                    .map(FessProp::normalizeIpAddress)
                    .collect(Collectors.toSet()));
            propMap.put(RATE_LIMIT_WHITELIST_IPS_SET, set);
        }
        return set;
    }

    /**
     * Tells whether {@code ip} is one of the addresses listed in {@code rate.limit.whitelist.ips}.
     * <p>
     * Both sides are canonicalised first, for the same reason as {@link #isRateLimitTrustedProxy}:
     * the shipped default lists {@code ::1}, while {@code getRemoteAddr()} reports the IPv6
     * loopback as {@code 0:0:0:0:0:0:0:1}, so a plain string match left a client on IPv6 loopback
     * rate limited and then blocked.
     * </p>
     *
     * @param ip the client address to test, may be null
     * @return true when the address is whitelisted
     */
    default boolean isRateLimitWhitelisted(final String ip) {
        if (StringUtil.isBlank(ip)) {
            return false;
        }
        return getRateLimitWhitelistIpsAsSet().contains(normalizeIpAddress(ip));
    }

    String getRateLimitBlockedIps();

    default Set<String> getRateLimitBlockedIpsAsSet() {
        @SuppressWarnings("unchecked")
        Set<String> set = (Set<String>) propMap.get(RATE_LIMIT_BLOCKED_IPS_SET);
        if (set == null) {
            set = split(getRateLimitBlockedIps(), ",").get(stream -> stream.map(String::trim)
                    .filter(StringUtil::isNotEmpty)
                    .map(FessProp::normalizeIpAddress)
                    .collect(Collectors.toSet()));
            propMap.put(RATE_LIMIT_BLOCKED_IPS_SET, set);
        }
        return set;
    }

    /**
     * Tells whether {@code ip} is one of the addresses listed in {@code rate.limit.blocked.ips}.
     * <p>
     * Both sides are canonicalised first, as in {@link #isRateLimitWhitelisted}, so an IPv6 address
     * is blocked however it is spelled in the configuration or by {@code getRemoteAddr()}.
     * </p>
     *
     * @param ip the client address to test, may be null
     * @return true when the address is statically blocked
     */
    default boolean isRateLimitBlockedIp(final String ip) {
        if (StringUtil.isBlank(ip)) {
            return false;
        }
        return getRateLimitBlockedIpsAsSet().contains(normalizeIpAddress(ip));
    }

    /** Matches a dotted-quad, so only real IPv4 literals reach InetAddress. */
    Pattern IPV4_LITERAL_PATTERN = Pattern.compile("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}");

    String RATE_LIMIT_TRUSTED_PROXIES_SET = "rateLimitTrustedProxiesSet";

    String getRateLimitTrustedProxies();

    default Set<String> getRateLimitTrustedProxiesAsSet() {
        @SuppressWarnings("unchecked")
        Set<String> set = (Set<String>) propMap.get(RATE_LIMIT_TRUSTED_PROXIES_SET);
        if (set == null) {
            set = split(getRateLimitTrustedProxies(), ",").get(stream -> stream.map(String::trim)
                    .filter(StringUtil::isNotEmpty)
                    .map(FessProp::normalizeIpAddress)
                    .collect(Collectors.toSet()));
            propMap.put(RATE_LIMIT_TRUSTED_PROXIES_SET, set);
        }
        return set;
    }

    /**
     * Tells whether {@code ip} is one of the proxies listed in {@code rate.limit.trusted.proxies}.
     * <p>
     * Both sides are canonicalised first, because the comparison used to be a plain string match
     * against {@code getRemoteAddr()} and the two spellings of the IPv6 loopback are not the same
     * string: the shipped default lists {@code ::1}, while Java renders that address as
     * {@code 0:0:0:0:0:0:0:1}. A reverse proxy reaching Fess over IPv6 loopback -- which is what
     * {@code proxy_pass http://localhost:8080} resolves to on a host where {@code localhost}
     * prefers IPv6 -- was therefore silently untrusted, so every client behind it shared one
     * rate-limit bucket and the forwarded-header handling never applied.
     * </p>
     *
     * @param ip the peer address to test, may be null
     * @return true when the peer is a configured trusted proxy
     */
    default boolean isRateLimitTrustedProxy(final String ip) {
        if (StringUtil.isBlank(ip)) {
            return false;
        }
        return getRateLimitTrustedProxiesAsSet().contains(normalizeIpAddress(ip));
    }

    /**
     * Canonicalises an IP address literal so that equivalent spellings compare equal.
     * <p>
     * Only literals are converted. A value that is neither an IPv4 nor an IPv6 literal is
     * returned unchanged, so that a hostname left in the configuration can never make this a
     * DNS lookup on the request path.
     * </p>
     *
     * @param value the configured or observed address
     * @return the canonical form, or {@code value} when it is not an address literal
     */
    static String normalizeIpAddress(final String value) {
        if (value == null) {
            return null;
        }
        final String trimmed = value.trim();
        if (trimmed.isEmpty() || !(trimmed.indexOf(':') >= 0 || IPV4_LITERAL_PATTERN.matcher(trimmed).matches())) {
            return trimmed;
        }
        try {
            return InetAddress.getByName(trimmed).getHostAddress();
        } catch (final UnknownHostException e) {
            return trimmed;
        }
    }

    String THEME_API_CSRF_SERVER_ORIGINS_SET = "themeApiCsrfServerOriginsSet";

    String getThemeApiCsrfServerOrigins();

    default Set<String> getThemeApiCsrfServerOriginsAsSet() {
        @SuppressWarnings("unchecked")
        Set<String> set = (Set<String>) propMap.get(THEME_API_CSRF_SERVER_ORIGINS_SET);
        if (set == null) {
            set = split(getThemeApiCsrfServerOrigins(), "[\\n,]")
                    .get(stream -> stream.map(String::trim).filter(StringUtil::isNotEmpty).collect(Collectors.toSet()));
            propMap.put(THEME_API_CSRF_SERVER_ORIGINS_SET, set);
        }
        return set;
    }

    /**
     * Resolves {@code api.chat.rate.limit.per.user.per.minute} from the system
     * properties, defaulting to {@code 30} on absence or parse failure. A return
     * value &le; 0 disables the chat rate limit entirely.
     *
     * <p>This single threshold governs both chat throttle buckets: authenticated callers
     * are limited per server-validated username, while guest / anonymous callers are
     * limited per client IP (see {@code ChatApiHelper#resolveChatRateLimitKey}). The
     * property name keeps its {@code per.user} form for backward compatibility.</p>
     *
     * @return max chat requests per minute per throttle key, or {@code <= 0} to disable
     */
    default int getChatRateLimitPerMinute() {
        try {
            return Integer.parseInt(getSystemProperty("api.chat.rate.limit.per.user.per.minute", "30"));
        } catch (final NumberFormatException e) {
            return 30;
        }
    }

    /**
     * Resolves {@code api.chat.max.concurrent.requests.per.user} from the system properties,
     * defaulting to {@code 3} on absence or parse failure. It caps the chat requests running at the
     * same time per throttle key, the same key as {@link #getChatRateLimitPerMinute()}. A return
     * value &le; 0 disables the cap.
     *
     * @return max chat requests running at the same time per throttle key, or {@code <= 0} to disable
     */
    default int getChatMaxConcurrentRequestsPerUser() {
        try {
            return Integer.parseInt(getSystemProperty("api.chat.max.concurrent.requests.per.user", "3"));
        } catch (final NumberFormatException e) {
            return 3;
        }
    }

    /**
     * Returns how often, in milliseconds, the progress of the running crawls is written to the crawl
     * configurations ({@code crawler.progress.interval}, in seconds). A blank, unparsable or non-positive
     * value falls back to 10 seconds, and a value above one day is taken as one day.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return the interval in milliseconds
     */
    default long getCrawlerProgressIntervalOrDefault() {
        long seconds = 10;
        try {
            final long value = Long.parseLong(get("crawler.progress.interval").trim());
            if (value > 0) {
                seconds = Math.min(value, 86400L);
            }
        } catch (final RuntimeException e) {
            // blank or not a number: keep the default
        }
        return seconds * 1000L;
    }

    /**
     * Returns the maximum allowed length for a v2 API string query parameter
     * (e.g. {@code q}, {@code sort}, {@code collapse_group}). Enforced server-side per
     * OWASP API4:2023 guidance.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum character length; defaults to {@code 1000}
     */
    default int getApiParamMaxLengthOrDefault() {
        final Integer value = getAsInteger("api.param.max.length");
        return value != null ? value : 1000;
    }

    /**
     * Returns the maximum number of values allowed for a v2 API repeatable
     * query parameter (e.g. array-typed fields).
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum item count; defaults to {@code 100}
     */
    default int getApiParamMaxArraySizeOrDefault() {
        final Integer value = getAsInteger("api.param.max.array.size");
        return value != null ? value : 100;
    }

    /**
     * Returns the maximum allowed length for a password field submitted via the
     * v2 API.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum character length; defaults to {@code 100}
     */
    default int getPasswordMaxLengthOrDefault() {
        final Integer value = getAsInteger("password.max.length");
        return value != null ? value : 100;
    }

    /**
     * Returns the upper clamp for the {@code facet.size} parameter applied at
     * the search chokepoint.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum facet field size; defaults to {@code 1000}
     */
    default int getQueryFacetFieldsSizeMaxOrDefault() {
        final Integer value = getAsInteger("query.facet.fields.size.max");
        return value != null ? value : 1000;
    }

    /**
     * Returns the upper clamp for the {@code facet.minDocCount} parameter applied
     * at the search chokepoint. Read as a long because the value (and its default)
     * may exceed the {@code int} range.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum facet minimum document count; defaults to {@code 2147483647}
     */
    default long getQueryFacetFieldsMinDocCountMaxOrDefault() {
        final String value = get("query.facet.fields.min_doc_count.max");
        if (value != null) {
            try {
                return Long.parseLong(value.trim());
            } catch (final NumberFormatException e) {
                // Fall through to the default when the configured value is not a valid long.
            }
        }
        return 2147483647L;
    }

    /**
     * Returns the maximum click-log timestamp ({@code rt}, epoch milliseconds)
     * accepted by the v2 click API. Read as a long because the value (and its
     * default) exceeds the {@code int} range.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum accepted {@code rt}; defaults to {@code 9999999999999}
     */
    default long getApiClickMaxTimestampOrDefault() {
        final String value = get("api.click.max.timestamp");
        if (value != null) {
            try {
                return Long.parseLong(value.trim());
            } catch (final NumberFormatException e) {
                // Fall through to the default when the configured value is not a valid long.
            }
        }
        return 9999999999999L;
    }

    /**
     * Returns the maximum number of space-separated terms (ASCII or ideographic space) accepted in the
     * {@code q} parameter of the v2 suggest-words API. Each term costs several analysis calls.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum count; defaults to {@code 20}
     */
    default int getApiSuggestMaxTermsOrDefault() {
        final Integer value = getAsInteger("api.suggest.max.terms");
        return value != null ? value : 20;
    }

    /**
     * Returns the maximum number of distinct {@code lang} values accepted by the v2 suggest-words API.
     * Each language multiplies the analysis calls made for every term of {@code q}.
     *
     * <p>Named {@code ...OrDefault} rather than {@code ...AsInteger}/{@code ...AsLong} on purpose: freegen
     * emits those two suffixes for every key in {@code fess_config.properties}, and a generated declaration
     * in {@link FessConfig} plus its {@code SimpleImpl} body would override this default and drop the
     * fallback below.</p>
     *
     * @return maximum count; defaults to {@code 5}
     */
    default int getApiSuggestMaxLanguagesOrDefault() {
        final Integer value = getAsInteger("api.suggest.max.languages");
        return value != null ? value : 5;
    }

    Integer getRankFusionPaginationDepthAsInteger();

    Integer getIndexerMaxResultWindowSizeAsInteger();

    /**
     * Returns the pagination depth sent with a search fused in the search engine, which is also
     * how many fused results such a search can page through.
     *
     * <p>This is {@code rank.fusion.pagination_depth}, but never more than
     * {@code indexer.max.result.window.size}, the value Fess takes for the index's
     * {@code index.max_result_window}: the search engine rejects a hybrid query whose
     * pagination depth is above that setting.</p>
     *
     * <p>A search sent with a {@code fusion} block ranks a window of this size instead, which the
     * search engine caps at {@value #MAX_FUSION_WINDOW_SIZE}.</p>
     *
     * @return the pagination depth for engine-side fusion
     */
    default int getRankFusionEnginePaginationDepth() {
        final int depth = Math.min(getRankFusionPaginationDepthAsInteger().intValue(), getIndexerMaxResultWindowSizeAsInteger().intValue());
        return isRankFusionEngineFusionBlock() ? Math.min(depth, MAX_FUSION_WINDOW_SIZE) : depth;
    }

    /**
     * Tells whether engine-side fusion is sent as a {@code fusion} block rather than with a search
     * pipeline. This is {@code rank.fusion.mode=fusion}, except while search results are collapsed:
     * a fusion block ranks its window before the results are collapsed, so the pages past the
     * groups in that window would be empty.
     *
     * @return true when a fused search carries a {@code fusion} block
     */
    default boolean isRankFusionEngineFusionBlock() {
        return getRankFusionModeType() == RankFusionMode.FUSION && getResultCollapseType() == CollapseType.NONE;
    }

    String getRankFusionMode();

    /**
     * Returns the mode {@code rank.fusion.mode} names. A blank or unknown value is
     * {@link RankFusionMode#KEYWORD}; {@code RankFusionProcessor} reports an unknown one at startup.
     *
     * @return the rank fusion mode
     */
    default RankFusionMode getRankFusionModeType() {
        final RankFusionMode mode = RankFusionMode.parse(getRankFusionMode());
        return mode != null ? mode : RankFusionMode.KEYWORD;
    }
}

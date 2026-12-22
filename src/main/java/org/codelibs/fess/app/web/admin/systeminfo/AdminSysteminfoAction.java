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
package org.codelibs.fess.app.web.admin.systeminfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.codelibs.core.lang.StringUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.fess.Constants;
import org.codelibs.fess.annotation.Secured;
import org.codelibs.fess.app.web.base.FessAdminAction;
import org.codelibs.fess.exception.ContainerNotAvailableException;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.ConfigEnvUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.SecretKeyUtil;
import org.codelibs.fess.util.RenderDataUtil;
import org.codelibs.fess.util.SystemUtil;
import org.lastaflute.core.direction.ObjectiveConfig;
import org.lastaflute.web.Execute;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.render.RenderData;
import org.lastaflute.web.ruts.process.ActionRuntime;

import jakarta.annotation.Resource;

/**
 * Admin action for System Info.
 *
 */
public class AdminSysteminfoAction extends FessAdminAction {

    /**
     * Default constructor.
     */
    public AdminSysteminfoAction() {
    }

    /** Role name for admin system info operations */
    public static final String ROLE = "admin-systeminfo";

    /** The placeholder shown in place of a sensitive value. */
    public static final String MASKED_VALUE = "XXXXXXXX";

    /** The start of a {@code -Dkey=} option: at the start of the text or after a space or a quote. */
    private static final Pattern JVM_OPTION_PATTERN = Pattern.compile("(?<![^\\s\"'])([\"']?)-D([^\\s=\"']+)=");

    /** A setting that holds the options of a child JVM, one per line. */
    private static final Pattern CHILD_JVM_OPTIONS_KEY = Pattern.compile("jvm\\.[a-z]+\\.options");

    /** The start of a line of those options that sets a property, after the Java versions it applies to if any. */
    private static final Pattern CHILD_JVM_PROPERTY_PATTERN = Pattern.compile("(?:[0-9]+-?:)?-D([^=]+)=");

    /** A line of a {@code key=value} text: the key and "=", then the value. */
    // matched only from the start of a line, so that a long line without "=" costs linear time
    private static final Pattern PROPERTY_LINE_PATTERN = Pattern.compile("(?<![^\\r\\n])([^=\\r\\n]+=)([^\\r\\n]+)");

    // ===================================================================================
    //                                                                           Attribute
    //                                                                           =========
    /** System properties for retrieving configuration information. */
    @Resource
    protected DynamicProperties systemProperties;

    private static final String[] bugReportLabels =
            { "file.separator", "file.encoding", "java.runtime.version", "java.vm.info", "java.vm.name", "java.vm.vendor",
                    "java.vm.version", "os.arch", "os.name", "os.version", "user.country", "user.language", "user.timezone" };

    // ===================================================================================
    //                                                                               Hook
    //                                                                              ======
    @Override
    protected void setupHtmlData(final ActionRuntime runtime) {
        super.setupHtmlData(runtime);
        runtime.registerData("helpLink", systemHelper.getHelpLink(fessConfig.getOnlineHelpNameSysteminfo()));
    }

    @Override
    protected String getActionRole() {
        return ROLE;
    }

    // ===================================================================================
    //                                                                              Index
    //                                                                      ==============
    /**
     * Displays the system information page with environment, properties, and configuration details.
     *
     * @return HTML response for the system info page
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse index() {
        return asHtml(path_AdminSysteminfo_AdminSysteminfoJsp).renderWith(data -> {
            registerEnvItems(data);
            registerPropItems(data);
            registerFessPropItems(data);
            registerBugReportItems(data);
        });
    }

    // ===================================================================================
    //                                                                        Assist Logic
    //                                                                        ============

    /**
     * Registers environment variables for rendering.
     *
     * @param data the render data to populate
     */
    protected void registerEnvItems(final RenderData data) {
        RenderDataUtil.register(data, "envItems", getEnvItems());
    }

    /**
     * Registers system properties for rendering.
     *
     * @param data the render data to populate
     */
    protected void registerPropItems(final RenderData data) {
        RenderDataUtil.register(data, "propItems", getPropItems());
    }

    /**
     * Registers Fess-specific properties for rendering.
     *
     * @param data the render data to populate
     */
    protected void registerFessPropItems(final RenderData data) {
        RenderDataUtil.register(data, "fessPropItems", getFessPropItems(fessConfig));
    }

    /**
     * Registers bug report items for rendering.
     *
     * @param data the render data to populate
     */
    protected void registerBugReportItems(final RenderData data) {
        RenderDataUtil.register(data, "bugReportItems", getBugReportItems());
    }

    /**
     * Gets a list of environment variables as key-value pairs. The value of a variable of a setting of Fess
     * (FESS_CONFIG_*, FESS_SYSTEM_*) or of a variable whose name says that it holds a secret
     * ({@link SecretKeyUtil#isSecretEnvName(String)}, such as {@code MY_SERVICE_TOKEN}) is masked.
     *
     * @return list of environment variable items
     */
    public static List<Map<String, String>> getEnvItems() {
        return getEnvItems(System.getenv());
    }

    /**
     * Gets a list of the given environment variables as key-value pairs, masked as {@link #getEnvItems()} does.
     *
     * @param env the environment variables
     * @return list of environment variable items
     */
    protected static List<Map<String, String>> getEnvItems(final Map<String, String> env) {
        final List<Map<String, String>> itemList = new ArrayList<>();
        for (final Map.Entry<String, String> entry : env.entrySet()) {
            final String name = entry.getKey();
            itemList.add(SecretKeyUtil.isSecretEnvName(name) ? createItem(name, MASKED_VALUE) : createMaskedItem(name, entry.getValue()));
        }
        return itemList;
    }

    /**
     * Gets a list of system properties as key-value pairs.
     *
     * @return list of system property items
     */
    public static List<Map<String, String>> getPropItems() {
        final List<Map<String, String>> itemList = new ArrayList<>();
        for (final Map.Entry<Object, Object> entry : System.getProperties().entrySet()) {
            final String key = entry.getKey().toString();
            itemList.add(isSecretProperty(key) ? createItem(key, MASKED_VALUE) : createMaskedItem(key, entry.getValue()));
        }
        return itemList;
    }

    /**
     * Gets a list of Fess-specific configuration properties as key-value pairs.
     *
     * @param fessConfig the Fess configuration object
     * @return list of Fess property items
     */
    public static List<Map<String, String>> getFessPropItems(final FessConfig fessConfig) {
        final List<Map<String, String>> itemList = new ArrayList<>();
        ComponentUtil.getSystemProperties().entrySet().stream().forEach(e -> itemList.add(createMaskedItem(e.getKey(), e.getValue())));
        if (fessConfig instanceof final ObjectiveConfig config) {
            config.keySet().stream().forEach(k -> itemList.add(createMaskedItem(k, config.get(k))));
        }
        return itemList;
    }

    /**
     * Checks if a property value should be masked for security reasons.
     *
     * <p>A {@code -Dfess.system.<key>} or {@code -Dfess.config.<key>} JVM argument carries the value
     * of the setting {@code <key>}, so it is masked under the same rule as that setting. Without
     * this the JVM property list showed, in cleartext, a password that App Properties masks.
     *
     * @param name the property key to check, optionally spelled as a JVM argument
     * @return true if the value should be masked, false otherwise
     */
    public static boolean isMaskedValue(final String name) {
        // the variable of a setting (FESS_CONFIG_*, FESS_SYSTEM_*) is how a secret is handed over, whatever the setting is
        return ConfigEnvUtil.isConfigEnvName(name) || SecretKeyUtil.isSecretKey(toSettingKey(name));
    }

    private static String toSettingKey(final String name) {
        if (name != null) {
            if (name.startsWith(Constants.SYSTEM_PROP_PREFIX)) {
                return name.substring(Constants.SYSTEM_PROP_PREFIX.length());
            }
            if (name.startsWith(Constants.FESS_CONFIG_PREFIX)) {
                return name.substring(Constants.FESS_CONFIG_PREFIX.length());
            }
        }
        return name;
    }

    /**
     * Delegates to {@link SecretKeyUtil#isPrivateKeyMaterial(String)}.
     *
     * @param key the property key to check
     * @return true if the key matches
     */
    protected static boolean isPrivateKeyMaterial(final String key) {
        return SecretKeyUtil.isPrivateKeyMaterial(key);
    }

    /**
     * Delegates to {@link SecretKeyUtil#isSsoClientCredential(String)}.
     *
     * @param key the property key to check
     * @return true if the key matches
     */
    protected static boolean isSsoClientCredential(final String key) {
        return SecretKeyUtil.isSsoClientCredential(key);
    }

    /**
     * Delegates to {@link SecretKeyUtil#isEmbeddingApiKey(String)}.
     *
     * @param key the property key to check
     * @return true if the key matches
     */
    protected static boolean isEmbeddingApiKey(final String key) {
        return SecretKeyUtil.isEmbeddingApiKey(key);
    }

    /**
     * Delegates to {@link SecretKeyUtil#isLlmApiKey(String)}.
     *
     * @param key the property key to check
     * @return true if the key matches
     */
    protected static boolean isLlmApiKey(final String key) {
        return SecretKeyUtil.isLlmApiKey(key);
    }

    /**
     * Delegates to {@link SecretKeyUtil#isWebhookUrls(String)}.
     *
     * @param key the property key to check
     * @return true if the key matches
     */
    protected static boolean isWebhookUrls(final String key) {
        return SecretKeyUtil.isWebhookUrls(key);
    }

    /**
     * Delegates to {@link SecretKeyUtil#isSecretName(String)}.
     *
     * @param key the property key to check
     * @return true if the key matches
     */
    protected static boolean isSecretName(final String key) {
        return SecretKeyUtil.isSecretName(key);
    }

    /**
     * Gets a list of items relevant for bug reports.
     *
     * @return list of bug report items
     */
    public static List<Map<String, String>> getBugReportItems() {
        final List<Map<String, String>> itemList = new ArrayList<>();
        for (final String label : bugReportLabels) {
            itemList.add(createPropItem(label));
        }

        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        for (final Map.Entry<Object, Object> entry : systemProperties.entrySet()) {
            final String k = entry.getKey().toString();
            if (isBugReportTarget(k)) {
                itemList.add(createMaskedItem(k, entry.getValue()));
            }
        }

        return itemList;
    }

    /**
     * Checks if a property should be included in bug reports.
     *
     * @param key the property key to check
     * @return true if the property should be included, false otherwise
     */
    private static boolean isBugReportTarget(final Object key) {
        if ("snapshot.path".equals(key) || "label.value".equals(key)) {
            return false;
        }
        return true;
    }

    /**
     * Creates a property item from a system property key.
     *
     * @param key the property key
     * @return map containing the key-value pair
     */
    protected static Map<String, String> createPropItem(final String key) {
        return createItem(key, System.getProperty(key));
    }

    /**
     * Creates a key-value item map for display, replacing the value with the masked
     * placeholder when the key is sensitive, and the value of each sensitive
     * {@code -Dkey=value} option inside a value that is an option string.
     * See {@link #maskSettingValue(String, String)}.
     *
     * @param label the item label, which is the key checked by {@link #isMaskedValue(String)}
     * @param value the item value
     * @return map containing the key and the possibly masked value
     */
    protected static Map<String, String> createMaskedItem(final Object label, final Object value) {
        if (label != null && isMaskedValue(label.toString())) {
            return createItem(label, MASKED_VALUE);
        }
        return createItem(label,
                value instanceof final String text ? maskSettingValue(label == null ? null : label.toString(), text) : value);
    }

    /**
     * Masks the secrets of the {@code -D} options in the value of a setting. A setting such as
     * {@code jvm.crawler.options} holds the options of a child JVM, one per line, and each line is one
     * argument of its command, so there the value of an option ends at the end of the line and may hold
     * spaces. The {@code system.properties} setting, the System Property field of the General page, is
     * masked by {@link #maskPropertyLines(String)}. Any other value is masked by
     * {@link #maskJvmOptions(String)}.
     *
     * @param key the key of the setting, which may be null
     * @param value the value of the setting
     * @return the value with the values of sensitive options replaced by the placeholder
     */
    public static String maskSettingValue(final String key, final String value) {
        if (Constants.APP_VALUE_PROPERTY.equals(toSettingKey(key))) {
            return maskPropertyLines(value);
        }
        if (key != null && CHILD_JVM_OPTIONS_KEY.matcher(toSettingKey(key)).matches()) {
            return Arrays.stream(value.split("\n", -1)).map(AdminSysteminfoAction::maskJvmOptionLine).collect(Collectors.joining("\n"));
        }
        return maskJvmOptions(value);
    }

    private static String maskJvmOptionLine(final String line) {
        final Matcher matcher = CHILD_JVM_PROPERTY_PATTERN.matcher(line);
        if (matcher.lookingAt() && (isMaskedValue(matcher.group(1)) || isSecretProperty(matcher.group(1)))) {
            return matcher.group() + MASKED_VALUE;
        }
        return maskJvmOptions(line);
    }

    /**
     * Masks a {@code key=value} text, one property per line, such as the System Property field of the
     * General page. The value of a line is replaced when its key is one whose value this page masks, or
     * one whose value is encrypted when the text is applied ({@code app.encrypt.property.pattern}). The
     * keys and the other lines are kept, except that sensitive {@code -Dkey=value} options and the
     * userinfo of URLs are removed from them too.
     *
     * @param text the text, which may be null
     * @return the masked text
     */
    public static String maskPropertyLines(final String text) {
        if (text == null) {
            return null;
        }
        final Pattern encryptedKeyPattern = Pattern.compile(ComponentUtil.getFessConfig().getAppEncryptPropertyPattern());
        final String masked = PROPERTY_LINE_PATTERN.matcher(text).replaceAll(result -> {
            final String key = result.group(1).substring(0, result.group(1).length() - 1).trim();
            final boolean secret = isMaskedValue(key) || isSecretProperty(key) || encryptedKeyPattern.matcher(key).matches();
            return Matcher.quoteReplacement(secret && !result.group(2).isBlank() ? result.group(1) + MASKED_VALUE : result.group());
        });
        return CredentialUrlUtil.removeUserInfoInText(maskJvmOptions(masked));
    }

    /**
     * Masks the value of every {@code -Dkey=value} option in an option string whose key is
     * sensitive under {@link #isMaskedValue(String)}, or is a JVM or library property whose
     * name ends with "password" or matches {@code app.encrypt.property.pattern}, and keeps the rest readable. An
     * environment variable such as {@code JAVA_TOOL_OPTIONS} or {@code FESS_JAVA_OPTS} is named
     * by its purpose, not by what it carries, so the variable name says nothing about the
     * secrets passed as {@code -Dfess.config.<key>=...} in it.
     *
     * <p>A value ends as {@link SystemUtil#replaceJvmOptionValues} describes.
     *
     * @param text the option string, which may be null
     * @return the text with the values of sensitive options replaced by the placeholder
     */
    public static String maskJvmOptions(final String text) {
        return SystemUtil.replaceJvmOptionValues(text, JVM_OPTION_PATTERN, name -> isMaskedValue(name) || isSecretProperty(name),
                value -> MASKED_VALUE);
    }

    private static boolean isSecretProperty(final String name) {
        // e.g. javax.net.ssl.trustStorePassword, or a key that Fess encrypts (app.encrypt.property.pattern), such as the
        // service.api.token of the System Property field; a setting of Fess (fess.config.*, fess.system.*) goes by its own rule
        return !name.startsWith(Constants.FESS_CONFIG_PREFIX) && !name.startsWith(Constants.SYSTEM_PROP_PREFIX)
                && (name.toLowerCase(Locale.ROOT).endsWith("password") || isEncryptedKey(name));
    }

    private static boolean isEncryptedKey(final String name) {
        try {
            return Pattern.compile(ComponentUtil.getFessConfig().getAppEncryptPropertyPattern()).matcher(name).matches();
        } catch (final IllegalStateException | ContainerNotAvailableException e) {
            // without the container there is no pattern, and the other rules apply
            return false;
        }
    }

    /**
     * Creates a key-value item map for display. The userinfo of every URL in the value is removed,
     * as {@link CredentialUrlUtil#removeUserInfoInText(String)} does: a setting such as an
     * {@code api.url} can carry a credential although its name is not sensitive.
     *
     * @param label the item label
     * @param value the item value
     * @return map containing the formatted key-value pair
     */
    protected static Map<String, String> createItem(final Object label, final Object value) {
        final Map<String, String> map = new HashMap<>(2);
        map.put(Constants.ITEM_LABEL, label != null ? label.toString() : StringUtil.EMPTY);
        map.put(Constants.ITEM_VALUE, value != null ? CredentialUrlUtil.removeUserInfoInText(value.toString()) : StringUtil.EMPTY);
        return map;
    }

}

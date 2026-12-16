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
package org.codelibs.fess.helper;

import static org.codelibs.core.stream.StreamUtil.stream;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.text.StringEscapeUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.app.web.base.login.FessCredential;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.login.credential.LoginCredential;
import org.lastaflute.web.util.LaRequestUtil;

import jakarta.annotation.PostConstruct;

/**
 * The helper for user activities.
 * This class provides methods to log user actions such as login, logout, and access.
 * It supports both LTSV and ECS log formats.
 *
 */
public class ActivityHelper {

    /** The longest user id, in characters, that a failed login records. */
    protected static final int LOGIN_FAILURE_USER_MAX_LENGTH = 64;

    /** The control characters, and the Unicode line and paragraph separators, that must not reach an LTSV record. */
    private static final Pattern LTSV_UNSAFE_PATTERN = Pattern.compile("[\\p{Cc}\\u2028\\u2029]");

    /**
     * Default constructor.
     */
    public ActivityHelper() {
        // Default constructor
    }

    /**
     * The logger.
     */
    protected Logger logger = null;

    /**
     * The logger name.
     */
    protected String loggerName = "fess.log.audit";

    /**
     * The permission separator.
     */
    protected String permissionSeparator = "|";

    /**
     * The flag to use ECS format.
     */
    protected boolean useEcsFormat = false;

    /**
     * The ECS version.
     */
    protected String ecsVersion = "1.2.0";

    /**
     * The ECS service name.
     */
    protected String ecsServiceName = "fess";

    /**
     * The ECS event dataset.
     */
    protected String ecsEventDataset = "app";

    /**
     * The environment map.
     */
    protected Map<String, String> envMap;

    /**
     * Initialize the helper.
     */
    @PostConstruct
    public void init() {
        logger = LogManager.getLogger(loggerName);
        final String logFormat = ComponentUtil.getFessConfig().getAppAuditLogFormat();
        if (StringUtil.isBlank(logFormat)) {
            useEcsFormat = "docker".equals(getEnvMap().get("FESS_APP_TYPE"));
        } else if ("ecs".equals(logFormat)) {
            useEcsFormat = true;
        }
    }

    /**
     * Get the environment map.
     * @return The environment map.
     */
    protected Map<String, String> getEnvMap() {
        if (envMap != null) {
            return envMap;
        }
        return System.getenv();
    }

    /**
     * Set the environment map.
     * @param envMap The environment map.
     */
    public void setEnvMap(final Map<String, String> envMap) {
        this.envMap = envMap;
    }

    /**
     * Log the login activity.
     * @param user The user.
     */
    public void login(final OptionalThing<FessUserBean> user) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.LOGIN.name());
        valueMap.put("user", user.map(FessUserBean::getUserId).orElse("-"));
        valueMap.put("permissions",
                user.map(u -> stream(u.getPermissions()).get(stream -> stream.collect(Collectors.joining(permissionSeparator))))
                        .filter(StringUtil::isNotBlank)
                        .orElse("-"));
        log(valueMap);
    }

    /**
     * Log the login failure activity.
     * @param credential The credential.
     */
    public void loginFailure(final OptionalThing<LoginCredential> credential) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.LOGIN_FAILURE.name());
        credential.ifPresent(c -> {
            valueMap.put("class", c.getClass().getSimpleName());
            if (c instanceof final FessCredential fessCredential) {
                valueMap.put("user", abbreviateUserId(fessCredential.getUserId()));
            }
        });
        log(valueMap);
    }

    /**
     * Cuts a user id that a failed login submitted to {@link #LOGIN_FAILURE_USER_MAX_LENGTH} characters, so that a long
     * value typed into the user name field is not written in full.
     * @param userId The submitted user id (may be null).
     * @return The user id, with "..." in place of what was cut.
     */
    protected String abbreviateUserId(final String userId) {
        if (userId == null || userId.codePointCount(0, userId.length()) <= LOGIN_FAILURE_USER_MAX_LENGTH) {
            return userId;
        }
        return userId.substring(0, userId.offsetByCodePoints(0, LOGIN_FAILURE_USER_MAX_LENGTH)) + "...";
    }

    /**
     * Log the logout activity.
     * @param user The user.
     */
    public void logout(final OptionalThing<FessUserBean> user) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.LOGOUT.name());
        valueMap.put("user", user.map(FessUserBean::getUserId).orElse("-"));
        valueMap.put("permissions",
                user.map(u -> stream(u.getPermissions()).get(stream -> stream.collect(Collectors.joining(permissionSeparator))))
                        .filter(StringUtil::isNotBlank)
                        .orElse("-"));
        log(valueMap);
    }

    /**
     * Log a login session that Fess ended, as opposed to one the user ended with a logout.
     * It is a separate action so that it is not read as a user logout.
     * @param user The user whose session was ended.
     * @param reason Why the session was ended.
     */
    public void sessionEnd(final OptionalThing<FessUserBean> user, final String reason) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.SESSION_END.name());
        valueMap.put("user", user.map(FessUserBean::getUserId).orElse("-"));
        valueMap.put("reason", reason != null ? reason : "-");
        log(valueMap);
    }

    /**
     * Log the access activity.
     * @param user The user.
     * @param path The path.
     * @param execute The execute.
     */
    public void access(final OptionalThing<FessUserBean> user, final String path, final String execute) {
        access(user.map(FessUserBean::getUserId).orElse("-"), path, execute);
    }

    /**
     * Log the access activity of a caller that is not a logged-in user, such as a request that carries an access token.
     * @param user The name to record as the user.
     * @param path The path.
     * @param execute The execute.
     */
    public void access(final String user, final String path, final String execute) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.ACCESS.name());
        valueMap.put("user", user);
        valueMap.put("path", path);
        valueMap.put("execute", execute);
        putRequestDetails(valueMap);
        log(valueMap);
    }

    /**
     * Adds the HTTP method and the {@code id} parameter of the current request to an access record.
     * <p>
     * The admin screens send the target of an update or a delete in the form body, so the request
     * path alone does not say which entry was changed. Only the {@code id} parameter is read, never
     * the whole form, which carries passwords and keys. A multipart request is left alone so that
     * reading a parameter does not parse an upload ahead of the action.
     * </p>
     * @param valueMap The value map of the access record.
     */
    protected void putRequestDetails(final Map<String, String> valueMap) {
        LaRequestUtil.getOptionalRequest().ifPresent(req -> {
            final String method = req.getMethod();
            if (StringUtil.isNotBlank(method)) {
                valueMap.put("method", method);
            }
            final String contentType = req.getContentType();
            if (contentType != null && contentType.regionMatches(true, 0, "multipart/", 0, "multipart/".length())) {
                return;
            }
            final String id = req.getParameter("id");
            if (StringUtil.isNotBlank(id)) {
                valueMap.put("id", id);
            }
        });
    }

    /**
     * Log the permission changed activity.
     * @param user The user.
     */
    public void permissionChanged(final OptionalThing<FessUserBean> user) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.UPDATE_PERMISSION.name());
        valueMap.put("user", user.map(FessUserBean::getUserId).orElse("-"));
        valueMap.put("permissions",
                user.map(u -> stream(u.getPermissions()).get(stream -> stream.collect(Collectors.joining(permissionSeparator))))
                        .filter(StringUtil::isNotBlank)
                        .orElse("-"));
        log(valueMap);
    }

    /**
     * Log the password changed activity.
     * Only the names are written, never a password or its hash.
     * @param user The user who changed the password.
     * @param target The name of the user whose password was changed.
     */
    public void passwordChanged(final OptionalThing<FessUserBean> user, final String target) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.UPDATE_PASSWORD.name());
        valueMap.put("user", user.map(FessUserBean::getUserId).orElse("-"));
        valueMap.put("target", target != null ? target : "-");
        log(valueMap);
    }

    /**
     * Log the passkey registered activity.
     * Only the names and the shortened credential ID are written, never a key.
     * @param user The user who registered the passkey.
     * @param target The name of the user the passkey was registered for.
     * @param credentialId The shortened credential ID of the passkey.
     */
    public void passkeyRegistered(final OptionalThing<FessUserBean> user, final String target, final String credentialId) {
        logPasskey(Action.REGISTER_PASSKEY, user, target, credentialId);
    }

    /**
     * Log the passkey deleted activity.
     * Only the names and the shortened credential ID are written.
     * @param user The user who deleted the passkey.
     * @param target The name of the user the passkey belonged to.
     * @param credentialId The shortened credential ID of the passkey.
     */
    public void passkeyDeleted(final OptionalThing<FessUserBean> user, final String target, final String credentialId) {
        logPasskey(Action.DELETE_PASSKEY, user, target, credentialId);
    }

    private void logPasskey(final Action action, final OptionalThing<FessUserBean> user, final String target, final String credentialId) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", action.name());
        valueMap.put("user", user.map(FessUserBean::getUserId).orElse("-"));
        valueMap.put("target", target != null ? target : "-");
        valueMap.put("credentialId", credentialId != null ? credentialId : "-");
        log(valueMap);
    }

    /**
     * Log the script execution activity.
     * @param scriptType The type of script (e.g., "groovy").
     * @param script The script content.
     * @param source The source of execution (e.g., "scheduler:JobName").
     * @param user The user who triggered the execution.
     * @param result The execution result (e.g., "success" or "failure:ExceptionType").
     */
    public void scriptExecution(final String scriptType, final String script, final String source, final String user, final String result) {
        if (!ComponentUtil.getFessConfig().isScriptAuditLogEnabled()) {
            return;
        }
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.SCRIPT_EXECUTION.name());
        valueMap.put("scriptType", scriptType != null ? scriptType : "-");
        valueMap.put("source", source != null ? source : "-");
        valueMap.put("user", user != null ? user : "-");
        valueMap.put("result", result != null ? result : "-");
        valueMap.put("script", normalizeScript(script));
        log(valueMap);
    }

    /**
     * Normalize script content for logging.
     * Replaces control characters and truncates if too long.
     * @param script The script content.
     * @return The normalized script content.
     */
    protected String normalizeScript(final String script) {
        if (script == null) {
            return "-";
        }
        final int maxLength = ComponentUtil.getFessConfig().getScriptAuditLogMaxLengthAsInteger();
        String normalized = script;
        if (normalized.length() > maxLength) {
            normalized = normalized.substring(0, maxLength - 3) + "...";
        }
        return normalized.replace('\n', ' ').replace('\r', ' ').replace('\t', '_');
    }

    /**
     * Log the access denied activity.
     * @param user The user.
     * @param path The path.
     */
    public void accessDenied(final OptionalThing<FessUserBean> user, final String path) {
        accessDenied(user.map(FessUserBean::getUserId).orElse("-"), path);
    }

    /**
     * Log the access denied activity of a caller that is not a logged-in user, such as a request that carries an access token.
     * @param user The name to record as the user.
     * @param path The path.
     */
    public void accessDenied(final String user, final String path) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", Action.ACCESS_DENIED.name());
        valueMap.put("user", user);
        valueMap.put("path", path);
        log(valueMap);
    }

    /**
     * Print the log.
     * @param action The action.
     * @param user The user.
     * @param params The parameters.
     */
    public void print(final String action, final OptionalThing<FessUserBean> user, final Map<String, String> params) {
        final Map<String, String> valueMap = new LinkedHashMap<>();
        valueMap.put("action", action.replace('\t', '_').toUpperCase(Locale.ENGLISH));
        valueMap.put("user", user.map(FessUserBean::getUserId).orElse("-"));
        final Comparator<Map.Entry<String, String>> c = Comparator.comparing(Map.Entry::getKey);
        params.entrySet().stream().sorted(c).forEach(e -> {
            valueMap.put(e.getKey(), e.getValue().replace('\t', '_'));
        });
        log(valueMap);
    }

    /**
     * Log the value map.
     * @param valueMap The value map.
     */
    protected void log(final Map<String, String> valueMap) {
        valueMap.put("ip", getClientIp());
        valueMap.put("time", DateTimeFormatter.ISO_INSTANT.format(ZonedDateTime.now()));
        if (useEcsFormat) {
            printByEcs(valueMap);
        } else {
            printByLtsv(valueMap);
        }
    }

    /**
     * Print the log by LTSV.
     * @param valueMap The value map.
     */
    protected void printByLtsv(final Map<String, String> valueMap) {
        printLog(valueMap.entrySet()
                .stream()
                .map(e -> toLtsvField(e.getKey()) + ":" + toLtsvField(e.getValue()))
                .collect(Collectors.joining("\t")));
    }

    /**
     * Makes a value safe to write as one LTSV field.
     *
     * The audit pattern is {@code %msg%n}, so a line break inside a value ends the record and a tab
     * starts a new field. VT, FF, FS, GS, RS, NEL, LS and PS end a line for other readers, so they are
     * replaced too, as are the rest of the control characters. User names reach this from
     * unauthenticated requests -- a failed login records the name that was typed -- so without this a
     * login attempt could append a forged record such as {@code action:LOGIN}. The ECS format escapes
     * its values as JSON instead.
     *
     * @param value the key or value (may be null)
     * @return the value with every control character, and NEL, LS and PS, replaced by a space and a tab by an underscore
     */
    protected String toLtsvField(final String value) {
        if (value == null) {
            return null;
        }
        return LTSV_UNSAFE_PATTERN.matcher(value.replace('\t', '_')).replaceAll(" ");
    }

    /**
     * Print the log by ECS.
     * @param valueMap The value map.
     */
    protected void printByEcs(final Map<String, String> valueMap) {
        final StringBuilder buf = new StringBuilder(100);
        buf.append("{\"@timestamp\":\"").append(valueMap.remove("time")).append('"');
        buf.append(",\"log.level\":\"INFO\"");
        buf.append(",\"ecs.version\":\"").append(ecsVersion).append('"');
        buf.append(",\"service.name\":\"").append(ecsServiceName).append('"');
        buf.append(",\"event.dataset\":\"").append(ecsEventDataset).append('"');
        buf.append(",\"process.thread.name\":\"").append(StringEscapeUtils.escapeJson(Thread.currentThread().getName())).append('"');
        buf.append(",\"log.logger\":\"").append(StringEscapeUtils.escapeJson(this.getClass().getName())).append('"');
        valueMap.entrySet()
                .stream()
                .forEach(e -> buf.append(",\"labels.")
                        .append(e.getKey())
                        .append("\":\"")
                        .append(StringEscapeUtils.escapeJson(e.getValue()))
                        .append('"'));
        buf.append('}');
        printLog(buf.toString());
    }

    /**
     * Print the log.
     * @param message The message.
     */
    protected void printLog(final String message) {
        logger.info(message);
    }

    /**
     * Get the client IP.
     * @return The client IP.
     */
    protected String getClientIp() {
        return LaRequestUtil.getOptionalRequest().map(req -> ComponentUtil.getViewHelper().getClientIp(req)).orElse("-");
    }

    /**
     * The action.
     */
    protected enum Action {
        /**
         * The login action.
         */
        LOGIN,
        /**
         * The logout action.
         */
        LOGOUT,
        /**
         * The action of a login session that Fess ended.
         */
        SESSION_END,
        /**
         * The access action.
         */
        ACCESS,
        /**
         * The login failure action.
         */
        LOGIN_FAILURE,
        /**
         * The update permission action.
         */
        UPDATE_PERMISSION,
        /**
         * The update password action.
         */
        UPDATE_PASSWORD,
        /**
         * The register passkey action.
         */
        REGISTER_PASSKEY,
        /**
         * The delete passkey action.
         */
        DELETE_PASSKEY,
        /**
         * The script execution action.
         */
        SCRIPT_EXECUTION,
        /**
         * The access denied action.
         */
        ACCESS_DENIED;
    }

    /**
     * Set the logger name.
     * @param loggerName The logger name.
     */
    public void setLoggerName(final String loggerName) {
        this.loggerName = loggerName;
    }

    /**
     * Set the permission separator.
     * @param permissionSeparator The permission separator.
     */
    public void setPermissionSeparator(final String permissionSeparator) {
        this.permissionSeparator = permissionSeparator;
    }

    /**
     * Set the ECS version.
     * @param ecsVersion The ECS version.
     */
    public void setEcsVersion(final String ecsVersion) {
        this.ecsVersion = ecsVersion;
    }

    /**
     * Set the ECS service name.
     * @param ecsServiceName The ECS service name.
     */
    public void setEcsServiceName(final String ecsServiceName) {
        this.ecsServiceName = ecsServiceName;
    }

    /**
     * Set the ECS event dataset.
     * @param ecsEventDataset The ECS event dataset.
     */
    public void setEcsEventDataset(final String ecsEventDataset) {
        this.ecsEventDataset = ecsEventDataset;
    }
}

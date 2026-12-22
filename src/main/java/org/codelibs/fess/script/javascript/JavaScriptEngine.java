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
package org.codelibs.fess.script.javascript;

import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import javax.script.Bindings;
import javax.script.Compilable;
import javax.script.CompiledScript;
import javax.script.ScriptException;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.exception.ScriptEngineException;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.script.AbstractScriptEngine;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.sai.api.scripting.SaiScriptEngineFactory;
import org.codelibs.sai.api.scripting.ScriptObjectMirror;
import org.lastaflute.di.core.factory.SingletonLaContainerFactory;
import org.lastaflute.job.LaJobRuntime;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * JavaScript script engine backed by Sai, the Nashorn fork maintained by CodeLibs.
 *
 * <p>Scripts are evaluated as ECMAScript 6. Sai parses ECMAScript 5.1 unless
 * <code>--language=es6</code> is given, and the option can only be passed through the factory,
 * which is why the engine is built from {@link SaiScriptEngineFactory} rather than looked up
 * through <code>ScriptEngineManager</code>. This matches
 * <code>FessJavaScriptExpressionEngine</code>, which does the same for Di xml expressions.</p>
 *
 * <p><b>Two-phase compilation.</b> A Fess script is written in one of two shapes. Scheduler jobs
 * and crawler config scripts are statements starting with <code>return</code>, which is a syntax
 * error at the top level of a JavaScript program. Data store field scripts and document boost
 * expressions are bare expressions such as <code>content.length()</code>, whose value must be
 * returned. So the template is first compiled as an expression, and only if that fails to parse
 * is it compiled as a statement block. The decision is made at compile time and cached, so
 * evaluation stays deterministic.</p>
 *
 * <p><b>Thread safety.</b> One engine instance is shared and a fresh {@link Bindings} is created
 * for every evaluation. Sai gives each Bindings its own global scope, so evaluations do not see
 * each other. Building an engine per evaluation costs about a millisecond and would also defeat
 * the compiled-script cache.</p>
 */
public class JavaScriptEngine extends AbstractScriptEngine {

    private static final Logger logger = LogManager.getLogger(JavaScriptEngine.class);

    /** The arguments for the Sai engine. "-doe" is the default of SaiScriptEngineFactory#getScriptEngine(). */
    protected static final String[] ENGINE_ARGS = { "-doe", "--language=es6" };

    /** The factory of the Sai engine. It is thread-safe and holds no state. */
    protected static final SaiScriptEngineFactory ENGINE_FACTORY = new SaiScriptEngineFactory();

    /** The levels of arrays and objects in a result that are converted; a deeper one (or a cycle) is an error. */
    protected static final int MAX_RESULT_DEPTH = 32;

    /** The length of an array in a result that is converted; a longer one, such as the sparse <code>a[50000000] = 1</code>, is an error. */
    protected static final int MAX_RESULT_ARRAY_LENGTH = 1_000_000;

    /** Maximum number of compiled scripts to cache. Configurable via DI. */
    protected int scriptCacheSize = 1000;

    /** Maximum length of script text included in warning log messages. Configurable via DI. */
    protected int maxScriptLogLength = 200;

    /** Whether to log script execution details for auditing purposes. Configurable via DI. */
    protected boolean scriptAuditLogEnabled;

    private final javax.script.ScriptEngine engine = ENGINE_FACTORY.getScriptEngine(ENGINE_ARGS);

    private Cache<String, CompiledScript> scriptCache;

    /**
     * Default constructor.
     */
    public JavaScriptEngine() {
        buildScriptCache();
    }

    /**
     * Rebuilds the script cache after DI injection.
     */
    @PostConstruct
    public void init() {
        buildScriptCache();
        scriptAuditLogEnabled = ComponentUtil.available() && ComponentUtil.getFessConfig().isScriptAuditLogEnabled()
                && ComponentUtil.hasComponent("activityHelper");
    }

    private void buildScriptCache() {
        final Cache<String, CompiledScript> oldCache = scriptCache;
        scriptCache = CacheBuilder.newBuilder().maximumSize(scriptCacheSize).build();
        if (oldCache != null) {
            oldCache.invalidateAll();
        }
    }

    /**
     * Sets the maximum number of compiled scripts to cache.
     *
     * @param scriptCacheSize the cache size
     */
    public void setScriptCacheSize(final int scriptCacheSize) {
        this.scriptCacheSize = scriptCacheSize;
    }

    /**
     * Sets the maximum length of script text included in warning log messages.
     *
     * @param maxScriptLogLength the max length
     */
    public void setMaxScriptLogLength(final int maxScriptLogLength) {
        this.maxScriptLogLength = maxScriptLogLength;
    }

    @Override
    public Object evaluate(final String template, final Map<String, Object> paramMap) {
        if (StringUtil.isBlank(template)) {
            if (logger.isDebugEnabled()) {
                logger.debug("Template is blank, returning null");
            }
            return null;
        }

        final Map<String, Object> safeParamMap = paramMap != null ? paramMap : Collections.emptyMap();

        try {
            final CompiledScript compiledScript = getOrCompile(template);
            final Bindings bindings = engine.createBindings();
            bindings.putAll(safeParamMap);
            bindings.put("container", SingletonLaContainerFactory.getContainer());

            if (logger.isDebugEnabled()) {
                logger.debug("Evaluating JavaScript: template={}", template);
            }

            final Object result = convertResult(compiledScript.eval(bindings));
            logScriptExecution(template, "success");
            return result;
        } catch (final JobProcessingException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Script raised JobProcessingException", e);
            }
            logScriptExecution(template, "failure:" + e.getClass().getSimpleName());
            throw e;
        } catch (final Exception e) {
            final String truncatedScript =
                    template.length() > maxScriptLogLength ? template.substring(0, maxScriptLogLength) + "..." : template;
            if (ExceptionUtils.indexOfType(e, InterruptedException.class) < 0) {
                logger.warn("Failed to evaluate JavaScript: job={}, script(length={})={}, parameterKeys={}", describeCurrentJob(),
                        template.length(), truncatedScript, safeParamMap.keySet(), e);
            } else if (logger.isDebugEnabled()) {
                // a stopped job: whoever ran the script reports it
                logger.debug("Script was interrupted: job={}", describeCurrentJob(), e);
            }
            logScriptExecution(template, "failure:" + e.getClass().getSimpleName());
            // A failure has to leave the method as a failure. Returning null made it
            // indistinguishable from a script that evaluates to null, and a scheduled job whose
            // script does not even compile was recorded as ok in the job log. The message names
            // the script rather than repeating the cause, which is carried by the cause itself
            // and logged above; ScriptExecutorJob puts this message in the job log's
            // script_result, where naming the script that failed is what identifies it.
            throw new ScriptEngineException("Failed to evaluate the script: " + truncatedScript, e);
        }
    }

    /**
     * Converts the script objects of a result to Java objects.
     *
     * <p>The callers (a data store, and the transformers of a web or file crawl) put the value of a
     * field script into the document and hand it to the search engine, and to the serializer
     * of the crawler data, as it is. The script object of a value is neither of them: a date field
     * refuses a script Date, and the registered classes of the serializer do not include
     * {@link ScriptObjectMirror}, so the crawl of a page whose field script returned an array failed.
     * They are converted here:</p>
     * <ul>
     * <li>a script Date is a {@link Date} (null for an invalid one),</li>
     * <li>a script array is an <code>Object[]</code> with an element for each index up to its length: a hole
     * (<code>[1,,3]</code>, <code>new Array(5)</code>) and an undefined element are null, and a property that
     * is not an index (<code>a.foo = 'x'</code>) is ignored,</li>
     * <li>a plain script object is a {@link LinkedHashMap},</li>
     * <li>an undefined value is null.</li>
     * </ul>
     * <p>The elements of an array and the values of an object are converted the same way. Any other
     * value is returned as it is: a Java object that the script returns, such as
     * <code>new java.util.Date(...)</code> or an array made by <code>Java.to(...)</code>, passes
     * through, and so does a function or a regular expression. An array or an object that is in a Java
     * container (a list or a map that is put in the result) is not looked into.</p>
     *
     * <p>An array or an object nested more than {@value #MAX_RESULT_DEPTH} levels deep (or one that refers
     * to itself) and an array longer than {@value #MAX_RESULT_ARRAY_LENGTH} are an error. A value shared
     * by several places is converted at each of them.</p>
     *
     * @param result the value the script evaluated to
     * @return the converted value
     */
    protected Object convertResult(final Object result) {
        return convertResult(result, 0);
    }

    private Object convertResult(final Object result, final int depth) {
        if (ScriptObjectMirror.isUndefined(result)) {
            return null;
        }
        if (!(result instanceof final ScriptObjectMirror mirror)) {
            return result;
        }
        if ("Date".equals(mirror.getClassName())) {
            final Object time = mirror.callMember("getTime");
            if (time instanceof final Number number && !Double.isNaN(number.doubleValue())) {
                return new Date(number.longValue());
            }
            return null;
        }
        if (mirror.isArray()) {
            checkDepth(depth);
            // by index up to the length, not by values(): a hole or an undefined element stays a place, and a property that is not an index is no element
            final Object length = mirror.getMember("length");
            final long size = length instanceof final Number number ? number.longValue() : 0L;
            if (size > MAX_RESULT_ARRAY_LENGTH) {
                throw new ScriptEngineException(
                        "The result has an array of " + size + " elements, more than " + MAX_RESULT_ARRAY_LENGTH + ".");
            }
            final Object[] array = new Object[(int) size];
            for (int i = 0; i < array.length; i++) {
                array[i] = convertResult(mirror.getSlot(i), depth + 1);
            }
            return array;
        }
        if ("Object".equals(mirror.getClassName())) {
            checkDepth(depth);
            final Map<String, Object> map = new LinkedHashMap<>();
            for (final Map.Entry<String, Object> entry : mirror.entrySet()) {
                map.put(entry.getKey(), convertResult(entry.getValue(), depth + 1));
            }
            return map;
        }
        return result;
    }

    private void checkDepth(final int depth) {
        // depth is the number of arrays and objects around this one: the 33rd level is the first that is an error
        if (depth >= MAX_RESULT_DEPTH) {
            throw new ScriptEngineException("The result is nested more than " + MAX_RESULT_DEPTH + " levels deep or refers to itself.");
        }
    }

    /**
     * Compiles the template, first as an expression and then as a statement block.
     *
     * @param template the script text
     * @return the compiled script
     */
    protected CompiledScript getOrCompile(final String template) {
        try {
            return scriptCache.get(template, () -> {
                final Compilable compilable = (Compilable) engine;
                try {
                    return compilable.compile("(function(){ return (" + template + "\n); })()");
                } catch (final ScriptException asExpression) {
                    if (logger.isDebugEnabled()) {
                        logger.debug("Not an expression, compiling as statements: {}", asExpression.getMessage());
                    }
                    return compilable.compile("(function(){ " + template + "\n})()");
                }
            });
        } catch (final ExecutionException e) {
            final Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new ScriptEngineException("Failed to compile the script.", cause);
        }
    }

    /**
     * Clears the compiled script cache.
     */
    @PreDestroy
    public void close() {
        scriptCache.invalidateAll();
        scriptCache.cleanUp();
    }

    @Override
    protected String getName() {
        return "javascript";
    }

    @Override
    protected String[] getAliases() {
        return new String[] { "js", "sai" };
    }

    /**
     * Gets the current scheduled job from the thread-local job runtime.
     *
     * @return the scheduled job if available, null otherwise
     */
    protected ScheduledJob getCurrentScheduledJob() {
        try {
            if (!ComponentUtil.hasComponent("jobHelper")) {
                return null;
            }
            final LaJobRuntime runtime = ComponentUtil.getJobHelper().getJobRuntime();
            if (runtime != null) {
                final Object job = runtime.getParameterMap().get(Constants.SCHEDULED_JOB);
                if (job instanceof ScheduledJob) {
                    return (ScheduledJob) job;
                }
            }
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to get scheduled job from thread local", e);
            }
        }
        return null;
    }

    /**
     * Describes the scheduled job the current evaluation belongs to, for the warning in
     * {@link #evaluate(String, Map)}.
     *
     * <p>A failed evaluation returns null instead of propagating, so a scheduler job whose script
     * cannot be evaluated is still recorded with a successful status. Naming the job here is what
     * ties that job log entry back to the warning; the script text on its own does not say which
     * job produced it.</p>
     *
     * @return the job name and id, or "none" when the evaluation is not part of a scheduled job
     */
    protected String describeCurrentJob() {
        final ScheduledJob job = getCurrentScheduledJob();
        if (job == null) {
            return "none";
        }
        return job.getName() + "(id=" + job.getId() + ")";
    }

    /**
     * Logs script execution to the audit log.
     *
     * @param script the script content that was executed
     * @param result the execution result
     */
    protected void logScriptExecution(final String script, final String result) {
        if (!scriptAuditLogEnabled) {
            return;
        }
        try {
            String source = "unknown";
            String user = "system";

            final ScheduledJob job = getCurrentScheduledJob();
            if (job != null) {
                source = "scheduler:" + job.getName();
                if (job.getCreatedBy() != null) {
                    user = job.getCreatedBy();
                }
            } else {
                try {
                    user = ComponentUtil.getSystemHelper().getUsername();
                } catch (final Exception e) {
                    // Ignore - background job context
                }
            }

            ComponentUtil.getActivityHelper().scriptExecution(getName(), script, source, user, result);
        } catch (final Exception e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Failed to log script execution", e);
            }
        }
    }
}

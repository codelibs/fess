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

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.exception.JobProcessingException;
import org.codelibs.fess.exception.ScriptEngineException;
import org.codelibs.fess.opensearch.config.exentity.ScheduledJob;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

public class JavaScriptEngineTest extends UnitFessTestCase {

    private JavaScriptEngine javaScriptEngine;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        javaScriptEngine = new JavaScriptEngine();
        javaScriptEngine.init();
    }

    @Override
    protected void tearDown(final TestInfo testInfo) throws Exception {
        if (javaScriptEngine != null) {
            javaScriptEngine.close();
        }
        super.tearDown(testInfo);
    }

    @Test
    public void test_evaluate_blankTemplate() {
        final Map<String, Object> params = new HashMap<>();
        assertNull(javaScriptEngine.evaluate(null, params));
        assertNull(javaScriptEngine.evaluate("", params));
        assertNull(javaScriptEngine.evaluate("   ", params));
    }

    @Test
    public void test_evaluate_expression() {
        final Map<String, Object> params = new HashMap<>();
        params.put("content", "hello world");
        params.put("boost1", Integer.valueOf(3));
        params.put("boost2", Integer.valueOf(4));

        assertEquals(11, javaScriptEngine.evaluate("content.length()", params));
        assertEquals(34.0d, javaScriptEngine.evaluate("10 * boost1 + boost2", params));
        assertEquals("hello world", javaScriptEngine.evaluate("content", params));
        assertEquals("literal", javaScriptEngine.evaluate("\"literal\"", params));
    }

    @Test
    public void test_evaluate_statementsWithReturn() {
        final Map<String, Object> params = new HashMap<>();
        params.put("value", Integer.valueOf(2));

        assertEquals(2, javaScriptEngine.evaluate("return value;", params));
        assertEquals(4.0d, javaScriptEngine.evaluate("var v = value * 2; return v;", params));
    }

    @Test
    public void test_evaluate_trailingLineComment() {
        final Map<String, Object> params = new HashMap<>();
        params.put("content", "abc");

        assertEquals(3, javaScriptEngine.evaluate("content.length() // trailing", params));
        assertEquals(1, javaScriptEngine.evaluate("return 1; // trailing", params));
    }

    @Test
    public void test_evaluate_es6() {
        final Map<String, Object> params = new HashMap<>();
        assertEquals("6", javaScriptEngine.evaluate("const [a, b, c] = [1, 2, 3]; return `${a + b + c}`;", params));
        assertEquals(42, javaScriptEngine.evaluate("const f = x => x * 2; return f(21);", params));
    }

    @Test
    public void test_evaluate_scriptDateBecomesJavaDate() {
        // A data store puts the result into the document as is, and the search engine cannot index
        // the script object of a JavaScript Date in a date field.
        final Map<String, Object> params = new HashMap<>();
        params.put("timestamp", Long.valueOf(1735700000L));

        final Object expression = javaScriptEngine.evaluate("new Date(timestamp * 1000)", params);
        assertTrue(String.valueOf(expression.getClass()), expression instanceof java.util.Date);
        assertEquals(1735700000000L, ((java.util.Date) expression).getTime());

        final Object statements = javaScriptEngine.evaluate("var d = new Date(timestamp * 1000); return d;", params);
        assertTrue(String.valueOf(statements.getClass()), statements instanceof java.util.Date);
        assertEquals(1735700000000L, ((java.util.Date) statements).getTime());

        final Object parsed = javaScriptEngine.evaluate("new Date('2025-01-01T02:53:20Z')", params);
        assertTrue(String.valueOf(parsed.getClass()), parsed instanceof java.util.Date);
        assertEquals(1735700000000L, ((java.util.Date) parsed).getTime());
    }

    @Test
    public void test_evaluate_javaDateIsReturnedAsIs() {
        final Object date = javaScriptEngine.evaluate("new java.util.Date(1735700000000)", new HashMap<>());
        assertTrue(String.valueOf(date.getClass()), date instanceof java.util.Date);
        assertEquals(1735700000000L, ((java.util.Date) date).getTime());
    }

    @Test
    public void test_evaluate_otherScriptObjectsAreNotConverted() {
        // only a Date is converted; an invalid Date becomes null rather than the epoch
        assertFalse(javaScriptEngine.evaluate("({a: 1})", new HashMap<>()) instanceof java.util.Date);
        assertEquals("abc", javaScriptEngine.evaluate("'abc'", new HashMap<>()));
        assertEquals(5, javaScriptEngine.evaluate("5", new HashMap<>()));
        // an invalid Date has no time to convert
        assertNull(javaScriptEngine.evaluate("new Date('not a date')", new HashMap<>()));
    }

    @Test
    public void test_evaluate_nullParamMap() {
        assertEquals(2, javaScriptEngine.evaluate("1 + 1", null));
    }

    @Test
    public void test_evaluate_containerIsBound() {
        final Map<String, Object> params = new HashMap<>();
        assertNotNull(javaScriptEngine.evaluate("return container;", params));
    }

    @Test
    public void test_evaluate_compilationFailureIsReported() {
        // A script that does not compile has to leave the method as a failure: returning null
        // made it indistinguishable from a script that evaluates to null, and a scheduled job
        // running one was recorded as ok.
        final Map<String, Object> params = new HashMap<>();
        org.junit.jupiter.api.Assertions.assertThrows(ScriptEngineException.class,
                () -> javaScriptEngine.evaluate("this is not ( valid javascript", params));
    }

    @Test
    public void test_evaluate_runtimeFailureIsReported() {
        final Map<String, Object> params = new HashMap<>();
        org.junit.jupiter.api.Assertions.assertThrows(ScriptEngineException.class,
                () -> javaScriptEngine.evaluate("undefinedVariable", params));
    }

    @Test
    public void test_evaluate_aScriptThatEvaluatesToNullIsNotAFailure() {
        // The reason the failure could not be reported before: both outcomes were null.
        assertNull(javaScriptEngine.evaluate("null", new HashMap<>()));
    }

    @Test
    public void test_evaluate_jobProcessingExceptionPropagates() {
        final Map<String, Object> params = new HashMap<>();
        params.put("thrower", new Runnable() {
            @Override
            public void run() {
                throw new JobProcessingException("boom");
            }
        });
        try {
            javaScriptEngine.evaluate("thrower.run(); return 1;", params);
            fail("JobProcessingException should be thrown");
        } catch (final JobProcessingException e) {
            assertTrue(e.getMessage().contains("boom"));
        }
    }

    @Test
    public void test_evaluate_concurrent_sharedTemplateCacheHit() throws Exception {
        // All 500 tasks evaluate the identical template, so the compiled-script cache is
        // populated once and the remaining tasks exercise concurrent eval() with fresh
        // bindings on a cache hit.
        final ExecutorService executor = Executors.newFixedThreadPool(8);
        final List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            final int n = i;
            futures.add(executor.submit(() -> {
                final Map<String, Object> params = new HashMap<>();
                params.put("n", Integer.valueOf(n));
                params.put("name", "job" + n);
                return String.valueOf(javaScriptEngine.evaluate("return name + ':' + (n + 1);", params));
            }));
        }
        try {
            for (int i = 0; i < futures.size(); i++) {
                assertEquals("job" + i + ":" + (i + 1), futures.get(i).get());
            }
        } finally {
            executor.shutdown();
        }
    }

    @Test
    public void test_evaluate_concurrent_distinctTemplatesCompileUnderContention() throws Exception {
        // Each task's template text embeds its own index, so every task misses the
        // compiled-script cache and compiles on the shared engine while the other threads
        // are compiling their own distinct templates at the same time. The expected string
        // combines a value baked into the template text (the index) with a value that can
        // only come from that task's own bindings (name and n), so cross-talk between
        // threads - whether from the cache or from bindings - would fail the assertion.
        final ExecutorService executor = Executors.newFixedThreadPool(8);
        final List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            final int n = i;
            futures.add(executor.submit(() -> {
                final Map<String, Object> params = new HashMap<>();
                params.put("n", Integer.valueOf(n));
                params.put("name", "job" + n);
                final String template = "return name + '#" + n + ":' + n;";
                return String.valueOf(javaScriptEngine.evaluate(template, params));
            }));
        }
        try {
            for (int i = 0; i < futures.size(); i++) {
                assertEquals("job" + i + "#" + i + ":" + i, futures.get(i).get());
            }
        } finally {
            executor.shutdown();
        }
    }

    @Test
    public void test_evaluate_failureWarnsWithTheJobName() {
        // A swallowed failure leaves the scheduler job with a successful status, so the warning is
        // the only record of it. Without the job name the warning cannot be matched to the job.
        final ScheduledJob scheduledJob = new ScheduledJob();
        scheduledJob.setId("J1");
        scheduledJob.setName("Migrated Crawler");
        final JavaScriptEngine engine = new JavaScriptEngine() {
            @Override
            protected ScheduledJob getCurrentScheduledJob() {
                return scheduledJob;
            }
        };
        engine.init();
        final LogCapturingAppender capture = LogCapturingAppender.attach(JavaScriptEngine.class);
        try {
            org.junit.jupiter.api.Assertions.assertThrows(ScriptEngineException.class,
                    () -> engine.evaluate("def x = 1; return \"${x}\";", new HashMap<>()));
            assertTrue(capture.warnings().stream().anyMatch(m -> m.contains("job=Migrated Crawler(id=J1)")),
                    "the warning must name the job whose script failed: " + capture.warnings());
        } finally {
            capture.detach();
            engine.close();
        }
    }

    @Test
    public void test_evaluate_interruptionIsNotReportedAsAFailedScript() {
        final LogCapturingAppender capture = LogCapturingAppender.attach(JavaScriptEngine.class);
        try {
            org.junit.jupiter.api.Assertions.assertThrows(ScriptEngineException.class, () -> javaScriptEngine
                    .evaluate("java.lang.Thread.currentThread().interrupt(); java.lang.Thread.sleep(1000); return 1;", new HashMap<>()));
            assertTrue(capture.warnings().isEmpty(), "stopping a job must not warn about its script: " + capture.warnings());
        } finally {
            capture.detach();
            Thread.interrupted();
        }
    }

    @Test
    public void test_evaluate_failureWarnsWithoutAJob() {
        // Document boosts, crawler field scripts and path mappings run outside the scheduler.
        final LogCapturingAppender capture = LogCapturingAppender.attach(JavaScriptEngine.class);
        try {
            org.junit.jupiter.api.Assertions.assertThrows(ScriptEngineException.class,
                    () -> javaScriptEngine.evaluate("def x = 1; return \"${x}\";", new HashMap<>()));
            assertTrue(capture.warnings().stream().anyMatch(m -> m.contains("job=none")),
                    "an evaluation outside a scheduled job must say so: " + capture.warnings());
        } finally {
            capture.detach();
        }
    }

    /**
     * A crawl job script narrows the crawl with {@code webConfigIds(String[])}, and in Groovy
     * that was written {@code ["id"] as String[]}. There is no such cast in JavaScript, and the
     * scripts the integration tests build rely on the engine converting a plain array literal
     * instead. If that ever stops holding, those jobs fail at run time with no compile error, so
     * it is pinned here rather than discovered in a crawl that never finishes.
     */
    @Test
    public void test_arrayLiteralBecomesAJavaArray() {
        final Map<String, Object> params = new HashMap<>();
        final ArrayTarget target = new ArrayTarget();
        params.put("t", target);

        assertEquals("a,b", javaScriptEngine.evaluate("return t.take([\"a\",\"b\"]).joined();", params));
        assertEquals("", javaScriptEngine.evaluate("return t.take([]).joined();", params));
        // The explicit form works too, and is what to reach for when the target is ambiguous.
        assertEquals("c", javaScriptEngine.evaluate("return t.take(Java.to([\"c\"], \"java.lang.String[]\")).joined();", params));
    }

    /** Stands in for CrawlJob, whose webConfigIds/fileConfigIds take a String array. */
    public static class ArrayTarget {
        private String[] values;

        /**
         * Records the array it was handed.
         *
         * @param values the array
         * @return this
         */
        public ArrayTarget take(final String[] values) {
            this.values = values;
            return this;
        }

        /**
         * Joins what was recorded, so a script can return a plain string.
         *
         * @return the joined values
         */
        public String joined() {
            return values == null ? "null" : String.join(",", values);
        }
    }

    @Test
    public void test_getNameAndAliases() {
        assertEquals("javascript", javaScriptEngine.getName());
        final String[] aliases = javaScriptEngine.getAliases();
        assertEquals(2, aliases.length);
        assertEquals("js", aliases[0]);
        assertEquals("sai", aliases[1]);
    }
}

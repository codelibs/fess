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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;
import java.util.List;

import org.codelibs.fess.crawler.serializer.DataSerializer;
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
    public void test_evaluate_otherValuesAreNotConvertedToADate() {
        assertFalse(javaScriptEngine.evaluate("({a: 1})", new HashMap<>()) instanceof java.util.Date);
        assertEquals("abc", javaScriptEngine.evaluate("'abc'", new HashMap<>()));
        assertEquals(5, javaScriptEngine.evaluate("5", new HashMap<>()));
        // an invalid Date has no time to convert, so it becomes null rather than the epoch
        assertNull(javaScriptEngine.evaluate("new Date('not a date')", new HashMap<>()));
    }

    @Test
    public void test_evaluate_scriptArrayBecomesJavaArray() {
        // The crawler data is serialized with a registry of classes that does not include the script
        // object of an array, so the crawl of a page whose field script returned one failed.
        final Map<String, Object> params = new HashMap<>();
        params.put("value", "alpha,beta,gamma");

        assertArrayEquals(new Object[] { "a", "b" }, (Object[]) javaScriptEngine.evaluate("['a', 'b']", params));
        assertArrayEquals(new Object[] { "a", "b" }, (Object[]) javaScriptEngine.evaluate("return ['a', 'b'];", params));
        assertArrayEquals(new Object[] { "alpha", "beta", "gamma" }, (Object[]) javaScriptEngine.evaluate("value.split(',')", params));
        assertArrayEquals(new Object[] { "ALPHA", "BETA", "GAMMA" },
                (Object[]) javaScriptEngine.evaluate("value.split(',').map(s => s.toUpperCase())", params));
        assertArrayEquals(new Object[] {}, (Object[]) javaScriptEngine.evaluate("[]", params));
        assertArrayEquals(new Object[] { "x", null }, (Object[]) javaScriptEngine.evaluate("['x', null]", params));
    }

    @Test
    public void test_evaluate_scriptArrayOfNumbers() {
        final Object[] numbers = (Object[]) javaScriptEngine.evaluate("[1, 2.5, 3]", new HashMap<>());
        assertEquals(3, numbers.length);
        assertEquals(1, ((Number) numbers[0]).intValue());
        assertEquals(2.5d, ((Number) numbers[1]).doubleValue());
        assertEquals(3, ((Number) numbers[2]).intValue());
        // a number that is a count of the elements
        assertEquals(2, ((Object[]) javaScriptEngine.evaluate("[10, 20].map(n => n / 10)", new HashMap<>())).length);
    }

    @Test
    public void test_evaluate_nestedScriptArraysObjectsAndDates() {
        final Object[] nested = (Object[]) javaScriptEngine.evaluate("[['a', 'b'], [], [['c']]]", new HashMap<>());
        assertEquals(3, nested.length);
        assertArrayEquals(new Object[] { "a", "b" }, (Object[]) nested[0]);
        assertArrayEquals(new Object[] {}, (Object[]) nested[1]);
        assertArrayEquals(new Object[] { "c" }, (Object[]) ((Object[]) nested[2])[0]);

        // a script object is a Map, in the order of its keys, and its values are converted too
        final Object[] withObject =
                (Object[]) javaScriptEngine.evaluate("[{name: 'n', tags: ['t1', 't2'], at: new Date(1735700000000)}]", new HashMap<>());
        final Map<?, ?> map = (Map<?, ?>) withObject[0];
        assertEquals(List.of("name", "tags", "at"), new ArrayList<>(map.keySet()));
        assertEquals("n", map.get("name"));
        assertArrayEquals(new Object[] { "t1", "t2" }, (Object[]) map.get("tags"));
        assertEquals(new java.util.Date(1735700000000L), map.get("at"));
        final Object plain = javaScriptEngine.evaluate("({a: 1, b: [2]})", new HashMap<>());
        assertTrue(String.valueOf(plain.getClass()), plain instanceof Map);
        assertEquals(2, ((Map<?, ?>) plain).size());
    }

    @Test
    public void test_evaluate_undefinedIsNull() {
        assertNull(javaScriptEngine.evaluate("undefined", new HashMap<>()));
        assertNull(javaScriptEngine.evaluate("var x = 1;", new HashMap<>()));
        assertArrayEquals(new Object[] { "a", null, "c" }, (Object[]) javaScriptEngine.evaluate("['a', undefined, 'c']", new HashMap<>()));
    }

    @Test
    public void test_evaluate_javaValuesPassThrough() {
        // an array made with Java.to, a Java list and a Java string are not script objects
        final Object strings = javaScriptEngine.evaluate("Java.to(['a', 'b'], 'java.lang.String[]')", new HashMap<>());
        assertTrue(String.valueOf(strings.getClass()), strings instanceof String[]);
        assertArrayEquals(new String[] { "a", "b" }, (String[]) strings);
        final List<String> list = new ArrayList<>(List.of("x", "y"));
        final Map<String, Object> params = new HashMap<>();
        params.put("list", list);
        assertSame(list, javaScriptEngine.evaluate("list", params));
        assertEquals("abc", javaScriptEngine.evaluate("new java.lang.String('abc')", new HashMap<>()));
    }

    @Test
    public void test_evaluate_aScriptArrayIsReadByIndexUpToItsLength() {
        final Map<String, Object> params = new HashMap<>();
        // a hole is a place of the array, and is null
        assertArrayEquals(new Object[] { 1, null, 3 }, toNumbers((Object[]) javaScriptEngine.evaluate("[1, , 3]", params)));
        assertArrayEquals(new Object[] { null, 2 },
                toNumbers((Object[]) javaScriptEngine.evaluate("var a = [1, 2]; delete a[0]; return a;", params)));
        assertArrayEquals(new Object[] { null, null, null, null, null }, (Object[]) javaScriptEngine.evaluate("new Array(5)", params));
        assertArrayEquals(new Object[] { 1, null, null, 4 },
                toNumbers((Object[]) javaScriptEngine.evaluate("var a = [1]; a[3] = 4; return a;", params)));
        assertArrayEquals(new Object[] { null, null }, (Object[]) javaScriptEngine
                .evaluate("var a = [1, 2]; a.length = 2; a[0] = undefined; a[1] = undefined; return a;", params));
        // a property that is not an index is no element
        assertArrayEquals(new Object[] { 1, 2 },
                toNumbers((Object[]) javaScriptEngine.evaluate("var a = [1, 2]; a.foo = 'x'; return a;", params)));
        // a shorter array
        assertArrayEquals(new Object[] { 1 },
                toNumbers((Object[]) javaScriptEngine.evaluate("var a = [1, 2, 3]; a.length = 1; return a;", params)));
    }

    private Object[] toNumbers(final Object[] values) {
        // the numbers of a script are Integer or Double: compare them by their int value
        return java.util.Arrays.stream(values).map(v -> v instanceof final Number n ? (Object) n.intValue() : v).toArray();
    }

    @Test
    public void test_evaluate_aVeryLongScriptArrayIsAnError() {
        for (final String script : new String[] { "var a = []; a[50000000] = 1; return a;", "var a = []; a.length = 1000001; return a;" }) {
            try {
                javaScriptEngine.evaluate(script, new HashMap<>());
                fail("an array that long cannot be converted: " + script);
            } catch (final ScriptEngineException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("Failed to evaluate the script"));
                assertTrue(String.valueOf(e.getCause()),
                        e.getCause().getMessage().contains("more than " + JavaScriptEngine.MAX_RESULT_ARRAY_LENGTH));
            }
        }
        // the limit itself is allowed
        assertEquals(JavaScriptEngine.MAX_RESULT_ARRAY_LENGTH, ((Object[]) javaScriptEngine
                .evaluate("new Array(" + JavaScriptEngine.MAX_RESULT_ARRAY_LENGTH + ")", new HashMap<>())).length);
    }

    @Test
    public void test_evaluate_theDepthLimitIsTheThirtyThirdLevel() {
        // 32 arrays inside each other are converted, the 33rd level is an error (the numbers are written here, to pin the documented limit)
        final String build = "var a = 'x'; for (var i = 0; i < %d; i++) { a = [a]; } return a;";
        Object converted = javaScriptEngine.evaluate(String.format(build, 32), new HashMap<>());
        for (int level = 1; level < 32; level++) {
            converted = ((Object[]) converted)[0];
        }
        assertArrayEquals(new Object[] { "x" }, (Object[]) converted);
        try {
            javaScriptEngine.evaluate(String.format(build, 33), new HashMap<>());
            fail("a 33rd level cannot be converted");
        } catch (final ScriptEngineException e) {
            assertTrue(String.valueOf(e.getCause()), e.getCause().getMessage().contains("32 levels deep"));
        }
        // the objects count as levels too
        final String buildObject = "var a = 'x'; for (var i = 0; i < %d; i++) { a = {k: a}; } return a;";
        assertTrue(javaScriptEngine.evaluate(String.format(buildObject, 32), new HashMap<>()) instanceof Map);
        try {
            javaScriptEngine.evaluate(String.format(buildObject, 33), new HashMap<>());
            fail("a 33rd level of objects cannot be converted");
        } catch (final ScriptEngineException e) {
            assertTrue(String.valueOf(e.getCause()), e.getCause().getMessage().contains("32 levels deep"));
        }
    }

    @Test
    public void test_evaluate_aCyclicResultIsAnError() {
        try {
            javaScriptEngine.evaluate("var a = []; a.push(a); return a;", new HashMap<>());
            fail("a result that refers to itself cannot be converted");
        } catch (final ScriptEngineException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("Failed to evaluate the script"));
        }
    }

    @Test
    public void test_evaluate_convertedResultsAreSerializedWithTheCrawlerDataSerializer() {
        // the page of a crawl is lost when a value of its data is a class the serializer does not know
        final DataSerializer serializer = new DataSerializer() {
            @Override
            protected String getSerializerType() {
                return "kryo";
            }
        };
        final Map<String, Object> data = new HashMap<>();
        data.put("tags", javaScriptEngine.evaluate("['a', 'b']", new HashMap<>()));
        data.put("scores", javaScriptEngine.evaluate("[1, 2.5]", new HashMap<>()));
        data.put("nested", javaScriptEngine.evaluate("[['x'], {k: ['v'], d: new Date(1735700000000)}]", new HashMap<>()));
        data.put("when", javaScriptEngine.evaluate("new Date(1735700000000)", new HashMap<>()));
        data.put("none", javaScriptEngine.evaluate("[]", new HashMap<>()));
        final Map<?, ?> read = (Map<?, ?>) serializer.fromBinaryToObject(serializer.fromObjectToBinary(data));
        assertArrayEquals(new Object[] { "a", "b" }, (Object[]) read.get("tags"));
        assertEquals(2, ((Object[]) read.get("scores")).length);
        final Object[] nested = (Object[]) read.get("nested");
        assertArrayEquals(new Object[] { "x" }, (Object[]) nested[0]);
        assertEquals(new java.util.Date(1735700000000L), ((Map<?, ?>) nested[1]).get("d"));
        assertEquals(new java.util.Date(1735700000000L), read.get("when"));
        assertEquals(0, ((Object[]) read.get("none")).length);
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

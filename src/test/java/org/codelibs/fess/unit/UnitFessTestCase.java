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
package org.codelibs.fess.unit;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.codelibs.core.timer.TimeoutManager;
import org.codelibs.fess.helper.MaintenanceHelper;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.dbflute.utflute.lastaflute.WebContainerTestCase;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.TestInfo;

public abstract class UnitFessTestCase extends WebContainerTestCase {
    @Override
    protected String prepareConfigFile() {
        return "test_app.xml";
    }

    @Override
    protected void setUp(TestInfo testInfo) throws Exception {
        // LogUtil.warnOnce remembers what it reported for the life of the JVM, so a test that
        // asserts a once-only WARN must not inherit the keys another test used up.
        LogUtil.resetWarnOnce();
        super.setUp(testInfo);
        // Operations that change something ask it, and the real one needs a search engine to answer.
        registerMaintenanceHelper(false);
    }

    /** Registers a maintenance helper which needs no search engine and reports the documents as being reindexed or not. */
    protected static void registerMaintenanceHelper(final boolean reindexing) {
        ComponentUtil.register(new MaintenanceHelper() {
            @Override
            public boolean isReadOnly() {
                return false;
            }

            @Override
            public boolean isReindexing() {
                return reindexing;
            }
        }, MaintenanceHelper.class.getCanonicalName());
    }

    @Override
    protected void tearDown(TestInfo testInfo) throws Exception {
        ComponentUtil.setFessConfig(null);
        super.tearDown(testInfo);
        // The TimeoutManager thread is a JVM-wide singleton, so a periodic task a test leaves behind
        // (SystemHelper.init() registers one per call) keeps calling ComponentUtil.getFessConfig() for the
        // rest of the fork and can assemble beans while a later test is still initializing its container.
        TimeoutManager.getInstance().clear();
    }

    @Override
    protected boolean isAssertionEqualsNumberInsensitive() {
        return true;
    }

    /**
     * Rewrites the range queries of a compact JSON string with gt, gte, lt and lte. fesen-httpclient up to 3.10 writes
     * from, to, include_lower and include_upper instead.
     *
     * @param json the JSON string without spaces
     * @return the JSON string that does not depend on the version of fesen-httpclient
     */
    protected static String rangeOperators(final String json) {
        return Pattern
                .compile("\"from\":(null|-?\\d+|\"[^\"]*\"),\"to\":(null|-?\\d+|\"[^\"]*\"),"
                        + "\"include_lower\":(true|false),\"include_upper\":(true|false),")
                .matcher(json)
                .replaceAll(m -> Matcher.quoteReplacement(("null".equals(m.group(1)) ? ""
                        : ("true".equals(m.group(3)) ? "\"gte\":" : "\"gt\":") + m.group(1) + ",")
                        + ("null".equals(m.group(2)) ? "" : ("true".equals(m.group(4)) ? "\"lte\":" : "\"lt\":") + m.group(2) + ",")));
    }

    // ===== Assert methods for JUnit 5 compatibility =====

    // fail with message
    protected void fail(String message) {
        Assertions.fail(message);
    }

    // assertTrue - JUnit 4 style (message first)
    protected void assertTrue(String message, boolean condition) {
        Assertions.assertTrue(condition, message);
    }

    // assertTrue - JUnit 5 style (message last)
    protected void assertTrue(boolean condition, String message) {
        Assertions.assertTrue(condition, message);
    }

    // assertFalse - JUnit 4 style (message first)
    protected void assertFalse(String message, boolean condition) {
        Assertions.assertFalse(condition, message);
    }

    // assertFalse - JUnit 5 style (message last)
    protected void assertFalse(boolean condition, String message) {
        Assertions.assertFalse(condition, message);
    }

    // assertNull - JUnit 5 style only (to avoid ambiguity with String actual)
    protected void assertNull(Object actual, String message) {
        Assertions.assertNull(actual, message);
    }

    // assertNotNull - JUnit 5 style only (to avoid ambiguity with String actual)
    protected void assertNotNull(Object actual, String message) {
        Assertions.assertNotNull(actual, message);
    }

    // assertEquals - JUnit 4 style (message first) - Object version
    protected void assertEquals(String message, Object expected, Object actual) {
        Assertions.assertEquals(expected, actual, message);
    }

    // assertEquals - JUnit 4 style (message first) - int version
    protected void assertEquals(String message, int expected, int actual) {
        Assertions.assertEquals(expected, actual, message);
    }

    // assertEquals - JUnit 5 style (message last) - int version
    // Symmetric with assertTrue/assertFalse JUnit 5 overloads above. The Object-arg
    // counterpart is deliberately omitted: assertEquals(Object,Object,String) would
    // be ambiguous with assertEquals(String,Object,Object) when all three args are
    // String. For Object comparisons in JUnit 5 style, use qualified
    // org.junit.jupiter.api.Assertions.assertEquals(...) at the call site.
    protected void assertEquals(int expected, int actual, String message) {
        Assertions.assertEquals(expected, actual, message);
    }

    // assertSame - JUnit 5 style (no message)
    protected void assertSame(Object expected, Object actual) {
        Assertions.assertSame(expected, actual);
    }

    // assertSame - JUnit 5 style (with message)
    protected void assertSame(Object expected, Object actual, String message) {
        Assertions.assertSame(expected, actual, message);
    }
}

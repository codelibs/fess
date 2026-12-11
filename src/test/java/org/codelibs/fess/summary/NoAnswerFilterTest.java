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
package org.codelibs.fess.summary;

import org.codelibs.fess.unit.UnitFessTestCase;
import org.junit.jupiter.api.Test;

public class NoAnswerFilterTest extends UnitFessTestCase {

    private static String feed(final NoAnswerFilter filter, final String... chunks) {
        final StringBuilder released = new StringBuilder();
        for (final String chunk : chunks) {
            released.append(filter.push(chunk));
        }
        released.append(filter.finish());
        return released.toString();
    }

    @Test
    public void test_sentinelInOneChunk_isNeverReleased() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("", feed(filter, "NO_ANSWER"));
        assertTrue(filter.isNoAnswer());
    }

    @Test
    public void test_sentinelSplitAcrossChunks_isNeverReleased() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("", filter.push("N"));
        assertEquals("", filter.push("O_"));
        assertEquals("", filter.push("ANS"));
        assertEquals("", filter.push("WER"));
        assertEquals("", filter.push(" more text the model should not have written"));
        assertEquals("", filter.finish());
        assertTrue(filter.isNoAnswer());
    }

    @Test
    public void test_sentinelAfterWhitespace_isDetected() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("", feed(filter, "\n ", "NO_ANSWER\n"));
        assertTrue(filter.isNoAnswer());
    }

    @Test
    public void test_sentinelInQuotesOrEmphasis_isDetected() {
        for (final String wrapped : new String[] { "`NO_ANSWER`", "**NO_ANSWER**", "\"NO_ANSWER\"", "'NO_ANSWER'", " `` NO_ANSWER" }) {
            final NoAnswerFilter filter = new NoAnswerFilter();
            org.junit.jupiter.api.Assertions.assertEquals("", feed(filter, wrapped.substring(0, 2), wrapped.substring(2)), wrapped);
            org.junit.jupiter.api.Assertions.assertTrue(filter.isNoAnswer(), wrapped);
        }
    }

    @Test
    public void test_emphasisedAnswer_isReleased() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("**Monday** is the day [1].", feed(filter, "**Mon", "day** is the day [1]."));
        assertFalse(filter.isNoAnswer());
    }

    @Test
    public void test_answerIsReleasedInFull_andInOrder() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("Burnable waste is collected on Monday [1].", feed(filter, "Burnable ", "waste is collected ", "on Monday [1]."));
        assertFalse(filter.isNoAnswer());
    }

    @Test
    public void test_answerThatStartsLikeTheSentinel_isReleasedOnceItDiverges() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("", filter.push("NO_"));
        assertEquals("NO_ONE answered [1].", filter.push("ONE answered [1]."));
        assertFalse(filter.isNoAnswer());
    }

    @Test
    public void test_heldPrefixIsReleasedAtTheEndOfTheStream() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("", filter.push("NO_"));
        assertEquals("NO_", filter.finish());
        assertFalse(filter.isNoAnswer());
    }

    @Test
    public void test_emptyStream_releasesNothing() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        assertEquals("", feed(filter, "", null, "  "));
        assertFalse(filter.isNoAnswer());
    }

    @Test
    public void test_firstCharactersAreHeldBack() {
        final NoAnswerFilter filter = new NoAnswerFilter();
        // "NO" could still be the sentinel, so nothing is released yet.
        assertEquals("", filter.push("NO"));
        // "No" (other case) cannot be, so the held text is released with the chunk.
        final NoAnswerFilter other = new NoAnswerFilter();
        assertEquals("No, the", other.push("No, the"));
    }
}

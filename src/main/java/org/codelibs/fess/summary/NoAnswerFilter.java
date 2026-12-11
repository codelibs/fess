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

/**
 * Holds back the first characters of a streamed summary to find out whether the LLM answered with
 * {@link SummaryPrompt#NO_ANSWER}. The sentinel is never passed on: text is released only once it
 * can no longer become the sentinel.
 *
 * <p>Not thread-safe; one instance serves one stream.</p>
 */
public class NoAnswerFilter {

    private static final String MARKUP = "`*\"'>";

    private final StringBuilder held = new StringBuilder();

    private boolean decided;

    private boolean noAnswer;

    /**
     * Feeds the next chunk of the stream.
     *
     * @param chunk the chunk (may be null)
     * @return the text that can be passed on now, empty while the chunk is held back or is the sentinel
     */
    public String push(final String chunk) {
        if (chunk == null || chunk.isEmpty()) {
            return "";
        }
        if (decided) {
            return noAnswer ? "" : chunk;
        }
        held.append(chunk);
        final String text = stripLeadingMarkup(held.toString());
        if (text.startsWith(SummaryPrompt.NO_ANSWER)) {
            decided = true;
            noAnswer = true;
            held.setLength(0);
            return "";
        }
        if (SummaryPrompt.NO_ANSWER.startsWith(text)) {
            return "";
        }
        decided = true;
        final String released = held.toString();
        held.setLength(0);
        return released;
    }

    /**
     * Drops the leading white space and quotation, emphasis or block quote marks, so that {@code `NO_ANSWER`},
     * {@code **NO_ANSWER**} and {@code "NO_ANSWER"} are the sentinel too.
     */
    private static String stripLeadingMarkup(final String text) {
        int start = 0;
        while (start < text.length() && (Character.isWhitespace(text.charAt(start)) || MARKUP.indexOf(text.charAt(start)) >= 0)) {
            start++;
        }
        return text.substring(start);
    }

    /**
     * Ends the stream.
     *
     * @return the text still held back, which is not the sentinel, or empty
     */
    public String finish() {
        if (decided) {
            return "";
        }
        decided = true;
        final String released = held.toString();
        held.setLength(0);
        return released.isBlank() ? "" : released;
    }

    /**
     * Tells whether the LLM answered with the sentinel.
     *
     * @return true if the stream started with {@link SummaryPrompt#NO_ANSWER}
     */
    public boolean isNoAnswer() {
        return noAnswer;
    }
}

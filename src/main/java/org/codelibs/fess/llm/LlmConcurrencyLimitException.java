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
package org.codelibs.fess.llm;

/**
 * Exception thrown when a request waited for a free LLM permit of this server and gave up.
 * It carries {@link LlmException#ERROR_RATE_LIMIT} so that clients see the same error code as before, but unlike
 * a rate limit answered by the LLM provider it says nothing about the provider's state.
 *
 * @author FessProject
 */
public class LlmConcurrencyLimitException extends LlmException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates a new exception.
     */
    public LlmConcurrencyLimitException() {
        super("Too many concurrent requests", ERROR_RATE_LIMIT);
    }
}

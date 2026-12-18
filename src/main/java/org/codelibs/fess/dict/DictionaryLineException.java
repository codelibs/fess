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
package org.codelibs.fess.dict;

/**
 * Exception thrown for a line of a dictionary file that the search engine cannot load.
 */
public class DictionaryLineException extends DictionaryException {

    /** Serial version UID for serialization. */
    private static final long serialVersionUID = 1L;

    /** The number of the line in the file, starting at 1. */
    private final int lineNumber;

    /**
     * Creates a new DictionaryLineException for the specified line.
     *
     * @param lineNumber the number of the line in the file, starting at 1
     */
    public DictionaryLineException(final int lineNumber) {
        super("The line cannot be loaded: lineNumber=" + lineNumber);
        this.lineNumber = lineNumber;
    }

    /**
     * Returns the number of the line.
     *
     * @return the number of the line in the file, starting at 1
     */
    public int getLineNumber() {
        return lineNumber;
    }
}

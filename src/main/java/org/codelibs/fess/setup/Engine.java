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
package org.codelibs.fess.setup;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The documents of the search engine, as far as {@code rekey} needs them. An index that does not
 * exist has no documents.
 */
interface Engine {

    /**
     * One document.
     *
     * @param id its ID
     * @param seqNo the sequence number it was read at
     * @param primaryTerm the primary term it was read at
     * @param source its fields
     */
    record Document(String id, String seqNo, String primaryTerm, Map<String, Object> source) {
    }

    boolean exists(String index) throws SetupException;

    List<Document> documents(String index) throws SetupException;

    List<Document> documents(String index, String field, String value) throws SetupException;

    /** @return the distinct values of a keyword field */
    List<String> values(String index, String field) throws SetupException;

    Optional<Document> get(String index, String id) throws SetupException;

    /** @return false if a document with that ID exists, which is left as it is */
    boolean create(String index, String id, Map<String, Object> source) throws SetupException;

    /** @return false if the document was changed after it was read, and so was not updated */
    boolean update(String index, Document document, Map<String, Object> fields) throws SetupException;

    void delete(String index, String id) throws SetupException;

    void refresh(String index) throws SetupException;
}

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
package org.codelibs.fess.api.v2.handlers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.api.v2.V2EnvelopeWriter;
import org.codelibs.fess.api.v2.V2ErrorCode;
import org.codelibs.fess.entity.SearchRequestParams;
import org.codelibs.fess.entity.SearchRequestParams.SearchRequestType;
import org.codelibs.fess.helper.SuggestHelper;
import org.codelibs.fess.helper.VirtualHostHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.suggest.entity.SuggestItem;
import org.codelibs.fess.suggest.request.suggest.SuggestRequestBuilder;
import org.codelibs.fess.suggest.request.suggest.SuggestResponse;
import org.codelibs.fess.util.ComponentUtil;
import org.lastaflute.core.message.UserMessages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Handles the {@code /api/v2/suggest-words} endpoint.
 */
public class SuggestWordsHandler {

    private static final Logger logger = LogManager.getLogger(SuggestWordsHandler.class);

    /**
     * Default constructor used by the DI container.
     */
    public SuggestWordsHandler() {
        // default constructor
    }

    /**
     * Processes one suggest words request.
     *
     * @param request the incoming HTTP request
     * @param response the HTTP response to write to
     * @throws IOException if writing the envelope fails
     */
    public void handle(final HttpServletRequest request, final HttpServletResponse response) throws IOException {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            response.setHeader("Allow", "GET");
            ComponentUtil.getV2EnvelopeWriter().writeError(response, V2ErrorCode.METHOD_NOT_ALLOWED, "method not allowed");
            return;
        }
        try {
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            final int maxLen = fessConfig.getApiParamMaxLengthOrDefault();
            final int maxItems = fessConfig.getApiParamMaxArraySizeOrDefault();
            final String q = V2ParamValidator.checkMaxLength(request.getParameter("q"), maxLen, "q");
            checkTermCount(q, fessConfig.getApiSuggestMaxTermsOrDefault());
            final String numStr = request.getParameter("num");
            final int num = resolveSize(numStr, 10, fessConfig.getPagingSearchPageMaxSizeAsInteger());
            // The raw arrays are bounded before they are reduced to their distinct, non-blank values.
            V2ParamValidator.checkArray(request.getParameterValues("fn"), maxItems, maxLen, "fn");
            V2ParamValidator.checkArray(request.getParameterValues("lang"), maxItems, maxLen, "lang");
            V2ParamValidator.checkArray(request.getParameterValues("label"), maxItems, maxLen, "label");
            final String[] fields = SearchRequestParams.getParamValueArray(request, "fn");
            final String[] langs = resolveLanguages(SearchRequestParams.getParamValueArray(request, "lang"), fessConfig,
                    fessConfig.getApiSuggestMaxLanguagesOrDefault());
            final String[] tags = SearchRequestParams.getParamValueArray(request, "label");

            final SuggestHelper suggestHelper = ComponentUtil.getSuggestHelper();
            final SuggestRequestBuilder builder = suggestHelper.suggester().suggest();
            if (q != null) {
                builder.setQuery(q);
            }
            for (final String field : fields) {
                builder.addField(field);
            }
            ComponentUtil.getRoleQueryHelper().build(SearchRequestType.SUGGEST).forEach(builder::addRole);
            builder.setSize(num);
            for (final String lang : langs) {
                builder.addLang(lang);
            }
            final VirtualHostHelper virtualHostHelper = ComponentUtil.getVirtualHostHelper();
            addTagFilters(builder, tags, virtualHostHelper.getVirtualHostKey());
            builder.addKind(SuggestItem.Kind.USER.toString());
            if (fessConfig.isSuggestSearchLog()) {
                builder.addKind(SuggestItem.Kind.QUERY.toString());
            }
            if (fessConfig.isSuggestDocuments()) {
                builder.addKind(SuggestItem.Kind.DOCUMENT.toString());
            }

            final SuggestResponse suggestResponse = builder.execute().getResponse();

            final List<Map<String, Object>> items = new ArrayList<>(suggestResponse.getItems().size());
            for (final SuggestItem item : suggestResponse.getItems()) {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("text", item.getText());
                final String[] itemTags = item.getTags();
                entry.put("types", itemTags == null ? new ArrayList<String>() : List.of(itemTags));
                items.add(entry);
            }

            final Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("q", q == null ? "" : q);
            payload.put("page_size", suggestResponse.getNum());
            payload.put("record_count", suggestResponse.getTotal());
            payload.put("query_time", suggestResponse.getTookMs());
            payload.put("suggest_words", items);
            ComponentUtil.getV2EnvelopeWriter().writeSuccess(response, payload);
        } catch (final InvalidRequestParameterException e) {
            ComponentUtil.getV2EnvelopeWriter().writeInvalidRequest(response, e, V2EnvelopeWriter.messageLocale(request));
        } catch (final Exception e) {
            ComponentUtil.getV2EnvelopeWriter().writeInternalError(response, e, logger, "/api/v2/suggest-words");
        }
    }

    /**
     * Restricts the suggest words to the requested labels and to the virtual host of the request.
     * A word needs any one of the labels. The virtual host narrows that further: given as one more label, a request
     * for a label would be offered the words of every host that has it.
     *
     * @param builder the request being built
     * @param labels the requested labels
     * @param virtualHostKey the key of the virtual host, or blank for none
     */
    protected void addTagFilters(final SuggestRequestBuilder builder, final String[] labels, final String virtualHostKey) {
        for (final String label : labels) {
            builder.addTag(label);
        }
        // a blank value is ignored
        builder.addRequiredTag(virtualHostKey);
    }

    /**
     * Counts the terms of a suggest query the way the suggester splits it: on ASCII and ideographic
     * spaces, with runs of spaces counting as one separator.
     *
     * @param q the query (may be {@code null})
     * @return the number of non-empty terms
     */
    static int countTerms(final String q) {
        if (q == null) {
            return 0;
        }
        int count = 0;
        boolean inTerm = false;
        for (int i = 0; i < q.length(); i++) {
            final char c = q.charAt(i);
            if (c == ' ' || c == '\u3000') {
                inTerm = false;
            } else if (!inTerm) {
                inTerm = true;
                count++;
            }
        }
        return count;
    }

    private static void checkTermCount(final String q, final int maxTerms) {
        if (countTerms(q) > maxTerms) {
            throw new InvalidRequestParameterException(
                    messages -> messages.addErrorsParamTooManyValues(UserMessages.GLOBAL_PROPERTY_KEY, "q", String.valueOf(maxTerms)),
                    "q exceeds the maximum number of values: " + maxTerms);
        }
    }

    /**
     * Maps the requested languages to the language codes of the search ({@code query.language.mapping}),
     * drops the ones that are not supported and the duplicates, and keeps at most {@code maxLanguages}
     * of them, in the order given. The suggester makes analysis calls for every term of the query and
     * every language, so the languages are bounded; a client that sends more languages than that still
     * gets suggestions for the first ones.
     *
     * @param langs the distinct, non-blank {@code lang} values of the request
     * @param fessConfig the configuration that holds the language mapping
     * @param maxLanguages the maximum number of languages to keep
     * @return the languages to hand to the suggester
     */
    static String[] resolveLanguages(final String[] langs, final FessConfig fessConfig, final int maxLanguages) {
        final String[] normalized = fessConfig.normalizeQueryLanguages(langs);
        return normalized.length > maxLanguages ? Arrays.copyOf(normalized, maxLanguages) : normalized;
    }

    /**
     * Resolves the effective suggest result size from the {@code num} request parameter.
     *
     * <p>Returns {@code defaultSize} when the parameter is blank or non-numeric.
     * Clamps the value to {@code maxSize} when it exceeds the maximum.
     * Throws {@link InvalidRequestParameterException} for non-positive values.</p>
     *
     * @param numParam    the raw {@code num} query parameter (may be {@code null} or blank)
     * @param defaultSize the size to use when {@code numParam} is absent or non-numeric
     * @param maxSize     the upper bound to clamp the requested size against
     * @return the effective size, in the range {@code [1, maxSize]}
     * @throws InvalidRequestParameterException if the parsed value is zero or negative
     */
    static int resolveSize(final String numParam, final int defaultSize, final int maxSize) {
        if (StringUtil.isBlank(numParam)) {
            return defaultSize;
        }
        try {
            final int requested = Integer.parseInt(numParam);
            if (requested <= 0) {
                throw new InvalidRequestParameterException(
                        messages -> messages.addErrorsInvalidPageSize(UserMessages.GLOBAL_PROPERTY_KEY, String.valueOf(requested)),
                        "num must be positive, got: " + requested);
            }
            return Math.min(requested, maxSize);
        } catch (final NumberFormatException e) {
            return defaultSize;
        }
    }
}

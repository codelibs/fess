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
package org.codelibs.fess.crawler.filter;

import org.codelibs.fess.util.UrlCaseUtil;

/**
 * The URL filter of a crawl with {@code config.url.ignore.case}: the include and exclude patterns see the
 * lower-cased URL. A redirect to another case of the requested URL is queued as it is, so that it can be
 * fetched, and would otherwise be matched in its own case.
 */
public class LowerCaseUrlFilter implements UrlFilter {

    private final UrlFilter urlFilter;

    /**
     * Creates a filter that matches lower-cased URLs.
     *
     * @param urlFilter the filter that holds the patterns
     */
    public LowerCaseUrlFilter(final UrlFilter urlFilter) {
        this.urlFilter = urlFilter;
    }

    @Override
    public void init(final String sessionId) {
        urlFilter.init(sessionId);
    }

    @Override
    public boolean match(final String url) {
        return urlFilter.match(UrlCaseUtil.toLowerCase(url));
    }

    @Override
    public void addInclude(final String urlPattern) {
        urlFilter.addInclude(urlPattern);
    }

    @Override
    public void addExclude(final String urlPattern) {
        urlFilter.addExclude(urlPattern);
    }

    @Override
    public void processUrl(final String url) {
        urlFilter.processUrl(url);
    }

    @Override
    public void clear() {
        urlFilter.clear();
    }
}

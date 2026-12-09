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
package org.codelibs.fess.util;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import org.codelibs.fess.crawler.builder.RequestDataBuilder;
import org.codelibs.fess.crawler.entity.RequestData;

/**
 * Lower-cases the case-insensitive part of a crawl URL, for crawl configs that set
 * {@code config.url.ignore.case=true}.
 *
 * <p>Only the scheme, the host and the path are lower-cased (with {@link String#toLowerCase(Locale)}
 * and {@link Locale#ROOT}). The user info, the query and the fragment keep their case, because they
 * can be case-sensitive. A URL of {@code s3:} or {@code gcs:} is returned as it is: object keys of
 * these services are case-sensitive.</p>
 */
public final class UrlCaseUtil {

    private UrlCaseUtil() {
        // do nothing
    }

    /**
     * Lower-cases the scheme, the host and the path of a URL.
     *
     * @param url the URL
     * @return the URL with the lower-cased scheme, host and path, or the argument itself if it is null or empty,
     *         or has no part to change
     */
    public static String toLowerCase(final String url) {
        if (url == null || url.isEmpty() || isCaseSensitiveScheme(url)) {
            return url;
        }
        int pathEnd = url.length();
        for (int i = 0; i < url.length(); i++) {
            final char c = url.charAt(i);
            if (c == '?' || c == '#') {
                pathEnd = i;
                break;
            }
        }
        final String head = url.substring(0, pathEnd);
        final String tail = url.substring(pathEnd);

        final int authorityStart = head.indexOf("://");
        if (authorityStart < 0) {
            return head.toLowerCase(Locale.ROOT) + tail;
        }
        final int hostStart = authorityStart + 3;
        int authorityEnd = head.indexOf('/', hostStart);
        if (authorityEnd < 0) {
            authorityEnd = head.length();
        }
        final String authority = head.substring(hostStart, authorityEnd);
        final int userInfoEnd = authority.lastIndexOf('@') + 1;
        return head.substring(0, authorityStart).toLowerCase(Locale.ROOT) + "://" + authority.substring(0, userInfoEnd)
                + authority.substring(userInfoEnd).toLowerCase(Locale.ROOT) + head.substring(authorityEnd).toLowerCase(Locale.ROOT) + tail;
    }

    /**
     * Copies child URLs with a lower-cased URL. The elements are copied, not changed, because the URL is part of
     * the hash code of a {@link RequestData}.
     *
     * @param childUrlList the child URLs
     * @return the copies, without the duplicates that lower-casing made
     */
    public static Set<RequestData> toLowerCaseUrls(final Set<RequestData> childUrlList) {
        final Set<RequestData> lowerCaseList = new LinkedHashSet<>(childUrlList.size());
        for (final RequestData data : childUrlList) {
            final RequestData copy =
                    RequestDataBuilder.newRequestData().get().url(toLowerCase(data.getUrl())).weight(data.getWeight()).build();
            if (data.getMethod() != null) {
                copy.setMethod(data.getMethod());
            }
            data.getHeaders().forEach(copy::addHeader);
            lowerCaseList.add(copy);
        }
        return lowerCaseList;
    }

    private static boolean isCaseSensitiveScheme(final String url) {
        final String lower = url.length() > 5 ? url.substring(0, 5).toLowerCase(Locale.ROOT) : url.toLowerCase(Locale.ROOT);
        return lower.startsWith("s3:") || lower.startsWith("gcs:");
    }
}

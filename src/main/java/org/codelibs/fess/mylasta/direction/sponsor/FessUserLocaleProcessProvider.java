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
package org.codelibs.fess.mylasta.direction.sponsor;

import java.util.Locale;

import org.apache.commons.lang3.LocaleUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LocaleUtil;
import org.dbflute.optional.OptionalObject;
import org.dbflute.optional.OptionalThing;
import org.dbflute.util.DfTypeUtil;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.servlet.request.RequestManager;
import org.lastaflute.web.servlet.request.UserLocaleProcessProvider;

/**
 * The provider of user locale process.
 *
 * @author jflute
 */
public class FessUserLocaleProcessProvider implements UserLocaleProcessProvider {
    private static final Logger logger = LogManager.getLogger(FessUserLocaleProcessProvider.class);

    @Override
    public boolean isAcceptCookieLocale() {
        return false;
    }

    @Override
    public OptionalThing<Locale> findBusinessLocale(final ActionRuntime runtimeMeta, final RequestManager requestManager) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String name = fessConfig.getQueryBrowserLangParameterName();
        if (StringUtil.isNotBlank(name)) {
            try {
                return requestManager.getParameter(name)
                        .filter(StringUtil::isNotBlank)
                        .map(LocaleUtils::toLocale)
                        .map(LocaleUtil::toBundleLocale);
            } catch (final Exception e) {
                logger.debug("Failed to parse locale: name={}", name, e);
            }
        }
        return OptionalObject.empty();
    }

    /**
     * Gives the locale of the request when it is a Chinese or Portuguese locale: it is read as simplified or
     * traditional Chinese or as Brazilian Portuguese ({@link LocaleUtil#toBundleLocale(Locale)}), as the message
     * bundles of these languages are named by language and country (a bare {@code zh} or {@code zh-SG} is
     * {@code zh_CN}, a {@code pt} or {@code pt-PT} is {@code pt_BR}). Any other locale is left to the browser.
     *
     * @param requestManager the manager of the request
     * @return the locale read as a bundle locale of Chinese or Portuguese, or empty for the browser default
     */
    @Override
    public OptionalThing<Locale> getRequestedLocale(final RequestManager requestManager) {
        final Locale locale = requestManager.getRequest().getLocale();
        final Locale regionLocale = LocaleUtil.toBundleLocale(locale);
        if (locale != null && !locale.equals(regionLocale)) {
            return OptionalObject.of(regionLocale);
        }
        return OptionalObject.empty(); // means browser default
    }

    // ===================================================================================
    //                                                                      Basic Override
    //                                                                      ==============
    @Override
    public String toString() {
        final String hash = Integer.toHexString(hashCode());
        return DfTypeUtil.toClassTitle(this) + ":{acceptCookieLocale=" + isAcceptCookieLocale() + "}@" + hash;
    }
}

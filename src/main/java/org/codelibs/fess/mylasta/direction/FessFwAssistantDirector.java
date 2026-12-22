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
package org.codelibs.fess.mylasta.direction;

import java.util.List;
import java.util.function.Consumer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.fess.app.web.base.FessAdminAction;
import org.codelibs.fess.exception.FessConfigurationException;
import org.codelibs.fess.mylasta.direction.sponsor.FessActionAdjustmentProvider;
import org.codelibs.fess.mylasta.direction.sponsor.FessApiFailureHook;
import org.codelibs.fess.mylasta.direction.sponsor.FessCookieResourceProvider;
import org.codelibs.fess.mylasta.direction.sponsor.FessCurtainBeforeHook;
import org.codelibs.fess.mylasta.direction.sponsor.FessCurtainFinallyHook;
import org.codelibs.fess.mylasta.direction.sponsor.FessJsonResourceProvider;
import org.codelibs.fess.mylasta.direction.sponsor.FessListedClassificationProvider;
import org.codelibs.fess.mylasta.direction.sponsor.FessMailDeliveryDepartmentCreator;
import org.codelibs.fess.mylasta.direction.sponsor.FessMultipartRequestHandler;
import org.codelibs.fess.mylasta.direction.sponsor.FessSecurityResourceProvider;
import org.codelibs.fess.mylasta.direction.sponsor.FessTimeResourceProvider;
import org.codelibs.fess.mylasta.direction.sponsor.FessUserLocaleProcessProvider;
import org.codelibs.fess.mylasta.direction.sponsor.FessUserTimeZoneProcessProvider;
import org.lastaflute.core.direction.CachedFwAssistantDirector;
import org.lastaflute.core.direction.FwAssistDirection;
import org.lastaflute.core.direction.FwCoreDirection;
import org.lastaflute.core.security.InvertibleCryptographer;
import org.lastaflute.core.security.OneWayCryptographer;
import org.lastaflute.db.dbflute.classification.ListedClassificationProvider;
import org.lastaflute.db.direction.FwDbDirection;
import org.lastaflute.web.direction.FwWebDirection;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.ruts.renderer.JspHtmlRenderingProvider;

import jakarta.annotation.Resource;

/**
 * The framework assistant director for Fess.
 *
 * @author jflute
 */
public class FessFwAssistantDirector extends CachedFwAssistantDirector {

    // ===================================================================================
    //                                                                          Definition
    //                                                                          ==========
    private static final Logger logger = LogManager.getLogger(FessFwAssistantDirector.class);

    /**
     * Forward path for the search-side show-errors rendering: the {@code ErrorPageServlet} mapping
     * in {@code web.xml}. Spelled as a literal on purpose -- this class is loaded by the crawler,
     * thumbnail, suggest and chunk child processes, whose classpath has no servlet API, so it must
     * not reference a servlet class even to read a constant.
     */
    static final String SEARCH_ERROR_FORWARD_PATH = "/error-page";

    /** Forward path for the admin-side show-errors rendering, relative to the JSP view root. */
    static final String ADMIN_ERROR_FORWARD_PATH = "/admin/error/admin_error.jsp";

    // ===================================================================================
    //                                                                           Attribute
    //                                                                           =========
    @Resource
    protected FessConfig fessConfig;

    // ===================================================================================
    //                                                                              Assist
    //                                                                              ======
    @Override
    protected void prepareAssistDirection(final FwAssistDirection direction) {
        direction.directConfig(nameList -> nameList.add("fess_config.properties"), "fess_env.properties");
    }

    // ===================================================================================
    //                                                                               Core
    //                                                                              ======
    @Override
    protected void prepareCoreDirection(final FwCoreDirection direction) {
        // this configuration is on fess_env.properties because this is true only when development
        direction.directDevelopmentHere(fessConfig.isDevelopmentHere());

        // titles of the application for logging are from configurations
        direction.directLoggingTitle(fessConfig.getDomainTitle(), fessConfig.getEnvironmentTitle());

        // this configuration is on sea_env.properties because it has no influence to production
        // even if you set true manually and forget to set false back
        direction.directFrameworkDebug(fessConfig.isFrameworkDebug()); // basically false

        // you can add your own process when your application is booting or closing
        direction.directCurtainBefore(createCurtainBeforeHook());
        direction.directCurtainFinally(createCurtainFinallyHook()); // when destroy

        direction.directSecurity(createSecurityResourceProvider());
        direction.directTime(createTimeResourceProvider());
        direction.directMail(createFessMailDeliveryDepartmentCreator().create());
        direction.directJson(createJsonResourceProvider());
    }

    protected FessJsonResourceProvider createJsonResourceProvider() {
        return new FessJsonResourceProvider();
    }

    protected FessCurtainBeforeHook createCurtainBeforeHook() {
        return new FessCurtainBeforeHook();
    }

    protected FessCurtainFinallyHook createCurtainFinallyHook() {
        return new FessCurtainFinallyHook();
    }

    protected FessSecurityResourceProvider createSecurityResourceProvider() {
        final InvertibleCryptographer inver;
        final String cipherKey = getCipherKey();
        final String cipherAlgorithm = fessConfig.getAppCipherAlgorithm();
        if ("blowfish".equalsIgnoreCase(cipherAlgorithm)) {
            logger.warn(
                    "Blowfish cipher is deprecated due to its 64-bit block size vulnerability. Please consider migrating to AES. algorithm={}",
                    cipherAlgorithm);
            inver = InvertibleCryptographer.createBlowfishCipher(cipherKey);
        } else if ("des".equalsIgnoreCase(cipherAlgorithm)) {
            logger.warn("DES cipher is deprecated due to its 56-bit key size vulnerability. Please consider migrating to AES. algorithm={}",
                    cipherAlgorithm);
            inver = InvertibleCryptographer.createDesCipher(cipherKey);
        } else if ("rsa".equalsIgnoreCase(cipherAlgorithm)) {
            inver = InvertibleCryptographer.createRsaCipher(cipherKey);
        } else {
            checkAesCipherKeyLength(cipherKey);
            inver = InvertibleCryptographer.createAesCipher(cipherKey);
        }

        final OneWayCryptographer oneWay;
        final String digestAlgorithm = fessConfig.getAppDigestAlgorithm();
        if ("sha512".equalsIgnoreCase(digestAlgorithm)) {
            oneWay = OneWayCryptographer.createSha512Cryptographer();
        } else if ("md5".equalsIgnoreCase(digestAlgorithm)) {
            logger.warn("MD5 digest is deprecated due to its collision vulnerabilities. Please consider migrating to SHA-256. algorithm={}",
                    digestAlgorithm);
            oneWay = new OneWayCryptographer("MD5", OneWayCryptographer.ENCODING_UTF8);
        } else {
            oneWay = OneWayCryptographer.createSha256Cryptographer();
        }

        return new FessSecurityResourceProvider(inver, oneWay);
    }

    /**
     * Gets {@code app.cipher.key}, which must not be empty.
     *
     * <p>An empty key would otherwise stop the start with only "Empty key" from the JDK in the log,
     * which does not name the setting.</p>
     *
     * @return The cipher key.
     * @throws FessConfigurationException If the key is empty.
     */
    protected String getCipherKey() {
        final String cipherKey = fessConfig.getAppCipherKey();
        if (cipherKey == null || cipherKey.isEmpty()) {
            throw new FessConfigurationException("app.cipher.key is empty, so Fess cannot start. "
                    + "Set it (in fess_config.properties, or as FESS_CONFIG_APP_CIPHER_KEY) to a key of 16, 24 or 32 characters, "
                    + "or run bin/fess-setup init before the first start to generate one.");
        }
        return cipherKey;
    }

    /**
     * Checks that {@code app.cipher.key} has a length AES takes: 16, 24 or 32 bytes.
     *
     * <p>A key of another length let Fess start. The first encryption or decryption then failed with
     * "Invalid AES key length", and the cryptographer of LastaFlute stayed half initialized, so every later
     * one failed with a {@link NullPointerException} or "Cipher not initialized".</p>
     *
     * <p>The bytes are counted the way {@code InvertibleCryptographer#createSKey} of LastaFlute makes the
     * key, with {@link String#getBytes()}.</p>
     *
     * @param cipherKey The cipher key, not empty.
     * @throws FessConfigurationException If the key is not 16, 24 or 32 bytes long.
     */
    protected void checkAesCipherKeyLength(final String cipherKey) {
        final int length = cipherKey.getBytes().length;
        if (length != 16 && length != 24 && length != 32) {
            throw new FessConfigurationException("app.cipher.key is " + length
                    + " bytes long, so Fess cannot start: AES takes a key of 16, 24 or 32 bytes. "
                    + "Set it (in fess_config.properties, or as FESS_CONFIG_APP_CIPHER_KEY) to a key of 16, 24 or 32 ASCII characters: "
                    + "the earlier key, if stored values were encrypted with one.");
        }
    }

    protected FessTimeResourceProvider createTimeResourceProvider() {
        return new FessTimeResourceProvider(fessConfig);
    }

    protected FessMailDeliveryDepartmentCreator createFessMailDeliveryDepartmentCreator() {
        return new FessMailDeliveryDepartmentCreator(fessConfig);
    }

    // ===================================================================================
    //                                                                                 DB
    //                                                                                ====
    @Override
    protected void prepareDbDirection(final FwDbDirection direction) {
        direction.directClassification(createListedClassificationProvider());
    }

    protected ListedClassificationProvider createListedClassificationProvider() {
        return new FessListedClassificationProvider();
    }

    // ===================================================================================
    //                                                                                Web
    //                                                                               =====
    @Override
    protected void prepareWebDirection(final FwWebDirection direction) {
        direction.directRequest(createUserLocaleProcessProvider(), createUserTimeZoneProcessProvider());
        direction.directCookie(createCookieResourceProvider());
        direction.directAdjustment(createActionAdjustmentProvider());
        direction.directMessage(createMessageNameList(), "fess_label");
        direction.directApiCall(createApiFailureHook());
        direction.directMultipart(FessMultipartRequestHandler::new);
        direction.directHtmlRendering(new JspHtmlRenderingProvider() {
            @Override
            protected String getShowErrorsForwardPath(final ActionRuntime runtime) {
                if (FessAdminAction.class.isAssignableFrom(runtime.getActionType())) {
                    return ADMIN_ERROR_FORWARD_PATH;
                }
                return SEARCH_ERROR_FORWARD_PATH;
            }
        });
    }

    protected Consumer<List<String>> createMessageNameList() {
        return nameList -> nameList.add("fess_message");
    }

    protected FessUserLocaleProcessProvider createUserLocaleProcessProvider() {
        return new FessUserLocaleProcessProvider();
    }

    protected FessUserTimeZoneProcessProvider createUserTimeZoneProcessProvider() {
        return new FessUserTimeZoneProcessProvider();
    }

    protected FessCookieResourceProvider createCookieResourceProvider() { // #change_it_first
        final InvertibleCryptographer cr = InvertibleCryptographer.createAesCipher("*unused@");
        return new FessCookieResourceProvider(fessConfig, cr);
    }

    protected FessActionAdjustmentProvider createActionAdjustmentProvider() {
        return new FessActionAdjustmentProvider(fessConfig);
    }

    protected FessApiFailureHook createApiFailureHook() {
        return new FessApiFailureHook();
    }
}

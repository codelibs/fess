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
package org.codelibs.fess.rank.fusion;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;

/**
 * Runs a test under a {@code rank.fusion.mode} other than the default, leaving every other setting
 * as configured.
 */
final class RankFusionModes {

    private RankFusionModes() {
    }

    static void use(final String mode) {
        use(mode, null);
    }

    /**
     * @param mode the value of {@code rank.fusion.mode}
     * @param removedEngineFusion the value left for {@code rank.fusion.engine.enabled}, or null for
     *        none; it is answered here because the real configuration remembers a value it has read
     */
    static void use(final String mode, final String removedEngineFusion) {
        final FessConfig original = ComponentUtil.getFessConfig();
        ComponentUtil.setFessConfig((FessConfig) Proxy.newProxyInstance(FessConfig.class.getClassLoader(),
                new Class<?>[] { FessConfig.class }, (proxy, method, args) -> {
                    if ("getRankFusionMode".equals(method.getName())) {
                        return mode;
                    }
                    // the settings derived from the mode have to see the mode set here
                    if (method.isDefault() && method.getName().contains("RankFusion")) {
                        return InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    if ("getOrDefault".equals(method.getName()) && "rank.fusion.engine.enabled".equals(args[0])) {
                        return removedEngineFusion != null ? removedEngineFusion : args[1];
                    }
                    try {
                        return method.invoke(original, args);
                    } catch (final InvocationTargetException e) {
                        throw e.getCause();
                    }
                }));
    }
}

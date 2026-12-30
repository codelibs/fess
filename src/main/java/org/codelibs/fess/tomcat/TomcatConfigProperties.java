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
package org.codelibs.fess.tomcat;

import java.util.Locale;
import java.util.Properties;
import java.util.function.UnaryOperator;

/**
 * The tomcat configuration, with what is given to a key of it from outside the file: the system property
 * {@code fess.<key>}, such as {@code -Dfess.tomcat.sessionTimeout=60}, or else the environment variable of that name
 * in upper case with every character other than a letter or a digit replaced by an underscore, such as
 * {@code FESS_TOMCAT_SESSIONTIMEOUT}. This works as for {@code fess.config.*}: an empty value counts as unset, except
 * that an empty option still overrides the file when there is no variable.
 *
 * <p>Tomcat is started before the web application, so this class depends on the JDK only.</p>
 */
public class TomcatConfigProperties extends Properties {

    private static final long serialVersionUID = 1L;

    private static final String KEY_PREFIX = "tomcat.";

    private static final String OPTION_PREFIX = "fess.";

    private final transient UnaryOperator<String> envReader;

    /**
     * Creates the configuration.
     *
     * @param file the keys of the configuration file, or {@code null} when there is none
     */
    public TomcatConfigProperties(final Properties file) {
        this(file, System::getenv);
    }

    TomcatConfigProperties(final Properties file, final UnaryOperator<String> envReader) {
        this.envReader = envReader;
        if (file != null) {
            putAll(file);
        }
    }

    @Override
    public String getProperty(final String key) {
        if (!key.startsWith(KEY_PREFIX)) {
            return super.getProperty(key);
        }
        final String name = OPTION_PREFIX + key;
        final String option = System.getProperty(name);
        if (option != null && !option.isEmpty()) {
            return option;
        }
        final String env = envReader.apply(name.replaceAll("[^A-Za-z0-9]", "_").toUpperCase(Locale.ROOT));
        if (env != null && !env.isEmpty()) {
            return env;
        }
        return option != null ? option : super.getProperty(key);
    }
}

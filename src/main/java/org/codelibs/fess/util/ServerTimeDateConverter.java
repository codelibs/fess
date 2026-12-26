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

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import org.codelibs.core.beans.converter.DateConverter;
import org.codelibs.core.exception.ParseRuntimeException;
import org.codelibs.core.lang.StringUtil;

/**
 * A {@link Date} converter which reads and writes the date and time of the server, that is, in the time zone of the JVM.
 * The converters of corelib use the default time zone of the library instead.
 */
public class ServerTimeDateConverter extends DateConverter {

    /**
     * Creates a converter.
     *
     * @param pattern the pattern of the date and time, as for {@link SimpleDateFormat}
     */
    public ServerTimeDateConverter(final String pattern) {
        super(pattern);
    }

    @Override
    public Object getAsObject(final String value) {
        if (StringUtil.isEmpty(value)) {
            return null;
        }
        try {
            return new SimpleDateFormat(pattern, Locale.ROOT).parse(value);
        } catch (final ParseException e) {
            throw new ParseRuntimeException(value);
        }
    }

    @Override
    public String getAsString(final Object value) {
        if (value == null) {
            return null;
        }
        return new SimpleDateFormat(pattern, Locale.ROOT).format((Date) value);
    }
}

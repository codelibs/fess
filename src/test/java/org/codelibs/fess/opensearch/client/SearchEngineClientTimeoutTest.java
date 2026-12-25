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
package org.codelibs.fess.opensearch.client;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.SocketTimeoutException;

import org.codelibs.fesen.opensearch.ExceptionsHelper;
import org.codelibs.fesen.opensearch.common.unit.TimeValue;
import org.codelibs.fesen.opensearch.transport.client.Client;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;

public class SearchEngineClientTimeoutTest extends UnitFessTestCase {

    @Test
    public void test_defaultTimeouts() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        assertEquals(10000, fessConfig.getFesenHttpConnectionTimeout());
        assertEquals(300000, fessConfig.getFesenHttpSocketTimeout());
    }

    @Test
    public void test_socketTimeout() throws Exception {
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public int availableProcessors() {
                return 1;
            }

            @Override
            public long getFesenHeartbeatInterval() {
                return 10000L;
            }

            @Override
            public String getFesenUsername() {
                return "";
            }

            @Override
            public String getFesenPassword() {
                return "";
            }

            @Override
            public String getFesenHttpSslCertificateAuthorities() {
                return "";
            }

            @Override
            public Integer getSearchEngineHttpConnectionTimeoutAsInteger() {
                return null;
            }

            @Override
            public Integer getSearchEngineHttpSocketTimeoutAsInteger() {
                return 200;
            }
        };
        // accepts connections, but never answers
        try (ServerSocket server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
                Client client = new SearchEngineClient().createHttpClient(fessConfig, "http://127.0.0.1:" + server.getLocalPort())) {
            final Exception e =
                    assertThrows(Exception.class, () -> client.prepareSearch("fess").execute().actionGet(TimeValue.timeValueSeconds(30)));
            assertNotNull(ExceptionsHelper.unwrap(e, SocketTimeoutException.class));
        }
    }
}

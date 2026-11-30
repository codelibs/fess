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

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.codelibs.fesen.opensearch.action.ActionRequest;
import org.codelibs.fesen.opensearch.action.DocWriteResponse.Result;
import org.codelibs.fesen.opensearch.action.support.PlainActionFuture;
import org.codelibs.fesen.opensearch.action.update.UpdateAction;
import org.codelibs.fesen.opensearch.action.update.UpdateRequest;
import org.codelibs.fesen.opensearch.action.update.UpdateRequestBuilder;
import org.codelibs.fesen.opensearch.action.update.UpdateResponse;
import org.codelibs.fesen.opensearch.core.index.shard.ShardId;
import org.codelibs.fesen.opensearch.script.Script;
import org.codelibs.fesen.opensearch.transport.client.Client;
import org.codelibs.fess.helper.LanguageHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * {@link SearchEngineClient#update(String, String, String, Object)} must not send a partial document: an update
 * rebuilds the document from {@code _source}, which does not hold the language fields such as {@code content_ja}.
 */
public class SearchEngineClientUpdateTest extends UnitFessTestCase {

    private final List<ActionRequest> requests = new ArrayList<>();

    private SearchEngineClient searchEngineClient;

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.setFessConfig(new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getIndexFieldLang() {
                return "lang";
            }

            @Override
            public String getIndexIndexTimeout() {
                return "1m";
            }
        });
        ComponentUtil.register(new LanguageHelper() {
            {
                langFields = new String[] { "content", "title" };
                supportedLanguages = new String[] { "ja", "en" };
            }
        }, "languageHelper");
        final Client client =
                (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] { Client.class }, (proxy, method, args) -> {
                    switch (method.getName()) {
                    case "prepareUpdate":
                        return new UpdateRequestBuilder((Client) proxy, UpdateAction.INSTANCE, null, null);
                    case "execute":
                        if (args != null && args.length == 2) {
                            requests.add((ActionRequest) args[1]);
                            final PlainActionFuture<Object> future = PlainActionFuture.newFuture();
                            future.onResponse(new UpdateResponse(new ShardId("fess.update", "_na_", 0), "id1", 1L, 1L, 2L, Result.UPDATED));
                            return future;
                        }
                        break;
                    case "toString":
                        return "client";
                    default:
                        break;
                    }
                    throw new UnsupportedOperationException(method.toString());
                });
        searchEngineClient = new SearchEngineClient();
        searchEngineClient.client = client;
    }

    @Test
    public void test_update_setsTheFieldWithAScriptThatCopiesTheLanguageFields() {
        final Date expires = new Date(1798761600000L);

        assertTrue(searchEngineClient.update("fess.update", "id1", "expires", expires));

        assertEquals(1, requests.size());
        final UpdateRequest request = (UpdateRequest) requests.get(0);
        assertEquals("fess.update", request.index());
        assertEquals("id1", request.id());
        assertNull(request.doc());
        assertEquals(ComponentUtil.getLanguageHelper().appendReindexScript("ctx._source[params.f]=params.v"),
                request.script().getIdOrCode());
        assertTrue(request.script().getIdOrCode().contains("ctx._source['content_'+docLang]=ctx._source['content']"));
        assertEquals("expires", paramsOf(request.script()).get("f"));
        assertEquals(expires, paramsOf(request.script()).get("v"));
    }

    @Test
    public void test_update_acceptsAnEmptyValue() {
        // a thumbnail that could not be generated is cleared with an empty string
        assertTrue(searchEngineClient.update("fess.update", "id1", "thumbnail", ""));

        final UpdateRequest request = (UpdateRequest) requests.get(0);
        assertEquals("", paramsOf(request.script()).get("v"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> paramsOf(final Script script) {
        try {
            final java.lang.reflect.Field field = Script.class.getDeclaredField("params");
            field.setAccessible(true);
            return (Map<String, Object>) field.get(script);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}

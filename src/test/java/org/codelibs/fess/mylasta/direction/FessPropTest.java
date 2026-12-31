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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import org.codelibs.core.io.FileUtil;
import org.codelibs.core.misc.DynamicProperties;
import org.codelibs.core.misc.Tuple3;
import org.codelibs.fess.Constants;
import org.codelibs.fess.entity.CollapseType;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.PrunedTag;
import org.codelibs.nekohtml.parsers.DOMParser;
import org.dbflute.optional.OptionalThing;
import org.codelibs.fesen.opensearch.search.sort.FieldSortBuilder;
import org.codelibs.fesen.opensearch.search.sort.SortBuilder;
import org.codelibs.fesen.opensearch.search.sort.SortOrder;
import org.junit.jupiter.api.Test;
import org.lastaflute.di.core.factory.SingletonLaContainerFactory;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

public class FessPropTest extends UnitFessTestCase {

    @Override
    protected boolean isUseOneTimeContainer() {
        return true;
    }

    @Test
    public void test_maxUsernameLength() throws IOException {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public Integer getLdapMaxUsernameLengthAsInteger() {
                return Integer.valueOf(-1);
            }
        };
        File file = File.createTempFile("test", ".properties");
        file.deleteOnExit();
        FileUtil.writeBytes(file.getAbsolutePath(), "ldap.security.principal=%s@fess.codelibs.local".getBytes("UTF-8"));
        DynamicProperties systemProps = new DynamicProperties(file);

        // Get existing component and update it instead of registering new one
        DynamicProperties existingProps = SingletonLaContainerFactory.getContainer().getComponent("systemProperties");
        existingProps.setProperty("ldap.security.principal", "%s@fess.codelibs.local");

        assertEquals("@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal(null));
        assertEquals("@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal(""));
        assertEquals("123456789@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal("123456789"));
        assertEquals("1234567890@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal("1234567890"));
        assertEquals("12345678901@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal("12345678901"));
    }

    @Test
    public void test_securityPrincipalEscaping() throws IOException {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public Integer getLdapMaxUsernameLengthAsInteger() {
                return Integer.valueOf(-1);
            }
        };
        DynamicProperties existingProps = SingletonLaContainerFactory.getContainer().getComponent("systemProperties");

        // A DN template: RDN special characters are escaped
        existingProps.setProperty("ldap.security.principal", "uid=%s,ou=People,dc=example,dc=com");
        assertEquals("uid=alice,ou=People,dc=example,dc=com", fessConfig.getLdapSecurityPrincipal("alice"));
        assertEquals("uid=a\\,b,ou=People,dc=example,dc=com", fessConfig.getLdapSecurityPrincipal("a,b"));
        assertEquals("uid=a\\,ou=x,ou=People,dc=example,dc=com", fessConfig.getLdapSecurityPrincipal("a,ou=x"));

        // A user principal name or a down-level name is not a DN: only the filter characters are escaped
        existingProps.setProperty("ldap.security.principal", "%s@example.com");
        assertEquals("a,b@example.com", fessConfig.getLdapSecurityPrincipal("a,b"));
        existingProps.setProperty("ldap.security.principal", "EXAMPLE\\%s");
        assertEquals("EXAMPLE\\a,b", fessConfig.getLdapSecurityPrincipal("a,b"));
    }

    @Test
    public void test_maxUsernameLength10() throws IOException {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public Integer getLdapMaxUsernameLengthAsInteger() {
                return Integer.valueOf(10);
            }
        };

        File file = File.createTempFile("test", ".properties");
        file.deleteOnExit();
        FileUtil.writeBytes(file.getAbsolutePath(), "ldap.security.principal=%s@fess.codelibs.local".getBytes("UTF-8"));
        DynamicProperties systemProps = new DynamicProperties(file);

        // Get existing component and update it instead of registering new one
        DynamicProperties existingProps = SingletonLaContainerFactory.getContainer().getComponent("systemProperties");
        existingProps.setProperty("ldap.security.principal", "%s@fess.codelibs.local");

        assertEquals("@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal(null));
        assertEquals("@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal(""));
        assertEquals("123456789@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal("123456789"));
        assertEquals("1234567890@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal("1234567890"));
        assertEquals("1234567890@fess.codelibs.local", fessConfig.getLdapSecurityPrincipal("12345678901"));
    }

    /**
     * Builds a config whose only answers are the two keys the admin-user comparison reads.
     *
     * @param adminUsers the value of authentication.admin.users
     * @param ignoreCase the value of authentication.admin.users.ignore.case
     * @return the config
     */
    private FessConfig createAdminUsersConfig(final String adminUsers, final String ignoreCase) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAuthenticationAdminUsers() {
                return adminUsers;
            }

            @Override
            public String getAuthenticationAdminUsersIgnoreCase() {
                return ignoreCase;
            }

            @Override
            public boolean isLdapAdminEnabled() {
                return true;
            }
        };
    }

    /**
     * Sets ldap.provider.url on the running container, which is what auto reads.
     *
     * @param url the URL, or null to leave the setting empty
     */
    private void setLdapProviderUrl(final String url) {
        final DynamicProperties systemProps = SingletonLaContainerFactory.getContainer().getComponent("systemProperties");
        if (url == null) {
            systemProps.remove(Constants.LDAP_PROVIDER_URL);
        } else {
            systemProps.setProperty(Constants.LDAP_PROVIDER_URL, url);
        }
    }

    /**
     * Without a directory the comparison cannot change any outcome: both branches of
     * FessLoginAssist#resolveCredential end at doAuthenticateLocal, and SpnegoAuthenticator resolves
     * nothing either way. So auto leaves such an installation comparing exactly, as it always did.
     */
    @Test
    public void test_isAdminUser_autoComparesExactlyWithoutLdap() {
        FessProp.propMap.clear();
        setLdapProviderUrl(null);
        final FessConfig fessConfig = createAdminUsersConfig("admin,operator", "auto");

        assertTrue(fessConfig.isAdminUser("admin"));
        assertTrue(fessConfig.isAdminUser("operator"));
        assertFalse(fessConfig.isAdminUser("ADMIN"));
        assertFalse(fessConfig.isAdminUser("Admin"));
        assertFalse(fessConfig.isAdminUser("OPERATOR"));
        assertFalse(fessConfig.isAdminUser("admin2"));
        assertFalse(fessConfig.isAdminUser(""));
        assertFalse(fessConfig.isAdminUser(null));
    }

    /**
     * A directory does not distinguish case in an account name -- Active Directory issues a ticket for
     * any casing of one -- so once ldap.provider.url names one, auto compares the reserved names the
     * way that directory does.
     */
    @Test
    public void test_isAdminUser_autoIgnoresCaseWithLdap() {
        FessProp.propMap.clear();
        setLdapProviderUrl("ldap://localhost:389/");
        final FessConfig fessConfig = createAdminUsersConfig("admin,operator", "auto");

        assertTrue(fessConfig.isAdminUser("admin"));
        assertTrue(fessConfig.isAdminUser("ADMIN"));
        assertTrue(fessConfig.isAdminUser("Admin"));
        assertTrue(fessConfig.isAdminUser("aDmIn"));
        assertTrue(fessConfig.isAdminUser("OPERATOR"));

        // Only the names it lists, whatever their case: a longer or shorter name is a different one.
        assertFalse(fessConfig.isAdminUser("admin2"));
        assertFalse(fessConfig.isAdminUser("adm"));
        assertFalse(fessConfig.isAdminUser("alice"));
        assertFalse(fessConfig.isAdminUser(""));
        assertFalse(fessConfig.isAdminUser(null));
    }

    /**
     * true asks for the directory comparison whether or not this Fess resolves names through one.
     */
    @Test
    public void test_isAdminUser_trueIgnoresCaseWithoutLdap() {
        FessProp.propMap.clear();
        setLdapProviderUrl(null);
        final FessConfig fessConfig = createAdminUsersConfig("admin,operator", "true");

        assertTrue(fessConfig.isAdminUser("ADMIN"));
        assertTrue(fessConfig.isAdminUser("OPERATOR"));
        assertFalse(fessConfig.isAdminUser("admin2"));
    }

    /**
     * false is the way out for an installation that has an account whose name differs from a reserved
     * one only in case and that must keep logging in.
     */
    @Test
    public void test_isAdminUser_falseComparesExactlyWithLdap() {
        FessProp.propMap.clear();
        setLdapProviderUrl("ldap://localhost:389/");
        final FessConfig fessConfig = createAdminUsersConfig("admin,operator", "false");

        assertTrue(fessConfig.isAdminUser("admin"));
        assertFalse(fessConfig.isAdminUser("ADMIN"));
        assertFalse(fessConfig.isAdminUser("Admin"));
    }

    /**
     * A comma-separated list is ordinarily written with a space after the comma. Untrimmed, every
     * entry but the first is compared as " name" and reserves nothing -- and for SSO that is the
     * fail-open direction: the account logs in and is handed the permission named after it.
     */
    @Test
    public void test_isAdminUser_trimsEachEntry() {
        FessProp.propMap.clear();
        setLdapProviderUrl("ldap://localhost:389/");
        final FessConfig fessConfig = createAdminUsersConfig("admin, operator , backup", "auto");

        assertTrue(fessConfig.isAdminUser("admin"));
        assertTrue(fessConfig.isAdminUser("operator"));
        assertTrue(fessConfig.isAdminUser("backup"));
        // The space is not part of any name, so it must not become part of one either.
        assertFalse(fessConfig.isAdminUser(" operator"));
        assertFalse(fessConfig.isAdminUser("operator "));
    }

    /**
     * The exact comparison reads the same list, so it has to trim the same way.
     */
    @Test
    public void test_isAdminUser_trimsEachEntryWithExactComparison() {
        FessProp.propMap.clear();
        setLdapProviderUrl(null);
        final FessConfig fessConfig = createAdminUsersConfig("admin, operator", "false");

        assertTrue(fessConfig.isAdminUser("operator"));
        assertFalse(fessConfig.isAdminUser("OPERATOR"));
        assertFalse(fessConfig.isAdminUser(" operator"));
    }

    /**
     * A trailing comma leaves an empty entry, which must reserve nothing rather than the empty name.
     */
    @Test
    public void test_isAdminUser_dropsBlankEntries() {
        FessProp.propMap.clear();
        setLdapProviderUrl("ldap://localhost:389/");
        final FessConfig fessConfig = createAdminUsersConfig("admin,,  ,", "auto");

        assertTrue(fessConfig.isAdminUser("admin"));
        assertFalse(fessConfig.isAdminUser(""));
        assertFalse(fessConfig.isAdminUser(" "));
        assertFalse(fessConfig.isAdminUser(null));
    }

    /**
     * The other half of authentication.admin.*: a role list written with a space after the comma
     * lost every entry but the first, and with it the administrator's access to every admin screen.
     */
    @Test
    public void test_getAuthenticationAdminRolesAsArray_trimsEachEntry() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAuthenticationAdminRoles() {
                return "admin, operator ,, ";
            }
        };

        final String[] roles = fessConfig.getAuthenticationAdminRolesAsArray();

        assertEquals(2, roles.length);
        assertEquals("admin", roles[0]);
        assertEquals("operator", roles[1]);
    }

    @Test
    public void test_getQueryCollapseInnerHitsSortBuilders_readsTheOrderAfterTheField() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getQueryCollapseInnerHitsSorts() {
                return "created:desc,score:asc,title,url:DESC";
            }
        };

        final SortBuilder<?>[] builders = fessConfig.getQueryCollapseInnerHitsSortBuilders().get();

        assertEquals(4, builders.length);
        assertEquals("created", ((FieldSortBuilder) builders[0]).getFieldName());
        assertEquals(SortOrder.DESC, builders[0].order());
        assertEquals(SortOrder.ASC, builders[1].order());
        assertEquals(SortOrder.ASC, builders[2].order());
        assertEquals(SortOrder.DESC, builders[3].order());
        FessProp.propMap.clear();
    }

    @Test
    public void test_getSearchResultLinkSchemesAsList_normalizesAndCaches() {
        FessProp.propMap.clear();
        try {
            final int[] reads = { 0 };
            final FessConfig fessConfig = new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public String getSearchResultLinkSchemes() {
                    reads[0]++;
                    return " HTTP, hammerspoon: ,,http ";
                }
            };

            assertEquals(java.util.List.of("http", "hammerspoon"), fessConfig.getSearchResultLinkSchemesAsList());
            assertEquals(java.util.List.of("http", "hammerspoon"), fessConfig.getSearchResultLinkSchemesAsList());
            assertEquals(1, reads[0]);
        } finally {
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_isSearchResultLinkAllowed() {
        FessProp.propMap.clear();
        try {
            final FessConfig defaults = new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public String getSearchResultLinkSchemes() {
                    return "http,https,file";
                }
            };
            assertTrue(defaults.isSearchResultLinkAllowed("https://example.com/a"));
            assertTrue(defaults.isSearchResultLinkAllowed("FILE:/mnt/a.txt"));
            assertTrue(defaults.isSearchResultLinkAllowed("relative/path.html"));
            assertTrue(defaults.isSearchResultLinkAllowed("a b:c"));
            assertFalse(defaults.isSearchResultLinkAllowed("hammerspoon://fessopen?path=x"));
            assertFalse(defaults.isSearchResultLinkAllowed("ms-msdt:/id PCWDiagnostic"));
            // The scheme is read the way a browser reads it.
            assertFalse(defaults.isSearchResultLinkAllowed("htt\tp-x://example.com/"));
            assertFalse(defaults.isSearchResultLinkAllowed("  hammerspoon://x"));

            FessProp.propMap.clear();
            final FessConfig custom = new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public String getSearchResultLinkSchemes() {
                    return "http,hammerspoon";
                }
            };
            assertTrue(custom.isSearchResultLinkAllowed("hammerspoon://fessopen?path=x"));
            assertFalse(custom.isSearchResultLinkAllowed("file:/mnt/a.txt"));
            // A scheme the setting does not list is refused, however the browser would read it.
            assertFalse(custom.isSearchResultLinkAllowed("javascript:alert(1)"));
            assertFalse(custom.isSearchResultLinkAllowed("JavaScript:alert(1)"));
            assertFalse(custom.isSearchResultLinkAllowed("java\tscript:alert(1)"));
            assertFalse(custom.isSearchResultLinkAllowed("\u0001data:text/html,x"));
            assertFalse(custom.isSearchResultLinkAllowed(" vbscript:msgbox(1)"));
        } finally {
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_getSearchResultLinkSchemesAsList_blankAllowsNone() {
        FessProp.propMap.clear();
        try {
            final FessConfig fessConfig = new FessConfig.SimpleImpl() {
                private static final long serialVersionUID = 1L;

                @Override
                public String getSearchResultLinkSchemes() {
                    return "";
                }
            };

            assertTrue(fessConfig.getSearchResultLinkSchemesAsList().isEmpty());
        } finally {
            FessProp.propMap.clear();
        }
    }

    /**
     * isLdapAdminEnabled refuses to make a reserved name editable in the directory, and reads the same
     * comparison -- so the switch moves that decision too.
     */
    @Test
    public void test_isLdapAdminEnabled_readsTheSameComparison() {
        FessProp.propMap.clear();
        setLdapProviderUrl("ldap://localhost:389/");
        assertFalse(createAdminUsersConfig("admin", "auto").isLdapAdminEnabled("ADMIN"));
        assertTrue(createAdminUsersConfig("admin", "false").isLdapAdminEnabled("ADMIN"));
        assertTrue(createAdminUsersConfig("admin", "auto").isLdapAdminEnabled("alice"));
        assertFalse(createAdminUsersConfig("admin", "auto").isLdapAdminEnabled("admin"));
    }

    @Test
    public void test_validateIndexRequiredFields() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getIndexAdminRequiredFields() {
                return "aaa,bbb";
            }
        };

        HashMap<String, Object> source = new HashMap<>();
        assertFalse(fessConfig.validateIndexRequiredFields(source));
        source.put("aaa", null);
        assertFalse(fessConfig.validateIndexRequiredFields(source));
        source.put("aaa", null);
        source.put("bbb", null);
        assertFalse(fessConfig.validateIndexRequiredFields(source));
        source.put("aaa", "");
        source.put("bbb", "");
        assertFalse(fessConfig.validateIndexRequiredFields(source));
        source.put("aaa", "");
        source.put("bbb", "a");
        assertFalse(fessConfig.validateIndexRequiredFields(source));
        source.put("aaa", " ");
        source.put("bbb", "a");
        assertFalse(fessConfig.validateIndexRequiredFields(source));
        source.put("aaa", "a");
        source.put("bbb", "a");
        assertTrue(fessConfig.validateIndexRequiredFields(source));
    }

    @Test
    public void test_getCrawlerDocumentSpaceCharsAsArray() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerDocumentSpaceChars() {
                return "u0020u3000";
            }
        };

        int[] chars = fessConfig.getCrawlerDocumentSpaceCharsAsArray();
        assertEquals(2, chars.length);
        assertEquals(32, chars[0]);
        assertEquals(12288, chars[1]);
    }

    @Test
    public void test_getCrawlerDocumentFullstopCharsAsArray() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerDocumentFullstopChars() {
                return "u0020u3000";
            }
        };

        int[] chars = fessConfig.getCrawlerDocumentFullstopCharsAsArray();
        assertEquals(2, chars.length);
        assertEquals(32, chars[0]);
        assertEquals(12288, chars[1]);
    }

    @Test
    public void test_endsWithFullstop() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerDocumentFullstopChars() {
                return "u002eu06d4u2e3cu3002";
            }
        };

        assertTrue(fessConfig.endsWithFullstop("abc."));
        assertTrue(fessConfig.endsWithFullstop("abc\u3002"));
        assertTrue(fessConfig.endsWithFullstop("abc\u06d4"));
        assertTrue(fessConfig.endsWithFullstop("."));
        assertFalse(fessConfig.endsWithFullstop("abc"));
        assertFalse(fessConfig.endsWithFullstop("abc.def"));
        assertFalse(fessConfig.endsWithFullstop("abc!"));
        assertFalse(fessConfig.endsWithFullstop("abc?"));
        assertFalse(fessConfig.endsWithFullstop("abc46"));
        assertFalse(fessConfig.endsWithFullstop("abc\uD83D\uDE00"));
        assertFalse(fessConfig.endsWithFullstop(""));
        assertFalse(fessConfig.endsWithFullstop(" "));
        assertFalse(fessConfig.endsWithFullstop(null));
    }

    @Test
    public void test_endsWithFullstop_supplementaryChar() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerDocumentFullstopChars() {
                return "u1f600";
            }
        };

        assertTrue(fessConfig.endsWithFullstop("abc\uD83D\uDE00"));
        assertFalse(fessConfig.endsWithFullstop("abc."));
    }

    // A 401 after the web authentication credential was sent means the credential was refused (or
    // withdrawn on a recrawl); like 403 it has to leave a failure URL, or the crawl ends with no trace.
    @Test
    public void test_isCrawlerFailureUrlStatusCodes_shippedDefault() throws IOException {
        FessProp.propMap.clear();
        final Properties props = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("fess_config.properties");
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        final String codes = props.getProperty("crawler.failure.url.status.codes");
        assertNotNull(codes);
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerFailureUrlStatusCodes() {
                return codes.trim();
            }
        };

        for (final int code : new int[] { 401, 403, 404, 410 }) {
            assertTrue("HTTP " + code + " must be a failure URL", fessConfig.isCrawlerFailureUrlStatusCodes(code));
        }
        // every 5xx response leaves a failure URL, or the crawl ends with no trace of a server error
        for (final int code : new int[] { 500, 502, 503, 504, 520, 599 }) {
            assertTrue("HTTP " + code + " must be a failure URL", fessConfig.isCrawlerFailureUrlStatusCodes(code));
        }
        for (final int code : new int[] { 200, 301, 304, 400, 429 }) {
            assertFalse("HTTP " + code + " must not be a failure URL", fessConfig.isCrawlerFailureUrlStatusCodes(code));
        }
    }

    @Test
    public void test_isCrawlerFailureUrlStatusCodes_range() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerFailureUrlStatusCodes() {
                return " 404 , 5XX,,429 ";
            }
        };

        for (final int code : new int[] { 404, 429, 500, 503, 599 }) {
            assertTrue("HTTP " + code + " must be a failure URL", fessConfig.isCrawlerFailureUrlStatusCodes(code));
        }
        for (final int code : new int[] { 200, 403, 499, 600 }) {
            assertFalse("HTTP " + code + " must not be a failure URL", fessConfig.isCrawlerFailureUrlStatusCodes(code));
        }
    }

    @Test
    public void test_getCrawlerDocumentHtmlPrunedTagsAsArray() throws Exception {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerDocumentHtmlPrunedTags() {
                return "script,div#main,p.image,a[rel=nofollow],div[x-y=a-.:_0]";
            }
        };

        PrunedTag[] tags = fessConfig.getCrawlerDocumentHtmlPrunedTagsAsArray();
        assertTrue(matchesTag(tags[0], "<script></script>"));
        assertTrue(matchesTag(tags[0], "<script id=\\\"main\\\"></script>"));
        assertFalse(matchesTag(tags[0], "<a></a>"));

        assertTrue(matchesTag(tags[1], "<div id=\"main\"></div>"));
        assertFalse(matchesTag(tags[1], "<div></div>"));

        assertTrue(matchesTag(tags[2], "<p class=\"image\"></p>"));
        assertFalse(matchesTag(tags[2], "<p></p>"));

        assertTrue(matchesTag(tags[3], "<a rel=\"nofollow\"></a>"));
        assertFalse(matchesTag(tags[3], "<a></a>"));

        assertTrue(matchesTag(tags[4], "<div x-y=\"a-.:_0\"></div>"));
        assertFalse(matchesTag(tags[4], "<div x-y=\"a 0\"></div>"));
    }

    @Test
    public void test_getAvailableSmbSidType() throws Exception {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSmbAvailableSidTypes() {
                return "1,2,5:2";
            }
        };

        assertNull(fessConfig.getAvailableSmbSidType(0));
        assertEquals(1, fessConfig.getAvailableSmbSidType(1));
        assertEquals(2, fessConfig.getAvailableSmbSidType(2));
        assertNull(fessConfig.getAvailableSmbSidType(3));
        assertNull(fessConfig.getAvailableSmbSidType(4));
        assertEquals(2, fessConfig.getAvailableSmbSidType(5));
    }

    private boolean matchesTag(final PrunedTag tag, final String text) throws Exception {
        final DOMParser parser = new DOMParser();
        final String html = "<html><body>" + text + "</body></html>";
        final ByteArrayInputStream is = new ByteArrayInputStream(html.getBytes("UTF-8"));
        parser.parse(new InputSource(is));
        Node node = parser.getDocument().getFirstChild().getLastChild().getFirstChild();
        return tag.matches(node);
    }

    @Test
    public void test_normalizeQueryLanguages() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getQueryLanguageMapping() {
                return "ja=ja\nzh_cn=zh-cn\nzh_TW=zh-tw\nzh=zh-cn";
            }
        };

        assertArrays(new String[] {}, fessConfig.normalizeQueryLanguages(new String[] {}));
        assertArrays(new String[] {}, fessConfig.normalizeQueryLanguages(new String[] { "unknown" }));
        assertArrays(new String[] { "ja" }, fessConfig.normalizeQueryLanguages(new String[] { "ja" }));
        assertArrays(new String[] { "ja" }, fessConfig.normalizeQueryLanguages(new String[] { "ja", "ja" }));
        assertArrays(new String[] { "ja" }, fessConfig.normalizeQueryLanguages(new String[] { "ja-jp" }));
        assertArrays(new String[] { "ja" }, fessConfig.normalizeQueryLanguages(new String[] { "ja_JP" }));
        assertArrays(new String[] { "ja", "zh-cn" }, fessConfig.normalizeQueryLanguages(new String[] { "ja", "zh" }));
        assertArrays(new String[] { "ja", "zh-cn" }, fessConfig.normalizeQueryLanguages(new String[] { "ja", "zh_CN" }));
        assertArrays(new String[] { "ja", "zh-cn" }, fessConfig.normalizeQueryLanguages(new String[] { "ja", "zh-cn" }));
        assertArrays(new String[] { "zh-cn" }, fessConfig.normalizeQueryLanguages(new String[] { "zh", "zh-cn" }));
        assertArrays(new String[] { "zh-tw" }, fessConfig.normalizeQueryLanguages(new String[] { "zh_TW" }));
    }

    @Test
    public void test_getQueryLanguages_browserLocaleIsUsedByDefault() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        assertTrue(fessConfig.isBrowserLocaleForSearchUsed());
        assertArrays(new String[] { "ja" }, fessConfig.getQueryLanguages(Collections.enumeration(List.of(Locale.JAPAN)), null));
    }

    @Test
    public void test_getQueryLanguages_browserLocaleTurnedOff() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final DynamicProperties systemProps = SingletonLaContainerFactory.getContainer().getComponent("systemProperties");
        try {
            fessConfig.setUseBrowserLocaleForSearch(false);

            assertArrays(new String[0], fessConfig.getQueryLanguages(Collections.enumeration(List.of(Locale.JAPAN)), null));
            assertArrays(new String[0], fessConfig.getQueryLanguages(Collections.enumeration(List.of(Locale.JAPAN)), new String[0]));
            // the languages of the request are not the browser locale
            assertArrays(new String[] { "de" },
                    fessConfig.getQueryLanguages(Collections.enumeration(List.of(Locale.JAPAN)), new String[] { "de" }));
        } finally {
            systemProps.remove(Constants.USE_BROWSER_LOCALE_FOR_SEARCH_PROPERTY);
        }
    }

    // Saving the General settings of 15.10 or earlier stored "false" under this key, while the browser
    // locale was used all the same, so the stored value must not turn it off after an upgrade.
    @Test
    public void test_getQueryLanguages_valueStoredByOlderVersionIsNotRead() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final DynamicProperties systemProps = SingletonLaContainerFactory.getContainer().getComponent("systemProperties");
        try {
            systemProps.setProperty("search.use.browser.locale", Constants.FALSE);

            assertTrue(fessConfig.isBrowserLocaleForSearchUsed());
            assertArrays(new String[] { "ja" }, fessConfig.getQueryLanguages(Collections.enumeration(List.of(Locale.JAPAN)), null));
        } finally {
            systemProps.remove("search.use.browser.locale");
        }
    }

    @Test
    public void test_getQueryLanguages_defaultLanguagesComeFirst() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getQueryDefaultLanguages() {
                return "fr";
            }

            @Override
            public String getQueryLanguageMapping() {
                return "de=de\nfr=fr\nja=ja";
            }
        };

        assertArrays(new String[] { "fr" },
                fessConfig.getQueryLanguages(Collections.enumeration(List.of(Locale.JAPAN)), new String[] { "de" }));
        FessProp.propMap.clear();
    }

    // with search.browser.locale.enabled on (the default), the browser locale reaches the mapping as it is
    @Test
    public void test_getQueryLanguages_chineseRegions() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final Map<String, String> expected = Map.of("CN", "zh-cn", "SG", "zh-cn", "TW", "zh-tw", "HK", "zh-tw", "MO", "zh-tw", "MY", "zh");
        expected.forEach((country, lang) -> assertArrays(new String[] { lang },
                fessConfig.getQueryLanguages(Collections.enumeration(List.of(Locale.of("zh", country))), null)));
    }

    @Test
    public void test_getQueryLanguages_chineseScripts() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        final Map<Locale, String> expected = Map.of(Locale.forLanguageTag("zh-Hans-HK"), "zh-cn", Locale.forLanguageTag("zh-Hans-MO"),
                "zh-cn", Locale.forLanguageTag("zh-Hant-SG"), "zh-tw", Locale.forLanguageTag("zh-Hans"), "zh-cn",
                Locale.forLanguageTag("zh-Hant"), "zh-tw", Locale.of("zh", "", "HANT"), "zh-tw", Locale.of("zh"), "zh");
        expected.forEach((locale, lang) -> assertArrays(new String[] { lang },
                fessConfig.getQueryLanguages(Collections.enumeration(List.of(locale)), null)));
    }

    @Test
    public void test_getQueryLocaleFromName() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getQueryLanguageMapping() {
                return "ja=ja\nzh_cn=zh-cn\nzh_TW=zh-tw\nzh=zh-cn";
            }
        };

        assertEquals(Locale.ROOT, fessConfig.getQueryLocaleFromName(null));
        assertEquals(Locale.ROOT, fessConfig.getQueryLocaleFromName(""));
        assertEquals(Locale.ROOT, fessConfig.getQueryLocaleFromName("ja"));
        assertEquals(Locale.JAPANESE, fessConfig.getQueryLocaleFromName("test_ja"));
        assertEquals(Locale.CHINESE, fessConfig.getQueryLocaleFromName("test_zh"));
        assertEquals(Locale.SIMPLIFIED_CHINESE, fessConfig.getQueryLocaleFromName("test_zh_cn"));
        assertEquals(Locale.TRADITIONAL_CHINESE, fessConfig.getQueryLocaleFromName("test_zh_TW"));
    }

    @Test
    public void test_isValidUserCode() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public Integer getUserCodeMinLengthAsInteger() {
                return 10;
            }

            @Override
            public Integer getUserCodeMaxLengthAsInteger() {
                return 20;
            }

            @Override
            public String getUserCodePattern() {
                return "[a-zA-Z0-9_]+";
            }
        };

        assertTrue(fessConfig.isValidUserCode("1234567890"));
        assertTrue(fessConfig.isValidUserCode("12345678901234567890"));
        assertTrue(fessConfig.isValidUserCode("1234567890abcdeABCD_"));

        assertFalse(fessConfig.isValidUserCode("123456789"));
        assertFalse(fessConfig.isValidUserCode("123456789012345678901"));
        assertFalse(fessConfig.isValidUserCode("123456789?"));
    }

    @Test
    public void test_getUserAgentName() throws IOException {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }
        };
        ComponentUtil.setFessConfig(fessConfig);
        SystemHelper systemHelper = new SystemHelper() {
            @Override
            public String getProductVersion() {
                return "98.76";
            }
        };
        ComponentUtil.register(systemHelper, "systemHelper");

        assertEquals("Mozilla/5.0 (compatible; Fess/98.76; +http://fess.codelibs.org/bot.html)", fessConfig.getUserAgentName());

        systemPropMap.put(Constants.CRAWLING_USER_AGENT_PROPERTY, "TestAgent");
        assertEquals("TestAgent", fessConfig.getUserAgentName());
    }

    @Test
    public void test_setSystemProperty_valueOfJvmOptionIsNotStored() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        final DynamicProperties systemProperties = ComponentUtil.getSystemProperties();
        final String key = "test.override.key";
        try {
            System.setProperty(Constants.SYSTEM_PROP_PREFIX + key, "from-option");
            fessConfig.setSystemProperty(key, "from-option");
            assertNull(systemProperties.getProperty(key));
            assertEquals("from-option", fessConfig.getSystemProperty(key));

            // a different value is stored and wins over the option
            fessConfig.setSystemProperty(key, "from-admin");
            assertEquals("from-admin", systemProperties.getProperty(key));

            // a stored value is written as before, even when it is the value of the option
            fessConfig.setSystemProperty(key, "from-option");
            assertEquals("from-option", systemProperties.getProperty(key));
        } finally {
            System.clearProperty(Constants.SYSTEM_PROP_PREFIX + key);
            systemProperties.remove(key);
        }
    }

    private void assertArrays(final String[] expected, final String[] actual) {
        Arrays.sort(expected);
        Arrays.sort(actual);
        assertEquals(String.join(",", expected), String.join(",", actual));
    }

    @Test
    public void test_getEntraIdPermissionFields_withNewKey() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test with new entraid.permission.fields key
        systemPropMap.put("entraid.permission.fields", "displayName,userPrincipalName");
        String[] fields = fessConfig.getEntraIdPermissionFields();
        assertEquals(2, fields.length);
        assertEquals("displayName", fields[0]);
        assertEquals("userPrincipalName", fields[1]);
    }

    @Test
    public void test_getEntraIdPermissionFields_withLegacyFallback() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test fallback to legacy aad.permission.fields key
        systemPropMap.put("aad.permission.fields", "mail,displayName");
        String[] fields = fessConfig.getEntraIdPermissionFields();
        assertEquals(2, fields.length);
        assertEquals("mail", fields[0]);
        assertEquals("displayName", fields[1]);
    }

    @Test
    public void test_getEntraIdPermissionFields_withDefault() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test default value when no key is set
        String[] fields = fessConfig.getEntraIdPermissionFields();
        assertEquals(1, fields.length);
        assertEquals("mail", fields[0]);
    }

    @Test
    public void test_getEntraIdPermissionFields_newKeyTakesPrecedence() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test that new key takes precedence over legacy key
        systemPropMap.put("entraid.permission.fields", "newField");
        systemPropMap.put("aad.permission.fields", "legacyField");
        String[] fields = fessConfig.getEntraIdPermissionFields();
        assertEquals(1, fields.length);
        assertEquals("newField", fields[0]);
    }

    @Test
    public void test_getEntraIdPermissionFields_blankLegacyKeyStillYieldsTheDefault() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // getSystemProperty substitutes the default only when the key is absent, so a legacy key
        // that is present but empty -- what the admin screen leaves behind for a cleared field --
        // came back as "" and split into no fields at all. The only permissions such a user then
        // gets are the raw group object IDs, so every document ACL'd by group mail turns
        // invisible to them.
        systemPropMap.put("aad.permission.fields", "");
        String[] fields = fessConfig.getEntraIdPermissionFields();
        assertEquals(1, fields.length);
        assertEquals("mail", fields[0]);

        // Both keys present and blank, which is what saving the admin screen twice produces.
        systemPropMap.put("entraid.permission.fields", "  ");
        fields = fessConfig.getEntraIdPermissionFields();
        assertEquals(1, fields.length);
        assertEquals("mail", fields[0]);
    }

    @Test
    public void test_isEntraIdUseDomainServices_withNewKey() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test with new entraid.use.ds key set to false
        systemPropMap.put("entraid.use.ds", "false");
        assertFalse(fessConfig.isEntraIdUseDomainServices());

        // Test with new entraid.use.ds key set to true
        systemPropMap.put("entraid.use.ds", "true");
        assertTrue(fessConfig.isEntraIdUseDomainServices());
    }

    @Test
    public void test_isEntraIdUseDomainServices_withLegacyFallback() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test fallback to legacy aad.use.ds key
        systemPropMap.put("aad.use.ds", "false");
        assertFalse(fessConfig.isEntraIdUseDomainServices());
    }

    @Test
    public void test_isEntraIdUseDomainServices_withDefault() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test default value (true) when no key is set
        assertTrue(fessConfig.isEntraIdUseDomainServices());
    }

    @Test
    public void test_isEntraIdUseDomainServices_blankLegacyKeyKeepsTheDocumentedDefault() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // A present-but-empty legacy key is not a configured "false": getSystemProperty hands
        // back "", which never equals "true", so the documented default of true silently flipped.
        systemPropMap.put("aad.use.ds", "");
        assertTrue(fessConfig.isEntraIdUseDomainServices());

        // Both keys present and blank, which is what saving the admin screen twice produces.
        systemPropMap.put("entraid.use.ds", "  ");
        assertTrue(fessConfig.isEntraIdUseDomainServices());
    }

    @Test
    public void test_isEntraIdUseDomainServices_newKeyTakesPrecedence() {
        final Map<String, String> systemPropMap = new HashMap<>();
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                return systemPropMap.getOrDefault(key, defaultValue);
            }

            @Override
            public String getSystemProperty(final String key) {
                return systemPropMap.get(key);
            }
        };

        // Test that new key takes precedence over legacy key
        systemPropMap.put("entraid.use.ds", "false");
        systemPropMap.put("aad.use.ds", "true");
        assertFalse(fessConfig.isEntraIdUseDomainServices());
    }

    @Test
    public void test_getLdapSecurityPrincipal_escapesSpecialChars() throws IOException {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public Integer getLdapMaxUsernameLengthAsInteger() {
                return Integer.valueOf(-1);
            }
        };

        DynamicProperties existingProps = SingletonLaContainerFactory.getContainer().getComponent("systemProperties");
        existingProps.setProperty("ldap.security.principal", "cn=%s,dc=example,dc=com");

        // Normal username
        assertEquals("cn=admin,dc=example,dc=com", fessConfig.getLdapSecurityPrincipal("admin"));

        // Asterisk injection attempt
        assertEquals("cn=admin\\2a,dc=example,dc=com", fessConfig.getLdapSecurityPrincipal("admin*"));

        // Parentheses injection attempt
        assertEquals("cn=admin\\29\\28cn=\\2a,dc=example,dc=com", fessConfig.getLdapSecurityPrincipal("admin)(cn=*"));

        // Backslash
        assertEquals("cn=admin\\5ctest,dc=example,dc=com", fessConfig.getLdapSecurityPrincipal("admin\\test"));
    }

    @Test
    public void test_getLdapAdminUserFilter_escapesSpecialChars() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminUserFilter() {
                return "(uid=%s)";
            }
        };

        // Normal name
        assertEquals("(uid=testuser)", fessConfig.getLdapAdminUserFilter("testuser"));

        // Asterisk injection attempt
        assertEquals("(uid=test\\2a)", fessConfig.getLdapAdminUserFilter("test*"));

        // LDAP injection attempt
        assertEquals("(uid=\\2a\\29\\28|\\28uid=\\2a)", fessConfig.getLdapAdminUserFilter("*)(|(uid=*"));
    }

    @Test
    public void test_getLdapAdminUserSecurityPrincipal_escapesSpecialChars() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminUserFilter() {
                return "uid=%s";
            }

            @Override
            public String getLdapAdminUserBaseDn() {
                return "ou=users,dc=example,dc=com";
            }
        };

        // Normal name
        assertEquals("uid=testuser,ou=users,dc=example,dc=com", fessConfig.getLdapAdminUserSecurityPrincipal("testuser"));

        // Asterisk injection attempt
        assertEquals("uid=test\\2a,ou=users,dc=example,dc=com", fessConfig.getLdapAdminUserSecurityPrincipal("test*"));
    }

    @Test
    public void test_getLdapAdminRoleFilter_escapesSpecialChars() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminRoleFilter() {
                return "(cn=%s)";
            }
        };

        // Normal name
        assertEquals("(cn=admin)", fessConfig.getLdapAdminRoleFilter("admin"));

        // Asterisk injection attempt
        assertEquals("(cn=admin\\2a)", fessConfig.getLdapAdminRoleFilter("admin*"));

        // LDAP injection attempt
        assertEquals("(cn=\\29\\28cn=\\2a\\29\\29\\28|\\28cn=admin)", fessConfig.getLdapAdminRoleFilter(")(cn=*))(|(cn=admin"));
    }

    @Test
    public void test_getLdapAdminRoleSecurityPrincipal_escapesSpecialChars() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminRoleFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminRoleBaseDn() {
                return "ou=roles,dc=example,dc=com";
            }
        };

        // Normal name
        assertEquals("cn=admin,ou=roles,dc=example,dc=com", fessConfig.getLdapAdminRoleSecurityPrincipal("admin"));

        // Asterisk injection attempt
        assertEquals("cn=admin\\2a,ou=roles,dc=example,dc=com", fessConfig.getLdapAdminRoleSecurityPrincipal("admin*"));
    }

    @Test
    public void test_getLdapAdminGroupFilter_escapesSpecialChars() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminGroupFilter() {
                return "(cn=%s)";
            }
        };

        // Normal name
        assertEquals("(cn=developers)", fessConfig.getLdapAdminGroupFilter("developers"));

        // Asterisk injection attempt
        assertEquals("(cn=dev\\2a)", fessConfig.getLdapAdminGroupFilter("dev*"));

        // LDAP injection attempt
        assertEquals("(cn=\\2a\\29\\28|\\28cn=\\2a)", fessConfig.getLdapAdminGroupFilter("*)(|(cn=*"));
    }

    @Test
    public void test_getLdapAdminGroupSecurityPrincipal_escapesSpecialChars() {
        FessProp.propMap.clear();
        FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminGroupFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminGroupBaseDn() {
                return "ou=groups,dc=example,dc=com";
            }
        };

        // Normal name
        assertEquals("cn=developers,ou=groups,dc=example,dc=com", fessConfig.getLdapAdminGroupSecurityPrincipal("developers"));

        // Asterisk injection attempt
        assertEquals("cn=dev\\2a,ou=groups,dc=example,dc=com", fessConfig.getLdapAdminGroupSecurityPrincipal("dev*"));
    }

    @Test
    public void test_getLdapAdminUserSecurityPrincipal_escapesDnSpecialChars() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminUserFilter() {
                return "uid=%s";
            }

            @Override
            public String getLdapAdminUserBaseDn() {
                return "ou=users,dc=example,dc=com";
            }
        };

        assertEquals("uid=taro,ou=users,dc=example,dc=com", fessConfig.getLdapAdminUserSecurityPrincipal("taro"));
        assertEquals("uid=a\\,ou=x,ou=users,dc=example,dc=com", fessConfig.getLdapAdminUserSecurityPrincipal("a,ou=x"));
        assertEquals("uid=a\\+b\\;c,ou=users,dc=example,dc=com", fessConfig.getLdapAdminUserSecurityPrincipal("a+b;c"));
    }

    @Test
    public void test_getLdapAdminRoleSecurityPrincipal_escapesDnSpecialChars() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminRoleFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminRoleBaseDn() {
                return "ou=roles,dc=example,dc=com";
            }
        };

        assertEquals("cn=admin,ou=roles,dc=example,dc=com", fessConfig.getLdapAdminRoleSecurityPrincipal("admin"));
        assertEquals("cn=a\\,ou=x,ou=roles,dc=example,dc=com", fessConfig.getLdapAdminRoleSecurityPrincipal("a,ou=x"));
    }

    @Test
    public void test_getLdapAdminGroupSecurityPrincipal_escapesDnSpecialChars() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminGroupFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminGroupBaseDn() {
                return "ou=groups,dc=example,dc=com";
            }
        };

        assertEquals("cn=developers,ou=groups,dc=example,dc=com", fessConfig.getLdapAdminGroupSecurityPrincipal("developers"));
        assertEquals("cn=a\\,ou=x,ou=groups,dc=example,dc=com", fessConfig.getLdapAdminGroupSecurityPrincipal("a,ou=x"));
    }

    /**
     * The DN is handed to JNDI as a String, which parses it as a CompositeName and then as an LDAP name. A
     * separator that is not escaped makes the name unparsable (or splits the RDN); an escaped one must come
     * back as the original value.
     */
    @Test
    public void test_getLdapAdminSecurityPrincipal_isParsedByJndiAsOneRdn() throws Exception {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getLdapAdminUserFilter() {
                return "uid=%s";
            }

            @Override
            public String getLdapAdminUserBaseDn() {
                return "ou=users,dc=example,dc=com";
            }

            @Override
            public String getLdapAdminRoleFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminRoleBaseDn() {
                return "ou=roles,dc=example,dc=com";
            }

            @Override
            public String getLdapAdminGroupFilter() {
                return "cn=%s";
            }

            @Override
            public String getLdapAdminGroupBaseDn() {
                return "ou=groups,dc=example,dc=com";
            }
        };

        for (final String name : new String[] { "taro", "a,b", "a+b;c", "a,ou=x", "a<b>c", "#a" }) {
            for (final String dn : new String[] { fessConfig.getLdapAdminUserSecurityPrincipal(name),
                    fessConfig.getLdapAdminRoleSecurityPrincipal(name), fessConfig.getLdapAdminGroupSecurityPrincipal(name) }) {
                final javax.naming.CompositeName composite = new javax.naming.CompositeName(dn);
                assertEquals(dn, 1, composite.size());
                final javax.naming.ldap.LdapName ldapName = new javax.naming.ldap.LdapName(composite.get(0));
                assertEquals(dn, 4, ldapName.size());
                assertEquals(dn, name, ldapName.getRdn(ldapName.size() - 1).getValue());
            }
        }
    }

    @Test
    public void test_getCrawlerMetadataNameMapping_markdownFrontMatterTitle() {
        // The Markdown extractor reports a front matter "title:" as frontmatter.title; without a
        // mapping the document fell back to its file name as the title.
        FessProp.propMap.clear();
        // The container's configuration is loaded from the shipped fess_config.properties.
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final Tuple3<String, String, String> mapping = fessConfig.getCrawlerMetadataNameMapping("frontmatter.title");
        assertNotNull(mapping);
        assertEquals("title", mapping.getValue1());
        assertEquals("string", mapping.getValue2());
        assertNotNull(fessConfig.getCrawlerMetadataNameMapping("dc:title"));
        assertNull(fessConfig.getCrawlerMetadataNameMapping("frontmatter.author"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_tikaBookkeeping() {
        FessProp.propMap.clear();
        // An upgraded installation keeps the crawler.metadata.content.excludes of the earlier version,
        // which does not list the tk: names of Tika 4.
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerMetadataContentExcludes() {
                return "resourceName,X-Parsed-By,Content-Encoding.*,Content-Type.*,X-TIKA.*,X-FESS.*";
            }
        };
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("tk:parsed-by"));
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("tk:resource-name"));
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("X-TIKA:Parsed-By"));
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("X-Parsed-By"));
        assertTrue(fessConfig.isCrawlerMetadataContentIncluded("dc:creator"));
        assertTrue(fessConfig.isCrawlerMetadataContentIncluded("meta:last-author"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_contentLength() {
        FessProp.propMap.clear();
        // Content-Length is the size of the file in bytes. Folded into the content, it makes a document
        // match a search for that number. An upgraded installation keeps the excludes of the earlier
        // version, and an administrator may have replaced them, so none of them is relied on.
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerMetadataContentExcludes() {
                return "resourceName,X-Parsed-By,Content-Encoding.*,Content-Type.*,X-TIKA.*,X-FESS.*";
            }
        };
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("Content-Length"));
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("application/pdf", "Content-Length"));
        assertTrue(fessConfig.isCrawlerMetadataContentIncluded("Content-Language"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_shippedExcludesListContentLength() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        assertTrue(fessConfig.getCrawlerMetadataContentExcludes().contains("Content-Length"));
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("Content-Length"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_shippedExcludes() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        assertTrue(fessConfig.getCrawlerMetadataContentExcludes().contains("tk:.*"));
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("tk:parsed-by"));
        assertTrue(fessConfig.isCrawlerMetadataContentIncluded("dc:creator"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_imageKeepsDescriptiveMetadata() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        // The names are the ones Tika reports for JPEG, TIFF, PNG and GIF files.
        for (final String name : new String[] { "dc:title", "dc:description", "dc:creator", "dc:subject", "w:Comments",
                "Exif IFD0:Image Description", "Exif IFD0:Artist", "Exif IFD0:Copyright", "Exif IFD0:Windows XP Title",
                "Exif IFD0:Windows XP Keywords", "Exif SubIFD:User Comment", "Object Name", "Caption/Abstract", "By-line",
                "Copyright Notice", "City", "Country/Primary Location Name", "tEXt tEXtEntry", "iTXt iTXtEntry" }) {
            assertTrue(name, fessConfig.isCrawlerMetadataContentIncluded("image/jpeg", name));
        }
        assertTrue(fessConfig.isCrawlerMetadataContentIncluded("IMAGE/TIFF", "dc:subject"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_imageDropsTechnicalMetadata() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        for (final String name : new String[] { "Image Width", "Image Height", "Component 1", "Number of Tables", "Version", "X Resolution",
                "Thumbnail Width Pixels", "Compression Type", "Data Precision", "File Name", "File Size", "File Modified Date",
                "Chroma ColorSpaceType", "Compression CompressionTypeName", "Data BitsPerSample", "Dimension PixelAspectRatio", "IHDR",
                "GraphicControlExtension", "imagereader:NumImages", "width", "height", "tiff:ImageWidth", "tiff:Make", "tiff:BitsPerSample",
                "Exif IFD0:Make", "Exif IFD0:X Resolution", "Exif IFD0:Strip Offsets", "Exif SubIFD:Exposure Time",
                "Exif SubIFD:ISO Speed Ratings", "Exif Thumbnail:Compression", "GPS:GPS Latitude", "geo:lat", "ICC:Profile Size",
                "ICC:Blue Colorant", "Interoperability:Interoperability Index", "exif:FNumber", "xmp-raw:crs:Exposure", "xmpMM:DocumentID",
                "xmp:CreatorTool", "xmp:dc:title", "dc:title:x-default", "dcterms:created", "Brightness", "Unknown tag (0x000a)",
                "Application Record Version", "Coded Character Set", "Content-Length", "Text TextEntry", "pHYs" }) {
            assertFalse(name, fessConfig.isCrawlerMetadataContentIncluded("image/jpeg", name));
        }
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_imageStillHonorsExcludes() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerMetadataContentExcludes() {
                return "dc:creator";
            }

            @Override
            public String getCrawlerMetadataContentImageIncludes() {
                return "dc:.*";
            }
        };
        assertTrue(fessConfig.isCrawlerMetadataContentIncluded("image/png", "dc:title"));
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("image/png", "dc:creator"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_imageEmptyIncludes() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getCrawlerMetadataContentExcludes() {
                return "";
            }

            @Override
            public String getCrawlerMetadataContentImageIncludes() {
                return "";
            }
        };
        assertFalse(fessConfig.isCrawlerMetadataContentIncluded("image/jpeg", "dc:title"));
        assertTrue(fessConfig.isCrawlerMetadataContentIncluded("application/pdf", "dc:title"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isCrawlerMetadataContentIncluded_nonImageIsNotRestricted() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        for (final String mimeType : new String[] { null, "", "application/pdf", "text/html", "audio/mpeg",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document" }) {
            assertTrue(mimeType, fessConfig.isCrawlerMetadataContentIncluded(mimeType, "Image Width"));
            assertTrue(mimeType, fessConfig.isCrawlerMetadataContentIncluded(mimeType, "meta:last-author"));
            assertFalse(mimeType, fessConfig.isCrawlerMetadataContentIncluded(mimeType, "tk:parsed-by"));
        }
        FessProp.propMap.clear();
    }

    @Test
    public void test_getChatRateLimitPerMinute_defaultValue() {
        // When the system property is not set, default is 30
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        assertEquals(30, fessConfig.getChatRateLimitPerMinute());
    }

    @Test
    public void test_getChatRateLimitPerMinute_zeroDisablesLimit() {
        // A return value <= 0 signals "disabled"
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                if ("api.chat.rate.limit.per.user.per.minute".equals(key)) {
                    return "0";
                }
                return defaultValue;
            }
        };
        assertTrue(fessConfig.getChatRateLimitPerMinute() <= 0);
    }

    @Test
    public void test_getChatRateLimitPerMinute_invalidValue_returnsDefault() {
        // Non-numeric config value -> NumberFormatException -> fallback 30
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                if ("api.chat.rate.limit.per.user.per.minute".equals(key)) {
                    return "bad-value";
                }
                return defaultValue;
            }
        };
        assertEquals(30, fessConfig.getChatRateLimitPerMinute());
    }

    @Test
    public void test_getChatMaxConcurrentRequestsPerUser_defaultValue() {
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        assertEquals(3, fessConfig.getChatMaxConcurrentRequestsPerUser());
    }

    @Test
    public void test_getChatMaxConcurrentRequestsPerUser_configuredValue() {
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                if ("api.chat.max.concurrent.requests.per.user".equals(key)) {
                    return "7";
                }
                return defaultValue;
            }
        };
        assertEquals(7, fessConfig.getChatMaxConcurrentRequestsPerUser());
    }

    @Test
    public void test_getChatMaxConcurrentRequestsPerUser_zeroDisablesLimit() {
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                if ("api.chat.max.concurrent.requests.per.user".equals(key)) {
                    return "0";
                }
                return defaultValue;
            }
        };
        assertEquals(0, fessConfig.getChatMaxConcurrentRequestsPerUser());
    }

    @Test
    public void test_getChatMaxConcurrentRequestsPerUser_invalidValue_returnsDefault() {
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            @Override
            public String getSystemProperty(final String key, final String defaultValue) {
                if ("api.chat.max.concurrent.requests.per.user".equals(key)) {
                    return "bad-value";
                }
                return defaultValue;
            }
        };
        assertEquals(3, fessConfig.getChatMaxConcurrentRequestsPerUser());
    }

    @Test
    public void test_apiV2InputBoundGetters_defaults() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        assertEquals(1000, fessConfig.getApiParamMaxLengthOrDefault());
        assertEquals(100, fessConfig.getApiParamMaxArraySizeOrDefault());
        assertEquals(20, fessConfig.getApiSuggestMaxTermsOrDefault());
        assertEquals(5, fessConfig.getApiSuggestMaxLanguagesOrDefault());
        assertEquals(100, fessConfig.getPasswordMaxLengthOrDefault());
        assertEquals(1000, fessConfig.getQueryFacetFieldsSizeMaxOrDefault());
        assertEquals(2147483647L, fessConfig.getQueryFacetFieldsMinDocCountMaxOrDefault());
        assertEquals(9999999999999L, fessConfig.getApiClickMaxTimestampOrDefault());
    }

    /**
     * A blank value in fess_config.properties reads back as null (getAsInteger) or as an
     * unparsable string (get), and every caller unboxes the result into a primitive. These
     * getters therefore must fall back to their documented default rather than hand a null
     * to the caller. See the naming note on the FessProp methods: an ...AsInteger/...AsLong
     * name here would be overridden by the generated FessConfig and drop the fallback.
     */
    @Test
    public void test_apiV2InputBoundGetters_fallBackOnBlankValue() {
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public Integer getAsInteger(final String propertyKey) {
                return null; // DfTypeUtil.toInteger("") is null
            }

            @Override
            public String get(final String propertyKey) {
                return ""; // blank value, as written by a hand-edited properties file
            }
        };
        assertEquals(1000, fessConfig.getApiParamMaxLengthOrDefault());
        assertEquals(100, fessConfig.getApiParamMaxArraySizeOrDefault());
        assertEquals(20, fessConfig.getApiSuggestMaxTermsOrDefault());
        assertEquals(5, fessConfig.getApiSuggestMaxLanguagesOrDefault());
        assertEquals(100, fessConfig.getPasswordMaxLengthOrDefault());
        assertEquals(1000, fessConfig.getQueryFacetFieldsSizeMaxOrDefault());
        assertEquals(2147483647L, fessConfig.getQueryFacetFieldsMinDocCountMaxOrDefault());
        assertEquals(9999999999999L, fessConfig.getApiClickMaxTimestampOrDefault());
    }

    @Test
    public void test_getCrawlerProgressIntervalOrDefault() {
        // the shipped default is 10 seconds
        assertEquals(10000L, ComponentUtil.getFessConfig().getCrawlerProgressIntervalOrDefault());
        assertEquals(30000L, createProgressIntervalConfig("30").getCrawlerProgressIntervalOrDefault());
        assertEquals(30000L, createProgressIntervalConfig(" 30 ").getCrawlerProgressIntervalOrDefault());
        // a value above one day is taken as one day
        assertEquals(86400000L, createProgressIntervalConfig("9223372036854775807").getCrawlerProgressIntervalOrDefault());
        // blank, not a number and not positive values fall back to 10 seconds
        assertEquals(10000L, createProgressIntervalConfig("").getCrawlerProgressIntervalOrDefault());
        assertEquals(10000L, createProgressIntervalConfig("abc").getCrawlerProgressIntervalOrDefault());
        assertEquals(10000L, createProgressIntervalConfig("0").getCrawlerProgressIntervalOrDefault());
        assertEquals(10000L, createProgressIntervalConfig("-5").getCrawlerProgressIntervalOrDefault());
        assertEquals(10000L, createProgressIntervalConfig(null).getCrawlerProgressIntervalOrDefault());
    }

    private FessConfig createProgressIntervalConfig(final String value) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String get(final String propertyKey) {
                return value;
            }
        };
    }

    @Test
    public void test_isSessionCookieSecureEnabled() {
        assertFalse(createSessionCookieSecureConfig("").isSessionCookieSecureEnabled());
        assertFalse(createSessionCookieSecureConfig(" ").isSessionCookieSecureEnabled());
        assertTrue(createSessionCookieSecureConfig("true").isSessionCookieSecureEnabled());
        assertTrue(createSessionCookieSecureConfig("TRUE").isSessionCookieSecureEnabled());
        assertTrue(createSessionCookieSecureConfig("True").isSessionCookieSecureEnabled());
        assertFalse(createSessionCookieSecureConfig("false").isSessionCookieSecureEnabled());
        assertFalse(createSessionCookieSecureConfig("yes").isSessionCookieSecureEnabled());
        assertFalse(createSessionCookieSecureConfig("1").isSessionCookieSecureEnabled());
    }

    private FessConfig createSessionCookieSecureConfig(final String value) {
        return new FessConfig.SimpleImpl() {
            @Override
            public String getOrDefault(final String propertyKey, final String defaultValue) {
                return "session.cookie.secure".equals(propertyKey) ? value : defaultValue;
            }
        };
    }

    // ------------------------------------------------------------------
    // Rate-limit whitelist / block list address canonicalisation

    private FessConfig createWhitelistConfig(final String value) {
        // The parsed set is cached in the static propMap, so each configuration starts clean.
        FessProp.propMap.clear();
        return new FessConfig.SimpleImpl() {
            @Override
            public String getRateLimitWhitelistIps() {
                return value;
            }
        };
    }

    private FessConfig createBlockedIpsConfig(final String value) {
        FessProp.propMap.clear();
        return new FessConfig.SimpleImpl() {
            @Override
            public String getRateLimitBlockedIps() {
                return value;
            }
        };
    }

    @Test
    public void test_isRateLimitWhitelisted_matchesEitherIpv6LoopbackSpelling() {
        final FessConfig config = createWhitelistConfig("127.0.0.1,::1");
        assertTrue(config.isRateLimitWhitelisted("0:0:0:0:0:0:0:1"));
        assertTrue(config.isRateLimitWhitelisted("::1"));

        final FessConfig expanded = createWhitelistConfig("0:0:0:0:0:0:0:1");
        assertTrue(expanded.isRateLimitWhitelisted("::1"));
        assertTrue(expanded.isRateLimitWhitelisted("0:0:0:0:0:0:0:1"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isRateLimitWhitelisted_ipv4Unchanged() {
        final FessConfig config = createWhitelistConfig("127.0.0.1, 192.168.1.10");
        assertTrue(config.isRateLimitWhitelisted("127.0.0.1"));
        assertTrue(config.isRateLimitWhitelisted("192.168.1.10"));
        assertFalse(config.isRateLimitWhitelisted("192.168.1.11"));
        assertFalse(config.isRateLimitWhitelisted("::1"));
        assertFalse(config.isRateLimitWhitelisted(""));
        assertFalse(config.isRateLimitWhitelisted(null));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isRateLimitBlockedIp_matchesEitherIpv6LoopbackSpelling() {
        final FessConfig compressed = createBlockedIpsConfig("::1");
        assertTrue(compressed.isRateLimitBlockedIp("0:0:0:0:0:0:0:1"));
        assertTrue(compressed.isRateLimitBlockedIp("::1"));

        final FessConfig expanded = createBlockedIpsConfig("0:0:0:0:0:0:0:1");
        assertTrue(expanded.isRateLimitBlockedIp("::1"));
        assertTrue(expanded.isRateLimitBlockedIp("0:0:0:0:0:0:0:1"));

        final FessConfig documentation = createBlockedIpsConfig("2001:db8::1");
        assertTrue(documentation.isRateLimitBlockedIp("2001:db8:0:0:0:0:0:1"));
        assertFalse(documentation.isRateLimitBlockedIp("2001:db8::2"));
        FessProp.propMap.clear();
    }

    @Test
    public void test_isRateLimitBlockedIp_ipv4UnchangedAndEmptyBlocksNothing() {
        final FessConfig config = createBlockedIpsConfig("192.168.1.10, 10.0.0.1");
        assertTrue(config.isRateLimitBlockedIp("192.168.1.10"));
        assertTrue(config.isRateLimitBlockedIp("10.0.0.1"));
        assertFalse(config.isRateLimitBlockedIp("192.168.1.11"));
        assertFalse(config.isRateLimitBlockedIp(""));
        assertFalse(config.isRateLimitBlockedIp(null));

        final FessConfig empty = createBlockedIpsConfig("");
        assertFalse(empty.isRateLimitBlockedIp("127.0.0.1"));
        assertFalse(empty.isRateLimitBlockedIp("0:0:0:0:0:0:0:1"));
        FessProp.propMap.clear();
    }

    // ------------------------------------------------------------------
    // Trusted-proxy address canonicalisation

    @Test
    public void test_normalizeIpAddress_ipv6LoopbackSpellingsAgree() {
        // The whole point: the configuration writes "::1", getRemoteAddr() reports
        // "0:0:0:0:0:0:0:1", and a plain string comparison between them is false.
        assertEquals(FessProp.normalizeIpAddress("0:0:0:0:0:0:0:1"), FessProp.normalizeIpAddress("::1"));
    }

    @Test
    public void test_normalizeIpAddress_ipv4IsUnchanged() {
        assertEquals("127.0.0.1", FessProp.normalizeIpAddress("127.0.0.1"));
        assertEquals("192.168.1.100", FessProp.normalizeIpAddress("192.168.1.100"));
    }

    @Test
    public void test_normalizeIpAddress_distinctAddressesStayDistinct() {
        assertFalse(FessProp.normalizeIpAddress("::1").equals(FessProp.normalizeIpAddress("2001:db8::1")));
        assertFalse(FessProp.normalizeIpAddress("::1").equals(FessProp.normalizeIpAddress("::2")));
        assertFalse(FessProp.normalizeIpAddress("127.0.0.1").equals(FessProp.normalizeIpAddress("127.0.0.2")));
    }

    @Test
    public void test_normalizeIpAddress_nonLiteralIsLeftAlone() {
        // A hostname must be returned untouched rather than resolved: this runs on the request
        // path, and a DNS lookup there would be a far worse problem than the one being fixed.
        assertEquals("proxy.example.com", FessProp.normalizeIpAddress("proxy.example.com"));
        assertEquals("not an address", FessProp.normalizeIpAddress("not an address"));
        assertEquals("", FessProp.normalizeIpAddress(""));
        assertNull(FessProp.normalizeIpAddress(null));
    }

    @Test
    public void test_normalizeIpAddress_malformedDottedQuadIsLeftAlone() {
        // Shaped like IPv4 but not valid; it must come back unchanged, not throw.
        assertEquals("999.999.999.999", FessProp.normalizeIpAddress("999.999.999.999"));
    }

    @Test
    public void test_normalizeIpAddress_trimsSurroundingSpace() {
        assertEquals("127.0.0.1", FessProp.normalizeIpAddress("  127.0.0.1  "));
    }

    @Test
    public void test_getDefaultSortForUser() {
        assertEquals("", sortConfig().getDefaultSortForUser(OptionalThing.empty()));
        assertEquals("last_modified.desc,score.desc",
                sortConfig("last_modified.desc,score.desc").getDefaultSortForUser(OptionalThing.empty()));
        // Two applicable values: the first one given for a field wins, matching how ui/config's
        // default_sort has always resolved it.
        assertEquals("last_modified.desc,score.desc",
                sortConfig("last_modified.desc", "last_modified.asc,score.desc").getDefaultSortForUser(OptionalThing.empty()));
    }

    private static FessConfig sortConfig(final String... values) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String[] getDefaultSortValues(final OptionalThing<FessUserBean> userBean) {
                return values;
            }
        };
    }

    @Test
    public void test_ragChatPermissions_encodedAndFollowsTheProperty() {
        FessProp.propMap.clear();
        ComponentUtil.register(new org.codelibs.fess.helper.PermissionHelper() {
            {
                systemHelper = new SystemHelper();
            }
        }, "permissionHelper");
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        try {
            assertEquals("", fessConfig.getRagChatPermissions());
            assertTrue(fessConfig.getRagChatPermissionSet().isEmpty(), "unset rag.chat.permissions must not restrict the chat");

            fessConfig.setRagChatPermissions(" {role}rag-user , {group}sales,{user}taro,, ");
            assertEquals(java.util.Set.of("Rrag-user", "2sales", "1taro"), fessConfig.getRagChatPermissionSet());

            // The parsed set is cached while the property is unchanged.
            assertSame(fessConfig.getRagChatPermissionSet(), fessConfig.getRagChatPermissionSet());

            // A change that does not go through the setter (a hand edit of system.properties picked up by the
            // live reload) is seen as well: the chat gate must not keep admitting or refusing by the old value.
            ComponentUtil.getSystemProperties().setProperty(Constants.RAG_CHAT_PERMISSIONS, "{role}other");
            assertEquals(java.util.Set.of("Rother"), fessConfig.getRagChatPermissionSet());
            fessConfig.setRagChatPermissions("{role}guest");
            assertEquals(java.util.Set.of("Rguest"), fessConfig.getRagChatPermissionSet());

            fessConfig.setRagChatPermissions("");
            assertTrue(fessConfig.getRagChatPermissionSet().isEmpty());
        } finally {
            fessConfig.setRagChatPermissions("");
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_ragChatRestrictions_emptyOverEmptyIsNotStored() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        ComponentUtil.getSystemProperties().remove(Constants.RAG_CHAT_PERMISSIONS);
        ComponentUtil.getSystemProperties().remove(Constants.RAG_CHAT_LABELS);
        try {
            // nothing set: saving the empty fields stores nothing, so a later environment variable still applies
            fessConfig.setRagChatPermissions("");
            fessConfig.setRagChatLabels("");
            assertNull(ComponentUtil.getSystemProperties().getProperty(Constants.RAG_CHAT_PERMISSIONS));
            assertNull(ComponentUtil.getSystemProperties().getProperty(Constants.RAG_CHAT_LABELS));

            // a set value is cleared by an empty one
            fessConfig.setRagChatPermissions("{role}guest");
            fessConfig.setRagChatLabels("public");
            fessConfig.setRagChatPermissions("");
            fessConfig.setRagChatLabels("");
            assertEquals("", ComponentUtil.getSystemProperties().getProperty(Constants.RAG_CHAT_PERMISSIONS));
            assertEquals("", ComponentUtil.getSystemProperties().getProperty(Constants.RAG_CHAT_LABELS));
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RAG_CHAT_PERMISSIONS);
            ComponentUtil.getSystemProperties().remove(Constants.RAG_CHAT_LABELS);
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_ragChatLabels_parsedAndFollowsTheProperty() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        try {
            assertEquals("", fessConfig.getRagChatLabels());
            assertTrue(fessConfig.getRagChatLabelValueList().isEmpty(), "unset rag.chat.labels must not restrict the chat");

            fessConfig.setRagChatLabels(" public, faq ,,public ");
            assertEquals(Arrays.asList("public", "faq"), fessConfig.getRagChatLabelValueList());

            // Cached while the property is unchanged, and re-parsed when it changes without the setter.
            assertSame(fessConfig.getRagChatLabelValueList(), fessConfig.getRagChatLabelValueList());
            ComponentUtil.getSystemProperties().setProperty(Constants.RAG_CHAT_LABELS, "other");
            assertEquals(Arrays.asList("other"), fessConfig.getRagChatLabelValueList());
            fessConfig.setRagChatLabels("last");
            assertEquals(Arrays.asList("last"), fessConfig.getRagChatLabelValueList());
        } finally {
            fessConfig.setRagChatLabels("");
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_defaultSortValues_followsTheProperty() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        try {
            fessConfig.setDefaultSortValue("last_modified.desc");
            assertEquals(Arrays.asList("last_modified.desc"), Arrays.asList(fessConfig.getDefaultSortValues(OptionalThing.empty())));

            ComponentUtil.getSystemProperties().setProperty(Constants.DEFAULT_SORT_VALUE_PROPERTY, "filename.asc");
            assertEquals(Arrays.asList("filename.asc"), Arrays.asList(fessConfig.getDefaultSortValues(OptionalThing.empty())));
            ComponentUtil.getSystemProperties().remove(Constants.DEFAULT_SORT_VALUE_PROPERTY);
            assertEquals(0, fessConfig.getDefaultSortValues(OptionalThing.empty()).length);
        } finally {
            fessConfig.setDefaultSortValue(null);
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_defaultLabelValues_followsTheProperty() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        try {
            fessConfig.setDefaultLabelValue("public");
            assertEquals(Arrays.asList("public"), Arrays.asList(fessConfig.getDefaultLabelValues(OptionalThing.empty())));

            ComponentUtil.getSystemProperties().setProperty(Constants.DEFAULT_LABEL_VALUE_PROPERTY, "faq");
            assertEquals(Arrays.asList("faq"), Arrays.asList(fessConfig.getDefaultLabelValues(OptionalThing.empty())));
            ComponentUtil.getSystemProperties().remove(Constants.DEFAULT_LABEL_VALUE_PROPERTY);
            assertEquals(0, fessConfig.getDefaultLabelValues(OptionalThing.empty()).length);
        } finally {
            fessConfig.setDefaultLabelValue(null);
            FessProp.propMap.clear();
        }
    }

    @Test
    public void test_virtualHosts_followsTheProperty() {
        FessProp.propMap.clear();
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getVirtualHostHeaders() {
                return "";
            }
        };
        try {
            fessConfig.setVirtualHostValue("Host:a.example.com=hostA");
            Tuple3<String, String, String>[] hosts = fessConfig.getVirtualHosts();
            assertEquals(1, hosts.length);
            assertEquals("hostA", hosts[0].getValue3());
            assertSame(hosts, fessConfig.getVirtualHosts());

            ComponentUtil.getSystemProperties().setProperty(Constants.VIRTUAL_HOST_VALUE_PROPERTY, "Host:b.example.com=hostB");
            hosts = fessConfig.getVirtualHosts();
            assertEquals(1, hosts.length);
            assertEquals("b.example.com", hosts[0].getValue2());
            assertEquals("hostB", hosts[0].getValue3());
        } finally {
            fessConfig.setVirtualHostValue(null);
            FessProp.propMap.clear();
        }
    }

    private FessConfig fessConfigOfType(final String type) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getSearchEngineType() {
                return type;
            }
        };
    }

    private void assertFesenType(final String type, final String expectedType, final boolean pluginless,
            final String expectedResourceType) {
        final FessConfig fessConfig = fessConfigOfType(type);
        assertEquals(type, expectedType, fessConfig.getFesenType());
        assertEquals(type, pluginless, fessConfig.isFesenPluginless());
        assertEquals(type, expectedResourceType, fessConfig.getFesenResourceType());
    }

    @Test
    public void test_fesenType_default() {
        assertFesenType("default", "default", false, "default");
    }

    @Test
    public void test_fesenType_vanilla() {
        assertFesenType("vanilla", "vanilla", true, "vanilla");
    }

    @Test
    public void test_fesenType_aws_usesTheVanillaResources() {
        assertFesenType("aws", "aws", true, "vanilla");
    }

    @Test
    public void test_fesenType_cloudIsAnAliasOfVanilla() {
        assertFesenType("cloud", "vanilla", true, "vanilla");
    }

    @Test
    public void test_fesenType_customTypePassesThrough() {
        assertFesenType("opensearch", "opensearch", false, "opensearch");
        // the type is compared as is, so a differently spelled value is a custom type
        assertFesenType("Vanilla", "Vanilla", false, "Vanilla");
    }

    @Test
    public void test_fesenType_isComparedStrictly() {
        // neither trimmed nor case-folded: a differently spelled plugin-less type is a custom type,
        // which keeps the plugins and reads fess_indices/_<type> as an override
        for (final String type : new String[] { " vanilla", "vanilla ", "VANILLA", "AWS", "Aws", "CLOUD", "Cloud" }) {
            assertFesenType(type, type, false, type);
        }
    }

    @Test
    public void test_fesenType_nullAndEmptyAreSafe() {
        assertFesenType(null, null, false, null);
        assertFesenType("", "", false, "");
        assertNull(FessProp.canonicalizeFesenType(null));
    }

    @Test
    public void test_fesenType_predicatesCanonicalizeAStubbedFesenType() {
        // Test doubles override getFesenType() only and cannot reach getSearchEngineType().
        final FessConfig fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getFesenType() {
                return "cloud";
            }
        };
        assertTrue(fessConfig.isFesenPluginless());
        assertEquals("vanilla", fessConfig.getFesenResourceType());
    }

    @Test
    public void test_getResultCollapseType_minhashIsNoneWhenPluginless() {
        ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "minhash");
        try {
            assertEquals(CollapseType.MINHASH, fessConfigOfType("default").getResultCollapseType());
            assertEquals(CollapseType.MINHASH, fessConfigOfType("opensearch").getResultCollapseType());
            assertEquals(CollapseType.NONE, fessConfigOfType("vanilla").getResultCollapseType());
            assertEquals(CollapseType.NONE, fessConfigOfType("aws").getResultCollapseType());
            assertEquals(CollapseType.NONE, fessConfigOfType("cloud").getResultCollapseType());
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        }
    }

    @Test
    public void test_getResultCollapseType_hostNeedsNoPlugins() {
        try {
            ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "host");
            for (final String engine : new String[] { "default", "vanilla", "aws", "cloud" }) {
                assertEquals(engine, CollapseType.HOST, fessConfigOfType(engine).getResultCollapseType());
            }
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        }
    }

    @Test
    public void test_getResultCollapseType_readsTheSwitchItReplaced() {
        try {
            for (final String on : new String[] { "true", "TRUE", "on" }) {
                ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, on);
                assertEquals(on, CollapseType.MINHASH, fessConfigOfType("default").getResultCollapseType());
            }
            ComponentUtil.getSystemProperties().setProperty(Constants.RESULT_COLLAPSED_PROPERTY, "false");
            assertEquals(CollapseType.NONE, fessConfigOfType("default").getResultCollapseType());
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
            assertEquals(CollapseType.NONE, fessConfigOfType("default").getResultCollapseType());
        } finally {
            ComponentUtil.getSystemProperties().remove(Constants.RESULT_COLLAPSED_PROPERTY);
        }
    }

    @Test
    public void test_themeSettings_parsedFilteredAndFollowsTheProperty() {
        FessProp.propMap.clear();
        final String lf = String.valueOf((char) 10);
        final String eq = String.valueOf((char) 61);
        final FessConfig fessConfig = new FessConfig.SimpleImpl();
        try {
            assertEquals(org.codelibs.core.lang.StringUtil.EMPTY, fessConfig.getThemeSettings());
            assertTrue(fessConfig.getThemeSettingsMap().isEmpty(), "an absent setting must serve nothing");
            fessConfig.setThemeSettings("a" + eq + "1" + lf + "b" + eq + " two ");
            assertEquals(Arrays.asList("a", "b"), new java.util.ArrayList<>(fessConfig.getThemeSettingsMap().keySet()));
            assertEquals("two", fessConfig.getThemeSettingsMap().get("b"));
            assertSame(fessConfig.getThemeSettingsMap(), fessConfig.getThemeSettingsMap());
            // A hand edit or a backup import runs no setter: invalid lines are dropped when read.
            ComponentUtil.getSystemProperties()
                    .setProperty(Constants.THEME_SETTINGS_PROPERTY, "bad line" + lf + "c" + eq + "3" + lf + "constructor" + eq + "x");
            assertEquals(Arrays.asList("c"), new java.util.ArrayList<>(fessConfig.getThemeSettingsMap().keySet()));
            ComponentUtil.getSystemProperties().setProperty(Constants.THEME_SETTINGS_PROPERTY, "bad line");
            assertTrue(fessConfig.getThemeSettingsMap().isEmpty());
            fessConfig.setThemeSettings("d" + eq + "4");
            assertEquals("4", fessConfig.getThemeSettingsMap().get("d"));
            fessConfig.setThemeSettings(null);
            assertTrue(fessConfig.getThemeSettingsMap().isEmpty());
            assertNull(ComponentUtil.getSystemProperties().getProperty(Constants.THEME_SETTINGS_PROPERTY));
        } finally {
            fessConfig.setThemeSettings(null);
            FessProp.propMap.clear();
        }
    }

    private static FessConfig createUsernamePolicyConfig(final String policy) {
        return new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAuthenticationLocalUsernamePolicy() {
                return policy;
            }
        };
    }

    @Test
    public void test_isLocalUsernameCaseMapped_shippedDefaultIsPreserved() {
        // the value of fess_config.properties as shipped, read through the real configuration
        assertEquals("preserved", ComponentUtil.getFessConfig().getAuthenticationLocalUsernamePolicy());
        assertFalse(ComponentUtil.getFessConfig().isLocalUsernameCaseMapped());
    }

    @Test
    public void test_isLocalUsernameCaseMapped_mappedAndPreserved() {
        assertTrue(createUsernamePolicyConfig("mapped").isLocalUsernameCaseMapped());
        assertTrue(createUsernamePolicyConfig("Mapped").isLocalUsernameCaseMapped());
        assertTrue(createUsernamePolicyConfig(" MAPPED ").isLocalUsernameCaseMapped());
        assertFalse(createUsernamePolicyConfig("preserved").isLocalUsernameCaseMapped());
        assertFalse(createUsernamePolicyConfig("Preserved").isLocalUsernameCaseMapped());
        // a blank value is the default, and says nothing
        final LogCapturingAppender appender = LogCapturingAppender.attach(FessProp.class);
        try {
            assertFalse(createUsernamePolicyConfig("").isLocalUsernameCaseMapped());
            assertFalse(createUsernamePolicyConfig("  ").isLocalUsernameCaseMapped());
            assertFalse(createUsernamePolicyConfig(null).isLocalUsernameCaseMapped());
            assertEquals(0, appender.renderedEvents().size());
        } finally {
            appender.detach();
        }
    }

    @Test
    public void test_isLocalUsernameCaseMapped_unknownValueIsPreservedAndWarnedOnce() {
        final LogCapturingAppender appender = LogCapturingAppender.attach(FessProp.class);
        try {
            for (int i = 0; i < 3; i++) {
                assertFalse(createUsernamePolicyConfig("map\nped").isLocalUsernameCaseMapped());
                assertFalse(createUsernamePolicyConfig("true").isLocalUsernameCaseMapped());
            }
            final List<String> events = appender.renderedEvents();
            assertEquals(events.toString(), 1, events.size());
            assertTrue(events.get(0), events.get(0).contains("authentication.local.username.policy"));
            assertTrue(events.get(0), events.get(0).contains("preserved is used"));
            // the value is written on one line
            assertFalse(events.get(0), events.get(0).contains("map\nped"));
        } finally {
            appender.detach();
        }
    }
}

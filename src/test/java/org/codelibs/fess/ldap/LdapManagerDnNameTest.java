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
package org.codelibs.fess.ldap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import javax.naming.Context;
import javax.naming.directory.BasicAttribute;
import javax.naming.directory.BasicAttributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.ModificationItem;

import org.codelibs.fess.exception.LdapOperationException;
import org.codelibs.fess.helper.SystemHelper;
import org.apache.logging.log4j.Level;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.unit.LogCapturingAppender;
import org.codelibs.fess.unit.UnitFessTestCase;
import org.codelibs.fess.util.ComponentUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Tests the DN that reaches the directory. It is checked on the wire, through the JDK LDAP provider,
 * because the provider reads a DN given as a String as a JNDI composite name and rewrites it.
 */
public class LdapManagerDnNameTest extends UnitFessTestCase {

    /** DNs of roles named a/b and a"b as Fess escapes them, a literal backslash, an escaped comma and a "/" in an OU. */
    private static final List<String> DNS = List.of("cn=a/b,ou=Role,dc=example,dc=com", "cn=a\\\"b,ou=Role,dc=example,dc=com",
            "cn=a\\\\b,ou=Role,dc=example,dc=com", "cn=sales\\,emea,ou=Role,dc=example,dc=com", "cn=plain,ou=a/b,dc=example,dc=com");

    @Override
    protected void setUp(final TestInfo testInfo) throws Exception {
        super.setUp(testInfo);
        ComponentUtil.register(new SystemHelper(), "systemHelper");
    }

    @Test
    public void test_insert_sendsTheWholeDn() throws Exception {
        assertDnsSent("add", (ldapManager, dn, env) -> {
            final BasicAttributes entry = new BasicAttributes();
            entry.put(new BasicAttribute("objectClass", "organizationalRole"));
            ldapManager.insert(dn, entry, env);
        });
    }

    @Test
    public void test_delete_sendsTheWholeDn() throws Exception {
        assertDnsSent("delete", (ldapManager, dn, env) -> ldapManager.delete(dn, env));
    }

    @Test
    public void test_modify_sendsTheWholeDn() throws Exception {
        assertDnsSent("modify", (ldapManager, dn, env) -> {
            final List<ModificationItem> modifyList = new ArrayList<>();
            modifyList.add(new ModificationItem(DirContext.REMOVE_ATTRIBUTE, new BasicAttribute("member", "uid=u,dc=example,dc=com")));
            ldapManager.modify(dn, modifyList, env);
        });
    }

    @Test
    public void test_search_sendsTheWholeBaseDn() throws Exception {
        assertDnsSent("search", (ldapManager, dn, env) -> ldapManager.search(dn, "(cn=a)", null, env, result -> {}));
    }

    @Test
    public void test_search_sendsAnEmptyBaseDn() throws Exception {
        try (RecordingLdapServer server = new RecordingLdapServer()) {
            newLdapManager().search("", "(cn=a)", null, server::env, result -> {});

            assertEquals(List.of("search "), server.requests);
        }
    }

    @Test
    public void test_changePassword_readsTheEntryThatItWrites() throws Exception {
        final String dn = "uid=taro,ou=People,dc=example,dc=com";
        try (RecordingLdapServer server = new RecordingLdapServer()) {
            server.entryDn = dn;

            assertTrue(newAdminLdapManager(server).changePassword("taro", "secret"));
            assertEquals(List.of("search " + dn, "modify " + dn), server.requests);
        }
    }

    @Test
    public void test_changePassword_writesNothingWithoutThatEntry() throws Exception {
        try (RecordingLdapServer server = new RecordingLdapServer()) {
            final LdapManager ldapManager = newAdminLdapManager(server);

            Assertions.assertThrows(LdapOperationException.class, () -> ldapManager.changePassword("taro", "secret"));
            assertEquals(List.of("search uid=taro,ou=People,dc=example,dc=com"), server.requests);
        }
    }

    @Test
    public void test_delete_warnsOfAnEntryThatStays() throws Exception {
        final String dn = "uid=taro,ou=Sales,ou=People,dc=example,dc=com";

        final List<String> warnings = deleteUser(dn);

        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains(dn), warnings.get(0));
    }

    @Test
    public void test_delete_doesNotWarnWhenTheEntryIsDeleted() throws Exception {
        assertEquals(List.of(), deleteUser("uid=taro,ou=People,dc=example,dc=com"));
    }

    /** Deletes the user "taro", whose entry is at {@code entryDn}, and returns the warnings. */
    private List<String> deleteUser(final String entryDn) throws IOException {
        final User user = new User();
        user.setName("taro");
        user.setGroups(new String[0]);
        user.setRoles(new String[0]);
        final LogCapturingAppender logs = LogCapturingAppender.attach(LdapManager.class);
        try (RecordingLdapServer server = new RecordingLdapServer()) {
            server.entryDn = entryDn;

            newAdminLdapManager(server).delete(user);

            assertEquals(List.of("search ou=People,dc=example,dc=com", "delete uid=taro,ou=People,dc=example,dc=com",
                    "search ou=People,dc=example,dc=com"), server.requests);
            return logs.messagesOnThisThreadAt(Level.WARN);
        } finally {
            logs.detach();
        }
    }

    private LdapManager newAdminLdapManager(final RecordingLdapServer server) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final LdapManager ldapManager = new LdapManager() {
            @Override
            protected Hashtable<String, String> createAdminEnv() {
                return server.env();
            }
        };
        ldapManager.fessConfig = new FessConfig.SimpleImpl() {
            private static final long serialVersionUID = 1L;

            @Override
            public String get(final String key) {
                return fessConfig.get(key);
            }

            @Override
            public Integer getAsInteger(final String key) {
                return fessConfig.getAsInteger(key);
            }

            @Override
            public boolean isLdapAdminEnabled(final String username) {
                return true;
            }

            @Override
            public String getLdapAdminUserFilter() {
                return "uid=%s";
            }

            @Override
            public String getLdapAdminUserBaseDn() {
                return "ou=People,dc=example,dc=com";
            }
        };
        return ldapManager;
    }

    private interface Operation {
        void apply(LdapManager ldapManager, String dn, Supplier<Hashtable<String, String>> env);
    }

    private void assertDnsSent(final String type, final Operation operation) throws IOException {
        try (RecordingLdapServer server = new RecordingLdapServer()) {
            final LdapManager ldapManager = newLdapManager();
            for (final String dn : DNS) {
                try {
                    operation.apply(ldapManager, dn, server::env);
                } catch (final RuntimeException e) {
                    server.requests.add("failed " + dn);
                }
            }

            assertEquals(DNS.stream().map(dn -> type + " " + dn).toList(), server.requests);
        }
    }

    private LdapManager newLdapManager() {
        final LdapManager ldapManager = new LdapManager();
        ldapManager.fessConfig = ComponentUtil.getFessConfig();
        return ldapManager;
    }

    /**
     * Just enough of an LDAP server, on the loopback interface, to answer a request with success and
     * keep the DN it named.
     */
    private static final class RecordingLdapServer implements AutoCloseable {
        final List<String> requests = new CopyOnWriteArrayList<>();

        /** The DN of the entry that a search finds; null when it finds none. */
        volatile String entryDn;

        private final ServerSocket serverSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());

        RecordingLdapServer() throws IOException {
            start(this::serve, "recording-ldap-server");
        }

        Hashtable<String, String> env() {
            final Hashtable<String, String> env = new Hashtable<>();
            env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
            env.put(Context.PROVIDER_URL, "ldap://127.0.0.1:" + serverSocket.getLocalPort());
            env.put("com.sun.jndi.ldap.connect.timeout", "5000");
            env.put("com.sun.jndi.ldap.read.timeout", "5000");
            return env;
        }

        private void serve() {
            while (!serverSocket.isClosed()) {
                try {
                    final Socket socket = serverSocket.accept();
                    start(() -> serve(socket), "recording-ldap-connection");
                } catch (final IOException e) {
                    // closed by close()
                }
            }
        }

        private void serve(final Socket socket) {
            try (socket) {
                answer(new DataInputStream(socket.getInputStream()), socket.getOutputStream());
            } catch (final IOException e) {
                // closed by the client
            }
        }

        private static void start(final Runnable task, final String name) {
            final Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            thread.start();
        }

        /** Reads LDAPMessage elements (RFC 4511) and answers each with success until the client unbinds. */
        private void answer(final DataInputStream in, final OutputStream out) throws IOException {
            while (in.read() == 0x30) {
                final DataInputStream message = new DataInputStream(new ByteArrayInputStream(in.readNBytes(readLength(in))));
                message.read(); // INTEGER tag of the message ID
                final byte[] messageId = message.readNBytes(readLength(message));
                final int operation = message.read();
                final byte[] body = message.readNBytes(readLength(message));
                switch (operation) {
                case 0x60 -> respond(out, messageId, 0x61); // bind
                case 0x63 -> { // search: answered with the entry, if one is set
                    requests.add("search " + firstString(body));
                    if (entryDn != null) {
                        respondEntry(out, messageId, entryDn);
                    }
                    respond(out, messageId, 0x65);
                }
                case 0x66 -> {
                    requests.add("modify " + firstString(body));
                    respond(out, messageId, 0x67);
                }
                case 0x68 -> {
                    requests.add("add " + firstString(body));
                    respond(out, messageId, 0x69);
                }
                case 0x4a -> { // delete: the body is the DN itself
                    final String dn = new String(body, StandardCharsets.UTF_8);
                    requests.add("delete " + dn);
                    if (dn.equals(entryDn)) {
                        entryDn = null;
                    }
                    respond(out, messageId, 0x6b);
                }
                case 0x42 -> {
                    return; // unbind
                }
                default -> throw new IOException("Unexpected operation: " + operation);
                }
            }
        }

        private static String firstString(final byte[] body) throws IOException {
            final DataInputStream in = new DataInputStream(new ByteArrayInputStream(body));
            in.read(); // OCTET STRING tag
            return new String(in.readNBytes(readLength(in)), StandardCharsets.UTF_8);
        }

        private static int readLength(final DataInputStream in) throws IOException {
            final int first = in.readUnsignedByte();
            if (first < 0x80) {
                return first;
            }
            int length = 0;
            for (int i = 0; i < (first & 0x7f); i++) {
                length = (length << 8) | in.readUnsignedByte();
            }
            return length;
        }

        /** Writes a SearchResultEntry without attributes. The DN is shorter than 100 bytes. */
        private static void respondEntry(final OutputStream out, final byte[] messageId, final String dn) throws IOException {
            final byte[] name = dn.getBytes(StandardCharsets.UTF_8);
            final ByteArrayOutputStream message = new ByteArrayOutputStream();
            message.write(0x02);
            message.write(messageId.length);
            message.write(messageId);
            message.write(new byte[] { 0x64, (byte) (name.length + 4), 0x04, (byte) name.length });
            message.write(name);
            message.write(new byte[] { 0x30, 0 });
            out.write(0x30);
            out.write(message.size());
            message.writeTo(out);
            out.flush();
        }

        private static void respond(final OutputStream out, final byte[] messageId, final int operation) throws IOException {
            final ByteArrayOutputStream message = new ByteArrayOutputStream();
            message.write(0x02);
            message.write(messageId.length);
            message.write(messageId);
            // LDAPResult: resultCode success, empty matchedDN and diagnosticMessage
            message.write(new byte[] { (byte) operation, 7, 0x0a, 1, 0, 0x04, 0, 0x04, 0 });
            out.write(0x30);
            out.write(message.size());
            out.write(message.toByteArray());
            out.flush();
        }

        @Override
        public void close() throws IOException {
            serverSocket.close();
        }
    }
}

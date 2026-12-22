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
package org.codelibs.fess.tomcat.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.apache.catalina.Session;
import org.apache.catalina.core.StandardContext;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.util.StandardSessionIdGenerator;
import org.codelibs.fess.session.SessionStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class FessSessionManagerTest {

    private final Tomcat tomcat = new Tomcat();

    private File baseDir;

    private int nodes;

    @BeforeEach
    public void setUp() throws Exception {
        baseDir = Files.createTempDirectory("fess-session-test").toFile();
        tomcat.setBaseDir(baseDir.getAbsolutePath());
    }

    @AfterEach
    public void tearDown() {
        baseDir.delete();
    }

    private FessSessionManager newManager(final FakeSessionStore store) {
        final StandardContext context = (StandardContext) tomcat.addContext("/node" + nodes++, baseDir.getAbsolutePath());
        final FessSessionManager manager = new FessSessionManager();
        manager.setSessionIdGenerator(new StandardSessionIdGenerator());
        context.setManager(manager);
        if (store != null) {
            context.getServletContext().setAttribute(FessSessionManager.BRIDGE_ATTRIBUTE, store.bridge());
        }
        return manager;
    }

    /** Runs the way the valve does around one request: touches the session, then saves. */
    private FessSession request(final FessSessionManager manager, final String id, final boolean create,
            final java.util.function.Consumer<FessSession> body) throws Exception {
        assertTrue(manager.beginRequest());
        try {
            Session session = id != null ? manager.findSession(id) : null;
            if (session != null && !session.isValid()) {
                session = null;
            }
            if (session == null && create) {
                session = manager.createSession(id);
            }
            if (session == null) {
                return null;
            }
            session.access();
            if (body != null) {
                body.accept((FessSession) session);
            }
            return (FessSession) session;
        } finally {
            manager.endRequest();
        }
    }

    @Test
    public void test_createEmptySession_isFessSession() {
        assertInstanceOf(FessSession.class, newManager(null).createEmptySession());
    }

    @Test
    public void test_withoutBridge_behavesAsMemory() throws Exception {
        final FessSessionManager manager = newManager(null);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        assertSame(session, manager.findSession(session.getId()));
        assertNull(manager.findSession("unknown"));
    }

    @Test
    public void test_newSession_isSavedAtEndOfRequest() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        assertEquals(1, store.docs.size());
        assertTrue(store.docs.containsKey(session.getId()));
        assertNotNull(session.getDigest());
        assertTrue(session.getPersistedAt() > 0);
    }

    @Test
    public void test_sessionNotTouched_isNotSaved() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, null);
        store.calls.clear();
        assertTrue(manager.beginRequest());
        manager.endRequest();
        assertTrue(store.calls.isEmpty());
        assertNotNull(session);
    }

    @Test
    public void test_unchangedSession_isNotWritten() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        assertEquals(1, store.fullWrites);
        request(manager, session.getId(), false, null);
        request(manager, session.getId(), false, null);
        assertEquals(1, store.fullWrites);
        assertEquals(0, store.touches);
    }

    @Test
    public void test_unchangedSession_isLoadedWithoutAttributes() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        request(manager, session.getId(), false, null);
        assertEquals(1, store.unchangedLoads);
        assertEquals("v", session.getAttribute("k"));
        // another node holds no copy, so it reads the attributes
        final FessSessionManager other = newManager(store);
        final FessSession onOther = request(other, session.getId(), false, null);
        assertEquals("v", onOther.getAttribute("k"));
        assertEquals(1, store.unchangedLoads);
        // a change on the other node reaches the first one with the attributes
        request(other, session.getId(), false, s -> s.setAttribute("k", "w"));
        assertEquals("w", request(manager, session.getId(), false, null).getAttribute("k"));
    }

    @Test
    public void test_lookupsInOneRequest_readTheStoreOnce() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        store.calls.clear();

        assertTrue(manager.beginRequest());
        try {
            assertSame(session, manager.findSession(session.getId()));
            assertSame(session, manager.findSession(session.getId()));
            assertNull(manager.findSession("unknown"));
            assertNull(manager.findSession("unknown"));
            // a session created under the id that was missing is found
            final Session created = manager.createSession("unknown");
            assertSame(created, manager.findSession("unknown"));
        } finally {
            manager.endRequest();
        }
        assertEquals(2, store.calls.stream().filter("load"::equals).count());

        // a lookup remembered under an id that the session no longer has is not answered with that session
        assertTrue(manager.beginRequest());
        try {
            final String oldId = session.getId();
            assertSame(session, manager.findSession(oldId));
            manager.rotateSessionId(session);
            assertNull(manager.findSession(oldId));
        } finally {
            manager.endRequest();
        }

        // the next request reads again
        store.calls.clear();
        assertNotNull(request(manager, session.getId(), false, null));
        assertEquals(1, store.calls.stream().filter("load"::equals).count());
    }

    @Test
    public void test_unchangedSession_isTouchedAfterInterval() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        store.touchIntervalMs = 0L;
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        request(manager, session.getId(), false, null);
        assertEquals(1, store.fullWrites);
        assertEquals(1, store.touches);
    }

    @Test
    public void test_changedSession_isWritten() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        request(manager, session.getId(), false, s -> s.setAttribute("k", "w"));
        assertEquals(2, store.fullWrites);
        assertEquals("w", ((java.util.Map<?, ?>) store.docs.get(session.getId()).get("attributes")).get("k"));
    }

    @Test
    public void test_otherNode_touchesSessionStoredLongAgo() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", "alice"));
        // the last write is older than the touch interval, and the expiry has not passed yet
        store.docs.get(onA.getId()).put("lastAccessedTime", System.currentTimeMillis() - 2 * store.touchIntervalMs);

        final FessSession onB = request(nodeB, onA.getId(), false, null);

        assertNotNull(onB);
        assertEquals(1, store.touches);
    }

    @Test
    public void test_otherNode_loadsSessionAndSharesChanges() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", "alice"));

        final FessSession onB = request(nodeB, onA.getId(), false, null);
        assertNotNull(onB);
        assertNotSame(onA, onB);
        assertEquals("alice", onB.getAttribute("user"));
        assertFalse(onB.isNew());
        assertEquals(onA.getCreationTimeInternal(), onB.getCreationTimeInternal());
        assertEquals(onA.getMaxInactiveInterval(), onB.getMaxInactiveInterval());

        request(nodeB, onA.getId(), false, s -> s.setAttribute("flash", "hello"));
        request(nodeB, onA.getId(), false, s -> s.removeAttribute("user"));

        final FessSession again = request(nodeA, onA.getId(), false, null);
        assertSame(onA, again, "the local session object must be updated in place, not replaced");
        assertEquals("hello", again.getAttribute("flash"));
        assertNull(again.getAttribute("user"));
    }

    @Test
    public void test_skippedAttribute_survivesApplyFromOtherNode() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> {
            s.setAttribute("user", "alice");
            s.setAttribute("skipPassword", "plain");
        });
        assertEquals(java.util.Set.of("skipPassword"), onA.getSkippedNames());
        assertFalse(((java.util.Map<?, ?>) store.docs.get(onA.getId()).get("attributes")).containsKey("skipPassword"));

        // another node changes the shared content, which A applies in place
        request(nodeB, onA.getId(), false, s -> s.setAttribute("flash", "hello"));
        final FessSession again = request(nodeA, onA.getId(), false, null);
        assertSame(onA, again);
        assertEquals("hello", again.getAttribute("flash"));
        assertEquals("plain", again.getAttribute("skipPassword"), "a skipped attribute is not removed by the apply");
        assertNull(nodeB.findSession(onA.getId()).getSession().getAttribute("skipPassword"));
    }

    @Test
    public void test_skippedAttribute_isNotOverwrittenByStoreValue() {
        final FessSession session = (FessSession) newManager(null).createEmptySession();
        session.setValid(true);
        session.setAttribute("skipPassword", "local");
        session.setSkippedNames(java.util.Set.of("skipPassword"));
        session.applyStoreState(1L, 2L, 30, "d", java.util.Map.of("skipPassword", "remote", "x", "y"));
        assertEquals("local", session.getAttribute("skipPassword"));
        assertEquals("y", session.getAttribute("x"));
    }

    @Test
    public void test_syncedAttributeRemovedOnOtherNode_isRemovedLocally() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> {
            s.setAttribute("user", "alice");
            s.setAttribute("flash", "hello");
            s.setAttribute("skipPassword", "plain");
        });
        request(nodeB, onA.getId(), false, s -> s.removeAttribute("flash"));
        final FessSession again = request(nodeA, onA.getId(), false, null);
        assertNull(again.getAttribute("flash"));
        assertEquals("alice", again.getAttribute("user"));
        assertEquals("plain", again.getAttribute("skipPassword"));
    }

    @Test
    public void test_regenerateSessionId_invalidatesOldAndSavesAllAttributesUnderNewId() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession old = request(manager, null, true, s -> s.setAttribute("user", "alice"));
        final String oldId = old.getId();
        final FessSession[] fresh = new FessSession[1];
        assertTrue(manager.beginRequest());
        try {
            // what SimpleSessionManager.regenerateSessionId does: invalidate, create a new session, copy the attributes back
            old.access();
            old.invalidate();
            fresh[0] = (FessSession) manager.createSession(null);
            fresh[0].access();
            fresh[0].setAttribute("user", "alice");
            fresh[0].setAttribute("flash", "hello");
        } finally {
            manager.endRequest();
        }
        assertNotEquals(oldId, fresh[0].getId());
        assertFalse(store.docs.containsKey(oldId));
        assertEquals(1, store.docs.size());
        assertEquals("hello", ((java.util.Map<?, ?>) store.docs.get(fresh[0].getId()).get("attributes")).get("flash"));
    }

    @Test
    public void test_unknownSession_isNull() throws Exception {
        assertNull(newManager(new FakeSessionStore()).findSession("nope"));
    }

    @Test
    public void test_invalidate_deletesFromStoreAndLogsOutOtherNode() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", "alice"));
        final FessSession onB = request(nodeB, onA.getId(), false, null);

        onB.invalidate();
        assertTrue(store.docs.isEmpty());

        // node A still has the session in memory but the store dropped it: it must not stay logged in
        assertNull(nodeA.findSession(onA.getId()));
        assertFalse(onA.isValid());
        assertNull(nodeA.findSession(onA.getId()));
    }

    @Test
    public void test_invalidateWhileStoreRejectsDelete_isNotBroughtBackOnThisNode() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("user", "alice"));
        final String id = session.getId();

        store.down = true;
        session.invalidate();
        store.down = false;
        // the document is still there, because the delete failed
        assertTrue(store.docs.containsKey(id));

        // the store is back, and the cookie of the logged-out session must not rebuild it
        assertNull(manager.findSession(id));
        assertNull(request(manager, id, false, null));
    }

    @Test
    public void test_invalidate_withWorkingStore_doesNotRefuseTheIdAfterwards() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("user", "alice"));
        session.invalidate();
        assertTrue(store.docs.isEmpty());
        assertTrue(manager.revokedIds.isEmpty());
    }

    @Test
    public void test_localExpiry_doesNotDeleteFromStore() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        session.expire();
        assertEquals(1, store.docs.size());
        assertEquals(0, store.count("delete"));
        assertEquals(0, manager.findSessions().length);
    }

    @Test
    public void test_staleLocalSession_isRenewedByStore() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("k", "v"));
        final long old = System.currentTimeMillis() - 10_000L;
        // the store says another node used the session just now
        store.docs.get(onA.getId()).put("lastAccessedTime", System.currentTimeMillis());
        onA.setMaxInactiveInterval(5);
        onA.setPersistedAt(old);
        final FessSession found = (FessSession) nodeA.findSession(onA.getId());
        assertSame(onA, found);
        assertTrue(onA.getLastAccessedTimeInternal() >= System.currentTimeMillis() - 1000L);
        assertEquals(1800, onA.getMaxInactiveInterval(), "maxInactiveInterval comes from the store");
    }

    @Test
    public void test_changeSessionId_deletesOldAndWritesNew() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        final String oldId = session.getId();
        assertTrue(manager.beginRequest());
        final String newId;
        try {
            session.access();
            newId = manager.rotateSessionId(session);
        } finally {
            manager.endRequest();
        }
        assertNotEquals(oldId, newId);
        assertFalse(store.docs.containsKey(oldId));
        assertTrue(store.docs.containsKey(newId));
        assertNotNull(session.getDigest());
        assertTrue(session.isValid(), "the new id is created in the store, not rejected as gone");
        assertEquals(0, store.gones);
    }

    @Test
    public void test_changeSessionId_waitsForAWriteOfTheOldIdAndTheNewIdIsWrittenAfterIt() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v1"));
        final String oldId = session.getId();

        // a write that has read the old id waits in the store while the login rotates the id
        final java.util.concurrent.CountDownLatch inSave = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        // the manager keeps the map it was given, so the operation is replaced in that map
        @SuppressWarnings("unchecked")
        final java.util.Map<String, java.util.function.Function<java.util.Map<String, Object>, Object>> bridge =
                (java.util.Map<String, java.util.function.Function<java.util.Map<String, Object>, Object>>) manager.getContext()
                        .getServletContext()
                        .getAttribute(FessSessionManager.BRIDGE_ATTRIBUTE);
        final java.util.function.Function<java.util.Map<String, Object>, Object> save = bridge.get(FessSessionManager.OP_SAVE);
        bridge.put(FessSessionManager.OP_SAVE, args -> {
            inSave.countDown();
            try {
                release.await(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return save.apply(args);
        });
        session.setAttribute("k", "v2");

        final Thread writer = new Thread(() -> manager.persist(session));
        writer.start();
        assertTrue(inSave.await(10, java.util.concurrent.TimeUnit.SECONDS));
        final java.util.concurrent.atomic.AtomicReference<String> rotated = new java.util.concurrent.atomic.AtomicReference<>();
        final Thread rotation = new Thread(() -> rotated.set(manager.rotateSessionId(session)));
        rotation.start();
        rotation.join(500L);
        assertTrue(rotation.isAlive(), "the id was changed while a write under the old id was in progress");

        release.countDown();
        writer.join(10_000L);
        rotation.join(10_000L);
        final String newId = rotated.get();
        assertNotEquals(oldId, newId);
        assertFalse(store.docs.containsKey(oldId), "the old document is gone and is not written again");
        manager.persist(session);
        assertTrue(store.docs.containsKey(newId));
        assertTrue(session.isValid(), "the renamed session is not expired as gone");
        assertEquals(0, store.gones);
    }

    @Test
    public void test_changeSessionId_resetsPersistedAt() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        assertTrue(session.getPersistedAt() > 0);

        manager.rotateSessionId(session);

        assertEquals(0L, session.getPersistedAt());
        assertNull(session.getDigest());
    }

    @Test
    public void test_sessionDeletedWhileInFlight_isExpiredLocallyAndNotRecreated() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", "alice"));
        final String id = onA.getId();

        // the changed content is saved at the end of a request that outlives the logout on another node
        final FessSession inFlight = request(nodeA, id, false, s -> {
            store.docs.remove(id);
            s.setAttribute("user", "bob");
        });

        assertNotNull(inFlight);
        assertEquals(1, store.gones);
        assertTrue(store.docs.isEmpty(), "a deleted session must not be written again");
        assertFalse(inFlight.isValid());
        assertEquals(0, store.count("delete"), "the local expiry does not delete from the store");
        assertEquals(0, nodeA.findSessions().length);
        assertNull(nodeA.findSession(id));
    }

    @Test
    public void test_sessionDeletedWhileInFlight_touchPathIsExpiredLocallyAndNotRecreated() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        store.touchIntervalMs = 0L;
        final FessSessionManager nodeA = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", "alice"));
        final String id = onA.getId();

        final FessSession inFlight = request(nodeA, id, false, s -> store.docs.remove(id));

        assertEquals(1, store.gones);
        assertTrue(store.docs.isEmpty());
        assertFalse(inFlight.isValid());
        assertNull(nodeA.findSession(id));
    }

    @Test
    public void test_goneSession_isNotSavedAgain() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", "alice"));
        final String id = onA.getId();
        request(nodeA, id, false, s -> {
            store.docs.remove(id);
            s.setAttribute("user", "bob");
        });
        store.calls.clear();

        // an old request still holding the expired session ends: nothing is written
        assertTrue(nodeA.beginRequest());
        try {
            onA.access();
        } finally {
            nodeA.endRequest();
        }

        assertEquals(0, store.count("save"));
        assertTrue(store.docs.isEmpty());
    }

    @Test
    public void test_loadFailure_keepsLocalSessionAndStopsWriting() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        store.down = true;
        final int savesBefore = store.count("save");
        final FessSession again = request(manager, session.getId(), false, s -> s.setAttribute("k", "changed"));
        assertSame(session, again);
        assertTrue(again.isDoNotPersist());
        assertEquals("changed", again.getAttribute("k"));
        assertEquals(savesBefore, store.count("save"));

        store.down = false;
        request(manager, session.getId(), false, null);
        assertFalse(session.isDoNotPersist(), "a successful load re-enables writing");
    }

    @Test
    public void test_loadFailureWithoutLocalSession_reusedIdIsNotWritten() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", "alice"));
        final String savedDigest = (String) store.docs.get(onA.getId()).get("digest");

        store.down = true;
        assertNull(nodeB.findSession(onA.getId()));
        // Tomcat re-creates the session under the requested id; it must not overwrite the stored one
        final int savesBefore = store.count("save");
        final FessSession reused = request(nodeB, onA.getId(), true, s -> s.setAttribute("user", "nobody"));
        assertTrue(reused.isDoNotPersist());
        assertEquals(savesBefore, store.count("save"));
        assertEquals(savedDigest, store.docs.get(onA.getId()).get("digest"));

        // once the store is readable again the session adopts what is stored
        store.down = false;
        final FessSession recovered = request(nodeB, onA.getId(), false, null);
        assertSame(reused, recovered);
        assertFalse(recovered.isDoNotPersist());
        assertEquals("alice", recovered.getAttribute("user"));
    }

    @Test
    public void test_loadFailure_isReportedForTheRequestOnly() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        store.down = true;
        assertTrue(manager.beginRequest());
        assertNull(manager.findSession("asked"));
        assertTrue(manager.isUnread("asked"));
        assertFalse(manager.isUnread("other"));
        assertFalse(manager.isUnread(null));
        manager.endRequest();
        assertFalse(manager.isUnread("asked"));

        // outside a request nothing is remembered
        assertNull(manager.findSession("asked"));
        assertFalse(manager.isUnread("asked"));
    }

    @Test
    public void test_endUnread_endsTheStoredSessionThatCouldNotBeRead() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final String readable = request(nodeA, null, true, s -> s.setAttribute("user", "alice")).getId();
        final String unread = request(nodeA, null, true, s -> s.setAttribute("user", "bob")).getId();

        assertTrue(nodeB.beginRequest());
        store.down = true;
        assertNull(nodeB.findSession(unread));
        store.down = false;
        // only the session this request could not read is ended
        nodeB.endUnread(readable);
        nodeB.endUnread(unread);
        nodeB.endRequest();

        assertTrue(store.docs.containsKey(readable));
        assertFalse(store.docs.containsKey(unread));
        assertNull(request(nodeA, unread, false, null));
    }

    @Test
    public void test_endUnread_whileTheStoreIsStillDown_refusesTheSessionHere() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final String id = request(nodeA, null, true, s -> s.setAttribute("user", "alice")).getId();

        assertTrue(nodeB.beginRequest());
        store.down = true;
        assertNull(nodeB.findSession(id));
        nodeB.endUnread(id);
        nodeB.endRequest();

        store.down = false;
        assertNull(request(nodeB, id, false, null));
    }

    @Test
    public void test_endUnread_doesNotPushOutTheSessionsRefusedForALogout() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        manager.revokedIds.add("logged-out");
        store.down = true;
        for (int i = 0; i <= FessSessionManager.DO_NOT_PERSIST_LIMIT; i++) {
            assertTrue(manager.beginRequest());
            assertNull(manager.findSession("id" + i));
            manager.endUnread("id" + i);
            manager.endRequest();
        }
        assertTrue(manager.revokedIds.contains("logged-out"));
        assertEquals(FessSessionManager.DO_NOT_PERSIST_LIMIT, manager.endedUnreadIds.size());
    }

    @Test
    public void test_keptUnread_endsOnceTheReadsKeepFailing() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        store.down = true;
        assertTrue(manager.beginRequest());
        assertNull(manager.findSession("asked"));
        assertTrue(manager.isKeptUnread("asked"));
        assertFalse(manager.isKeptUnread("other"));
        // once the reads have failed for longer than the limit, the client gets a cookie again
        manager.keepUnreadCookieMillis = 0L;
        assertFalse(manager.isKeptUnread("asked"));
        // and a logout still ends the stored session
        assertTrue(manager.isUnread("asked"));
        manager.endRequest();
    }

    @Test
    public void test_keptUnread_countsFromTheFirstFailureSinceTheLastRead() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        store.down = true;
        assertTrue(manager.beginRequest());
        assertNull(manager.findSession("asked"));
        manager.endRequest();
        manager.unreadSince.put("asked", 1L);
        assertTrue(manager.beginRequest());
        assertNull(manager.findSession("asked"));
        assertFalse(manager.isKeptUnread("asked"));
        manager.endRequest();

        store.down = false;
        assertTrue(manager.beginRequest());
        assertNull(manager.findSession("asked"));
        manager.endRequest();
        assertFalse(manager.unreadSince.containsKey("asked"));
    }

    @Test
    public void test_endUnreadAttribute_isTheOneTheWebApplicationReads() {
        assertEquals(SessionStore.END_UNREAD_ATTRIBUTE, FessSessionManager.END_UNREAD_ATTRIBUTE);
    }

    @Test
    public void test_saveFailure_isSwallowed() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        store.down = true;
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v"));
        assertNotNull(session);
        assertNull(session.getDigest());
    }

    @Test
    public void test_processExpires_purgesStore() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        request(manager, null, true, s -> s.setAttribute("k", "v"));
        final java.util.Map<String, Object> expired = new java.util.HashMap<>(store.docs.values().iterator().next());
        expired.put("expiredTime", 1L);
        store.docs.put("old", expired);
        manager.processExpires();
        assertEquals(1, store.purges);
        assertFalse(store.docs.containsKey("old"));
        assertEquals(1, store.docs.size());
    }

    @Test
    public void test_purgeFailure_isSwallowed() {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        store.down = true;
        manager.processExpires();
    }

    @Test
    public void test_doNotPersistIds_isBounded() {
        final FessSessionManager manager = newManager(null);
        final List<String> ids = new ArrayList<>();
        for (int i = 0; i < FessSessionManager.DO_NOT_PERSIST_LIMIT + 10; i++) {
            ids.add("id" + i);
            manager.doNotPersistIds.add("id" + i);
        }
        assertEquals(FessSessionManager.DO_NOT_PERSIST_LIMIT, manager.doNotPersistIds.size());
        assertFalse(manager.doNotPersistIds.contains("id0"));
    }

    @Test
    public void test_loadAndUnload_areNoOps() throws Exception {
        final FessSessionManager manager = newManager(null);
        manager.load();
        manager.unload();
    }

    @Test
    public void test_persistHolding_savesTheSessionThatHoldsTheChangedObject_withoutARequest() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        // a mutable value that a session holds and that something other than a request changes; its text is its content
        final java.util.concurrent.atomic.AtomicReference<String> user = new java.util.concurrent.atomic.AtomicReference<>("PENDING");
        final FessSession holder = request(manager, null, true, s -> s.setAttribute("user", user));
        final FessSession other = request(manager, null, true, s -> s.setAttribute("user", "someone else"));
        assertTrue(String.valueOf(store.docs.get(holder.getId()).get("digest")).contains("PENDING"));

        user.set("RESOLVED");
        // the end of a request is the only save: without help, the store keeps the old content
        assertTrue(String.valueOf(store.docs.get(holder.getId()).get("digest")).contains("PENDING"));

        store.calls.clear();
        manager.persistHolding(value -> value == user);

        // only the session that holds it is written, and the store now has the new content
        assertEquals(1, store.count("save"));
        assertTrue(String.valueOf(store.docs.get(holder.getId()).get("digest")).contains("RESOLVED"));
        assertTrue(String.valueOf(store.docs.get(other.getId()).get("digest")).contains("someone else"));
    }

    @Test
    public void test_persistHolding_withoutBridgeOrMatch_doesNothing() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        request(manager, null, true, s -> s.setAttribute("user", "alice"));
        store.calls.clear();
        manager.persistHolding(value -> "bob".equals(value));
        assertTrue(store.calls.isEmpty());

        final FessSessionManager memory = newManager(null);
        request(memory, null, true, s -> s.setAttribute("user", "alice"));
        memory.persistHolding(value -> "alice".equals(value));
    }

    @Test
    public void test_persistHolding_survivesAFailingStoreAndPredicate() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        request(manager, null, true, s -> s.setAttribute("user", "alice"));
        request(manager, null, true, s -> s.setAttribute("user", "bob"));
        // a predicate that throws for one session must not stop the others
        final java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();
        manager.persistHolding(value -> {
            asked.incrementAndGet();
            throw new IllegalStateException("broken predicate");
        });
        assertEquals(2, asked.get());

        store.down = true;
        manager.persistHolding(value -> true);
    }

    @Test
    public void test_persist_doesNotInterleaveTheWritesOfOneSession() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v1"));

        // the first write waits in the store; a second one for the same session must not start (and snapshot) before it ends
        final java.util.concurrent.CountDownLatch inSave = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.atomic.AtomicInteger saves = new java.util.concurrent.atomic.AtomicInteger();
        final java.util.Map<String, java.util.function.Function<java.util.Map<String, Object>, Object>> bridge = store.bridge();
        final java.util.function.Function<java.util.Map<String, Object>, Object> save = bridge.get(FessSessionManager.OP_SAVE);
        bridge.put(FessSessionManager.OP_SAVE, args -> {
            if (saves.incrementAndGet() == 1) {
                inSave.countDown();
                try {
                    release.await(10, java.util.concurrent.TimeUnit.SECONDS);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return save.apply(args);
        });
        final FessSessionManager slow = newManager(null);
        final org.apache.catalina.Context context = slow.getContext();
        context.getServletContext().setAttribute(FessSessionManager.BRIDGE_ATTRIBUTE, bridge);
        final FessSession local = (FessSession) slow.createSession(session.getId());
        local.setAttribute("k", "v2");

        final Thread first = new Thread(() -> slow.persist(local));
        first.start();
        assertTrue(inSave.await(10, java.util.concurrent.TimeUnit.SECONDS));
        final Thread second = new Thread(() -> slow.persist(local));
        second.start();
        second.join(500L);
        assertTrue(second.isAlive(), "the second write started while the first one was in progress");
        assertEquals(1, saves.get());

        release.countDown();
        first.join(10_000L);
        second.join(10_000L);
        assertEquals(2, saves.get());
    }

    @Test
    public void test_refresh_waitsForAWriteOfTheSameSession() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final FessSessionManager manager = newManager(store);
        final FessSession session = request(manager, null, true, s -> s.setAttribute("k", "v1"));

        // a state read before a write must not be applied after it: the read waits for the write that holds the lock
        final java.util.concurrent.CountDownLatch locked = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        final Thread writer = new Thread(() -> {
            synchronized (session.getPersistLock()) {
                locked.countDown();
                try {
                    release.await(10, java.util.concurrent.TimeUnit.SECONDS);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        writer.start();
        assertTrue(locked.await(10, java.util.concurrent.TimeUnit.SECONDS));
        final Thread reader = new Thread(() -> manager.refresh(session, store.bridge().get(FessSessionManager.OP_LOAD)));
        reader.start();
        reader.join(500L);
        assertTrue(reader.isAlive(), "the state was read while a write of the session was in progress");

        release.countDown();
        reader.join(10_000L);
        assertFalse(reader.isAlive());
        writer.join(10_000L);
    }

    private static final String[] DIRECT = { "1carol", "2A1" };

    private static final String[] FULL = { "1carol", "2A1", "2A0" };

    /** Makes the fake store keep and hand out copies of the users, as the real one does by serializing them. */
    private static void storeCopiesUsers(final FakeSessionStore store) {
        store.copier = v -> v instanceof final org.codelibs.fess.mylasta.action.FessUserBean bean
                && bean.getFessUser() instanceof final org.codelibs.fess.ldap.LdapUser u
                        ? new org.codelibs.fess.mylasta.action.FessUserBean(new org.codelibs.fess.ldap.LdapUser(u.getName(),
                                u.isNameFromProvider(), u.getResolvedPermissions().clone(), u.getPermissionState()))
                        : v;
        store.describer = v -> v instanceof final org.codelibs.fess.mylasta.action.FessUserBean bean
                && bean.getFessUser() instanceof final org.codelibs.fess.ldap.LdapUser u
                        ? u.getName() + "/" + u.getPermissionState() + "/" + String.join(",", u.getResolvedPermissions())
                        : String.valueOf(v);
    }

    private static org.codelibs.fess.ldap.LdapUser userOf(final FessSession session) {
        return (org.codelibs.fess.ldap.LdapUser) ((org.codelibs.fess.mylasta.action.FessUserBean) session.getAttribute("user"))
                .getFessUser();
    }

    /** The predicate of LdapManager#persistSession for the user whose nested groups were resolved. */
    private static java.util.function.Predicate<Object> holdsUserOf(final org.codelibs.fess.ldap.LdapUser resolved) {
        return v -> v instanceof final org.codelibs.fess.mylasta.action.FessUserBean bean
                && bean.getFessUser() instanceof final org.codelibs.fess.ldap.LdapUser held && held.takeResolutionOf(resolved);
    }

    @Test
    public void test_persistHolding_reachesTheCopyThatARefreshPutInPlaceOfTheUser() throws Exception {
        // the walk of node A runs while a request of the session on node B changes the store and a request on node A reads that
        final FakeSessionStore store = new FakeSessionStore();
        storeCopiesUsers(store);
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final org.codelibs.fess.ldap.LdapUser original =
                new org.codelibs.fess.ldap.LdapUser("carol", false, DIRECT, org.codelibs.fess.entity.FessUser.PermissionState.PENDING);
        final FessSession onA =
                request(nodeA, null, true, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(original)));
        final String id = onA.getId();

        request(nodeB, id, false, s -> s.setAttribute("seen", "on B"));
        request(nodeA, id, false, null);
        // the precondition of the case: the session of node A now holds a restored copy, and the walk will end in the original
        assertNotSame(original, userOf(onA));
        assertEquals("on B", onA.getAttribute("seen"));

        final org.codelibs.fess.ldap.LdapUser walked =
                new org.codelibs.fess.ldap.LdapUser("carol", false, FULL, org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED);
        nodeA.persistHolding(holdsUserOf(walked));

        // the other node reads the settled state
        final FessSession onB = request(nodeB, id, false, null);
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED, userOf(onB).getPermissionState());
        assertEquals(java.util.List.of(FULL), java.util.List.of(userOf(onB).getResolvedPermissions()));
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED, userOf(onA).getPermissionState());
    }

    @Test
    public void test_persistHolding_doesNotUndoAChangeThatAnotherNodeMadeMeanwhile() throws Exception {
        // node A last read the store before node B changed another attribute; the background write of node A must keep it
        final FakeSessionStore store = new FakeSessionStore();
        storeCopiesUsers(store);
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final org.codelibs.fess.ldap.LdapUser original =
                new org.codelibs.fess.ldap.LdapUser("carol", false, DIRECT, org.codelibs.fess.entity.FessUser.PermissionState.PENDING);
        final FessSession onA =
                request(nodeA, null, true, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(original)));
        final String id = onA.getId();
        request(nodeB, id, false, s -> s.setAttribute("seen", "on B"));
        assertNull(onA.getAttribute("seen"));

        final org.codelibs.fess.ldap.LdapUser walked =
                new org.codelibs.fess.ldap.LdapUser("carol", false, FULL, org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED);
        nodeA.persistHolding(holdsUserOf(walked));

        final FessSession onB = request(newManager(store), id, false, null);
        assertEquals("on B", onB.getAttribute("seen"));
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED, userOf(onB).getPermissionState());
        assertEquals(java.util.List.of(FULL), java.util.List.of(userOf(onB).getResolvedPermissions()));
    }

    @Test
    public void test_persistHolding_leavesAnotherUsersSessionAndAnIdleSessionAlone() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        storeCopiesUsers(store);
        final FessSessionManager manager = newManager(store);
        final FessSession dave = request(manager, null, true, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(
                new org.codelibs.fess.ldap.LdapUser("dave", false, DIRECT, org.codelibs.fess.entity.FessUser.PermissionState.PENDING))));
        final FessSession carol = request(manager, null, true,
                s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(new org.codelibs.fess.ldap.LdapUser("carol",
                        false, DIRECT, org.codelibs.fess.entity.FessUser.PermissionState.PENDING))));
        // idle past its timeout, not yet swept: a background save must not expire it
        carol.setMaxInactiveInterval(1);
        Thread.sleep(1_200L);
        store.calls.clear();

        manager.persistHolding(holdsUserOf(
                new org.codelibs.fess.ldap.LdapUser("carol", false, FULL, org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED)));

        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.PENDING, userOf(dave).getPermissionState());
        assertTrue(carol.isAlive(), "the background save expired an idle session");
    }

    @Test
    public void test_refresh_aStaleSaveOfAnotherNodeDoesNotLeaveTheUserUnsettledEverywhere() throws Exception {
        // node B read the session while the user was PENDING, node A settled it meanwhile, and node B saved what it had read
        final FakeSessionStore store = new FakeSessionStore();
        storeCopiesUsers(store);
        store.reconciles = true;
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final org.codelibs.fess.ldap.LdapUser original =
                new org.codelibs.fess.ldap.LdapUser("carol", false, DIRECT, org.codelibs.fess.entity.FessUser.PermissionState.PENDING);
        final FessSession onA =
                request(nodeA, null, true, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(original)));
        final String id = onA.getId();
        final org.codelibs.fess.ldap.LdapUser walked =
                new org.codelibs.fess.ldap.LdapUser("carol", false, FULL, org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED);

        request(nodeB, id, false, s -> {
            s.setAttribute("seen", "on B");
            nodeA.persistHolding(holdsUserOf(walked));
        });
        // the store has the older user again, with the attribute of node B
        assertTrue(store.describer.apply(
                store.docs.values().iterator().next().get("attributes") instanceof final java.util.Map<?, ?> m ? m.get("user") : null)
                .contains("PENDING"));

        request(nodeA, id, false, null);
        assertEquals("on B", onA.getAttribute("seen"));
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED, userOf(onA).getPermissionState());
        assertEquals(java.util.List.of(FULL), java.util.List.of(userOf(onA).getResolvedPermissions()));

        // the request of node A wrote it back, so the other node and a node that never saw the session read the settled user
        final FessSession again = request(nodeB, id, false, null);
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED, userOf(again).getPermissionState());
        final FessSession fresh = request(newManager(store), id, false, null);
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED, userOf(fresh).getPermissionState());
        assertEquals("on B", fresh.getAttribute("seen"));
    }

    @Test
    public void test_refresh_neverCarriesAUserOfAnotherAccountOrUnsettlesASettledOne() throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        storeCopiesUsers(store);
        store.reconciles = true;
        final FessSessionManager nodeA = newManager(store);
        final FessSessionManager nodeB = newManager(store);
        final FessSession onA = request(nodeA, null, true, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(
                new org.codelibs.fess.ldap.LdapUser("carol", false, FULL, org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED))));
        final String id = onA.getId();

        // another account in the store (a new login of the same cookie is impossible, the id rotates, but the guard must hold anyway)
        request(nodeB, id, false, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(
                new org.codelibs.fess.ldap.LdapUser("dave", false, DIRECT, org.codelibs.fess.entity.FessUser.PermissionState.PENDING))));
        request(nodeA, id, false, null);
        assertEquals("dave", userOf(onA).getName());
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.PENDING, userOf(onA).getPermissionState());

        // a settled user in the store is never replaced by a user of this node that is still unsettled
        final FessSession onA2 = request(nodeA, null, true, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(
                new org.codelibs.fess.ldap.LdapUser("erin", false, DIRECT, org.codelibs.fess.entity.FessUser.PermissionState.PENDING))));
        request(nodeB, onA2.getId(), false, s -> s.setAttribute("user", new org.codelibs.fess.mylasta.action.FessUserBean(
                new org.codelibs.fess.ldap.LdapUser("erin", false, FULL, org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED))));
        request(nodeA, onA2.getId(), false, null);
        assertEquals(org.codelibs.fess.entity.FessUser.PermissionState.RESOLVED, userOf(onA2).getPermissionState());
    }

    /** Starts a write of the session that waits in the store, invalidates the session meanwhile, and lets the write end. */
    private FakeSessionStore invalidateWhileAWriteIsInTheStore(final boolean persistedBefore) throws Exception {
        final FakeSessionStore store = new FakeSessionStore();
        final java.util.concurrent.CountDownLatch inSave = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        final java.util.Map<String, java.util.function.Function<java.util.Map<String, Object>, Object>> bridge = store.bridge();
        final java.util.function.Function<java.util.Map<String, Object>, Object> save = bridge.get(FessSessionManager.OP_SAVE);
        final java.util.concurrent.atomic.AtomicBoolean armed = new java.util.concurrent.atomic.AtomicBoolean();
        bridge.put(FessSessionManager.OP_SAVE, args -> {
            if (armed.compareAndSet(true, false)) {
                inSave.countDown();
                try {
                    release.await(10, java.util.concurrent.TimeUnit.SECONDS);
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return save.apply(args);
        });
        final FessSessionManager manager = newManager(null);
        manager.getContext().getServletContext().setAttribute(FessSessionManager.BRIDGE_ATTRIBUTE, bridge);
        final FessSession session = (FessSession) manager.createSession(null);
        session.setAttribute("user", "carol");
        if (persistedBefore) {
            manager.persist(session);
            assertEquals(1, store.docs.size());
        }
        session.setAttribute("seen", "again");
        armed.set(true);
        final Thread writer = new Thread(() -> manager.persist(session));
        writer.start();
        assertTrue(inSave.await(10, java.util.concurrent.TimeUnit.SECONDS));

        session.invalidate();
        release.countDown();
        writer.join(10_000L);
        assertFalse(writer.isAlive());
        return store;
    }

    @Test
    public void test_invalidateWhileAWriteIsInTheStore_neverStoredSessionIsNotLeftBehind() throws Exception {
        assertTrue(invalidateWhileAWriteIsInTheStore(false).docs.isEmpty(), "the write recreated the document of a logged-out session");
    }

    @Test
    public void test_invalidateWhileAWriteIsInTheStore_storedSessionIsNotLeftBehind() throws Exception {
        assertTrue(invalidateWhileAWriteIsInTheStore(true).docs.isEmpty(), "the write kept the document of a logged-out session");
    }
}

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
package org.codelibs.fess.app.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.codelibs.fesen.opensearch.action.index.IndexAction;
import org.codelibs.fesen.opensearch.action.index.IndexRequestBuilder;
import org.codelibs.fesen.opensearch.action.admin.indices.refresh.RefreshResponse;
import org.codelibs.fess.opensearch.user.allcommon.EsAbstractEntity.RequestOptionCall;
import org.codelibs.fess.opensearch.user.cbean.UserCB;
import org.codelibs.fess.opensearch.user.exbhv.UserBhv;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.dbflute.bhv.readable.CBCall;
import org.dbflute.bhv.readable.EntityRowHandler;
import org.dbflute.optional.OptionalEntity;

/**
 * A user index that checks the version condition of a write the way the search engine does. A cursor walks the
 * users as they were when it was opened, and a search sees a write only after a refresh.
 */
class StubUserIndex extends UserBhv {

    private final Map<String, User> stored = new LinkedHashMap<>();

    private final Map<String, User> searchable = new LinkedHashMap<>();

    /** Run after the cursor has read its users and before it hands over the first one. */
    Runnable afterRead = () -> {};

    /** The IDs of users that are changed again before every write. */
    final List<String> busyIds = new ArrayList<>();

    /** Thrown by every write when set. */
    RuntimeException failure;

    void put(final String id, final String password, final String[] roles, final String[] groups) {
        final User user = new User();
        user.setId(id);
        user.setName(id);
        user.setPassword(password);
        user.setRoles(roles);
        user.setGroups(groups);
        user.asDocMeta().seqNo(1L).primaryTerm(3L);
        stored.put(id, user);
        searchable.put(id, copy(user));
    }

    User stored(final String id) {
        return stored.get(id);
    }

    /** A change by someone else that the search does not see yet. */
    void change(final String id, final String password) {
        final User user = stored.get(id);
        user.setPassword(password);
        user.asDocMeta().seqNo(user.asDocMeta().seqNo() + 1);
    }

    void remove(final String id) {
        stored.remove(id);
    }

    @Override
    public void selectCursor(final CBCall<UserCB> cbLambda, final EntityRowHandler<User> entityLambda) {
        cbLambda.callback(new UserCB());
        final List<User> snapshot = searchable.values().stream().map(StubUserIndex::copy).toList();
        afterRead.run();
        snapshot.forEach(entityLambda::handle);
    }

    @Override
    public OptionalEntity<User> selectByPK(final String id) {
        final User user = searchable.get(id);
        return OptionalEntity.ofNullable(user == null ? null : copy(user), () -> {
            throw new IllegalStateException("not found: " + id);
        });
    }

    @Override
    public RefreshResponse refresh() {
        searchable.clear();
        stored.forEach((id, user) -> searchable.put(id, copy(user)));
        return null;
    }

    @Override
    public void insertOrUpdate(final User entity) {
        write(entity, -2L, 0L);
    }

    @Override
    public void update(final User entity, final RequestOptionCall<IndexRequestBuilder> opLambda) {
        final IndexRequestBuilder builder = new IndexRequestBuilder(null, IndexAction.INSTANCE);
        opLambda.callback(builder);
        write(entity, builder.request().ifSeqNo(), builder.request().ifPrimaryTerm());
    }

    private void write(final User entity, final long ifSeqNo, final long ifPrimaryTerm) {
        if (failure != null) {
            throw failure;
        }
        final String id = entity.getId();
        if (busyIds.contains(id)) {
            change(id, stored.get(id).getPassword());
        }
        final User current = stored.get(id);
        if (ifSeqNo >= 0
                && (current == null || current.asDocMeta().seqNo() != ifSeqNo || current.asDocMeta().primaryTerm() != ifPrimaryTerm)) {
            throw new IllegalStateException("type=version_conflict_engine_exception");
        }
        final User user = copy(entity);
        user.asDocMeta()
                .seqNo(current == null ? 1L : current.asDocMeta().seqNo() + 1)
                .primaryTerm(current == null ? 3L : current.asDocMeta().primaryTerm());
        stored.put(id, user);
    }

    private static User copy(final User source) {
        final User user = new User();
        user.setId(source.getId());
        user.setName(source.getName());
        user.setPassword(source.getPassword());
        user.setRoles(source.getRoles().clone());
        user.setGroups(source.getGroups().clone());
        user.asDocMeta().seqNo(source.asDocMeta().seqNo()).primaryTerm(source.asDocMeta().primaryTerm());
        return user;
    }
}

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

import static org.codelibs.core.stream.StreamUtil.stream;

import java.util.Arrays;
import java.util.Hashtable;

import org.apache.commons.lang3.ArrayUtils;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.entity.FessUser;
import org.codelibs.fess.mylasta.action.FessUserBean;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.dbflute.optional.OptionalThing;

/**
 * An LDAP user.
 */
public class LdapUser implements FessUser {

    private static final long serialVersionUID = 1L;

    /** The environment for LDAP connection. */
    protected Hashtable<String, String> env;

    /** The name of the user. */
    protected String name;

    /**
     * Whether {@link #name} was asserted by an identity provider rather than typed at a login form.
     *
     * <p>Decides whether the user permission may be re-read as a NetBIOS-qualified {@code
     * DOMAIN\name}. A name typed at the login form may carry that qualifier and dropping it is what
     * makes the permission match the documents; a name an identity provider asserted carries the
     * account's own characters, so taking the tail of a backslash inside it names a different
     * account's permission.
     */
    protected final boolean nameFromProvider;

    /**
     * Whether the nested-group walk has already published its result.
     *
     * <p>Guards the synchronous write below. {@link LdapManager#getRoles} schedules that walk and
     * then returns, so the assignment of its return value happens after the walk was handed to the
     * timer -- and if the walk finished in between, assigning would overwrite the fuller set with
     * the direct-only one and leave the state reporting {@code RESOLVED} over it. The walk's write
     * and the check before the synchronous one both hold the lock of this user, so the walk cannot
     * publish between the check and the write.
     */
    protected volatile boolean nestedRolesPublished;

    /**
     * The permissions of the user.
     *
     * <p>Volatile because the nested-group resolution writes it from a {@code TimeoutManager}
     * thread while request threads read it. Reads take no lock, and the directory search is never
     * run under one: the first read of this field performs it inline, so a lock around it would be
     * held across an LDAP round trip and the background writer would block a pool thread behind
     * it. Only the two writes are locked (see {@link #nestedRolesPublished}). Two concurrent first
     * requests can each run the search, which costs duplicate work but converges.
     */
    protected volatile String[] permissions = null;

    /**
     * How far this user's group and role permissions have got.
     *
     * <p>Starts {@link PermissionState#RESOLVED} rather than {@code PENDING}: unlike an Entra ID
     * user, this one resolves its permissions inline on first read, and background work is only
     * scheduled for the nested-group walk ({@code ldap.group.filter}) and for the sAMAccountName
     * of the groups ({@code ldap.samaccountname.group}). With the shipped defaults neither is
     * configured, so the synchronous result is the whole answer and there is no window to
     * report. {@link LdapManager#getRoles} moves it to {@code PENDING} at the moment it actually
     * schedules that work.
     *
     * <p>Volatile for the same reason as {@link #permissions}. {@code RESOLVED} and {@code FAILED}
     * are always written <em>after</em> the permissions they describe, so a reader that sees
     * {@code RESOLVED} cannot see stale ones. {@code PENDING} is written before the first
     * permissions exist at all, which is the state's whole point.
     */
    protected volatile PermissionState permissionState = PermissionState.RESOLVED;

    /**
     * Constructs a new LDAP user.
     *
     * @param env The environment for LDAP connection.
     * @param name The name of the user.
     */
    public LdapUser(final Hashtable<String, String> env, final String name) {
        this(env, name, false);
    }

    /**
     * Constructs a new LDAP user.
     *
     * @param env The environment for LDAP connection.
     * @param name The name of the user.
     * @param nameFromProvider Whether the name was asserted by an identity provider rather than
     *            typed at a login form.
     */
    public LdapUser(final Hashtable<String, String> env, final String name, final boolean nameFromProvider) {
        this.env = env;
        this.name = name;
        this.nameFromProvider = nameFromProvider;
    }

    /**
     * Rebuilds an LDAP user from what a session store kept of it.
     *
     * <p>The environment is left empty on purpose: it holds the bind credentials (the user's own
     * password after a login form, the administrator's after an SSO login), which are never stored.
     * The permissions must therefore be given, because {@link #getPermissions()} searches the
     * directory with the environment only while they are null.
     *
     * @param name The name of the user.
     * @param nameFromProvider Whether the name was asserted by an identity provider.
     * @param permissions The permissions the user had resolved, never null.
     * @param permissionState How far the permission resolution had got, never null.
     */
    public LdapUser(final String name, final boolean nameFromProvider, final String[] permissions, final PermissionState permissionState) {
        this(new Hashtable<>(), name, nameFromProvider);
        this.permissions = permissions;
        this.permissionState = permissionState;
    }

    /**
     * Returns the permissions as far as they have been resolved, without searching the directory.
     *
     * @return The resolved permissions, or null when {@link #getPermissions()} has not run yet.
     */
    public String[] getResolvedPermissions() {
        return permissions;
    }

    /**
     * Returns whether this user's name was asserted by an identity provider.
     *
     * @return true when the name came from a provider, false when a user typed it.
     */
    public boolean isNameFromProvider() {
        return nameFromProvider;
    }

    /**
     * Takes over the result of the nested-group resolution of a user that is this user, when this one is the copy a session
     * store restored while the resolution was running.
     *
     * <p>The resolution publishes into the instance that scheduled it. When another request of the session refreshed the
     * session from the store in the meantime, the session holds a restored copy instead, which stays {@code PENDING}. The
     * copy is the same user (same name, asserted by the same kind of source), so it takes the permissions and the state.
     * Only a copy that is still {@code PENDING}, or that holds {@code FAILED} where this result is {@code RESOLVED}, takes it,
     * and only once it has permissions of its own: an instance that has none is still inside {@link #getPermissions()} and
     * publishes its own result. A copy that already took this result (it holds the same array) matches again; one that
     * settled by itself with an equal result does not.</p>
     *
     * @param resolved The user whose resolution ended, with {@code RESOLVED} or {@code FAILED}, or the instance of a session that
     *        a resolution may be publishing into right now (its state is read before its permissions).
     * @return true if this user is {@code resolved} or now holds its result, false if it is another user or is settled otherwise.
     */
    public boolean takeResolutionOf(final LdapUser resolved) {
        if (this == resolved) {
            return true;
        }
        // The state first, then the set: the walk publishes the set before the state, so a state that is seen
        // here comes with its set, whereas the other order could pair the direct groups with RESOLVED.
        final PermissionState resolvedState = resolved.getPermissionState();
        final String[] resolvedPermissions = resolved.permissions;
        if (resolvedPermissions == null || resolvedState == PermissionState.PENDING || permissions == null || !name.equals(resolved.name)
                || nameFromProvider != resolved.nameFromProvider) {
            return false;
        }
        final PermissionState state = getPermissionState();
        if (state == PermissionState.PENDING || state == PermissionState.FAILED && resolvedState == PermissionState.RESOLVED) {
            // Permissions first, as everywhere: a reader that sees the state must not see the set it replaced.
            permissions = resolvedPermissions;
            permissionState = resolvedState;
            return true;
        }
        return permissions == resolvedPermissions && state == resolvedState;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String[] getPermissions() {
        if (permissions == null) {
            final FessConfig fessConfig = ComponentUtil.getFessConfig();
            final String baseDn = fessConfig.getLdapBaseDn();
            final String accountFilter = fessConfig.getLdapAccountFilter();
            final String groupFilter = fessConfig.getLdapGroupFilter();
            if (StringUtil.isNotBlank(baseDn) && StringUtil.isNotBlank(accountFilter)) {
                final LdapManager ldapManager = ComponentUtil.getLdapManager();
                // Appended to both writes, not just the synchronous one: a lazy write that carried
                // only what the nested-group walk collected would hand back a strictly smaller set
                // than the synchronous result, the user losing their own permission at the moment
                // that walk succeeded.
                //
                // Taken from LdapManager rather than assembled here from the prefix and the name.
                // Only LdapManager knows whether this name was asserted by a provider -- which
                // decides whether a backslash in it is a NetBIOS qualifier to drop or a character
                // of the name -- and it is the one place that decides how far folding reaches.
                // Assembling it here produced a second, differently spelled permission for the
                // same identity, in the same set as the first.
                //
                // Both writes are also gated on ldap.role.search.user.enabled, which is what that
                // setting has always claimed to control. Adding it here regardless made the setting
                // unable to withhold anything.
                final String[] userPermissions =
                        fessConfig.isLdapRoleSearchUserEnabled() ? new String[] { ldapManager.getUserPermissionName(this) }
                                : StringUtil.EMPTY_STRINGS;
                final String[] directPermissions =
                        distinct(ArrayUtils.addAll(ldapManager.getRoles(this, baseDn, accountFilter, groupFilter, roles -> {
                            synchronized (this) {
                                permissions = distinct(ArrayUtils.addAll(roles, userPermissions));
                                nestedRolesPublished = true;
                            }
                            ComponentUtil.getActivityHelper().permissionChanged(OptionalThing.of(new FessUserBean(this)));
                        }), userPermissions));
                synchronized (this) {
                    if (!nestedRolesPublished) {
                        permissions = directPermissions;
                    }
                }
            } else {
                permissions = StringUtil.EMPTY_STRINGS;
            }
        }
        return permissions;
    }

    /**
     * {@inheritDoc}
     *
     * <p>A bare field read. It must stay one: this is called on every search, through the v2
     * search handler's per-request permission-state lookup, and {@link #getPermissions()}
     * performs the directory search inline, so anything that consulted the permissions here --
     * including {@link #getGroupNames()} and {@link #getRoleNames()}, which derive from them --
     * would turn a status check into an LDAP round trip.
     */
    @Override
    public PermissionState getPermissionState() {
        // Null-checked, not just returned. This class is Serializable and lives in the session, and
        // serialVersionUID is unchanged, so a session written by a release without this field
        // deserializes with it null -- field initializers do not run during deserialization. Tomcat's
        // default StandardManager persists sessions across a restart into a directory that survives
        // a package upgrade, so that stream is a real upgrade path, and the interface documents this
        // as never null.
        final PermissionState state = permissionState;
        return state == null ? PermissionState.RESOLVED : state;
    }

    /**
     * Records how far this user's group and role permissions have got.
     *
     * <p>Called by {@link LdapManager} around the nested-group walk. Always write the permissions
     * before the state that describes them.
     *
     * @param permissionState The state, never null.
     */
    public void setPermissionState(final PermissionState permissionState) {
        this.permissionState = permissionState;
    }

    @Override
    public String[] getRoleNames() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return stream(getPermissions()).get(stream -> stream.filter(s -> s.startsWith(fessConfig.getRoleSearchRolePrefix()))
                .map(s -> s.substring(1))
                .toArray(n -> new String[n]));
    }

    @Override
    public String[] getGroupNames() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        return stream(getPermissions()).get(stream -> stream.filter(s -> s.startsWith(fessConfig.getRoleSearchGroupPrefix()))
                .map(s -> s.substring(1))
                .toArray(n -> new String[n]));
    }

    /**
     * Returns the environment for LDAP connection.
     *
     * @return The environment for LDAP connection.
     */
    public Hashtable<String, String> getEnvironment() {
        return env;
    }

    @Override
    public boolean isEditable() {
        return ComponentUtil.getFessConfig().isLdapAdminEnabled(name);
    }

    private static String[] distinct(final String[] values) {
        if (values == null) {
            return StringUtil.EMPTY_STRINGS;
        }
        if (values.length < 2) {
            return values;
        }
        return Arrays.stream(values).distinct().toArray(n -> new String[n]);
    }

}

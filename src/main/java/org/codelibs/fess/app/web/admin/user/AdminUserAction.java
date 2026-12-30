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
package org.codelibs.fess.app.web.admin.user;

import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.apache.commons.lang3.ArrayUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.beans.util.BeanUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.annotation.Secured;
import org.codelibs.fess.app.pager.UserPager;
import org.codelibs.fess.app.service.GroupService;
import org.codelibs.fess.app.service.PasskeyService;
import org.codelibs.fess.app.service.RoleService;
import org.codelibs.fess.app.service.UserService;
import org.codelibs.fess.app.web.CrudMode;
import org.codelibs.fess.app.web.base.FessAdminAction;
import org.codelibs.fess.exception.UserChangedConcurrentlyException;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.opensearch.user.exentity.Passkey;
import org.codelibs.fess.opensearch.user.exentity.User;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fess.util.RenderDataUtil;
import org.dbflute.optional.OptionalEntity;
import org.dbflute.optional.OptionalThing;
import org.lastaflute.web.Execute;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.render.RenderData;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.validation.VaErrorHook;
import org.lastaflute.web.validation.VaMessenger;

import jakarta.annotation.Resource;

/**
 * Admin action for User management.
 *
 */
public class AdminUserAction extends FessAdminAction {

    /**
     * Default constructor.
     */
    public AdminUserAction() {
    }

    /** Role name for admin user operations */
    public static final String ROLE = "admin-user";

    private static final Logger logger = LogManager.getLogger(AdminUserAction.class);

    /**
     * Names that are not accepted as user attributes, in lower case. Each one is a property of the user
     * that is not a profile field.
     */
    private static final Set<String> RESERVED_ATTRIBUTE_NAMES = Set.of("id", "versionno", "name", "password", "roles", "groups",
            "originalpassword", "passwordchangedat", User.PASSWORD_CHANGED_AT, "attributes");

    // ===================================================================================
    //                                                                           Attribute
    //                                                                           =========
    @Resource
    private UserService userService;
    @Resource
    private RoleService roleService;
    @Resource
    private GroupService groupService;
    @Resource
    private PasskeyService passkeyService;
    @Resource
    private UserPager userPager;

    // ===================================================================================
    //                                                                               Hook
    //                                                                              ======
    @Override
    protected void setupHtmlData(final ActionRuntime runtime) {
        super.setupHtmlData(runtime);
        runtime.registerData("helpLink", systemHelper.getHelpLink(fessConfig.getOnlineHelpNameUser()));
        runtime.registerData("ldapAdminEnabled", fessConfig.isLdapAdminEnabled());
    }

    @Override
    protected String getActionRole() {
        return ROLE;
    }

    // ===================================================================================
    //                                                                      Search Execute
    //                                                                      ==============
    /**
     * Displays the user management index page.
     *
     * @return HTML response for the user list page
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse index() {
        return asListHtml();
    }

    /**
     * Displays a paginated list of users.
     *
     * @param pageNumber the page number to display (optional)
     * @param form the search form containing filter criteria
     * @return HTML response with the user list
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse list(final OptionalThing<Integer> pageNumber, final SearchForm form) {
        pageNumber.ifPresent(num -> {
            userPager.setCurrentPageNumber(limitPageNumber(pageNumber.get(), userPager.getPageSize()));
        }).orElse(() -> {
            userPager.setCurrentPageNumber(0);
        });
        return asHtml(path_AdminUser_AdminUserJsp).renderWith(data -> {
            searchPaging(data, form);
        });
    }

    /**
     * Searches for users based on the provided search criteria.
     *
     * @param form the search form containing search criteria
     * @return HTML response with filtered user results
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse search(final SearchForm form) {
        copyBeanToBean(form, userPager, op -> op.exclude(Constants.PAGER_CONVERSION_RULE));
        return asHtml(path_AdminUser_AdminUserJsp).renderWith(data -> {
            searchPaging(data, form);
        });
    }

    /**
     * Resets the search criteria and displays all users.
     *
     * @param form the search form to reset
     * @return HTML response with the reset user list
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse reset(final SearchForm form) {
        userPager.clear();
        return asHtml(path_AdminUser_AdminUserJsp).renderWith(data -> {
            searchPaging(data, form);
        });
    }

    /**
     * Registers pagination and user list data for rendering the user search results.
     *
     * @param data the render data container to populate
     * @param form the search form containing pagination parameters
     */
    protected void searchPaging(final RenderData data, final SearchForm form) {
        RenderDataUtil.register(data, "userItems", userService.getUserList(userPager)); // page navi
        // restore from pager
        copyBeanToBean(userPager, form, op -> op.include("id"));
    }

    /**
     * Registers the passkeys of a user for the details page. The list is read-only information
     * (never key material). It is shown while the feature is on, and while the user still has
     * passkeys, so that an administrator can clean up after the feature was turned off.
     *
     * @param data the render data container to populate
     * @param userName the name of the user whose passkeys are listed
     */
    protected void registerPasskeys(final RenderData data, final String userName) {
        final List<Passkey> passkeys = passkeyService.getPasskeys(userName);
        RenderDataUtil.register(data, "passkeyItems", passkeys);
        RenderDataUtil.register(data, "passkeyVisible", passkeyService.isEnabled() || !passkeys.isEmpty());
    }

    private void registerForms(final RenderData data) {
        RenderDataUtil.register(data, "roleItems", roleService.getAvailableRoleList());
        RenderDataUtil.register(data, "groupItems", groupService.getAvailableGroupList());
    }

    // ===================================================================================
    //                                                                        Edit Execute
    //                                                                        ============
    // -----------------------------------------------------
    //                                            Entry Page
    //                                            ----------
    /**
     * Displays the form for creating a new user.
     *
     * @return HTML response for the user creation form
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse createnew() {
        saveToken();
        return asHtml(path_AdminUser_AdminUserEditJsp).useForm(CreateForm.class, op -> {
            op.setup(form -> {
                form.initialize();
                form.crudMode = CrudMode.CREATE;
            });
        }).renderWith(data -> {
            registerForms(data);
        });
    }

    /**
     * Displays the form for editing an existing user.
     *
     * @param form the edit form containing user ID
     * @return HTML response for the user edit form
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse edit(final EditForm form) {
        validate(form, messages -> {}, this::asListHtml);
        final String id = form.id;
        userService.getUser(id).ifPresent(entity -> {
            copyBeanToBean(entity, form, op -> {});
            putLdapAttributes(entity, form.attributes);
        }).orElse(() -> {
            throwValidationError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(GLOBAL, id), this::asListHtml);
        });
        resetPassword(form);
        saveToken();
        if (Integer.valueOf(CrudMode.EDIT).equals(form.crudMode)) {
            // back
            form.crudMode = CrudMode.DETAILS;
            return asDetailsHtml();
        }
        form.crudMode = CrudMode.EDIT;
        return asEditHtml();
    }

    // -----------------------------------------------------
    //                                               Details
    //                                               -------
    /**
     * Displays the details of a user.
     *
     * @param crudMode the CRUD mode for the operation
     * @param id the ID of the user to display
     * @return HTML response for the user details page
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse details(final int crudMode, final String id) {
        verifyCrudMode(crudMode, CrudMode.DETAILS, this::asListHtml);
        saveToken();
        final var optEntity = verifyFound(userService.getUser(id), id, this::asListHtml);
        return asHtml(path_AdminUser_AdminUserDetailsJsp).useForm(EditForm.class, op -> {
            op.setup(form -> {
                optEntity.ifPresent(entity -> {
                    copyBeanToBean(entity, form, copyOp -> {
                        copyOp.excludeNull();
                    });
                    form.crudMode = crudMode;
                });
                resetPassword(form);
            });
        }).renderWith(data -> {
            registerForms(data);
            optEntity.ifPresent(entity -> registerPasskeys(data, entity.getName()));
        });
    }

    // -----------------------------------------------------
    //                                         Actually Crud
    //                                         -------------
    /**
     * Creates a new user.
     *
     * @param form the create form containing the new user data
     * @return HTML response redirecting to the list page after creation
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse create(final CreateForm form) {
        verifyCrudMode(form.crudMode, CrudMode.CREATE, this::asListHtml);
        validate(form, messages -> {}, this::asEditHtml);
        validateAttributes(form.attributes, v -> throwValidationError(v, this::asEditHtml));
        verifyRolesAndGroups(form, roleService, groupService, v -> throwValidationError(v, this::asEditHtml));
        verifyPassword(form, this::asEditHtml);
        verifyToken(this::asEditHtml);
        getUser(form).ifPresent(entity -> {
            try {
                userService.store(entity);
                logger.info("Created user: {}", LogUtil.sanitize(entity.getName()));
                saveInfo(messages -> messages.addSuccessCrudCreateCrudTable(GLOBAL));
            } catch (final Exception e) {
                logger.warn("Failed to create user: {}", LogUtil.sanitize(form.name), e);
                throwValidationError(messages -> messages.addErrorsCrudFailedToCreateCrudTable(GLOBAL, buildThrowableMessage(e)),
                        this::asEditHtml);
            }
        }).orElse(() -> {
            throwValidationError(messages -> messages.addErrorsCrudFailedToCreateInstance(GLOBAL), this::asEditHtml);
        });
        return redirect(getClass());
    }

    /**
     * Updates an existing user.
     *
     * @param form the edit form containing the updated user data
     * @return HTML response redirecting to the list page after update
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse update(final EditForm form) {
        verifyCrudMode(form.crudMode, CrudMode.EDIT, this::asListHtml);
        validate(form, messages -> {}, this::asEditHtml);
        validateAttributes(form.attributes, v -> throwValidationError(v, this::asEditHtml));
        verifyRolesAndGroups(form, roleService, groupService, v -> throwValidationError(v, this::asEditHtml));
        verifyPassword(form, this::asEditHtml);
        verifyToken(this::asEditHtml);
        getUserToUpdate(form).ifPresent(entity -> {
            try {
                // setting a password removes all passkeys of the user (see UserService#store)
                final List<String> resetPasskeys =
                        StringUtil.isNotBlank(form.password) ? userService.getPasskeyCredentialIds(entity.getName()) : List.of();
                userService.store(entity);
                if (StringUtil.isNotBlank(form.password)) {
                    activityHelper.passwordChanged(getUserBean(), entity.getName());
                    resetPasskeys.forEach(credentialId -> activityHelper.passkeyDeleted(getUserBean(), entity.getName(), credentialId));
                }
                logger.info("Updated user: {}", LogUtil.sanitize(entity.getName()));
                saveInfo(messages -> messages.addSuccessCrudUpdateCrudTable(GLOBAL));
            } catch (final UserChangedConcurrentlyException e) {
                logger.info("The user was changed by someone else: {}", LogUtil.sanitize(form.name));
                throwValidationError(messages -> messages.addErrorsUserChangedConcurrently(GLOBAL), this::asEditHtml);
            } catch (final Exception e) {
                logger.warn("Failed to update user: {}", LogUtil.sanitize(form.name), e);
                throwValidationError(messages -> messages.addErrorsCrudFailedToUpdateCrudTable(GLOBAL, buildThrowableMessage(e)),
                        this::asEditHtml);
            }
        }).orElse(() -> {
            throwValidationError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(GLOBAL, form.id), this::asEditHtml);
        });
        return redirect(getClass());
    }

    /**
     * Deletes a user.
     *
     * @param form the edit form containing the ID of the user to delete
     * @return HTML response redirecting to the list page after deletion
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse delete(final EditForm form) {
        verifyCrudMode(form.crudMode, CrudMode.DETAILS, this::asListHtml);
        validate(form, messages -> {}, this::asDetailsHtml);
        getUserBean().ifPresent(u -> {
            if (u.getFessUser() instanceof User && form.name.equals(u.getUserId())) {
                throwValidationError(messages -> messages.addErrorsCouldNotDeleteLoggedInUser(GLOBAL), this::asDetailsHtml);
            }
        });
        verifyToken(this::asDetailsHtml);
        final String id = form.id;
        userService.getUser(id).ifPresent(entity -> {
            try {
                userService.delete(entity);
                logger.info("Deleted user: {}", LogUtil.sanitize(entity.getName()));
                saveInfo(messages -> messages.addSuccessCrudDeleteCrudTable(GLOBAL));
            } catch (final Exception e) {
                logger.warn("Failed to delete user: {}", LogUtil.sanitize(form.name), e);
                throwValidationError(messages -> messages.addErrorsCrudFailedToDeleteCrudTable(GLOBAL, buildThrowableMessage(e)),
                        this::asDetailsHtml);
            }
        }).orElse(() -> {
            throwValidationError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(GLOBAL, id), this::asDetailsHtml);
        });
        return redirect(getClass());
    }

    /**
     * Resets (deletes) one passkey of a user, so that the user can register a new one.
     *
     * @param form the form containing the user ID and the credential ID of the passkey
     * @return HTML response redirecting to the details page of the user
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse deletePasskey(final DeletePasskeyForm form) {
        validate(form, messages -> {}, this::asListHtml);
        verifyToken(this::asListHtml);
        final String id = form.id;
        final User user = userService.getUser(id).orElseGet(() -> {
            throwValidationError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(GLOBAL, id), this::asListHtml);
            return null;
        });
        final String admin = systemHelper.getUsername();
        final String credentialId = PasskeyService.abbreviate(form.credentialId);
        try {
            if (!passkeyService.delete(user.getName(), form.credentialId)) {
                logger.warn("Passkey not found: admin={}, userName={}, credentialId={}", LogUtil.sanitize(admin),
                        LogUtil.sanitize(user.getName()), LogUtil.sanitize(credentialId));
                saveError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(GLOBAL, credentialId));
                return redirectToDetails(id);
            }
            logger.info("Deleted passkey: admin={}, userName={}, credentialId={}", LogUtil.sanitize(admin),
                    LogUtil.sanitize(user.getName()), LogUtil.sanitize(credentialId));
            activityHelper.passkeyDeleted(getUserBean(), user.getName(), credentialId);
            // a session opened with the removed passkey must not outlive it
            userService.endOtherSessions(user.getName());
            saveInfo(messages -> messages.addSuccessCrudDeleteCrudTable(GLOBAL));
        } catch (final Exception e) {
            logger.warn("Failed to delete passkey: admin={}, userName={}, credentialId={}", LogUtil.sanitize(admin),
                    LogUtil.sanitize(user.getName()), LogUtil.sanitize(credentialId), e);
            saveError(messages -> messages.addErrorsCrudFailedToDeleteCrudTable(GLOBAL, buildThrowableMessage(e)));
        }
        return redirectToDetails(id);
    }

    private HtmlResponse redirectToDetails(final String id) {
        return redirectWith(getClass(), moreUrl("details/" + CrudMode.DETAILS + "/" + id));
    }

    //===================================================================================
    //                                                                       Assist Logic
    //                                                                       ============
    private static OptionalEntity<User> getEntity(final CreateForm form) {
        switch (form.crudMode) {
        case CrudMode.CREATE:
            return OptionalEntity.of(new User()).map(entity -> {
                entity.setId(Base64.getUrlEncoder().encodeToString(form.name.getBytes(Constants.CHARSET_UTF_8)));
                return entity;
            });
        case CrudMode.EDIT:
            if (form instanceof EditForm) {
                return ComponentUtil.getComponent(UserService.class).getUser(((EditForm) form).id);
            }
            break;
        default:
            break;
        }
        return OptionalEntity.empty();
    }

    /**
     * Returns the stored user that the edit form is saved onto. The form is refused if the user was changed
     * since the form was shown, before anything is written: its hidden version number is the version of the
     * stored user at that time.
     *
     * @param form the edit form
     * @return optional user entity populated from the form
     */
    protected OptionalEntity<User> getUserToUpdate(final EditForm form) {
        return getUserToUpdate(form,
                () -> throwValidationError(messages -> messages.addErrorsUserChangedConcurrently(GLOBAL), this::asEditHtml));
    }

    /**
     * Returns the stored user that the form is saved onto, after checking that the form is not out of date.
     * Shared with the admin API, whose body carries the version of the user it was read from in the same way.
     * The check runs before the form is applied to the user, so nothing is encoded or written for a refused form.
     *
     * @param form the edit form or API body
     * @param onStale called when the stored user was changed since the form was read. It must throw the
     *        refusal of the caller; if it returns, the form is applied anyway.
     * @return optional user entity populated from the form
     */
    public static OptionalEntity<User> getUserToUpdate(final EditForm form, final Runnable onStale) {
        return getEntity(form).map(entity -> {
            if (isStaleForm(entity, form)) {
                logger.info("The edit form of a user is stale: id={}, formVersion={}, storedVersion={}", form.id, form.versionNo,
                        entity.getVersionNo());
                onStale.run();
            }
            return populateUser(form, entity);
        });
    }

    /**
     * Tells whether the stored user was changed since the edit form was shown.
     *
     * @param stored the user as it is stored now
     * @param form the edit form, carrying the version of the user at the time it was shown
     * @return true if the versions differ. A version that was not read (negative or missing) cannot be compared,
     *         and the form is not judged stale.
     */
    protected static boolean isStaleForm(final User stored, final EditForm form) {
        final Long version = stored.getVersionNo();
        return version != null && version.longValue() >= 0L && form.versionNo != null && version.longValue() != form.versionNo.longValue();
    }

    /**
     * Returns the user entity based on the provided form data, applying any necessary transformations.
     *
     * @param form the form containing user data for retrieval and update
     * @return optional user entity populated from the form
     */
    public static OptionalEntity<User> getUser(final CreateForm form) {
        return getEntity(form).map(entity -> populateUser(form, entity));
    }

    /**
     * Adds the values LDAP holds to the attributes shown. They are set on the user itself, not in the attributes read
     * from the index, and an attribute posted empty is removed from the LDAP entry.
     *
     * @param user the user read, with the LDAP values applied
     * @param attributes the attributes of the form
     */
    private static void putLdapAttributes(final User user, final Map<String, String> attributes) {
        BeanUtil.copyBeanToNewMap(user).forEach((key, value) -> {
            if ((value instanceof String || value instanceof Long) && !RESERVED_ATTRIBUTE_NAMES.contains(key.toLowerCase(Locale.ROOT))) {
                attributes.put(key, value.toString());
            }
        });
    }

    private static User populateUser(final CreateForm form, final User entity) {
        // copyMapToBean looks up a property without regard to case
        form.attributes.keySet().removeIf(key -> RESERVED_ATTRIBUTE_NAMES.contains(key.toLowerCase(Locale.ROOT)));
        copyMapToBean(form.attributes, entity, op -> op.exclude(Constants.COMMON_CONVERSION_RULE));
        copyBeanToBean(form, entity, op -> op.exclude(ArrayUtils.addAll(Constants.COMMON_CONVERSION_RULE, "password")));
        if (form.crudMode.intValue() == CrudMode.CREATE || StringUtil.isNotBlank(form.password)) {
            final String encodedPassword = ComponentUtil.getPasswordHashHelper().encode(form.password);
            entity.setOriginalPassword(form.password);
            entity.setPassword(encodedPassword);
        }
        return entity;
    }

    /**
     * Creates a label/value map item for dropdowns or list displays.
     *
     * @param label the display label for the item
     * @param value the value associated with the item
     * @return a map containing the label and value entries
     */
    protected Map<String, String> createItem(final String label, final String value) {
        final Map<String, String> map = new HashMap<>(2);
        map.put(Constants.ITEM_LABEL, label);
        map.put(Constants.ITEM_VALUE, value);
        return map;
    }

    // ===================================================================================
    //                                                                        Small Helper
    //                                                                        ============

    /**
     * Validates the password and confirmation fields in the form for user creation and update.
     *
     * @param form the form containing password and confirmation fields
     * @param validationErrorLambda callback to report validation errors
     */
    protected void verifyPassword(final CreateForm form, final VaErrorHook validationErrorLambda) {
        if (form.crudMode == CrudMode.CREATE && StringUtil.isBlank(form.password)) {
            resetPassword(form);
            throwValidationError(messages -> {
                messages.addErrorsBlankPassword("password");
            }, validationErrorLambda);
        }
        if (form.password != null && !form.password.equals(form.confirmPassword)) {
            form.confirmPassword = null;
            throwValidationError(messages -> {
                messages.addErrorsInvalidConfirmPassword("confirmPassword");
            }, validationErrorLambda);
        }
        verifyPasswordPolicy(form, messages -> throwValidationError(messages, validationErrorLambda));
    }

    /**
     * Applies the configured password policy to the form's password, reporting the first rule it
     * breaks. Shared with the REST API so that a password the admin screens refuse cannot be set
     * through an API call instead.
     *
     * @param form the form carrying the password to check
     * @param throwError callback to report a policy violation
     */
    public static void verifyPasswordPolicy(final CreateForm form, final Consumer<VaMessenger<FessMessages>> throwError) {
        if (StringUtil.isBlank(form.password)) {
            return;
        }
        final String validationError = ComponentUtil.getSystemHelper().validatePassword(form.password);
        if (StringUtil.isNotBlank(validationError)) {
            resetPassword(form);
            throwError.accept(messages -> addPasswordValidationError(messages, validationError));
        }
    }

    /**
     * Adds a password validation error message to the messages object based on the error key.
     *
     * @param messages the FessMessages object to add the error to
     * @param errorKey the error key identifying the type of password validation error
     */
    protected static void addPasswordValidationError(final FessMessages messages, final String errorKey) {
        switch (errorKey) {
        case "errors.password_length" -> messages.addErrorsPasswordLength("password",
                String.valueOf(ComponentUtil.getFessConfig().getPasswordMinLengthAsInteger()));
        case "errors.password_too_long" -> messages.addErrorsPasswordTooLong("password",
                String.valueOf(ComponentUtil.getPasswordHashHelper().getMaxPasswordBytes()));
        case "errors.password_no_uppercase" -> messages.addErrorsPasswordNoUppercase("password");
        case "errors.password_no_lowercase" -> messages.addErrorsPasswordNoLowercase("password");
        case "errors.password_no_digit" -> messages.addErrorsPasswordNoDigit("password");
        case "errors.password_no_special_char" -> messages.addErrorsPasswordNoSpecialChar("password");
        case "errors.password_is_blacklisted" -> messages.addErrorsPasswordIsBlacklisted("password");
        default -> messages.addErrorsBlankPassword("password");
        }
    }

    /**
     * Resets the password and confirmation fields in the user form.
     *
     * @param form the form whose password fields should be reset
     */
    public static void resetPassword(final CreateForm form) {
        form.password = null;
        form.confirmPassword = null;
    }

    /**
     * Rejects a role or group the caller identified by anything other than its id. A user stores
     * roles and groups by id, and {@link User#getRoleNames()} reads them back by Base64-decoding
     * them, so a value that is not an id - a role name, which an API caller has every reason to
     * think is what is wanted - is written without complaint and cannot be read back afterwards.
     * Shared with the REST API so that both paths refuse the same values.
     *
     * @param form the form carrying the role and group ids
     * @param roleService the service used to resolve a role id
     * @param groupService the service used to resolve a group id
     * @param throwError callback to report an id that does not resolve
     */
    public static void verifyRolesAndGroups(final CreateForm form, final RoleService roleService, final GroupService groupService,
            final Consumer<VaMessenger<FessMessages>> throwError) {
        verifyIds(form.roles, "roles", id -> roleService.getRole(id).isPresent(), throwError);
        verifyIds(form.groups, "groups", id -> groupService.getGroup(id).isPresent(), throwError);
    }

    /**
     * Reports the first id in the given array that does not resolve.
     *
     * @param ids the ids to check, which may be null
     * @param property the form property the ids came from
     * @param resolvable tells whether one id resolves to a stored entity
     * @param throwError callback to report an id that does not resolve
     */
    protected static void verifyIds(final String[] ids, final String property, final Predicate<String> resolvable,
            final Consumer<VaMessenger<FessMessages>> throwError) {
        if (ids == null) {
            return;
        }
        for (final String id : ids) {
            if (StringUtil.isBlank(id) || !resolvable.test(id)) {
                throwError.accept(messages -> messages.addErrorsInvalidRoleOrGroupId(property, id));
            }
        }
    }

    /**
     * Validates LDAP user attribute types using the configured LDAP manager.
     *
     * @param attributes the map of attributes to validate
     * @param throwError callback to report any validation errors
     */
    public static void validateAttributes(final Map<String, String> attributes, final Consumer<VaMessenger<FessMessages>> throwError) {
        ComponentUtil.getLdapManager()
                .validateUserAttributes(Long.class, attributes,
                        s -> throwError.accept(messages -> messages.addErrorsPropertyTypeLong("attributes." + s, "attributes." + s)));
    }

    // ===================================================================================
    //                                                                              JSP
    //                                                                           =========

    private HtmlResponse asListHtml() {
        return asHtml(path_AdminUser_AdminUserJsp).renderWith(data -> {
            RenderDataUtil.register(data, "userItems", userService.getUserList(userPager)); // page navi
        }).useForm(SearchForm.class, setup -> {
            setup.setup(form -> {
                copyBeanToBean(userPager, form, op -> op.include("id"));
            });
        });
    }

    private HtmlResponse asEditHtml() {
        return asHtml(path_AdminUser_AdminUserEditJsp).renderWith(data -> {
            registerForms(data);
        });
    }

    private HtmlResponse asDetailsHtml() {
        return asHtml(path_AdminUser_AdminUserDetailsJsp).renderWith(data -> {
            registerForms(data);
        });
    }
}

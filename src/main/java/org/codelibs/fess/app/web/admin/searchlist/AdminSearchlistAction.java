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
package org.codelibs.fess.app.web.admin.searchlist;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.annotation.Secured;
import org.codelibs.fess.app.web.CrudMode;
import org.codelibs.fess.app.web.base.FessAdminAction;
import org.codelibs.fess.entity.SearchRenderData;
import org.codelibs.fess.exception.InvalidQueryException;
import org.codelibs.fess.exception.ResultOffsetExceededException;
import org.codelibs.fess.helper.ProtocolHelper;
import org.codelibs.fess.helper.QueryHelper;
import org.codelibs.fess.helper.SearchHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.action.FessMessages;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.SearchEngineClient;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.LogUtil;
import org.codelibs.fess.util.RenderDataUtil;
import org.dbflute.optional.OptionalEntity;
import org.lastaflute.web.Execute;
import org.lastaflute.web.response.HtmlResponse;
import org.lastaflute.web.response.render.RenderData;
import org.lastaflute.web.ruts.process.ActionRuntime;
import org.lastaflute.web.validation.VaMessenger;
import org.codelibs.fesen.opensearch.index.query.QueryBuilder;
import org.codelibs.fesen.opensearch.index.query.QueryBuilders;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Admin action for Search List.
 *
 */
public class AdminSearchlistAction extends FessAdminAction {

    /**
     * Default constructor.
     */
    public AdminSearchlistAction() {
    }

    /** Role name for admin search list operations */
    public static final String ROLE = "admin-searchlist";

    // ===================================================================================
    // Constant
    //
    private static final Logger logger = LogManager.getLogger(AdminSearchlistAction.class);

    private static final Set<String> STANDARD_EDIT_FIELDS = Set.of("url", "title", "role", "boost", "label", "lang", "mimetype", "filetype",
            "filename", "content", "has_cache", "cache", "digest", "host", "site", "segment", "config_id", "parent_id", "content_length",
            "favorite_count", "click_count", "created", "timestamp", "last_modified", "expires", "virtual_host", "doc_id");

    /**
     * System-managed fields written by the content-chunk embedding pipeline
     * ({@link org.codelibs.fess.helper.ChunkVectorHelper}). They are never editable in this raw-document screen: the
     * {@code content_chunk_vector} field is a {@code nested} mapping that OpenSearch would reject if
     * a scalar string were posted into it, and both are kept consistent with {@code content}
     * only by the pipeline. They are hidden from the editable-field walk and stripped from any
     * client-supplied doc map (server-side, regardless of transport) by {@link #stripSystemManagedFields}
     * before it is overlaid onto the fetched entity in {@link #create}/{@link #update}.
     */
    private static Set<String> systemManagedFields() {
        return Set.of(Constants.CONTENT_CHUNK_VECTOR_FIELD, Constants.CONTENT_CHUNK_STATUS_FIELD,
                ComponentUtil.getFessConfig().getIndexFieldTag());
    }

    /**
     * Strips {@link #systemManagedFields()} (and, when the FETCHED entity's existing {@code content}
     * value is a {@code List} -- i.e. an already-chunked document -- the {@code content} key too) from
     * a client-supplied doc map, in place, before it is overlaid onto the freshly-fetched entity via
     * {@code entity.putAll(...)}.
     *
     * <p>{@link #registerContentReadOnly} only renders the {@code content} textarea as {@code disabled}
     * for an already-chunked document, and the editable-field walk in {@link #registerExtraFields} only
     * hides {@link #systemManagedFields()} from that same rendering pass -- neither stops a direct POST
     * or API call that includes these keys in the submitted map, since a disabled/hidden form control is
     * purely a client-side rendering convention. This method is the server-side enforcement point,
     * shared by this action's {@link #create}/{@link #update} and {@code ApiAdminSearchlistAction}'s
     * {@code post$doc}/{@code put$doc} (via static import, mirroring how {@link #getDoc}/
     * {@link #validateFields} are already shared between the two).</p>
     *
     * @param entity the freshly-fetched entity (read-only here; only its existing {@code content} value
     *               is inspected, never mutated)
     * @param doc the client-supplied doc map (mutated in place: system-managed keys removed)
     */
    public static void stripSystemManagedFields(final Map<String, Object> entity, final Map<String, Object> doc) {
        if (doc == null) {
            return;
        }
        systemManagedFields().forEach(doc::remove);
        if (entity != null && entity.get("content") instanceof List<?>) {
            doc.remove("content");
        }
    }

    /**
     * Drops the {@code skipped} content chunk status of an edited document that has content. The status was
     * set for the content the document had before, and the content chunk job never selects a skipped
     * document, so the job would not look at the new content. Other statuses are left as they are.
     *
     * <p>Shared with {@code ApiAdminSearchlistAction}'s {@code put$doc}.</p>
     *
     * @param entity the document to store, with the edited values applied (mutated in place)
     */
    public static void resetSkippedChunkStatus(final Map<String, Object> entity) {
        if (Constants.SKIPPED.equals(entity.get(Constants.CONTENT_CHUNK_STATUS_FIELD))
                && StringUtil.isNotBlank(Objects.toString(entity.get(ComponentUtil.getFessConfig().getIndexFieldContent()), null))) {
            entity.remove(Constants.CONTENT_CHUNK_STATUS_FIELD);
        }
    }

    // ===================================================================================
    // Attribute
    // =========

    /** Client for interacting with the search engine. */
    @Resource
    protected SearchEngineClient searchEngineClient;

    /** Helper for building and parsing search queries. */
    @Resource
    protected QueryHelper queryHelper;

    /** Helper for executing search operations. */
    @Resource
    protected SearchHelper searchHelper;

    /** HTTP servlet request for accessing request parameters. */
    @Resource
    protected HttpServletRequest request;

    /** Current form reference for rendering extra fields on the edit page. */
    private CreateForm currentForm;

    /** List of document items returned from search */
    public List<Map<String, Object>> documentItems;

    /** Number of results per page */
    public String pageSize;

    /** Current page number for pagination */
    public String currentPageNumber;

    /** Total number of records found */
    public String allRecordCount;

    /** Total number of pages for pagination */
    public String allPageCount;

    /** Flag indicating if there is a next page */
    public boolean existNextPage;

    /** Flag indicating if there is a previous page */
    public boolean existPrevPage;

    /** Starting record number for current page */
    public String currentStartRecordNumber;

    /** Ending record number for current page */
    public String currentEndRecordNumber;

    /** List of page numbers for pagination */
    public List<String> pageNumberList;

    /** Search execution time in milliseconds */
    public String execTime;

    // ===================================================================================
    // Hook
    // ======
    @Override
    protected void setupHtmlData(final ActionRuntime runtime) {
        super.setupHtmlData(runtime);

        runtime.registerData("helpLink", systemHelper.getHelpLink(fessConfig.getOnlineHelpNameSearchlist()));
    }

    @Override
    protected String getActionRole() {
        return ROLE;
    }

    // ===================================================================================
    // Search Execute
    // ==============
    /**
     * Displays the search list management index page.
     *
     * @param form the list form for filtering
     * @return HTML response for the search list page
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse index(final ListForm form) {
        saveToken();
        validate(form, messages -> {}, () -> asHtml(path_AdminError_AdminErrorJsp));
        return asListHtml();
    }

    /**
     * Performs a search operation with the provided form data.
     *
     * @param form the list form containing search criteria
     * @return HTML response with search results
     */
    protected HtmlResponse doSearch(final ListForm form) {
        validate(form, messages -> {}, this::asListHtml);

        if (StringUtil.isBlank(form.q)) {
            // query matches on all documents.
            form.q = Constants.MATCHES_ALL_QUERY;
        }
        final WebRenderData renderData = new WebRenderData();
        form.initialize();
        request.setAttribute(Constants.SEARCH_LOG_ACCESS_TYPE, Constants.SEARCH_LOG_ACCESS_TYPE_ADMIN);
        try {
            searchHelper.search(form, renderData, getUserBean());
            return asListHtml().renderWith(data -> {
                renderData.register(data);
            });
        } catch (final InvalidQueryException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Invalid query: {}", form.q, e);
            }
            throwValidationError(e.getMessageCode(), this::asListHtml);
        } catch (final ResultOffsetExceededException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Invalid offset: {}", form.offset, e);
            }
            throwValidationError(messages -> messages.addErrorsResultSizeExceeded(GLOBAL), this::asListHtml);
        }

        throwValidationError(messages -> messages.addErrorsInvalidQueryUnknown(GLOBAL), this::asListHtml);
        return null; // ignore
    }

    /**
     * Executes a search based on the provided search criteria.
     *
     * @param form the list form containing search criteria
     * @return HTML response with search results
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse search(final ListForm form) {
        saveToken();
        return doSearch(form);
    }

    /**
     * Navigates to the previous page of search results.
     *
     * @param form the list form containing current search criteria
     * @return HTML response with previous page results
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse prev(final ListForm form) {
        saveToken();
        return doMove(form, -1);
    }

    /**
     * Navigates to the next page of search results.
     *
     * @param form the list form containing current search criteria
     * @return HTML response with next page results
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse next(final ListForm form) {
        saveToken();
        return doMove(form, 1);
    }

    /**
     * Navigates to a specific page of search results.
     *
     * @param form the list form containing target page information
     * @return HTML response with specified page results
     */
    @Execute
    @Secured({ ROLE, ROLE + VIEW })
    public HtmlResponse move(final ListForm form) {
        saveToken();
        return doMove(form, 0);
    }

    /**
     * Handles pagination movement logic.
     *
     * @param form the list form containing current state
     * @param move the direction to move (-1 for previous, 0 for specific page, 1 for next)
     * @return HTML response with moved page results
     */
    protected HtmlResponse doMove(final ListForm form, final int move) {
        form.initialize();
        Integer pageNumber = form.pn;
        if (pageNumber != null && pageNumber > 0) {
            pageNumber = pageNumber + move;
            if (pageNumber < 1) {
                pageNumber = 1;
            }
            form.start = (pageNumber - 1) * form.getPageSize();
        }
        return doSearch(form);
    }

    // -----------------------------------------------------
    // Confirm
    // -------

    /**
     * Deletes a single document from the search index.
     *
     * @param form the delete form containing document ID
     * @return HTML response redirecting to the list page
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse delete(final DeleteForm form) {
        validate(form, messages -> {}, this::asListHtml);
        verifyToken(this::asListHtml);
        final String docId = form.docId;
        try {
            final QueryBuilder query = QueryBuilders.termQuery(fessConfig.getIndexFieldDocId(), docId);
            searchEngineClient.deleteByQuery(fessConfig.getIndexDocumentUpdateIndex(), query);
            saveInfo(messages -> messages.addSuccessDeleteDocFromIndex(GLOBAL));
        } catch (final Exception e) {
            logger.warn("Failed to process a request.", e);
            throwValidationError(messages -> messages.addErrorsFailedToDeleteDocInAdmin(GLOBAL), this::asListHtml);
        }
        return asListHtml();
    }

    /**
     * Deletes all documents matching the current search query.
     *
     * @param form the list form containing search criteria
     * @return HTML response redirecting to the list page
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse deleteall(final ListForm form) {
        validate(form, messages -> {}, this::asListHtml);
        verifyToken(this::asListHtml);
        try {
            searchHelper.deleteByQuery(request, form);
            saveInfo(messages -> messages.addSuccessDeleteDocFromIndex(GLOBAL));
        } catch (final InvalidQueryException e) {
            if (logger.isDebugEnabled()) {
                logger.debug("Invalid query: {}", form.q, e);
            }
            throwValidationError(e.getMessageCode(), this::asListHtml);
        }
        return asListHtml();
    }

    /**
     * Displays the form for creating a new document.
     *
     * @param form the create form
     * @return HTML response for the document creation form
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse createnew(final CreateForm form) {
        saveToken();
        form.initialize();
        form.crudMode = CrudMode.CREATE;
        getDoc(form).ifPresent(entity -> {
            form.doc = fessConfig.convertToEditableDoc(entity);
        });
        currentForm = form;
        return asEditHtml();
    }

    /**
     * Displays the form for editing an existing document.
     *
     * @param form the edit form containing document ID
     * @return HTML response for the document edit form
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse edit(final EditForm form) {
        validate(form, messages -> {}, this::asListHtml);
        getDoc(form).ifPresent(entity -> {
            form.doc = fessConfig.convertToEditableDoc(entity);
            joinMultipleValues(form.doc);
            form.id = (String) entity.remove(fessConfig.getIndexFieldId());
            form.seqNo = (Long) entity.remove(fessConfig.getIndexFieldSeqNo());
            form.primaryTerm = (Long) entity.remove(fessConfig.getIndexFieldPrimaryTerm());
        }).orElse(() -> {
            throwValidationError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(GLOBAL, form.id), this::asListHtml);
        });
        currentForm = form;
        saveToken();
        return asEditHtml();
    }

    /**
     * Creates a new document in the search index.
     *
     * @param form the create form containing document data
     * @return HTML response redirecting to the list page after creation
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse create(final CreateForm form) {
        currentForm = form;
        verifyCrudMode(form.crudMode, CrudMode.CREATE, this::asListHtml);
        validate(form, messages -> {}, this::asEditHtml);
        validateFields(form.doc, v -> throwValidationError(v, this::asEditHtml));
        validateFileUrl(form.doc, null);
        verifyToken(this::asEditHtml);
        getDoc(form).ifPresent(entity -> {
            try {
                stripSystemManagedFields(entity, form.doc);
                final Map<String, Object> doc = fessConfig.convertToStorableDoc(form.doc);
                doc.remove(fessConfig.getIndexFieldThumbnail());
                entity.putAll(doc);
                ComponentUtil.getCrawlingInfoHelper().setHostIfBlank(entity);

                final String newId = ComponentUtil.getCrawlingInfoHelper().generateId(entity);
                entity.put(fessConfig.getIndexFieldId(), newId);

                final String index = fessConfig.getIndexDocumentUpdateIndex();
                ComponentUtil.getLanguageHelper().updateDocument(entity);
                ComponentUtil.getTagTypeHelper().applyTags(List.of(entity));
                searchEngineClient.store(index, entity);
                saveInfo(messages -> messages.addSuccessCrudCreateCrudTable(GLOBAL));
            } catch (final Exception e) {
                logger.warn("Failed to add a document: docId={}",
                        LogUtil.sanitize(String.valueOf(entity.get(fessConfig.getIndexFieldDocId()))), e);
                throwValidationError(messages -> messages.addErrorsCrudFailedToCreateCrudTable(GLOBAL, buildThrowableMessage(e)),
                        this::asEditHtml);
            }
        }).orElse(() -> {
            throwValidationError(messages -> messages.addErrorsCrudFailedToCreateInstance(GLOBAL), this::asEditHtml);
        });
        return redirect(getClass());
    }

    /**
     * Updates an existing document in the search index.
     *
     * @param form the edit form containing updated document data
     * @return HTML response redirecting to the search results after update
     */
    @Execute
    @Secured({ ROLE })
    public HtmlResponse update(final EditForm form) {
        currentForm = form;
        verifyCrudMode(form.crudMode, CrudMode.EDIT, this::asListHtml);
        validate(form, messages -> {}, this::asEditHtml);
        validateFields(form.doc, v -> throwValidationError(v, this::asEditHtml));
        final OptionalEntity<Map<String, Object>> target = getDoc(form);
        validateFileUrl(form.doc, target.map(entity -> entity.get(fessConfig.getIndexFieldUrl())).orElse(null));
        verifyToken(this::asEditHtml);
        target.ifPresent(entity -> {
            final String index = fessConfig.getIndexDocumentUpdateIndex();
            try {
                stripSystemManagedFields(entity, form.doc);
                overlayOnStoredDoc(entity, fessConfig.convertToStorableDoc(form.doc));
                resetSkippedChunkStatus(entity);

                final String newId = ComponentUtil.getCrawlingInfoHelper().generateId(entity);
                final String oldId = (String) entity.get(fessConfig.getIndexFieldId());
                if (!newId.equals(oldId)) {
                    entity.put(fessConfig.getIndexFieldId(), newId);
                    entity.remove(fessConfig.getIndexFieldVersion());
                    final Long seqNo = (Long) entity.remove(fessConfig.getIndexFieldSeqNo());
                    final Long primaryTerm = (Long) entity.remove(fessConfig.getIndexFieldPrimaryTerm());
                    if (seqNo != null && primaryTerm != null && oldId != null) {
                        searchEngineClient.delete(index, oldId, seqNo, primaryTerm);
                    }
                }

                ComponentUtil.getLanguageHelper().updateDocument(entity);
                ComponentUtil.getTagTypeHelper().applyTags(List.of(entity));
                searchEngineClient.store(index, entity);
                saveInfo(messages -> messages.addSuccessCrudUpdateCrudTable(GLOBAL));
            } catch (final Exception e) {
                logger.warn("Failed to update a document: docId={}",
                        LogUtil.sanitize(String.valueOf(entity.get(fessConfig.getIndexFieldDocId()))), e);
                throwValidationError(messages -> messages.addErrorsCrudFailedToUpdateCrudTable(GLOBAL, buildThrowableMessage(e)),
                        this::asEditHtml);
            }
        }).orElse(() -> {
            throwValidationError(messages -> messages.addErrorsCrudCouldNotFindCrudTable(GLOBAL, form.id), this::asEditHtml);
        });
        if (StringUtil.isBlank(form.q)) {
            // the edit screen was opened without a query, so the list shows all documents
            return redirectWith(getClass(), moreUrl("search"));
        }
        return redirectWith(getClass(), moreUrl("search").params("q", URLEncoder.encode(form.q, Constants.CHARSET_UTF_8)));
    }

    /**
     * Overlays the values of the edit screen on a stored document. The thumbnail and the crawl configuration decide
     * what Fess fetches with the settings of a crawl, so this screen changes neither of them, and a stored thumbnail
     * is dropped when the URL changes. A field with several values that was shown as one text keeps them, unless the
     * text was changed.
     */
    private void overlayOnStoredDoc(final Map<String, Object> entity, final Map<String, Object> doc) {
        final String thumbnailField = fessConfig.getIndexFieldThumbnail();
        final String urlField = fessConfig.getIndexFieldUrl();
        doc.remove(thumbnailField);
        doc.remove(fessConfig.getIndexFieldConfigId());
        doc.entrySet().removeIf(e -> entity.get(e.getKey()) instanceof final List<?> values && toText(values).equals(e.getValue()));
        if (doc.containsKey(urlField) && !doc.get(urlField).equals(entity.get(urlField))) {
            entity.remove(thumbnailField);
        }
        entity.putAll(doc);
    }

    /**
     * Shows a field that is edited as one value but holds several, such as a title a crawl found twice, as one text.
     * {@code content} stays a list, because its chunks are shown one by one and are not edited.
     */
    private void joinMultipleValues(final Map<String, Object> doc) {
        final String contentField = fessConfig.getIndexFieldContent();
        doc.replaceAll((key, value) -> !contentField.equals(key) && value instanceof final List<?> values ? toText(values) : value);
    }

    private static String toText(final List<?> values) {
        // a text input drops line breaks and the posted text is trimmed, so both are done here to recognize an unchanged text
        return values.stream()
                .filter(Objects::nonNull)
                .map(Object::toString)
                .collect(Collectors.joining(", "))
                .replaceAll("[\r\n]", "")
                .trim();
    }

    // ===================================================================================
    //                                                                       Validation
    //                                                                           =========
    /**
     * Validates document fields according to index field requirements.
     *
     * @param doc the document to validate
     * @param throwError consumer to handle validation errors
     */
    public static void validateFields(final Map<String, Object> doc, final Consumer<VaMessenger<FessMessages>> throwError) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();

        try {
            if (!fessConfig.validateIndexRequiredFields(doc)) {
                throwError.accept(messages -> fessConfig.invalidIndexRequiredFields(doc)
                        .stream()
                        .forEach(s -> messages.addErrorsPropertyRequired("doc." + s, s)));
            }

            if (!fessConfig.validateIndexArrayFields(doc)) {
                throwError.accept(messages -> fessConfig.invalidIndexArrayFields(doc)
                        .stream()
                        .forEach(s -> messages.addErrorsPropertyTypeArray("doc." + s, s)));
            }
            if (!fessConfig.validateIndexDateFields(doc)) {
                throwError.accept(messages -> fessConfig.invalidIndexDateFields(doc)
                        .stream()
                        .forEach(s -> messages.addErrorsPropertyTypeDate("doc." + s, s)));
            }
            if (!fessConfig.validateIndexIntegerFields(doc)) {
                throwError.accept(messages -> fessConfig.invalidIndexIntegerFields(doc)
                        .stream()
                        .forEach(s -> messages.addErrorsPropertyTypeInteger("doc." + s, s)));
            }
            if (!fessConfig.validateIndexLongFields(doc)) {
                throwError.accept(messages -> fessConfig.invalidIndexLongFields(doc)
                        .stream()
                        .forEach(s -> messages.addErrorsPropertyTypeLong("doc." + s, s)));
            }
            if (!fessConfig.validateIndexFloatFields(doc)) {
                throwError.accept(messages -> fessConfig.invalidIndexFloatFields(doc)
                        .stream()
                        .forEach(s -> messages.addErrorsPropertyTypeFloat("doc." + s, s)));
            }
            if (!fessConfig.validateIndexDoubleFields(doc)) {
                throwError.accept(messages -> fessConfig.invalidIndexDoubleFields(doc)
                        .stream()
                        .forEach(s -> messages.addErrorsPropertyTypeDouble("doc." + s, s)));
            }
        } catch (final Exception e) {
            throwError.accept(messages -> messages.addErrorsCrudFailedToUpdateCrudTable(GLOBAL, e.getMessage()));
        }
    }

    /**
     * Refuses a URL of a file system that differs from the stored one. {@code /go/} reads such a file on the server,
     * so only a crawl decides which files those are. The path-mapped URL is checked as well, because {@code /go/}
     * decides on it and reads the stored one.
     */
    private void validateFileUrl(final Map<String, Object> doc, final Object storedUrl) {
        final String urlField = fessConfig.getIndexFieldUrl();
        final Object url = doc.get(urlField);
        if (url == null || url.equals(storedUrl)) {
            return;
        }
        final ProtocolHelper protocolHelper = ComponentUtil.getProtocolHelper();
        if (!(url instanceof final String value) || protocolHelper.isFileSystemPath(value)
                || protocolHelper.isFileSystemPath(ComponentUtil.getPathMappingHelper().replaceUrl(value))) {
            throwValidationError(messages -> messages.addErrorsFileUrlNotEditable("doc." + urlField), this::asEditHtml);
        }
    }

    // ===================================================================================
    //                                                                              JSP
    //                                                                           =========
    /**
     * Retrieves or creates a document entity based on the form data.
     *
     * @param form the form containing document information
     * @return optional entity containing the document data, or empty if not found
     */
    public static OptionalEntity<Map<String, Object>> getDoc(final CreateForm form) {
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final SearchEngineClient searchEngineClient = ComponentUtil.getSearchEngineClient();
        switch (form.crudMode) {
        case CrudMode.CREATE:
            final Map<String, Object> entity = new HashMap<>();
            entity.put(fessConfig.getIndexFieldDocId(), systemHelper.generateDocId(entity));
            return OptionalEntity.of(entity);
        case CrudMode.EDIT:
            final String docId;
            if (form.doc != null) {
                docId = (String) form.doc.get(fessConfig.getIndexFieldDocId());
            } else {
                docId = null;
            }
            if (StringUtil.isNotBlank(docId)) {
                return searchEngineClient.getDocument(fessConfig.getIndexDocumentUpdateIndex(), builder -> {
                    builder.setQuery(QueryBuilders.termQuery(fessConfig.getIndexFieldDocId(), docId));
                    return true;
                });
            }
            break;
        default:
            break;
        }
        return OptionalEntity.empty();
    }

    private HtmlResponse asListHtml() {
        return asHtml(path_AdminSearchlist_AdminSearchlistJsp);
    }

    private HtmlResponse asEditHtml() {
        return asHtml(path_AdminSearchlist_AdminSearchlistEditJsp).renderWith(data -> {
            registerExtraFields(data);
        });
    }

    private void registerExtraFields(final RenderData data) {
        final Set<String> arrayFieldSet = fessConfig.getIndexAdminArrayFieldSet();
        final Set<String> dateFieldSet = fessConfig.getIndexAdminDateFieldSet();
        final Set<String> integerFieldSet = fessConfig.getIndexAdminIntegerFieldSet();
        final Set<String> longFieldSet = fessConfig.getIndexAdminLongFieldSet();
        final Set<String> floatFieldSet = fessConfig.getIndexAdminFloatFieldSet();
        final Set<String> doubleFieldSet = fessConfig.getIndexAdminDoubleFieldSet();

        final Set<String> reservedFields = Set.of(fessConfig.getIndexFieldId(), fessConfig.getIndexFieldVersion(),
                fessConfig.getIndexFieldSeqNo(), fessConfig.getIndexFieldPrimaryTerm());

        // Collect candidate fields from config definitions and document keys
        final Set<String> candidateFields = new java.util.TreeSet<>(arrayFieldSet);
        candidateFields.addAll(dateFieldSet);
        candidateFields.addAll(integerFieldSet);
        candidateFields.addAll(longFieldSet);
        candidateFields.addAll(floatFieldSet);
        candidateFields.addAll(doubleFieldSet);
        final Map<String, Object> doc = currentForm != null ? currentForm.doc : null;
        if (doc != null) {
            candidateFields.addAll(doc.keySet());
        }

        registerContentReadOnly(data, doc);

        final Set<String> systemManagedFields = systemManagedFields();
        final String thumbnailField = fessConfig.getIndexFieldThumbnail();
        final List<String> extraFieldNames = new ArrayList<>();
        final Map<String, String> extraFieldTypes = new TreeMap<>();
        candidateFields.stream()
                .filter(key -> !STANDARD_EDIT_FIELDS.contains(key) && !reservedFields.contains(key) && !systemManagedFields.contains(key)
                        && !thumbnailField.equals(key))
                .forEach(key -> {
                    final String type;
                    if (arrayFieldSet.contains(key)) {
                        type = "array";
                    } else if (dateFieldSet.contains(key)) {
                        type = "date";
                    } else if (integerFieldSet.contains(key) || longFieldSet.contains(key) || floatFieldSet.contains(key)
                            || doubleFieldSet.contains(key)) {
                        type = "number";
                    } else {
                        type = "text";
                    }
                    extraFieldNames.add(key);
                    extraFieldTypes.put(key, type);
                });
        RenderDataUtil.register(data, "extraFieldNames", extraFieldNames);
        RenderDataUtil.register(data, "extraFieldTypes", extraFieldTypes);
    }

    /**
     * Registers how the {@code content} field is rendered in the edit screen. Three states:
     * <ul>
     * <li><b>editable</b> (plain string at or under the size gate, and every create): the normal
     * {@code doc.content} text input.</li>
     * <li><b>chunk list</b>: once a document has been processed by the content-chunk pipeline its
     * {@code content} is a {@code List<String>} of chunks rather than a single string; rendering that
     * in the editable text input would show Java's bracket-joined {@code List#toString()} and let a
     * submit overwrite the stored content with that garbage (desyncing it from
     * {@code content_chunk_vector}). Instead the chunks are registered as {@code contentChunks} and
     * rendered as a per-chunk collapsible read-only list, omitted from the submitted form so the
     * fetch-and-overlay in {@link #update} preserves them untouched.</li>
     * <li><b>too large</b>: when the total content length (string length, or sum of chunk lengths)
     * exceeds {@code page.searchlist.content.max.length} (default 100000 chars), no content body is
     * registered at all -- only {@code contentTooLarge} with the length (and chunk count for chunked
     * documents) for a metadata-only message. The gate is judged by the length of the ACTUALLY
     * fetched content, not the stored {@code content_length} field, which can be absent or stale.
     * An oversized plain string is likewise omitted from the form so the fetch-and-overlay preserves
     * it; {@link #stripSystemManagedFields} is deliberately NOT extended to the string case, so API
     * callers can still legitimately update large string content.</li>
     * </ul>
     *
     * @param data the render data to populate
     * @param doc the editable document map, or null
     */
    private void registerContentReadOnly(final RenderData data, final Map<String, Object> doc) {
        // The content field is referred to by the literal "content" throughout this screen (it is a
        // STANDARD_EDIT_FIELD and the JSP binds doc.content directly), so match that convention here.
        final Object content = doc != null ? doc.get("content") : null;
        final int maxLength = fessConfig.getPageSearchlistContentMaxLengthAsInteger();
        if (content instanceof final List<?> rawChunks) {
            final List<String> chunks = rawChunks.stream().map(String::valueOf).toList();
            final long totalLength = chunks.stream().mapToLong(String::length).sum();
            RenderDataUtil.register(data, "contentReadOnly", true);
            RenderDataUtil.register(data, "contentChunkCount", chunks.size());
            RenderDataUtil.register(data, "contentLength", totalLength);
            if (totalLength > maxLength) {
                RenderDataUtil.register(data, "contentTooLarge", true);
            } else {
                RenderDataUtil.register(data, "contentTooLarge", false);
                RenderDataUtil.register(data, "contentChunks", chunks);
            }
        } else if (content instanceof final String text && text.length() > maxLength) {
            RenderDataUtil.register(data, "contentReadOnly", true);
            RenderDataUtil.register(data, "contentTooLarge", true);
            RenderDataUtil.register(data, "contentLength", (long) text.length());
        } else {
            RenderDataUtil.register(data, "contentReadOnly", false);
            RenderDataUtil.register(data, "contentTooLarge", false);
        }
    }

    /**
     * Web-specific implementation of SearchRenderData for rendering search results in the admin interface.
     */
    protected static class WebRenderData extends SearchRenderData {

        /**
         * Default constructor.
         */
        protected WebRenderData() {
        }

        /**
         * Registers all search-related data for rendering in the web interface.
         *
         * @param data the render data to populate
         */
        public void register(final RenderData data) {
            RenderDataUtil.register(data, "queryId", queryId);
            RenderDataUtil.register(data, "documentItems", documentItems);
            RenderDataUtil.register(data, "facetResponse", facetResponse);
            RenderDataUtil.register(data, "appendHighlightParams", appendHighlightParams);
            RenderDataUtil.register(data, "execTime", execTime);
            RenderDataUtil.register(data, "pageSize", pageSize);
            RenderDataUtil.register(data, "fusionOffset", offset);
            RenderDataUtil.register(data, "currentPageNumber", currentPageNumber);
            RenderDataUtil.register(data, "allRecordCount", allRecordCount);
            RenderDataUtil.register(data, "allRecordCountRelation", allRecordCountRelation);
            RenderDataUtil.register(data, "allPageCount", allPageCount);
            RenderDataUtil.register(data, "existNextPage", existNextPage);
            RenderDataUtil.register(data, "existPrevPage", existPrevPage);
            RenderDataUtil.register(data, "currentStartRecordNumber", currentStartRecordNumber);
            RenderDataUtil.register(data, "currentEndRecordNumber", currentEndRecordNumber);
            RenderDataUtil.register(data, "pageNumberList", pageNumberList);
            RenderDataUtil.register(data, "partialResults", partialResults);
            RenderDataUtil.register(data, "timedOut", timedOut);
            RenderDataUtil.register(data, "shardFailed", shardFailed);
            RenderDataUtil.register(data, "queryTime", queryTime);
            RenderDataUtil.register(data, "searchQuery", searchQuery);
            RenderDataUtil.register(data, "requestedTime", requestedTime);
        }
    }
}

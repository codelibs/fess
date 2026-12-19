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

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.beans.util.BeanUtil;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.fess.Constants;
import org.codelibs.fess.app.pager.FailureUrlPager;
import org.codelibs.fess.entity.FailureUrlDetails;
import org.codelibs.fess.exception.ContainerNotAvailableException;
import org.codelibs.fess.helper.CrawlingConfigHelper;
import org.codelibs.fess.helper.SystemHelper;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.opensearch.client.BulkRejectedException;
import org.codelibs.fess.opensearch.client.SearchEngineClientException;
import org.codelibs.fess.opensearch.config.cbean.FailureUrlCB;
import org.codelibs.fess.opensearch.config.exbhv.FailureUrlBhv;
import org.codelibs.fess.opensearch.config.exentity.CrawlingConfig;
import org.codelibs.fess.opensearch.config.exentity.FailureUrl;
import org.codelibs.fess.taglib.FessFunctions;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.CredentialUrlUtil;
import org.codelibs.fess.util.CsvUtil;
import org.dbflute.cbean.result.PagingResultBean;
import org.dbflute.optional.OptionalEntity;

import com.orangesignal.csv.CsvWriter;

import jakarta.annotation.Resource;

/**
 * Service class for managing failure URLs that occur during web crawling.
 * Provides functionality to store, retrieve, and manage failed crawling attempts
 * with their associated error information.
 */
public class FailureUrlService {

    /** Logger instance for this class */
    private static final Logger logger = LogManager.getLogger(FailureUrlService.class);

    /**
     * Default constructor.
     */
    public FailureUrlService() {
        // Default constructor
    }

    /** The columns of the CSV export. The stack trace is not exported: it is long and not meant to be passed around. */
    protected static final List<String> CSV_COLUMNS =
            List.of("url", "errorName", "errorCount", "lastAccessTime", "httpStatusCode", "mimeType", "contentLength");

    /** Behavior class for FailureUrl entity operations */
    @Resource
    protected FailureUrlBhv failureUrlBhv;

    /** Configuration settings for Fess */
    @Resource
    protected FessConfig fessConfig;

    /**
     * Retrieves a paginated list of failure URLs based on the provided pager criteria.
     *
     * @param failureUrlPager the pager containing search criteria and pagination settings
     * @return a list of FailureUrl entities matching the criteria
     */
    public List<FailureUrl> getFailureUrlList(final FailureUrlPager failureUrlPager) {

        final PagingResultBean<FailureUrl> failureUrlList = failureUrlBhv.selectPage(cb -> {
            cb.paging(failureUrlPager.getPageSize(), failureUrlPager.getCurrentPageNumber());
            setupListCondition(cb, failureUrlPager);
        });

        // update pager
        BeanUtil.copyBeanToBean(failureUrlList, failureUrlPager, option -> option.include(Constants.PAGER_CONVERSION_RULE));
        failureUrlPager.setPageNumberList(failureUrlList.pageRange(op -> {
            op.rangeSize(fessConfig.getPagingPageRangeSizeAsInteger());
        }).createPageNumberList());

        return failureUrlList;
    }

    /**
     * Retrieves a specific failure URL by its ID.
     *
     * @param id the unique identifier of the failure URL
     * @return an OptionalEntity containing the FailureUrl if found, empty otherwise
     */
    public OptionalEntity<FailureUrl> getFailureUrl(final String id) {
        return failureUrlBhv.selectByPK(id);
    }

    /**
     * Stores or updates a failure URL entity in the data store.
     *
     * @param failureUrl the FailureUrl entity to store or update
     */
    public void store(final FailureUrl failureUrl) {

        failureUrlBhv.insertOrUpdate(failureUrl, op -> {
            op.setRefreshPolicy(Constants.TRUE);
        });

    }

    /**
     * Deletes a failure URL entity from the data store.
     *
     * @param failureUrl the FailureUrl entity to delete
     */
    public void delete(final FailureUrl failureUrl) {

        failureUrlBhv.delete(failureUrl, op -> {
            op.setRefreshPolicy(Constants.TRUE);
        });

    }

    /**
     * Sets up the condition builder for listing failure URLs with pagination and filtering.
     *
     * @param cb the condition builder to configure
     * @param failureUrlPager the pager containing filter criteria
     */
    protected void setupListCondition(final FailureUrlCB cb, final FailureUrlPager failureUrlPager) {
        if (failureUrlPager.id != null) {
            cb.query().docMeta().setId_Equal(failureUrlPager.id);
        }
        // TODO Long, Integer, String supported only.

        // setup condition
        cb.query().addOrderBy_LastAccessTime_Desc();

        buildSearchCondition(failureUrlPager, cb);
    }

    /**
     * Writes the failure URLs that match the criteria of the pager as CSV, the latest failure first: a
     * header row followed by one row per failure URL. The paging of the pager is ignored and the number
     * of rows is not limited, so the rows are read with a cursor and written one by one. The point in
     * time of the cursor is released when the write fails, for example when the client has gone.
     * The userinfo of a URL (user:password@) is removed, since the file is passed around.
     * The writer is flushed but not closed.
     *
     * @param pager the pager containing the filter criteria
     * @param writer the writer to write the CSV to
     * @throws IOException if writing fails
     */
    public void exportCsv(final FailureUrlPager pager, final Writer writer) throws IOException {
        // not closed: that would close the writer of the caller
        @SuppressWarnings("resource")
        final CsvWriter csvWriter = new CsvWriter(writer, CsvUtil.createCsvConfig());
        csvWriter.writeValues(CSV_COLUMNS);
        try {
            failureUrlBhv.selectCursor(cb -> {
                cb.query().addOrderBy_LastAccessTime_Desc();
                buildSearchCondition(pager, cb);
            }, entity -> writeRow(csvWriter, entity));
            csvWriter.flush();
        } catch (final UncheckedIOException e) {
            // thrown by the cursor handler, which cannot throw a checked exception
            throw e.getCause();
        }
    }

    private void writeRow(final CsvWriter csvWriter, final FailureUrl entity) {
        try {
            csvWriter
                    .writeValues(Stream
                            .of(CredentialUrlUtil.removeUserInfo(entity.getUrl()), entity.getErrorName(), entity.getErrorCount(),
                                    entity.getLastAccessTime() != null ? FessFunctions.formatDate(new Date(entity.getLastAccessTime()))
                                            : null,
                                    entity.getHttpStatusCode(), entity.getMimeType(), entity.getContentLength())
                            .map(CsvUtil::toCell)
                            .toList());
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Deletes all failure URLs that match the criteria specified in the pager.
     *
     * @param failureUrlPager the pager containing deletion criteria
     */
    public void deleteAll(final FailureUrlPager failureUrlPager) {
        failureUrlBhv.queryDelete(cb -> {
            buildSearchCondition(failureUrlPager, cb);
        });
    }

    /**
     * Builds search conditions for failure URL queries based on pager criteria.
     *
     * @param failureUrlPager the pager containing search criteria
     * @param cb the condition builder to configure with search conditions
     */
    private void buildSearchCondition(final FailureUrlPager failureUrlPager, final FailureUrlCB cb) {
        // search
        if (StringUtil.isNotBlank(failureUrlPager.url)) {
            cb.query().setUrl_Wildcard(FessAppService.checkWildcard(failureUrlPager.url));
        }

        if (StringUtil.isNotBlank(failureUrlPager.errorCountMax)) {
            cb.query().setErrorCount_LessEqual(Integer.parseInt(failureUrlPager.errorCountMax));
        }
        if (StringUtil.isNotBlank(failureUrlPager.errorCountMin)) {
            cb.query().setErrorCount_GreaterEqual(Integer.parseInt(failureUrlPager.errorCountMin));
        }

        if (StringUtil.isNotBlank(failureUrlPager.errorName)) {
            cb.query().setErrorName_Wildcard(FessAppService.checkWildcard(failureUrlPager.errorName));
        }

    }

    /**
     * Deletes all failure URLs associated with a specific configuration ID.
     *
     * @param configId the configuration ID to delete failure URLs for
     */
    public void deleteByConfigId(final String configId) {
        failureUrlBhv.queryDelete(cb -> {
            cb.query().setConfigId_Equal(configId);
        });
    }

    /**
     * Stores a new failure URL or updates an existing one with error information.
     * Creates a new failure URL entry or increments the error count for an existing URL.
     *
     * @param crawlingConfig the crawling configuration associated with the failure
     * @param errorName the name/type of the error that occurred
     * @param url the URL that failed to be crawled
     * @param e the exception that caused the failure
     * @return the stored or updated FailureUrl entity, or null if the exception should be ignored
     */
    public FailureUrl store(final CrawlingConfig crawlingConfig, final String errorName, final String url, final Throwable e) {
        return store(crawlingConfig, errorName, url, e, null);
    }

    /**
     * Stores a new failure URL or updates an existing one with error information and what is known
     * about the document. Every detail is assigned on every call, null included, so that the details
     * of an earlier failure of the same URL do not stay on the record when this failure has none.
     *
     * @param crawlingConfig the crawling configuration associated with the failure
     * @param errorName the name/type of the error that occurred
     * @param url the URL that failed to be crawled
     * @param e the exception that caused the failure
     * @param details the size, MIME type and HTTP status of the document, or null when none is known
     * @return the stored or updated FailureUrl entity, or null if the exception should be ignored
     */
    public FailureUrl store(final CrawlingConfig crawlingConfig, final String errorName, final String url, final Throwable e,
            final FailureUrlDetails details) {
        if (e instanceof ContainerNotAvailableException || isRecordedRejection(e)) {
            return null;
        }

        final FailureUrlBhv bhv = getFailureUrlBhv();
        final FailureUrl failureUrl = bhv.selectEntity(cb -> {
            cb.query().setUrl_Equal(url);
            if (crawlingConfig != null) {
                cb.query().setConfigId_Equal(crawlingConfig.getConfigId());
            }
        }).map(entity -> {
            entity.setErrorCount(entity.getErrorCount() + 1);
            return entity;
        }).orElseGet(() -> {
            final FailureUrl entity = new FailureUrl();
            entity.setErrorCount(1);
            entity.setUrl(url);
            if (crawlingConfig != null) {
                entity.setConfigId(crawlingConfig.getConfigId());
            }
            return entity;
        });

        failureUrl.setErrorName(errorName);
        failureUrl.setErrorLog(getStackTrace(e));
        failureUrl.setLastAccessTime(ComponentUtil.getSystemHelper().getCurrentTimeAsLong());
        failureUrl.setThreadName(Thread.currentThread().getName());
        failureUrl.setContentLength(details != null ? details.contentLength() : null);
        failureUrl.setMimeType(details != null ? details.mimeType() : null);
        failureUrl.setHttpStatusCode(details != null ? details.httpStatusCode() : null);

        bhv.insertOrUpdate(failureUrl, op -> {
            op.setRefreshPolicy(Constants.TRUE);
        });
        return failureUrl;
    }

    /**
     * Stores a failure URL for each rejected document, under its own URL and crawling configuration,
     * and marks the exception so that nothing else is stored for it. If one of them cannot be stored,
     * the exception is left unmarked and the caller records it as any other failure.
     *
     * @param e the exception that has the rejected documents
     * @param errorName the error name of the failure URLs
     */
    public void storeRejectedDocuments(final BulkRejectedException e, final String errorName) {
        final List<BulkRejectedException.RejectedDocument> rejectedDocuments = e.getRejectedDocuments();
        if (rejectedDocuments.isEmpty() || rejectedDocuments.stream().anyMatch(d -> d.url() == null)) {
            return;
        }
        try {
            final CrawlingConfigHelper crawlingConfigHelper = ComponentUtil.getCrawlingConfigHelper();
            for (final BulkRejectedException.RejectedDocument document : rejectedDocuments) {
                store(crawlingConfigHelper.getCrawlingConfig(document.configId()), errorName, document.url(),
                        new SearchEngineClientException("Failed to index a document: " + document.reason()));
            }
            e.setRecorded();
        } catch (final Exception ex) {
            logger.warn("Failed to store the failure URLs of {} rejected documents.", rejectedDocuments.size(), ex);
        }
    }

    /**
     * Checks whether the throwable is, or is caused by, a rejection of documents whose failure URLs have
     * already been stored, one for each document. A data store catches such a rejection while it works on
     * the document that filled the batch, and may wrap it.
     *
     * @param t the throwable
     * @return true if nothing more is to be stored for it
     */
    private boolean isRecordedRejection(final Throwable t) {
        return ExceptionUtils.getThrowableList(t)
                .stream()
                .anyMatch(cause -> cause instanceof final BulkRejectedException e && e.isRecorded());
    }

    /**
     * Returns the behavior used to store a failure URL.
     *
     * @return the failure URL behavior
     */
    protected FailureUrlBhv getFailureUrlBhv() {
        return ComponentUtil.getComponent(FailureUrlBhv.class);
    }

    /**
     * Extracts and returns the stack trace from a throwable as a string.
     * The stack trace is abbreviated if it exceeds the configured maximum length.
     *
     * @param t the throwable to extract the stack trace from
     * @return the stack trace as a string, or empty string if extraction fails
     */
    private String getStackTrace(final Throwable t) {
        final SystemHelper systemHelper = ComponentUtil.getSystemHelper();
        try (final StringWriter sw = new StringWriter(); final PrintWriter pw = new PrintWriter(sw)) {
            t.printStackTrace(pw);
            pw.flush();
            return systemHelper.abbreviateLongText(sw.toString());
        } catch (final IOException e) {
            logger.warn("Failed to print the stack trace {}", t.getMessage(), e);
        }
        return StringUtil.EMPTY;
    }
}

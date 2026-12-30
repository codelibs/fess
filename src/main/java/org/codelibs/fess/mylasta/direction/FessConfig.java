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

import org.lastaflute.core.direction.exception.ConfigPropertyNotFoundException;

/**
 * @author FreeGen
 */
public interface FessConfig extends FessEnv, org.codelibs.fess.mylasta.direction.FessProp {

    /** The key of the configuration. e.g. Fess */
    String DOMAIN_TITLE = "domain.title";

    /** The key of the configuration. e.g. default */
    String search_engine_TYPE = "search_engine.type";

    /** The key of the configuration. e.g. http://localhost:9200 */
    String search_engine_HTTP_URL = "search_engine.http.url";

    /** The key of the configuration. e.g.  */
    String search_engine_HTTP_SSL_certificate_authorities = "search_engine.http.ssl.certificate_authorities";

    /** The key of the configuration. e.g.  */
    String search_engine_USERNAME = "search_engine.username";

    /** The key of the configuration. e.g.  */
    String search_engine_PASSWORD = "search_engine.password";

    /** The key of the configuration. e.g. 10000 */
    String search_engine_heartbeat_interval = "search_engine.heartbeat_interval";

    /** The key of the configuration. e.g. 10000 */
    String search_engine_http_connection_timeout = "search_engine.http.connection_timeout";

    /** The key of the configuration. e.g. 300000 */
    String search_engine_http_socket_timeout = "search_engine.http.socket_timeout";

    /** The key of the configuration. e.g. aes */
    String APP_CIPHER_ALGORITHM = "app.cipher.algorithm";

    /** The key of the configuration. e.g. ___change__me___ */
    String APP_CIPHER_KEY = "app.cipher.key";

    /** The key of the configuration. e.g. sha256 */
    String APP_DIGEST_ALGORITHM = "app.digest.algorithm";

    /** The key of the configuration. e.g. bcrypt */
    String APP_PASSWORD_ALGORITHM = "app.password.algorithm";

    /** The key of the configuration. e.g. 10 */
    String APP_PASSWORD_BCRYPT_COST = "app.password.bcrypt.cost";

    /** The key of the configuration. e.g. true */
    String APP_PASSWORD_UPGRADE_ENABLED = "app.password.upgrade.enabled";

    /** The key of the configuration. e.g. (?i).*password|.*passphrase|.*key|.*token|.*secret */
    String APP_ENCRYPT_PROPERTY_PATTERN = "app.encrypt.property.pattern";

    /** The key of the configuration. e.g. .*password.*|.*secret.*|.*key.*|.*token.*|.*credential.*|.*auth.*|.*private.* */
    String APP_LOG_SENSITIVE_PROPERTY_PATTERN = "app.log.sensitive.property.pattern";

    /** The key of the configuration. e.g.  */
    String APP_EXTENSION_NAMES = "app.extension.names";

    /** The key of the configuration. e.g.  */
    String APP_AUDIT_LOG_FORMAT = "app.audit.log.format";

    /** The key of the configuration. e.g. true */
    String SCRIPT_AUDIT_LOG_ENABLED = "script.audit.log.enabled";

    /** The key of the configuration. e.g. 100 */
    String SCRIPT_AUDIT_LOG_MAX_LENGTH = "script.audit.log.max.length";

    /** The key of the configuration. e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Dhttp.maxConnections=20<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx512m<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:-OmitStackTraceInFastThrow<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=1m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=5<br>
     * -Djcifs.client.responseTimeout=30000<br>
     * -Djcifs.client.soTimeout=35000<br>
     * -Djcifs.client.connTimeout=60000<br>
     * -Djcifs.client.sessionTimeout=60000<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j.skipJansi=true<br>
     * -Dsun.java2d.cmm=sun.java2d.cmm.kcms.KcmsServiceProvider<br>
     * -Dorg.apache.pdfbox.rendering.UsePureJavaCMYKConversion=true<br>
     *  */
    String JVM_CRAWLER_OPTIONS = "jvm.crawler.options";

    /** The key of the configuration. e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx256m<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=1m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=30<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j.skipJansi=true<br>
     *  */
    String JVM_SUGGEST_OPTIONS = "jvm.suggest.options";

    /** The key of the configuration. e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx1g<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=1m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=30<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j.skipJansi=true<br>
     *  */
    String JVM_CHUNK_OPTIONS = "jvm.chunk.options";

    /** The key of the configuration. e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx256m<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:-OmitStackTraceInFastThrow<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=4m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=50<br>
     * -Djcifs.client.responseTimeout=30000<br>
     * -Djcifs.client.soTimeout=35000<br>
     * -Djcifs.client.connTimeout=60000<br>
     * -Djcifs.client.sessionTimeout=60000<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j.skipJansi=true<br>
     * -Dsun.java2d.cmm=sun.java2d.cmm.kcms.KcmsServiceProvider<br>
     * -Dorg.apache.pdfbox.rendering.UsePureJavaCMYKConversion=true<br>
     *  */
    String JVM_THUMBNAIL_OPTIONS = "jvm.thumbnail.options";

    /** The key of the configuration. e.g. default_crawler */
    String JOB_SYSTEM_JOB_IDS = "job.system.job.ids";

    /** The key of the configuration. e.g. Web Crawler - {0} */
    String JOB_TEMPLATE_TITLE_WEB = "job.template.title.web";

    /** The key of the configuration. e.g. File Crawler - {0} */
    String JOB_TEMPLATE_TITLE_FILE = "job.template.title.file";

    /** The key of the configuration. e.g. Data Crawler - {0} */
    String JOB_TEMPLATE_TITLE_DATA = "job.template.title.data";

    /** The key of the configuration. e.g. return container.getComponent("crawlJob").logLevel("info").webConfigIds([{0}]).fileConfigIds([{1}]).dataConfigIds([{2}]).jobExecutor(executor).execute(); */
    String JOB_TEMPLATE_SCRIPT = "job.template.script";

    /** The key of the configuration. e.g. 0 */
    String JOB_MAX_CRAWLER_PROCESSES = "job.max.crawler.processes";

    /** The key of the configuration. e.g. javascript */
    String JOB_DEFAULT_SCRIPT = "job.default.script";

    /** The key of the configuration. e.g.  */
    String JOB_SYSTEM_PROPERTY_FILTER_PATTERN = "job.system.property.filter.pattern";

    /** The key of the configuration. e.g. true */
    String JOB_STOP_PROCESSES_ON_SHUTDOWN = "job.stop.processes.on.shutdown";

    /** The key of the configuration. e.g. 0 */
    String PROCESSORS = "processors";

    /** The key of the configuration. e.g. java */
    String JAVA_COMMAND_PATH = "java.command.path";

    /** The key of the configuration. e.g. python */
    String PYTHON_COMMAND_PATH = "python.command.path";

    /** The key of the configuration. e.g. UTF-8 */
    String PATH_ENCODING = "path.encoding";

    /** The key of the configuration. e.g. true */
    String USE_OWN_TMP_DIR = "use.own.tmp.dir";

    /** The key of the configuration. e.g. 4000 */
    String MAX_LOG_OUTPUT_LENGTH = "max.log.output.length";

    /** The key of the configuration. e.g. 50 */
    String ADAPTIVE_LOAD_CONTROL = "adaptive.load.control";

    /** The key of the configuration. e.g. 100 */
    String WEB_LOAD_CONTROL = "web.load.control";

    /** The key of the configuration. e.g. 100 */
    String API_LOAD_CONTROL = "api.load.control";

    /** The key of the configuration. e.g. 1 */
    String LOAD_CONTROL_MONITOR_INTERVAL = "load.control.monitor.interval";

    /** The key of the configuration. e.g. ar,bg,bn,ca,ckb_IQ,cs,da,de,el,en_IE,en,es,et,eu,fa,fi,fr,gl,gu,he,hi,hr,hu,hy,id,it,ja,ko,lt,lv,mk,ml,nl,no,pa,pl,pt_BR,pt,ro,ru,si,sq,sv,ta,te,th,tl,tr,uk,ur,vi,zh_CN,zh_TW,zh */
    String SUPPORTED_LANGUAGES = "supported.languages";

    /** The key of the configuration. e.g. 60 */
    String API_ACCESS_TOKEN_LENGTH = "api.access.token.length";

    /** The key of the configuration. e.g.  */
    String API_ACCESS_TOKEN_REQUEST_PARAMETER = "api.access.token.request.parameter";

    /** The key of the configuration. e.g. Radmin-api */
    String API_ADMIN_ACCESS_PERMISSIONS = "api.admin.access.permissions";

    /** The key of the configuration. e.g.  */
    String API_SEARCH_ACCEPT_REFERERS = "api.search.accept.referers";

    /** The key of the configuration. e.g. false */
    String API_SEARCH_SCROLL = "api.search.scroll";

    /** The key of the configuration. e.g. false */
    String API_SEARCH_EXPORT = "api.search.export";

    /** The key of the configuration. e.g. 1000 */
    String API_SEARCH_EXPORT_MAX_SIZE = "api.search.export.max.size";

    /** The key of the configuration. e.g. title,url_link,last_modified,content_length,filetype */
    String API_SEARCH_EXPORT_FIELDS = "api.search.export.fields";

    /** The key of the configuration. e.g. 10 */
    String API_SEARCH_EXPORT_RATE_LIMIT_PER_MINUTE = "api.search.export.rate.limit.per.minute";

    /** The key of the configuration. e.g. false */
    String API_SEARCH_SIMILAR = "api.search.similar";

    /** The key of the configuration. e.g. 30 */
    String API_SEARCH_SIMILAR_RATE_LIMIT_PER_MINUTE = "api.search.similar.rate.limit.per.minute";

    /** The key of the configuration. e.g. Referrer-Policy:strict-origin-when-cross-origin */
    String API_JSON_RESPONSE_HEADERS = "api.json.response.headers";

    /** The key of the configuration. e.g. false */
    String API_JSON_RESPONSE_EXCEPTION_INCLUDED = "api.json.response.exception.included";

    /** The key of the configuration. e.g. Referrer-Policy:strict-origin-when-cross-origin */
    String API_GSA_RESPONSE_HEADERS = "api.gsa.response.headers";

    /** The key of the configuration. e.g. false */
    String API_GSA_RESPONSE_EXCEPTION_INCLUDED = "api.gsa.response.exception.included";

    /** The key of the configuration. e.g. Referrer-Policy:strict-origin-when-cross-origin */
    String API_DASHBOARD_RESPONSE_HEADERS = "api.dashboard.response.headers";

    /** The key of the configuration. e.g. * */
    String API_CORS_ALLOW_ORIGIN = "api.cors.allow.origin";

    /** The key of the configuration. e.g. GET, POST, OPTIONS, DELETE, PUT */
    String API_CORS_ALLOW_METHODS = "api.cors.allow.methods";

    /** The key of the configuration. e.g. 3600 */
    String API_CORS_MAX_AGE = "api.cors.max.age";

    /** The key of the configuration. e.g. Origin, Content-Type, Accept, Authorization, X-Requested-With, X-Fess-CSRF-Token */
    String API_CORS_ALLOW_HEADERS = "api.cors.allow.headers";

    /** The key of the configuration. e.g. true */
    String API_CORS_ALLOW_CREDENTIALS = "api.cors.allow.credentials";

    /** The key of the configuration. e.g. false */
    String API_JSONP_ENABLED = "api.jsonp.enabled";

    /** The key of the configuration. e.g. status,timed_out */
    String API_PING_search_engine_FIELDS = "api.ping.search_engine.fields";

    /** The key of the configuration. e.g. false */
    String RATE_LIMIT_ENABLED = "rate.limit.enabled";

    /** The key of the configuration. e.g. 100 */
    String RATE_LIMIT_REQUESTS_PER_WINDOW = "rate.limit.requests.per.window";

    /** The key of the configuration. e.g. 60000 */
    String RATE_LIMIT_WINDOW_MS = "rate.limit.window.ms";

    /** The key of the configuration. e.g. 300000 */
    String RATE_LIMIT_BLOCK_DURATION_MS = "rate.limit.block.duration.ms";

    /** The key of the configuration. e.g. 60 */
    String RATE_LIMIT_RETRY_AFTER_SECONDS = "rate.limit.retry.after.seconds";

    /** The key of the configuration. e.g. 127.0.0.1,::1 */
    String RATE_LIMIT_WHITELIST_IPS = "rate.limit.whitelist.ips";

    /** The key of the configuration. e.g.  */
    String RATE_LIMIT_BLOCKED_IPS = "rate.limit.blocked.ips";

    /** The key of the configuration. e.g. 127.0.0.1,::1 */
    String RATE_LIMIT_TRUSTED_PROXIES = "rate.limit.trusted.proxies";

    /** The key of the configuration. e.g. 1000 */
    String RATE_LIMIT_CLEANUP_INTERVAL = "rate.limit.cleanup.interval";

    /** The key of the configuration. e.g. 64 */
    String RATE_LIMIT_IPV6_PREFIX_LENGTH = "rate.limit.ipv6.prefix.length";

    /** The key of the configuration. e.g. false */
    String BOT_CHALLENGE_ENABLED = "bot.challenge.enabled";

    /** The key of the configuration. e.g.  */
    String BOT_CHALLENGE_SECRET = "bot.challenge.secret";

    /** The key of the configuration. e.g. 1800 */
    String BOT_CHALLENGE_TTL_SECONDS = "bot.challenge.ttl.seconds";

    /** The key of the configuration. e.g. 16 */
    String BOT_CHALLENGE_POW_DIFFICULTY_BITS = "bot.challenge.pow.difficulty.bits";

    /** The key of the configuration. e.g. /search,/chat,/api/v2/search,/api/v2/chat,/api/v2/documents,/api/v2/related-content,/api/v2/related-queries,/api/v1,/json,/suggest */
    String BOT_CHALLENGE_PATHS = "bot.challenge.paths";

    /** The key of the configuration. e.g.  */
    String BOT_CHALLENGE_EXEMPT_IPS = "bot.challenge.exempt.ips";

    /** The key of the configuration. e.g. Googlebot,bingbot */
    String BOT_CHALLENGE_EXEMPT_USER_AGENTS = "bot.challenge.exempt.user.agents";

    /** The key of the configuration. e.g.  */
    String VIRTUAL_HOST_HEADERS = "virtual.host.headers";

    /** The key of the configuration. e.g.  */
    String HTTP_PROXY_HOST = "http.proxy.host";

    /** The key of the configuration. e.g. 8080 */
    String HTTP_PROXY_PORT = "http.proxy.port";

    /** The key of the configuration. e.g.  */
    String HTTP_PROXY_USERNAME = "http.proxy.username";

    /** The key of the configuration. e.g.  */
    String HTTP_PROXY_PASSWORD = "http.proxy.password";

    /** The key of the configuration. e.g. 262144000 */
    String HTTP_FILEUPLOAD_MAX_SIZE = "http.fileupload.max.size";

    /** The key of the configuration. e.g. 262144 */
    String HTTP_FILEUPLOAD_THRESHOLD_SIZE = "http.fileupload.threshold.size";

    /** The key of the configuration. e.g. 10 */
    String HTTP_FILEUPLOAD_MAX_FILE_COUNT = "http.fileupload.max.file.count";

    /** The key of the configuration. e.g. 0 */
    String CRAWLER_HTTP_thread_pool_SIZE = "crawler.http.thread_pool.size";

    /** The key of the configuration. e.g. kryo */
    String CRAWLER_DATA_SERIALIZER = "crawler.data.serializer";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DATA_MAX_BYTES = "crawler.data.max.bytes";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH = "crawler.document.max.content.length";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH_MIMETYPES = "crawler.document.max.content.length.mimetypes";

    /** The key of the configuration. e.g. 100 */
    String CRAWLER_DOCUMENT_MAX_SITE_LENGTH = "crawler.document.max.site.length";

    /** The key of the configuration. e.g. UTF-8 */
    String CRAWLER_DOCUMENT_SITE_ENCODING = "crawler.document.site.encoding";

    /** The key of the configuration. e.g. unknown */
    String CRAWLER_DOCUMENT_UNKNOWN_HOSTNAME = "crawler.document.unknown.hostname";

    /** The key of the configuration. e.g. false */
    String CRAWLER_DOCUMENT_USE_SITE_ENCODING_ON_ENGLISH = "crawler.document.use.site.encoding.on.english";

    /** The key of the configuration. e.g. true */
    String CRAWLER_DOCUMENT_APPEND_DATA = "crawler.document.append.data";

    /** The key of the configuration. e.g. false */
    String CRAWLER_DOCUMENT_APPEND_FILENAME = "crawler.document.append.filename";

    /** The key of the configuration. e.g. 20 */
    String CRAWLER_DOCUMENT_MAX_ALPHANUM_TERM_SIZE = "crawler.document.max.alphanum.term.size";

    /** The key of the configuration. e.g. 10 */
    String CRAWLER_DOCUMENT_MAX_SYMBOL_TERM_SIZE = "crawler.document.max.symbol.term.size";

    /** The key of the configuration. e.g. false */
    String CRAWLER_DOCUMENT_DUPLICATE_TERM_REMOVED = "crawler.document.duplicate.term.removed";

    /** The key of the configuration. e.g. u0009u000Au000Bu000Cu000Du001Cu001Du001Eu001Fu0020u00A0u1680u180Eu2000u2001u2002u2003u2004u2005u2006u2007u2008u2009u200Au200Bu200Cu202Fu205Fu3000uFEFFuFFFDu00B6 */
    String CRAWLER_DOCUMENT_SPACE_CHARS = "crawler.document.space.chars";

    /** The key of the configuration. e.g. u002eu06d4u2e3cu3002 */
    String CRAWLER_DOCUMENT_FULLSTOP_CHARS = "crawler.document.fullstop.chars";

    /** The key of the configuration. e.g. UTF-8 */
    String CRAWLER_CRAWLING_DATA_ENCODING = "crawler.crawling.data.encoding";

    /** The key of the configuration. e.g. http,https */
    String CRAWLER_WEB_PROTOCOLS = "crawler.web.protocols";

    /** The key of the configuration. e.g. file,smb,smb1,ftp */
    String CRAWLER_FILE_PROTOCOLS = "crawler.file.protocols";

    /** The key of the configuration. e.g. ^FESS_ENV_.* */
    String CRAWLER_DATA_ENV_PARAM_KEY_PATTERN = "crawler.data.env.param.key.pattern";

    /** The key of the configuration. e.g. false */
    String CRAWLER_IGNORE_ROBOTS_TXT = "crawler.ignore.robots.txt";

    /** The key of the configuration. e.g. false */
    String CRAWLER_IGNORE_ROBOTS_TAGS = "crawler.ignore.robots.tags";

    /** The key of the configuration. e.g. true */
    String CRAWLER_IGNORE_CONTENT_EXCEPTION = "crawler.ignore.content.exception";

    /** The key of the configuration. e.g. true */
    String CRAWLER_IGNORE_MAX_CONTENT_LENGTH_EXCEPTION = "crawler.ignore.max.content.length.exception";

    /** The key of the configuration. e.g. true */
    String CRAWLER_IGNORE_ZIP_BOMB_EXCEPTION = "crawler.ignore.zip.bomb.exception";

    /** The key of the configuration. e.g. 2 */
    String CRAWLER_DOCUMENT_TIKA_MAX_COMPRESSION_RATIO = "crawler.document.tika.max.compression.ratio";

    /** The key of the configuration. e.g. 10000000 */
    String CRAWLER_DOCUMENT_TIKA_MAX_UNCOMPRESSION_SIZE = "crawler.document.tika.max.uncompression.size";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_TIKA_MAX_TEXT_BYTES = "crawler.document.tika.max.text.bytes";

    /** The key of the configuration. e.g. 404,403,410,401,5xx */
    String CRAWLER_FAILURE_URL_STATUS_CODES = "crawler.failure.url.status.codes";

    /** The key of the configuration. e.g. 60 */
    String CRAWLER_SYSTEM_MONITOR_INTERVAL = "crawler.system.monitor.interval";

    /** The key of the configuration. e.g. 10 */
    String CRAWLER_PROGRESS_INTERVAL = "crawler.progress.interval";

    /** The key of the configuration. e.g. true */
    String CRAWLER_HOTTHREAD_ignore_idle_threads = "crawler.hotthread.ignore_idle_threads";

    /** The key of the configuration. e.g. 500ms */
    String CRAWLER_HOTTHREAD_INTERVAL = "crawler.hotthread.interval";

    /** The key of the configuration. e.g. 10 */
    String CRAWLER_HOTTHREAD_SNAPSHOTS = "crawler.hotthread.snapshots";

    /** The key of the configuration. e.g. 3 */
    String CRAWLER_HOTTHREAD_THREADS = "crawler.hotthread.threads";

    /** The key of the configuration. e.g. 30s */
    String CRAWLER_HOTTHREAD_TIMEOUT = "crawler.hotthread.timeout";

    /** The key of the configuration. e.g. cpu */
    String CRAWLER_HOTTHREAD_TYPE = "crawler.hotthread.type";

    /** The key of the configuration. e.g. resourceName,X-Parsed-By,Content-Encoding.*,Content-Type.*,X-TIKA.*,tk:.*,X-FESS.* */
    String CRAWLER_METADATA_CONTENT_EXCLUDES = "crawler.metadata.content.excludes";

    /** The key of the configuration. e.g. dc:title,dc:description,dc:creator,dc:subject,dc:rights,w:Comments,Exif IFD0:Image Description,Exif IFD0:Artist,Exif IFD0:Copyright,Exif IFD0:Windows XP .*,Exif SubIFD:User Comment,Object Name,Headline,Caption/Abstract,By-line,By-line Title,Credit,Source,Copyright Notice,Sub-location,City,Province/State,Country/Primary Location Name,Special Instructions,tEXt tEXtEntry,iTXt iTXtEntry,zTXt zTXtEntry */
    String CRAWLER_METADATA_CONTENT_IMAGE_INCLUDES = "crawler.metadata.content.image.includes";

    /** The key of the configuration. e.g. title=title:string<br>
     * Title=title:string<br>
     * dc:title=title:string<br>
     * frontmatter.title=title:string<br>
     *  */
    String CRAWLER_METADATA_NAME_MAPPING = "crawler.metadata.name.mapping";

    /** The key of the configuration. e.g. //BODY */
    String CRAWLER_DOCUMENT_HTML_CONTENT_XPATH = "crawler.document.html.content.xpath";

    /** The key of the configuration. e.g. //HTML/@lang */
    String CRAWLER_DOCUMENT_HTML_LANG_XPATH = "crawler.document.html.lang.xpath";

    /** The key of the configuration. e.g. //META[@name='description']/@content */
    String CRAWLER_DOCUMENT_HTML_DIGEST_XPATH = "crawler.document.html.digest.xpath";

    /** The key of the configuration. e.g. //LINK[@rel='canonical'][1]/@href */
    String CRAWLER_DOCUMENT_HTML_CANONICAL_XPATH = "crawler.document.html.canonical.xpath";

    /** The key of the configuration. e.g. noscript,script,style,template,header,footer,aside,nav,a[rel=nofollow] */
    String CRAWLER_DOCUMENT_HTML_PRUNED_TAGS = "crawler.document.html.pruned.tags";

    /** The key of the configuration. e.g. 120 */
    String CRAWLER_DOCUMENT_HTML_MAX_DIGEST_LENGTH = "crawler.document.html.max.digest.length";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_HTML_DEFAULT_LANG = "crawler.document.html.default.lang";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_INDEX_PATTERNS = "crawler.document.html.default.include.index.patterns";

    /** The key of the configuration. e.g. (?i).*(css|js|jpeg|jpg|gif|png|bmp|wmv|xml|ico|exe) */
    String CRAWLER_DOCUMENT_HTML_DEFAULT_EXCLUDE_INDEX_PATTERNS = "crawler.document.html.default.exclude.index.patterns";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_SEARCH_PATTERNS = "crawler.document.html.default.include.search.patterns";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_HTML_DEFAULT_EXCLUDE_SEARCH_PATTERNS = "crawler.document.html.default.exclude.search.patterns";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_FILE_NAME_ENCODING = "crawler.document.file.name.encoding";

    /** The key of the configuration. e.g. No title. */
    String CRAWLER_DOCUMENT_FILE_NO_TITLE_LABEL = "crawler.document.file.no.title.label";

    /** The key of the configuration. e.g. false */
    String CRAWLER_DOCUMENT_FILE_IGNORE_EMPTY_CONTENT = "crawler.document.file.ignore.empty.content";

    /** The key of the configuration. e.g. 100 */
    String CRAWLER_DOCUMENT_FILE_MAX_TITLE_LENGTH = "crawler.document.file.max.title.length";

    /** The key of the configuration. e.g. 200 */
    String CRAWLER_DOCUMENT_FILE_MAX_DIGEST_LENGTH = "crawler.document.file.max.digest.length";

    /** The key of the configuration. e.g. true */
    String CRAWLER_DOCUMENT_FILE_APPEND_META_CONTENT = "crawler.document.file.append.meta.content";

    /** The key of the configuration. e.g. true */
    String CRAWLER_DOCUMENT_FILE_APPEND_BODY_CONTENT = "crawler.document.file.append.body.content";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_FILE_DEFAULT_LANG = "crawler.document.file.default.lang";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_INDEX_PATTERNS = "crawler.document.file.default.include.index.patterns";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_INDEX_PATTERNS = "crawler.document.file.default.exclude.index.patterns";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_SEARCH_PATTERNS = "crawler.document.file.default.include.search.patterns";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_SEARCH_PATTERNS = "crawler.document.file.default.exclude.search.patterns";

    /** The key of the configuration. e.g. true */
    String CRAWLER_DOCUMENT_FILE_OWNER_ENABLED = "crawler.document.file.owner.enabled";

    /** The key of the configuration. e.g. true */
    String CRAWLER_DOCUMENT_FILE_LAST_MODIFIER_ENABLED = "crawler.document.file.last.modifier.enabled";

    /** The key of the configuration. e.g. true */
    String CRAWLER_DOCUMENT_CACHE_ENABLED = "crawler.document.cache.enabled";

    /** The key of the configuration. e.g. 2621440 */
    String CRAWLER_DOCUMENT_CACHE_MAX_SIZE = "crawler.document.cache.max.size";

    /** The key of the configuration. e.g. text/html */
    String CRAWLER_DOCUMENT_CACHE_SUPPORTED_MIMETYPES = "crawler.document.cache.supported.mimetypes";

    /** The key of the configuration. e.g. text/html */
    String CRAWLER_DOCUMENT_CACHE_HTML_MIMETYPES = "crawler.document.cache.html.mimetypes";

    /** The key of the configuration. e.g.  */
    String CRAWLER_DOCUMENT_MIMETYPE_EXTENSION_OVERRIDES = "crawler.document.mimetype.extension.overrides";

    /** The key of the configuration. e.g. false */
    String CRAWLER_DOCUMENT_OCR_ENABLED = "crawler.document.ocr.enabled";

    /** The key of the configuration. e.g. eng */
    String CRAWLER_DOCUMENT_OCR_LANGUAGE = "crawler.document.ocr.language";

    /** The key of the configuration. e.g. 120 */
    String CRAWLER_DOCUMENT_OCR_TIMEOUT = "crawler.document.ocr.timeout";

    /** The key of the configuration. e.g. 0 */
    String CRAWLER_DOCUMENT_OCR_PDF_MAX_SIZE = "crawler.document.ocr.pdf.max.size";

    /** The key of the configuration. e.g. true */
    String INDEXER_THREAD_DUMP_ENABLED = "indexer.thread.dump.enabled";

    /** The key of the configuration. e.g. 1000 */
    String INDEXER_UNPROCESSED_DOCUMENT_SIZE = "indexer.unprocessed.document.size";

    /** The key of the configuration. e.g. true */
    String INDEXER_CLICK_COUNT_ENABLED = "indexer.click.count.enabled";

    /** The key of the configuration. e.g. true */
    String INDEXER_FAVORITE_COUNT_ENABLED = "indexer.favorite.count.enabled";

    /** The key of the configuration. e.g. 5000 */
    String INDEXER_WEBFS_COMMIT_MARGIN_TIME = "indexer.webfs.commit.margin.time";

    /** The key of the configuration. e.g. 3600 */
    String INDEXER_WEBFS_MAX_EMPTY_LIST_COUNT = "indexer.webfs.max.empty.list.count";

    /** The key of the configuration. e.g. 10000 */
    String INDEXER_WEBFS_UPDATE_INTERVAL = "indexer.webfs.update.interval";

    /** The key of the configuration. e.g. 10 */
    String INDEXER_WEBFS_MAX_DOCUMENT_CACHE_SIZE = "indexer.webfs.max.document.cache.size";

    /** The key of the configuration. e.g. 1048576 */
    String INDEXER_WEBFS_MAX_DOCUMENT_REQUEST_SIZE = "indexer.webfs.max.document.request.size";

    /** The key of the configuration. e.g. 10000 */
    String INDEXER_DATA_MAX_DOCUMENT_CACHE_SIZE = "indexer.data.max.document.cache.size";

    /** The key of the configuration. e.g. 1048576 */
    String INDEXER_DATA_MAX_DOCUMENT_REQUEST_SIZE = "indexer.data.max.document.request.size";

    /** The key of the configuration. e.g. 100 */
    String INDEXER_DATA_MAX_DELETE_CACHE_SIZE = "indexer.data.max.delete.cache.size";

    /** The key of the configuration. e.g. 10 */
    String INDEXER_DATA_MAX_REDIRECT_COUNT = "indexer.data.max.redirect.count";

    /** The key of the configuration. e.g. content,important_content,title */
    String INDEXER_LANGUAGE_FIELDS = "indexer.language.fields";

    /** The key of the configuration. e.g. 1000 */
    String INDEXER_LANGUAGE_DETECT_LENGTH = "indexer.language.detect.length";

    /** The key of the configuration. e.g. 10000 */
    String INDEXER_MAX_RESULT_WINDOW_SIZE = "indexer.max.result.window.size";

    /** The key of the configuration. e.g. 50000 */
    String INDEXER_MAX_SEARCH_DOC_SIZE = "indexer.max.search.doc.size";

    /** The key of the configuration. e.g. default */
    String INDEX_CODEC = "index.codec";

    /** The key of the configuration. e.g. 5 */
    String INDEX_number_of_shards = "index.number_of_shards";

    /** The key of the configuration. e.g. 0-1 */
    String INDEX_auto_expand_replicas = "index.auto_expand_replicas";

    /** The key of the configuration. e.g. SHA-512 */
    String INDEX_ID_DIGEST_ALGORITHM = "index.id.digest.algorithm";

    /** The key of the configuration. e.g. admin */
    String INDEX_USER_initial_password = "index.user.initial_password";

    /** The key of the configuration. e.g. favorite_count */
    String INDEX_FIELD_favorite_count = "index.field.favorite_count";

    /** The key of the configuration. e.g. click_count */
    String INDEX_FIELD_click_count = "index.field.click_count";

    /** The key of the configuration. e.g. config_id */
    String INDEX_FIELD_config_id = "index.field.config_id";

    /** The key of the configuration. e.g. expires */
    String INDEX_FIELD_EXPIRES = "index.field.expires";

    /** The key of the configuration. e.g. url */
    String INDEX_FIELD_URL = "index.field.url";

    /** The key of the configuration. e.g. doc_id */
    String INDEX_FIELD_doc_id = "index.field.doc_id";

    /** The key of the configuration. e.g. _id */
    String INDEX_FIELD_ID = "index.field.id";

    /** The key of the configuration. e.g. _version */
    String INDEX_FIELD_VERSION = "index.field.version";

    /** The key of the configuration. e.g. _seq_no */
    String INDEX_FIELD_seq_no = "index.field.seq_no";

    /** The key of the configuration. e.g. _primary_term */
    String INDEX_FIELD_primary_term = "index.field.primary_term";

    /** The key of the configuration. e.g. lang */
    String INDEX_FIELD_LANG = "index.field.lang";

    /** The key of the configuration. e.g. has_cache */
    String INDEX_FIELD_has_cache = "index.field.has_cache";

    /** The key of the configuration. e.g. last_modified */
    String INDEX_FIELD_last_modified = "index.field.last_modified";

    /** The key of the configuration. e.g. etag */
    String INDEX_FIELD_ETAG = "index.field.etag";

    /** The key of the configuration. e.g. owner */
    String INDEX_FIELD_OWNER = "index.field.owner";

    /** The key of the configuration. e.g. last_modifier */
    String INDEX_FIELD_last_modifier = "index.field.last_modifier";

    /** The key of the configuration. e.g. anchor */
    String INDEX_FIELD_ANCHOR = "index.field.anchor";

    /** The key of the configuration. e.g. segment */
    String INDEX_FIELD_SEGMENT = "index.field.segment";

    /** The key of the configuration. e.g. role */
    String INDEX_FIELD_ROLE = "index.field.role";

    /** The key of the configuration. e.g. boost */
    String INDEX_FIELD_BOOST = "index.field.boost";

    /** The key of the configuration. e.g. created */
    String INDEX_FIELD_CREATED = "index.field.created";

    /** The key of the configuration. e.g. timestamp */
    String INDEX_FIELD_TIMESTAMP = "index.field.timestamp";

    /** The key of the configuration. e.g. label */
    String INDEX_FIELD_LABEL = "index.field.label";

    /** The key of the configuration. e.g. tag */
    String INDEX_FIELD_TAG = "index.field.tag";

    /** The key of the configuration. e.g. mimetype */
    String INDEX_FIELD_MIMETYPE = "index.field.mimetype";

    /** The key of the configuration. e.g. parent_id */
    String INDEX_FIELD_parent_id = "index.field.parent_id";

    /** The key of the configuration. e.g. important_content */
    String INDEX_FIELD_important_content = "index.field.important_content";

    /** The key of the configuration. e.g. content */
    String INDEX_FIELD_CONTENT = "index.field.content";

    /** The key of the configuration. e.g. content_minhash_bits */
    String INDEX_FIELD_content_minhash_bits = "index.field.content_minhash_bits";

    /** The key of the configuration. e.g. cache */
    String INDEX_FIELD_CACHE = "index.field.cache";

    /** The key of the configuration. e.g. digest */
    String INDEX_FIELD_DIGEST = "index.field.digest";

    /** The key of the configuration. e.g. title */
    String INDEX_FIELD_TITLE = "index.field.title";

    /** The key of the configuration. e.g. host */
    String INDEX_FIELD_HOST = "index.field.host";

    /** The key of the configuration. e.g. site */
    String INDEX_FIELD_SITE = "index.field.site";

    /** The key of the configuration. e.g. content_length */
    String INDEX_FIELD_content_length = "index.field.content_length";

    /** The key of the configuration. e.g. filetype */
    String INDEX_FIELD_FILETYPE = "index.field.filetype";

    /** The key of the configuration. e.g. filename */
    String INDEX_FIELD_FILENAME = "index.field.filename";

    /** The key of the configuration. e.g. thumbnail */
    String INDEX_FIELD_THUMBNAIL = "index.field.thumbnail";

    /** The key of the configuration. e.g. virtual_host */
    String INDEX_FIELD_virtual_host = "index.field.virtual_host";

    /** The key of the configuration. e.g. content_title */
    String RESPONSE_FIELD_content_title = "response.field.content_title";

    /** The key of the configuration. e.g. content_description */
    String RESPONSE_FIELD_content_description = "response.field.content_description";

    /** The key of the configuration. e.g. url_link */
    String RESPONSE_FIELD_url_link = "response.field.url_link";

    /** The key of the configuration. e.g. site_path */
    String RESPONSE_FIELD_site_path = "response.field.site_path";

    /** The key of the configuration. e.g. 50 */
    String RESPONSE_MAX_TITLE_LENGTH = "response.max.title.length";

    /** The key of the configuration. e.g. 100 */
    String RESPONSE_MAX_SITE_PATH_LENGTH = "response.max.site.path.length";

    /** The key of the configuration. e.g. true */
    String RESPONSE_HIGHLIGHT_content_title_ENABLED = "response.highlight.content_title.enabled";

    /** The key of the configuration. e.g. application/pdf,text/plain */
    String RESPONSE_INLINE_MIMETYPES = "response.inline.mimetypes";

    /** The key of the configuration. e.g. text/html=X-XSS-Protection: 1; mode=block<br>
     * text/html=X-Frame-Options: SAMEORIGIN<br>
     *  */
    String RESPONSE_HEADERS = "response.headers";

    /** The key of the configuration. e.g. fess.search */
    String INDEX_DOCUMENT_SEARCH_INDEX = "index.document.search.index";

    /** The key of the configuration. e.g. fess.update */
    String INDEX_DOCUMENT_UPDATE_INDEX = "index.document.update.index";

    /** The key of the configuration. e.g. fess */
    String INDEX_DOCUMENT_SUGGEST_INDEX = "index.document.suggest.index";

    /** The key of the configuration. e.g. fess_crawler */
    String INDEX_DOCUMENT_CRAWLER_INDEX = "index.document.crawler.index";

    /** The key of the configuration. e.g. 10 */
    String INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_shards = "index.document.crawler.queue.number_of_shards";

    /** The key of the configuration. e.g. 10 */
    String INDEX_DOCUMENT_CRAWLER_DATA_number_of_shards = "index.document.crawler.data.number_of_shards";

    /** The key of the configuration. e.g. 10 */
    String INDEX_DOCUMENT_CRAWLER_FILTER_number_of_shards = "index.document.crawler.filter.number_of_shards";

    /** The key of the configuration. e.g. 1 */
    String INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_replicas = "index.document.crawler.queue.number_of_replicas";

    /** The key of the configuration. e.g. 1 */
    String INDEX_DOCUMENT_CRAWLER_DATA_number_of_replicas = "index.document.crawler.data.number_of_replicas";

    /** The key of the configuration. e.g. 1 */
    String INDEX_DOCUMENT_CRAWLER_FILTER_number_of_replicas = "index.document.crawler.filter.number_of_replicas";

    /** The key of the configuration. e.g. fess_config */
    String INDEX_CONFIG_INDEX = "index.config.index";

    /** The key of the configuration. e.g. fess_user */
    String INDEX_USER_INDEX = "index.user.index";

    /** The key of the configuration. e.g. fess_log */
    String INDEX_LOG_INDEX = "index.log.index";

    /** The key of the configuration. e.g.  */
    String INDEX_DICTIONARY_PREFIX = "index.dictionary.prefix";

    /** The key of the configuration. e.g. lang,role,label,anchor,virtual_host */
    String INDEX_ADMIN_ARRAY_FIELDS = "index.admin.array.fields";

    /** The key of the configuration. e.g. expires,created,timestamp,last_modified */
    String INDEX_ADMIN_DATE_FIELDS = "index.admin.date.fields";

    /** The key of the configuration. e.g.  */
    String INDEX_ADMIN_INTEGER_FIELDS = "index.admin.integer.fields";

    /** The key of the configuration. e.g. content_length,favorite_count,click_count */
    String INDEX_ADMIN_LONG_FIELDS = "index.admin.long.fields";

    /** The key of the configuration. e.g. boost */
    String INDEX_ADMIN_FLOAT_FIELDS = "index.admin.float.fields";

    /** The key of the configuration. e.g.  */
    String INDEX_ADMIN_DOUBLE_FIELDS = "index.admin.double.fields";

    /** The key of the configuration. e.g. url,title,role,boost */
    String INDEX_ADMIN_REQUIRED_FIELDS = "index.admin.required.fields";

    /** The key of the configuration. e.g. 3m */
    String INDEX_SEARCH_TIMEOUT = "index.search.timeout";

    /** The key of the configuration. e.g. 3m */
    String INDEX_SCROLL_SEARCH_TIMEOUT = "index.scroll.search.timeout";

    /** The key of the configuration. e.g. 3m */
    String INDEX_INDEX_TIMEOUT = "index.index.timeout";

    /** The key of the configuration. e.g. 3m */
    String INDEX_BULK_TIMEOUT = "index.bulk.timeout";

    /** The key of the configuration. e.g. 3m */
    String INDEX_DELETE_TIMEOUT = "index.delete.timeout";

    /** The key of the configuration. e.g. 10m */
    String INDEX_HEALTH_TIMEOUT = "index.health.timeout";

    /** The key of the configuration. e.g. 1m */
    String INDEX_INDICES_TIMEOUT = "index.indices.timeout";

    /** The key of the configuration. e.g. text/html=html<br>
     * application/msword=word<br>
     * application/vnd.openxmlformats-officedocument.wordprocessingml.document=word<br>
     * application/vnd.ms-excel=excel<br>
     * application/vnd.ms-excel.sheet.2=excel<br>
     * application/vnd.ms-excel.sheet.3=excel<br>
     * application/vnd.ms-excel.sheet.4=excel<br>
     * application/vnd.ms-excel.workspace.3=excel<br>
     * application/vnd.ms-excel.workspace.4=excel<br>
     * application/vnd.openxmlformats-officedocument.spreadsheetml.sheet=excel<br>
     * application/vnd.ms-powerpoint=powerpoint<br>
     * application/vnd.openxmlformats-officedocument.presentationml.presentation=powerpoint<br>
     * application/vnd.oasis.opendocument.text=odt<br>
     * application/vnd.oasis.opendocument.spreadsheet=ods<br>
     * application/vnd.oasis.opendocument.presentation=odp<br>
     * application/pdf=pdf<br>
     * application/x-fictionbook+xml=fb2<br>
     * application/e-pub+zip=epub<br>
     * application/x-ibooks+zip=ibooks<br>
     * text/plain=txt<br>
     * application/rtf=rtf<br>
     * application/vnd.ms-htmlhelp=chm<br>
     * application/zip=zip<br>
     * application/x-7z-comressed=7z<br>
     * application/x-bzip=bz<br>
     * application/x-bzip2=bz2<br>
     * application/x-tar=tar<br>
     * application/x-rar-compressed=rar<br>
     * video/3gp=3gp<br>
     * video/3g2=3g2<br>
     * video/x-msvideo=avi<br>
     * video/x-flv=flv<br>
     * video/mpeg=mpeg<br>
     * video/mp4=mp4<br>
     * video/ogv=ogv<br>
     * video/quicktime=qt<br>
     * video/x-m4v=m4v<br>
     * audio/x-aif=aif<br>
     * audio/midi=midi<br>
     * audio/mpga=mpga<br>
     * audio/mp4=mp4a<br>
     * audio/ogg=oga<br>
     * audio/x-wav=wav<br>
     * image/webp=webp<br>
     * image/bmp=bmp<br>
     * image/x-icon=ico<br>
     * image/x-icon=ico<br>
     * image/png=png<br>
     * image/svg+xml=svg<br>
     * image/tiff=tiff<br>
     * image/jpeg=jpg<br>
     *  */
    String INDEX_FILETYPE = "index.filetype";

    /** The key of the configuration. e.g. 100 */
    String INDEX_REINDEX_SIZE = "index.reindex.size";

    /** The key of the configuration. e.g. {"source":{"index":"__SOURCE_INDEX__","size":__SIZE__},"dest":{"index":"__DEST_INDEX__"},"script":{"source":"__SCRIPT_SOURCE__"}} */
    String INDEX_REINDEX_BODY = "index.reindex.body";

    /** The key of the configuration. e.g. adaptive */
    String INDEX_REINDEX_requests_per_second = "index.reindex.requests_per_second";

    /** The key of the configuration. e.g. false */
    String INDEX_REINDEX_REFRESH = "index.reindex.refresh";

    /** The key of the configuration. e.g. 1m */
    String INDEX_REINDEX_TIMEOUT = "index.reindex.timeout";

    /** The key of the configuration. e.g. 5m */
    String INDEX_REINDEX_SCROLL = "index.reindex.scroll";

    /** The key of the configuration. e.g.  */
    String INDEX_REINDEX_max_docs = "index.reindex.max_docs";

    /** The key of the configuration. e.g. 1000 */
    String QUERY_MAX_LENGTH = "query.max.length";

    /** The key of the configuration. e.g. 10000 */
    String QUERY_TIMEOUT = "query.timeout";

    /** The key of the configuration. e.g. true */
    String QUERY_TIMEOUT_LOGGING = "query.timeout.logging";

    /** The key of the configuration. e.g. 10000 */
    String QUERY_TRACK_TOTAL_HITS = "query.track.total.hits";

    /** The key of the configuration. e.g. location */
    String QUERY_GEO_FIELDS = "query.geo.fields";

    /** The key of the configuration. e.g. browser_lang */
    String QUERY_BROWSER_LANG_PARAMETER_NAME = "query.browser.lang.parameter.name";

    /** The key of the configuration. e.g. true */
    String QUERY_REPLACE_TERM_WITH_PREFIX_QUERY = "query.replace.term.with.prefix.query";

    /** The key of the configuration. e.g. -1 */
    String QUERY_ORSEARCH_MIN_HIT_COUNT = "query.orsearch.min.hit.count";

    /** The key of the configuration. e.g. u0021u002Cu002Eu003Fu0589u061Fu06D4u0700u0701u0702u0964u104Au104Bu1362u1367u1368u166Eu1803u1809u203Cu203Du2047u2048u2049u3002uFE52uFE57uFF01uFF0EuFF1FuFF61 */
    String QUERY_HIGHLIGHT_TERMINAL_CHARS = "query.highlight.terminal.chars";

    /** The key of the configuration. e.g. 60 */
    String QUERY_HIGHLIGHT_FRAGMENT_SIZE = "query.highlight.fragment.size";

    /** The key of the configuration. e.g. 2 */
    String QUERY_HIGHLIGHT_NUMBER_OF_FRAGMENTS = "query.highlight.number.of.fragments";

    /** The key of the configuration. e.g. fvh */
    String QUERY_HIGHLIGHT_TYPE = "query.highlight.type";

    /** The key of the configuration. e.g. &lt;strong&gt; */
    String QUERY_HIGHLIGHT_TAG_PRE = "query.highlight.tag.pre";

    /** The key of the configuration. e.g. &lt;/strong&gt; */
    String QUERY_HIGHLIGHT_TAG_POST = "query.highlight.tag.post";

    /** The key of the configuration. e.g. u0009u000Au0013u0020 */
    String QUERY_HIGHLIGHT_BOUNDARY_CHARS = "query.highlight.boundary.chars";

    /** The key of the configuration. e.g. 20 */
    String QUERY_HIGHLIGHT_BOUNDARY_MAX_SCAN = "query.highlight.boundary.max.scan";

    /** The key of the configuration. e.g. chars */
    String QUERY_HIGHLIGHT_BOUNDARY_SCANNER = "query.highlight.boundary.scanner";

    /** The key of the configuration. e.g. default */
    String QUERY_HIGHLIGHT_ENCODER = "query.highlight.encoder";

    /** The key of the configuration. e.g. false */
    String QUERY_HIGHLIGHT_FORCE_SOURCE = "query.highlight.force.source";

    /** The key of the configuration. e.g. span */
    String QUERY_HIGHLIGHT_FRAGMENTER = "query.highlight.fragmenter";

    /** The key of the configuration. e.g. -1 */
    String QUERY_HIGHLIGHT_FRAGMENT_OFFSET = "query.highlight.fragment.offset";

    /** The key of the configuration. e.g. 0 */
    String QUERY_HIGHLIGHT_NO_MATCH_SIZE = "query.highlight.no.match.size";

    /** The key of the configuration. e.g. score */
    String QUERY_HIGHLIGHT_ORDER = "query.highlight.order";

    /** The key of the configuration. e.g. 256 */
    String QUERY_HIGHLIGHT_PHRASE_LIMIT = "query.highlight.phrase.limit";

    /** The key of the configuration. e.g. hl_content,digest */
    String QUERY_HIGHLIGHT_CONTENT_DESCRIPTION_FIELDS = "query.highlight.content.description.fields";

    /** The key of the configuration. e.g. true */
    String QUERY_HIGHLIGHT_BOUNDARY_POSITION_DETECT = "query.highlight.boundary.position.detect";

    /** The key of the configuration. e.g. query */
    String QUERY_HIGHLIGHT_TEXT_FRAGMENT_TYPE = "query.highlight.text.fragment.type";

    /** The key of the configuration. e.g. 3 */
    String QUERY_HIGHLIGHT_TEXT_FRAGMENT_SIZE = "query.highlight.text.fragment.size";

    /** The key of the configuration. e.g. 5 */
    String QUERY_HIGHLIGHT_TEXT_FRAGMENT_PREFIX_LENGTH = "query.highlight.text.fragment.prefix.length";

    /** The key of the configuration. e.g. 5 */
    String QUERY_HIGHLIGHT_TEXT_FRAGMENT_SUFFIX_LENGTH = "query.highlight.text.fragment.suffix.length";

    /** The key of the configuration. e.g. 100000 */
    String QUERY_MAX_SEARCH_RESULT_OFFSET = "query.max.search.result.offset";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_DEFAULT_FIELDS = "query.additional.default.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_RESPONSE_FIELDS = "query.additional.response.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_API_RESPONSE_FIELDS = "query.additional.api.response.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_SCROLL_RESPONSE_FIELDS = "query.additional.scroll.response.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_CACHE_RESPONSE_FIELDS = "query.additional.cache.response.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_HIGHLIGHTED_FIELDS = "query.additional.highlighted.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_SEARCH_FIELDS = "query.additional.search.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_FACET_FIELDS = "query.additional.facet.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_SORT_FIELDS = "query.additional.sort.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_ANALYZED_FIELDS = "query.additional.analyzed.fields";

    /** The key of the configuration. e.g.  */
    String QUERY_ADDITIONAL_NOT_ANALYZED_FIELDS = "query.additional.not.analyzed.fields";

    /** The key of the configuration. e.g. UE,U,T,RK,S,LANG */
    String QUERY_GSA_RESPONSE_FIELDS = "query.gsa.response.fields";

    /** The key of the configuration. e.g. en */
    String QUERY_GSA_DEFAULT_LANG = "query.gsa.default.lang";

    /** The key of the configuration. e.g.  */
    String QUERY_GSA_DEFAULT_SORT = "query.gsa.default.sort";

    /** The key of the configuration. e.g. MT_ */
    String QUERY_GSA_META_PREFIX = "query.gsa.meta.prefix";

    /** The key of the configuration. e.g. charset */
    String QUERY_GSA_INDEX_FIELD_CHARSET = "query.gsa.index.field.charset";

    /** The key of the configuration. e.g. content_type */
    String QUERY_GSA_INDEX_FIELD_content_type_ = "query.gsa.index.field.content_type.";

    /** The key of the configuration. e.g. 4 */
    String QUERY_COLLAPSE_MAX_CONCURRENT_GROUP_RESULTS = "query.collapse.max.concurrent.group.results";

    /** The key of the configuration. e.g. collapsed_docs */
    String QUERY_COLLAPSE_INNER_HITS_NAME = "query.collapse.inner.hits.name";

    /** The key of the configuration. e.g. 0 */
    String QUERY_COLLAPSE_INNER_HITS_SIZE = "query.collapse.inner.hits.size";

    /** The key of the configuration. e.g.  */
    String QUERY_COLLAPSE_INNER_HITS_SORTS = "query.collapse.inner.hits.sorts";

    /** The key of the configuration. e.g.  */
    String QUERY_DEFAULT_LANGUAGES = "query.default.languages";

    /** The key of the configuration. e.g. _query */
    String QUERY_JSON_DEFAULT_PREFERENCE = "query.json.default.preference";

    /** The key of the configuration. e.g. _query */
    String QUERY_GSA_DEFAULT_PREFERENCE = "query.gsa.default.preference";

    /** The key of the configuration. e.g. ar=ar<br>
     * bg=bg<br>
     * bn=bn<br>
     * ca=ca<br>
     * ckb-iq=ckb-iq<br>
     * ckb_IQ=ckb-iq<br>
     * cs=cs<br>
     * da=da<br>
     * de=de<br>
     * el=el<br>
     * en=en<br>
     * en-ie=en-ie<br>
     * en_IE=en-ie<br>
     * es=es<br>
     * et=et<br>
     * eu=eu<br>
     * fa=fa<br>
     * fi=fi<br>
     * fr=fr<br>
     * gl=gl<br>
     * gu=gu<br>
     * he=he<br>
     * hi=hi<br>
     * hr=hr<br>
     * hu=hu<br>
     * hy=hy<br>
     * id=id<br>
     * it=it<br>
     * ja=ja<br>
     * ko=ko<br>
     * lt=lt<br>
     * lv=lv<br>
     * mk=mk<br>
     * ml=ml<br>
     * nl=nl<br>
     * no=no<br>
     * pa=pa<br>
     * pl=pl<br>
     * pt=pt<br>
     * pt-br=pt-br<br>
     * pt_BR=pt-br<br>
     * ro=ro<br>
     * ru=ru<br>
     * si=si<br>
     * sq=sq<br>
     * sv=sv<br>
     * ta=ta<br>
     * te=te<br>
     * th=th<br>
     * tl=tl<br>
     * tr=tr<br>
     * uk=uk<br>
     * ur=ur<br>
     * vi=vi<br>
     * zh-cn=zh-cn<br>
     * zh_CN=zh-cn<br>
     * zh-sg=zh-cn<br>
     * zh-tw=zh-tw<br>
     * zh_TW=zh-tw<br>
     * zh-hk=zh-tw<br>
     * zh-mo=zh-tw<br>
     * zh=zh<br>
     *  */
    String QUERY_LANGUAGE_MAPPING = "query.language.mapping";

    /** The key of the configuration. e.g. 0.5 */
    String QUERY_BOOST_TITLE = "query.boost.title";

    /** The key of the configuration. e.g. 1.0 */
    String QUERY_BOOST_TITLE_LANG = "query.boost.title.lang";

    /** The key of the configuration. e.g. 0.05 */
    String QUERY_BOOST_CONTENT = "query.boost.content";

    /** The key of the configuration. e.g. 0.1 */
    String QUERY_BOOST_CONTENT_LANG = "query.boost.content.lang";

    /** The key of the configuration. e.g. -1.0 */
    String QUERY_BOOST_important_content = "query.boost.important_content";

    /** The key of the configuration. e.g. -1.0 */
    String QUERY_BOOST_important_content_LANG = "query.boost.important_content.lang";

    /** The key of the configuration. e.g. 4 */
    String QUERY_BOOST_FUZZY_MIN_LENGTH = "query.boost.fuzzy.min.length";

    /** The key of the configuration. e.g. false */
    String QUERY_BOOST_FUZZY_CJK_ENABLED = "query.boost.fuzzy.cjk.enabled";

    /** The key of the configuration. e.g. false */
    String QUERY_BOOST_FUZZY_DIGIT_ENABLED = "query.boost.fuzzy.digit.enabled";

    /** The key of the configuration. e.g. 0.01 */
    String QUERY_BOOST_FUZZY_TITLE = "query.boost.fuzzy.title";

    /** The key of the configuration. e.g. AUTO */
    String QUERY_BOOST_FUZZY_TITLE_FUZZINESS = "query.boost.fuzzy.title.fuzziness";

    /** The key of the configuration. e.g. 10 */
    String QUERY_BOOST_FUZZY_TITLE_EXPANSIONS = "query.boost.fuzzy.title.expansions";

    /** The key of the configuration. e.g. 0 */
    String QUERY_BOOST_FUZZY_TITLE_prefix_length = "query.boost.fuzzy.title.prefix_length";

    /** The key of the configuration. e.g. true */
    String QUERY_BOOST_FUZZY_TITLE_TRANSPOSITIONS = "query.boost.fuzzy.title.transpositions";

    /** The key of the configuration. e.g. 0.005 */
    String QUERY_BOOST_FUZZY_CONTENT = "query.boost.fuzzy.content";

    /** The key of the configuration. e.g. AUTO */
    String QUERY_BOOST_FUZZY_CONTENT_FUZZINESS = "query.boost.fuzzy.content.fuzziness";

    /** The key of the configuration. e.g. 10 */
    String QUERY_BOOST_FUZZY_CONTENT_EXPANSIONS = "query.boost.fuzzy.content.expansions";

    /** The key of the configuration. e.g. 0 */
    String QUERY_BOOST_FUZZY_CONTENT_prefix_length = "query.boost.fuzzy.content.prefix_length";

    /** The key of the configuration. e.g. true */
    String QUERY_BOOST_FUZZY_CONTENT_TRANSPOSITIONS = "query.boost.fuzzy.content.transpositions";

    /** The key of the configuration. e.g. bool */
    String QUERY_DEFAULT_query_type = "query.default.query_type";

    /** The key of the configuration. e.g. 0.1 */
    String QUERY_DISMAX_tie_breaker = "query.dismax.tie_breaker";

    /** The key of the configuration. e.g.  */
    String QUERY_BOOL_minimum_should_match = "query.bool.minimum_should_match";

    /** The key of the configuration. e.g. 50 */
    String QUERY_PREFIX_EXPANSIONS = "query.prefix.expansions";

    /** The key of the configuration. e.g. 0 */
    String QUERY_PREFIX_SLOP = "query.prefix.slop";

    /** The key of the configuration. e.g. 0 */
    String QUERY_FUZZY_prefix_length = "query.fuzzy.prefix_length";

    /** The key of the configuration. e.g. 50 */
    String QUERY_FUZZY_EXPANSIONS = "query.fuzzy.expansions";

    /** The key of the configuration. e.g. true */
    String QUERY_FUZZY_TRANSPOSITIONS = "query.fuzzy.transpositions";

    /** The key of the configuration. e.g. label */
    String QUERY_FACET_FIELDS = "query.facet.fields";

    /** The key of the configuration. e.g. 100 */
    String QUERY_FACET_FIELDS_SIZE = "query.facet.fields.size";

    /** The key of the configuration. e.g. 1000 */
    String QUERY_FACET_FIELDS_SIZE_MAX = "query.facet.fields.size.max";

    /** The key of the configuration. e.g. 1 */
    String QUERY_FACET_FIELDS_min_doc_count = "query.facet.fields.min_doc_count";

    /** The key of the configuration. e.g. 2147483647 */
    String QUERY_FACET_FIELDS_min_doc_count_MAX = "query.facet.fields.min_doc_count.max";

    /** The key of the configuration. e.g. count.desc */
    String QUERY_FACET_FIELDS_SORT = "query.facet.fields.sort";

    /** The key of the configuration. e.g.  */
    String QUERY_FACET_FIELDS_MISSING = "query.facet.fields.missing";

    /** The key of the configuration. e.g. labels.facet_timestamp_title:labels.facet_timestamp_1day=timestamp:[now/d-1d TO *]	labels.facet_timestamp_1week=timestamp:[now/d-7d TO *]	labels.facet_timestamp_1month=timestamp:[now/d-1M TO *]	labels.facet_timestamp_1year=timestamp:[now/d-1y TO *]<br>
     * labels.facet_contentLength_title:labels.facet_contentLength_10k=content_length:[0 TO 9999]	labels.facet_contentLength_10kto100k=content_length:[10000 TO 99999]	labels.facet_contentLength_100kto500k=content_length:[100000 TO 499999]	labels.facet_contentLength_500kto1m=content_length:[500000 TO 999999]	labels.facet_contentLength_1m=content_length:[1000000 TO *]<br>
     * labels.facet_filetype_title:labels.facet_filetype_html=filetype:html	labels.facet_filetype_word=filetype:word	labels.facet_filetype_excel=filetype:excel	labels.facet_filetype_powerpoint=filetype:powerpoint	labels.facet_filetype_odt=filetype:odt	labels.facet_filetype_ods=filetype:ods	labels.facet_filetype_odp=filetype:odp	labels.facet_filetype_pdf=filetype:pdf	labels.facet_filetype_txt=filetype:txt	labels.facet_filetype_others=filetype:others<br>
     *  */
    String QUERY_FACET_QUERIES = "query.facet.queries";

    /** The key of the configuration. e.g. keyword */
    String RANK_FUSION_MODE = "rank.fusion.mode";

    /** The key of the configuration. e.g. 200 */
    String RANK_FUSION_window_size = "rank.fusion.window_size";

    /** The key of the configuration. e.g. 20 */
    String RANK_FUSION_rank_constant = "rank.fusion.rank_constant";

    /** The key of the configuration. e.g. -1 */
    String RANK_FUSION_THREADS = "rank.fusion.threads";

    /** The key of the configuration. e.g. 10000 */
    String RANK_FUSION_TIMEOUT = "rank.fusion.timeout";

    /** The key of the configuration. e.g. rf_score */
    String RANK_FUSION_score_field = "rank.fusion.score_field";

    /** The key of the configuration. e.g. rrf */
    String RANK_FUSION_COMBINATION_TECHNIQUE = "rank.fusion.combination.technique";

    /** The key of the configuration. e.g. min_max */
    String RANK_FUSION_NORMALIZATION_TECHNIQUE = "rank.fusion.normalization.technique";

    /** The key of the configuration. e.g.  */
    String RANK_FUSION_COMBINATION_WEIGHTS = "rank.fusion.combination.weights";

    /** The key of the configuration. e.g. 1000 */
    String RANK_FUSION_pagination_depth = "rank.fusion.pagination_depth";

    /** The key of the configuration. e.g. true */
    String SMB_ROLE_FROM_FILE = "smb.role.from.file";

    /** The key of the configuration. e.g. 1,2,4:2,5:1 */
    String SMB_AVAILABLE_SID_TYPES = "smb.available.sid.types";

    /** The key of the configuration. e.g. true */
    String FILE_ROLE_FROM_FILE = "file.role.from.file";

    /** The key of the configuration. e.g. true */
    String FTP_ROLE_FROM_FILE = "ftp.role.from.file";

    /** The key of the configuration. e.g. fess_basic_config.bulk,fess_config.bulk,fess_user.bulk,system.properties,fess.json,doc.json */
    String INDEX_BACKUP_TARGETS = "index.backup.targets";

    /** The key of the configuration. e.g. chat_log.ndjson,click_log.ndjson,favorite_log.ndjson,search_log.ndjson,user_info.ndjson */
    String INDEX_BACKUP_LOG_TARGETS = "index.backup.log.targets";

    /** The key of the configuration. e.g. 60000 */
    String INDEX_BACKUP_LOG_LOAD_TIMEOUT = "index.backup.log.load.timeout";

    /** The key of the configuration. e.g. org.codelibs,org.dbflute,org.lastaflute */
    String LOGGING_APP_PACKAGES = "logging.app.packages";

    /** The key of the configuration. e.g. true */
    String LOGGING_SEARCH_DOCS_ENABLED = "logging.search.docs.enabled";

    /** The key of the configuration. e.g. filetype,created,click_count,title,doc_id,url,score,site,filename,host,digest,boost,mimetype,favorite_count,_id,lang,last_modified,content_length,timestamp */
    String LOGGING_SEARCH_DOCS_FIELDS = "logging.search.docs.fields";

    /** The key of the configuration. e.g. true */
    String LOGGING_SEARCH_USE_LOGFILE = "logging.search.use.logfile";

    /** The key of the configuration. e.g. 10000 */
    String LOGGING_SEARCH_MAX_QUEUE_SIZE = "logging.search.max.queue.size";

    /** The key of the configuration. e.g. 10000 */
    String LOGGING_CLICK_MAX_QUEUE_SIZE = "logging.click.max.queue.size";

    /** The key of the configuration. e.g. 10000 */
    String LOGGING_CHAT_MAX_QUEUE_SIZE = "logging.chat.max.queue.size";

    /** The key of the configuration. e.g. true */
    String SEARCH_HISTORY_ENABLED = "search.history.enabled";

    /** The key of the configuration. e.g. 10 */
    String SEARCH_HISTORY_SIZE = "search.history.size";

    /** The key of the configuration. e.g. false */
    String USER_TAG_ENABLED = "user.tag.enabled";

    /** The key of the configuration. e.g. 50 */
    String USER_TAG_NAME_MAX_LENGTH = "user.tag.name.max.length";

    /** The key of the configuration. e.g. 1000 */
    String USER_TAG_MAX_TAGS = "user.tag.max.tags";

    /** The key of the configuration. e.g. 10000 */
    String USER_TAG_MAX_PATHS = "user.tag.max.paths";

    /** The key of the configuration. e.g. 10000 */
    String USER_TAG_QUEUE_MAX_SIZE = "user.tag.queue.max.size";

    /** The key of the configuration. e.g. 100 */
    String USER_TAG_PROCESS_BATCH_SIZE = "user.tag.process.batch.size";

    /** The key of the configuration. e.g. 1000 */
    String USER_TAG_VISIBLE_MAX_SIZE = "user.tag.visible.max.size";

    /** The key of the configuration. e.g. 10000 */
    String FORM_ADMIN_MAX_INPUT_SIZE = "form.admin.max.input.size";

    /** The key of the configuration. e.g. false */
    String FORM_ADMIN_LABEL_IN_CONFIG_ENABLED = "form.admin.label.in.config.enabled";

    /** The key of the configuration. e.g. __TEMPLATE__ */
    String FORM_ADMIN_DEFAULT_TEMPLATE_NAME = "form.admin.default.template.name";

    /** The key of the configuration. e.g. auto */
    String OSDD_LINK_ENABLED = "osdd.link.enabled";

    /** The key of the configuration. e.g. true */
    String CLIPBOARD_COPY_ICON_ENABLED = "clipboard.copy.icon.enabled";

    /** The key of the configuration. e.g. http,https,ftp,ftps,file,smb,smb1,storage,s3,gcs */
    String SEARCH_RESULT_LINK_SCHEMES = "search.result.link.schemes";

    /** The key of the configuration. e.g. admin */
    String AUTHENTICATION_ADMIN_USERS = "authentication.admin.users";

    /** The key of the configuration. e.g. auto */
    String AUTHENTICATION_ADMIN_USERS_IGNORE_CASE = "authentication.admin.users.ignore.case";

    /** The key of the configuration. e.g. preserved */
    String AUTHENTICATION_LOCAL_USERNAME_POLICY = "authentication.local.username.policy";

    /** The key of the configuration. e.g. admin */
    String AUTHENTICATION_ADMIN_ROLES = "authentication.admin.roles";

    /** The key of the configuration. e.g.  */
    String ROLE_SEARCH_DEFAULT_PERMISSIONS = "role.search.default.permissions";

    /** The key of the configuration. e.g. {role}guest */
    String ROLE_SEARCH_DEFAULT_DISPLAY_PERMISSIONS = "role.search.default.display.permissions";

    /** The key of the configuration. e.g. {role}guest */
    String ROLE_SEARCH_GUEST_PERMISSIONS = "role.search.guest.permissions";

    /** The key of the configuration. e.g. 1 */
    String ROLE_SEARCH_USER_PREFIX = "role.search.user.prefix";

    /** The key of the configuration. e.g. 2 */
    String ROLE_SEARCH_GROUP_PREFIX = "role.search.group.prefix";

    /** The key of the configuration. e.g. R */
    String ROLE_SEARCH_ROLE_PREFIX = "role.search.role.prefix";

    /** The key of the configuration. e.g. D */
    String ROLE_SEARCH_DENIED_PREFIX = "role.search.denied.prefix";

    /** The key of the configuration. e.g. / */
    String COOKIE_DEFAULT_PATH = "cookie.default.path";

    /** The key of the configuration. e.g. 3600 */
    String COOKIE_DEFAULT_EXPIRE = "cookie.default.expire";

    /** The key of the configuration. e.g. cookie */
    String SESSION_TRACKING_MODES = "session.tracking.modes";

    /** The key of the configuration. e.g.  */
    String SESSION_COOKIE_SECURE = "session.cookie.secure";

    /** The key of the configuration. e.g.  */
    String SESSION_COOKIE_NAME = "session.cookie.name";

    /** The key of the configuration. e.g.  */
    String SESSION_TIMEOUT = "session.timeout";

    /** The key of the configuration. e.g. q,num,sort */
    String COOKIE_SEARCH_PARAMETER_KEYS = "cookie.search.parameter.keys";

    /** The key of the configuration. e.g. q */
    String COOKIE_SEARCH_PARAMETER_required_keys = "cookie.search.parameter.required_keys";

    /** The key of the configuration. e.g. 1000 */
    String COOKIE_SEARCH_PARAMETER_MAX_LENGTH = "cookie.search.parameter.max.length";

    /** The key of the configuration. e.g. 65536 */
    String COOKIE_SEARCH_PARAMETER_MAX_DECOMPRESSED_LENGTH = "cookie.search.parameter.max.decompressed.length";

    /** The key of the configuration. e.g. 4096 */
    String COOKIE_SEARCH_PARAMETER_MAX_RESTORED_LENGTH = "cookie.search.parameter.max.restored.length";

    /** The key of the configuration. e.g. fsrp */
    String COOKIE_SEARCH_PARAMETER_NAME = "cookie.search.parameter.name";

    /** The key of the configuration. e.g. true */
    String COOKIE_SEARCH_PARAMETER_http_only = "cookie.search.parameter.http_only";

    /** The key of the configuration. e.g.  */
    String COOKIE_SEARCH_PARAMETER_SECURE = "cookie.search.parameter.secure";

    /** The key of the configuration. e.g. 60 */
    String COOKIE_SEARCH_PARAMETER_max_age = "cookie.search.parameter.max_age";

    /** The key of the configuration. e.g.  */
    String COOKIE_SEARCH_PARAMETER_DOMAIN = "cookie.search.parameter.domain";

    /** The key of the configuration. e.g. / */
    String COOKIE_SEARCH_PARAMETER_PATH = "cookie.search.parameter.path";

    /** The key of the configuration. e.g. Lax */
    String COOKIE_SEARCH_PARAMETER_same_site = "cookie.search.parameter.same_site";

    /** The key of the configuration. e.g. 25 */
    String PAGING_PAGE_SIZE = "paging.page.size";

    /** The key of the configuration. e.g. 5 */
    String PAGING_PAGE_RANGE_SIZE = "paging.page.range.size";

    /** The key of the configuration. e.g. true */
    String PAGING_PAGE_RANGE_FILL_LIMIT = "paging.page.range.fill.limit";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_DOCBOOST_MAX_FETCH_SIZE = "page.docboost.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_KEYMATCH_MAX_FETCH_SIZE = "page.keymatch.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_LABELTYPE_MAX_FETCH_SIZE = "page.labeltype.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_TAGTYPE_MAX_FETCH_SIZE = "page.tagtype.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_ROLETYPE_MAX_FETCH_SIZE = "page.roletype.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_USER_MAX_FETCH_SIZE = "page.user.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_ROLE_MAX_FETCH_SIZE = "page.role.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_GROUP_MAX_FETCH_SIZE = "page.group.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_CRAWLING_INFO_PARAM_MAX_FETCH_SIZE = "page.crawling.info.param.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_CRAWLING_INFO_MAX_FETCH_SIZE = "page.crawling.info.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_DATA_CONFIG_MAX_FETCH_SIZE = "page.data.config.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_WEB_CONFIG_MAX_FETCH_SIZE = "page.web.config.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_FILE_CONFIG_MAX_FETCH_SIZE = "page.file.config.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_DUPLICATE_HOST_MAX_FETCH_SIZE = "page.duplicate.host.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_FAILURE_URL_MAX_FETCH_SIZE = "page.failure.url.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_FAVORITE_LOG_MAX_FETCH_SIZE = "page.favorite.log.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_FILE_AUTH_MAX_FETCH_SIZE = "page.file.auth.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_WEB_AUTH_MAX_FETCH_SIZE = "page.web.auth.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_PATH_MAPPING_MAX_FETCH_SIZE = "page.path.mapping.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_REQUEST_HEADER_MAX_FETCH_SIZE = "page.request.header.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_SCHEDULED_JOB_MAX_FETCH_SIZE = "page.scheduled.job.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_DICTIONARY_MAX_FETCH_SIZE = "page.dictionary.max.fetch.size";

    /** The key of the configuration. e.g. 5000 */
    String PAGE_RELATEDCONTENT_MAX_FETCH_SIZE = "page.relatedcontent.max.fetch.size";

    /** The key of the configuration. e.g. 5000 */
    String PAGE_RELATEDQUERY_MAX_FETCH_SIZE = "page.relatedquery.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_THUMBNAIL_QUEUE_MAX_FETCH_SIZE = "page.thumbnail.queue.max.fetch.size";

    /** The key of the configuration. e.g. 100 */
    String PAGE_THUMBNAIL_PURGE_MAX_FETCH_SIZE = "page.thumbnail.purge.max.fetch.size";

    /** The key of the configuration. e.g. 1000 */
    String PAGE_SCORE_BOOSTER_MAX_FETCH_SIZE = "page.score.booster.max.fetch.size";

    /** The key of the configuration. e.g. 10000 */
    String PAGE_SEARCHLOG_MAX_FETCH_SIZE = "page.searchlog.max.fetch.size";

    /** The key of the configuration. e.g. true */
    String PAGE_SEARCHLIST_TRACK_TOTAL_HITS = "page.searchlist.track.total.hits";

    /** The key of the configuration. e.g. 100000 */
    String PAGE_SEARCHLIST_CONTENT_MAX_LENGTH = "page.searchlist.content.max.length";

    /** The key of the configuration. e.g. 0 */
    String PAGING_SEARCH_PAGE_START = "paging.search.page.start";

    /** The key of the configuration. e.g. 10 */
    String PAGING_SEARCH_PAGE_SIZE = "paging.search.page.size";

    /** The key of the configuration. e.g. 100 */
    String PAGING_SEARCH_PAGE_MAX_SIZE = "paging.search.page.max.size";

    /** The key of the configuration. e.g. 1000 */
    String API_PARAM_MAX_LENGTH = "api.param.max.length";

    /** The key of the configuration. e.g. 100 */
    String API_PARAM_MAX_ARRAY_SIZE = "api.param.max.array.size";

    /** The key of the configuration. e.g. 9999999999999 */
    String API_CLICK_MAX_TIMESTAMP = "api.click.max.timestamp";

    /** The key of the configuration. e.g. 20 */
    String API_SUGGEST_MAX_TERMS = "api.suggest.max.terms";

    /** The key of the configuration. e.g. 5 */
    String API_SUGGEST_MAX_LANGUAGES = "api.suggest.max.languages";

    /** The key of the configuration. e.g. -1 */
    String SEARCHLOG_AGG_SHARD_SIZE = "searchlog.agg.shard.size";

    /** The key of the configuration. e.g.  */
    String SEARCHLOG_REQUEST_HEADERS = "searchlog.request.headers";

    /** The key of the configuration. e.g. 100 */
    String SEARCHLOG_PROCESS_batch_size = "searchlog.process.batch_size";

    /** The key of the configuration. e.g. 30 */
    String related_query_GENERATE_DAYS = "related_query.generate.days";

    /** The key of the configuration. e.g. 100 */
    String related_query_GENERATE_TERM_SIZE = "related_query.generate.term.size";

    /** The key of the configuration. e.g. 5 */
    String related_query_GENERATE_QUERY_SIZE = "related_query.generate.query.size";

    /** The key of the configuration. e.g. 3 */
    String related_query_GENERATE_MIN_SESSIONS = "related_query.generate.min.sessions";

    /** The key of the configuration. e.g. 10 */
    String related_query_GENERATE_SESSION_INTERVAL = "related_query.generate.session.interval";

    /** The key of the configuration. e.g. 1000 */
    String related_query_GENERATE_SEED_LOG_SIZE = "related_query.generate.seed.log.size";

    /** The key of the configuration. e.g. 200 */
    String related_query_GENERATE_SEED_SESSION_SIZE = "related_query.generate.seed.session.size";

    /** The key of the configuration. e.g. 2000 */
    String related_query_GENERATE_LOG_FETCH_SIZE = "related_query.generate.log.fetch.size";

    /** The key of the configuration. e.g. 2 */
    String related_query_GENERATE_QUERY_MIN_LENGTH = "related_query.generate.query.min.length";

    /** The key of the configuration. e.g. 50 */
    String related_query_GENERATE_QUERY_MAX_LENGTH = "related_query.generate.query.max.length";

    /** The key of the configuration. e.g. 100 */
    String DOCREPORT_DUPLICATE_GROUP_SIZE = "docreport.duplicate.group.size";

    /** The key of the configuration. e.g. 10 */
    String DOCREPORT_DUPLICATE_DOCS_SIZE = "docreport.duplicate.docs.size";

    /** The key of the configuration. e.g. 10000 */
    String DOCREPORT_DUPLICATE_EXPORT_PAGE_SIZE = "docreport.duplicate.export.page.size";

    /** The key of the configuration. e.g. 365 */
    String DOCREPORT_DORMANT_DAYS = "docreport.dormant.days";

    /** The key of the configuration. e.g. 100 */
    String THUMBNAIL_HTML_IMAGE_MIN_WIDTH = "thumbnail.html.image.min.width";

    /** The key of the configuration. e.g. 100 */
    String THUMBNAIL_HTML_IMAGE_MIN_HEIGHT = "thumbnail.html.image.min.height";

    /** The key of the configuration. e.g. 3.0 */
    String THUMBNAIL_HTML_IMAGE_MAX_ASPECT_RATIO = "thumbnail.html.image.max.aspect.ratio";

    /** The key of the configuration. e.g. 100000000 */
    String THUMBNAIL_HTML_IMAGE_MAX_PIXELS = "thumbnail.html.image.max.pixels";

    /** The key of the configuration. e.g. 100 */
    String THUMBNAIL_HTML_IMAGE_THUMBNAIL_WIDTH = "thumbnail.html.image.thumbnail.width";

    /** The key of the configuration. e.g. 100 */
    String THUMBNAIL_HTML_IMAGE_THUMBNAIL_HEIGHT = "thumbnail.html.image.thumbnail.height";

    /** The key of the configuration. e.g. png */
    String THUMBNAIL_HTML_IMAGE_FORMAT = "thumbnail.html.image.format";

    /** The key of the configuration. e.g. //IMG */
    String THUMBNAIL_HTML_IMAGE_XPATH = "thumbnail.html.image.xpath";

    /** The key of the configuration. e.g. svg,html,css,js */
    String THUMBNAIL_HTML_IMAGE_EXCLUDE_EXTENSIONS = "thumbnail.html.image.exclude.extensions";

    /** The key of the configuration. e.g. 0 */
    String THUMBNAIL_GENERATOR_INTERVAL = "thumbnail.generator.interval";

    /** The key of the configuration. e.g. all */
    String THUMBNAIL_GENERATOR_TARGETS = "thumbnail.generator.targets";

    /** The key of the configuration. e.g. true */
    String THUMBNAIL_CRAWLER_ENABLED = "thumbnail.crawler.enabled";

    /** The key of the configuration. e.g. false */
    String THUMBNAIL_FETCH_OTHER_HOST_ENABLED = "thumbnail.fetch.other.host.enabled";

    /** The key of the configuration. e.g. 60 */
    String THUMBNAIL_SYSTEM_MONITOR_INTERVAL = "thumbnail.system.monitor.interval";

    /** The key of the configuration. e.g. userCode */
    String USER_CODE_REQUEST_PARAMETER = "user.code.request.parameter";

    /** The key of the configuration. e.g. 20 */
    String USER_CODE_MIN_LENGTH = "user.code.min.length";

    /** The key of the configuration. e.g. 100 */
    String USER_CODE_MAX_LENGTH = "user.code.max.length";

    /** The key of the configuration. e.g. [a-zA-Z0-9_]+ */
    String USER_CODE_PATTERN = "user.code.pattern";

    /** The key of the configuration. e.g. Administrator */
    String MAIL_FROM_NAME = "mail.from.name";

    /** The key of the configuration. e.g. root@localhost */
    String MAIL_FROM_ADDRESS = "mail.from.address";

    /** The key of the configuration. e.g.  */
    String MAIL_HOSTNAME = "mail.hostname";

    /** The key of the configuration. e.g.  */
    String SCHEDULER_TARGET_NAME = "scheduler.target.name";

    /** The key of the configuration. e.g. org.codelibs.fess.app.job.ScriptExecutorJob */
    String SCHEDULER_JOB_CLASS = "scheduler.job.class";

    /** The key of the configuration. e.g. QUIT */
    String SCHEDULER_CONCURRENT_EXEC_MODE = "scheduler.concurrent.exec.mode";

    /** The key of the configuration. e.g. 30 */
    String SCHEDULER_MONITOR_INTERVAL = "scheduler.monitor.interval";

    /** The key of the configuration. e.g. 60 */
    String COORDINATOR_POLL_INTERVAL = "coordinator.poll.interval";

    /** The key of the configuration. e.g. 180000 */
    String COORDINATOR_HEARTBEAT_TTL = "coordinator.heartbeat.ttl";

    /** The key of the configuration. e.g. 7200000 */
    String COORDINATOR_OPERATION_TTL = "coordinator.operation.ttl";

    /** The key of the configuration. e.g. 3 */
    String COORDINATOR_OPERATION_RETRY = "coordinator.operation.retry";

    /** The key of the configuration. e.g. 600000 */
    String COORDINATOR_EVENT_TTL = "coordinator.event.ttl";

    /** The key of the configuration. e.g. https://fess.codelibs.org/{lang}/{version}/admin/ */
    String ONLINE_HELP_BASE_LINK = "online.help.base.link";

    /** The key of the configuration. e.g. https://fess.codelibs.org/{lang}/{version}/install/install.html */
    String ONLINE_HELP_INSTALLATION = "online.help.installation";

    /** The key of the configuration. e.g. https://fess.codelibs.org/{lang}/eol.html */
    String ONLINE_HELP_EOL = "online.help.eol";

    /** The key of the configuration. e.g. failureurl */
    String ONLINE_HELP_NAME_FAILUREURL = "online.help.name.failureurl";

    /** The key of the configuration. e.g. elevateword */
    String ONLINE_HELP_NAME_ELEVATEWORD = "online.help.name.elevateword";

    /** The key of the configuration. e.g. reqheader */
    String ONLINE_HELP_NAME_REQHEADER = "online.help.name.reqheader";

    /** The key of the configuration. e.g. synonym */
    String ONLINE_HELP_NAME_DICT_SYNONYM = "online.help.name.dict.synonym";

    /** The key of the configuration. e.g. dict */
    String ONLINE_HELP_NAME_DICT = "online.help.name.dict";

    /** The key of the configuration. e.g. kuromoji */
    String ONLINE_HELP_NAME_DICT_KUROMOJI = "online.help.name.dict.kuromoji";

    /** The key of the configuration. e.g. protwords */
    String ONLINE_HELP_NAME_DICT_PROTWORDS = "online.help.name.dict.protwords";

    /** The key of the configuration. e.g. stopwords */
    String ONLINE_HELP_NAME_DICT_STOPWORDS = "online.help.name.dict.stopwords";

    /** The key of the configuration. e.g. stemmeroverride */
    String ONLINE_HELP_NAME_DICT_STEMMEROVERRIDE = "online.help.name.dict.stemmeroverride";

    /** The key of the configuration. e.g. mapping */
    String ONLINE_HELP_NAME_DICT_MAPPING = "online.help.name.dict.mapping";

    /** The key of the configuration. e.g. webconfig */
    String ONLINE_HELP_NAME_WEBCONFIG = "online.help.name.webconfig";

    /** The key of the configuration. e.g. searchlist */
    String ONLINE_HELP_NAME_SEARCHLIST = "online.help.name.searchlist";

    /** The key of the configuration. e.g. log */
    String ONLINE_HELP_NAME_LOG = "online.help.name.log";

    /** The key of the configuration. e.g. general */
    String ONLINE_HELP_NAME_GENERAL = "online.help.name.general";

    /** The key of the configuration. e.g. role */
    String ONLINE_HELP_NAME_ROLE = "online.help.name.role";

    /** The key of the configuration. e.g. joblog */
    String ONLINE_HELP_NAME_JOBLOG = "online.help.name.joblog";

    /** The key of the configuration. e.g. keymatch */
    String ONLINE_HELP_NAME_KEYMATCH = "online.help.name.keymatch";

    /** The key of the configuration. e.g. relatedquery */
    String ONLINE_HELP_NAME_RELATEDQUERY = "online.help.name.relatedquery";

    /** The key of the configuration. e.g. relatedcontent */
    String ONLINE_HELP_NAME_RELATEDCONTENT = "online.help.name.relatedcontent";

    /** The key of the configuration. e.g. wizard */
    String ONLINE_HELP_NAME_WIZARD = "online.help.name.wizard";

    /** The key of the configuration. e.g. badword */
    String ONLINE_HELP_NAME_BADWORD = "online.help.name.badword";

    /** The key of the configuration. e.g. pathmap */
    String ONLINE_HELP_NAME_PATHMAP = "online.help.name.pathmap";

    /** The key of the configuration. e.g. boostdoc */
    String ONLINE_HELP_NAME_BOOSTDOC = "online.help.name.boostdoc";

    /** The key of the configuration. e.g. dataconfig */
    String ONLINE_HELP_NAME_DATACONFIG = "online.help.name.dataconfig";

    /** The key of the configuration. e.g. systeminfo */
    String ONLINE_HELP_NAME_SYSTEMINFO = "online.help.name.systeminfo";

    /** The key of the configuration. e.g. user */
    String ONLINE_HELP_NAME_USER = "online.help.name.user";

    /** The key of the configuration. e.g. group */
    String ONLINE_HELP_NAME_GROUP = "online.help.name.group";

    /** The key of the configuration. e.g. dashboard */
    String ONLINE_HELP_NAME_DASHBOARD = "online.help.name.dashboard";

    /** The key of the configuration. e.g. webauth */
    String ONLINE_HELP_NAME_WEBAUTH = "online.help.name.webauth";

    /** The key of the configuration. e.g. fileconfig */
    String ONLINE_HELP_NAME_FILECONFIG = "online.help.name.fileconfig";

    /** The key of the configuration. e.g. fileauth */
    String ONLINE_HELP_NAME_FILEAUTH = "online.help.name.fileauth";

    /** The key of the configuration. e.g. labeltype */
    String ONLINE_HELP_NAME_LABELTYPE = "online.help.name.labeltype";

    /** The key of the configuration. e.g. tagtype */
    String ONLINE_HELP_NAME_TAGTYPE = "online.help.name.tagtype";

    /** The key of the configuration. e.g. duplicatehost */
    String ONLINE_HELP_NAME_DUPLICATEHOST = "online.help.name.duplicatehost";

    /** The key of the configuration. e.g. scheduler */
    String ONLINE_HELP_NAME_SCHEDULER = "online.help.name.scheduler";

    /** The key of the configuration. e.g. crawlinginfo */
    String ONLINE_HELP_NAME_CRAWLINGINFO = "online.help.name.crawlinginfo";

    /** The key of the configuration. e.g. backup */
    String ONLINE_HELP_NAME_BACKUP = "online.help.name.backup";

    /** The key of the configuration. e.g. upgrade */
    String ONLINE_HELP_NAME_UPGRADE = "online.help.name.upgrade";

    /** The key of the configuration. e.g. esreq */
    String ONLINE_HELP_NAME_SEREQ = "online.help.name.sereq";

    /** The key of the configuration. e.g. accesstoken */
    String ONLINE_HELP_NAME_ACCESSTOKEN = "online.help.name.accesstoken";

    /** The key of the configuration. e.g. suggest */
    String ONLINE_HELP_NAME_SUGGEST = "online.help.name.suggest";

    /** The key of the configuration. e.g. searchlog */
    String ONLINE_HELP_NAME_SEARCHLOG = "online.help.name.searchlog";

    /** The key of the configuration. e.g. maintenance */
    String ONLINE_HELP_NAME_MAINTENANCE = "online.help.name.maintenance";

    /** The key of the configuration. e.g. plugin */
    String ONLINE_HELP_NAME_PLUGIN = "online.help.name.plugin";

    /** The key of the configuration. e.g. storage */
    String ONLINE_HELP_NAME_STORAGE = "online.help.name.storage";

    /** The key of the configuration. e.g. docreport */
    String ONLINE_HELP_NAME_DOCREPORT = "online.help.name.docreport";

    /** The key of the configuration. e.g. de,es,fr,ja,ko,zh-cn */
    String ONLINE_HELP_SUPPORTED_LANGS = "online.help.supported.langs";

    /** The key of the configuration. e.g. https://discuss.codelibs.org/c/Fess{lang}/ */
    String FORUM_LINK = "forum.link";

    /** The key of the configuration. e.g. en,ja */
    String FORUM_SUPPORTED_LANGS = "forum.supported.langs";

    /** The key of the configuration. e.g. 0 */
    String SUGGEST_POPULAR_WORD_SEED = "suggest.popular.word.seed";

    /** The key of the configuration. e.g.  */
    String SUGGEST_POPULAR_WORD_TAGS = "suggest.popular.word.tags";

    /** The key of the configuration. e.g.  */
    String SUGGEST_POPULAR_WORD_FIELDS = "suggest.popular.word.fields";

    /** The key of the configuration. e.g.  */
    String SUGGEST_POPULAR_WORD_EXCLUDES = "suggest.popular.word.excludes";

    /** The key of the configuration. e.g. 10 */
    String SUGGEST_POPULAR_WORD_SIZE = "suggest.popular.word.size";

    /** The key of the configuration. e.g. 30 */
    String SUGGEST_POPULAR_WORD_WINDOW_SIZE = "suggest.popular.word.window.size";

    /** The key of the configuration. e.g. 10 */
    String SUGGEST_POPULAR_WORD_QUERY_FREQ = "suggest.popular.word.query.freq";

    /** The key of the configuration. e.g. 1 */
    String SUGGEST_MIN_HIT_COUNT = "suggest.min.hit.count";

    /** The key of the configuration. e.g. _default */
    String SUGGEST_FIELD_CONTENTS = "suggest.field.contents";

    /** The key of the configuration. e.g. label */
    String SUGGEST_FIELD_TAGS = "suggest.field.tags";

    /** The key of the configuration. e.g. role */
    String SUGGEST_FIELD_ROLES = "suggest.field.roles";

    /** The key of the configuration. e.g. content,title */
    String SUGGEST_FIELD_INDEX_CONTENTS = "suggest.field.index.contents";

    /** The key of the configuration. e.g. 0 */
    String SUGGEST_UPDATE_REQUEST_INTERVAL = "suggest.update.request.interval";

    /** The key of the configuration. e.g. 2 */
    String SUGGEST_UPDATE_DOC_PER_REQUEST = "suggest.update.doc.per.request";

    /** The key of the configuration. e.g. 50% */
    String SUGGEST_UPDATE_CONTENTS_LIMIT_NUM_PERCENTAGE = "suggest.update.contents.limit.num.percentage";

    /** The key of the configuration. e.g. 10000 */
    String SUGGEST_UPDATE_CONTENTS_LIMIT_NUM = "suggest.update.contents.limit.num";

    /** The key of the configuration. e.g. 50000 */
    String SUGGEST_UPDATE_CONTENTS_LIMIT_DOC_SIZE = "suggest.update.contents.limit.doc.size";

    /** The key of the configuration. e.g. 1 */
    String SUGGEST_SOURCE_READER_SCROLL_SIZE = "suggest.source.reader.scroll.size";

    /** The key of the configuration. e.g. 1000 */
    String SUGGEST_POPULAR_WORD_CACHE_SIZE = "suggest.popular.word.cache.size";

    /** The key of the configuration. e.g. 60 */
    String SUGGEST_POPULAR_WORD_CACHE_EXPIRE = "suggest.popular.word.cache.expire";

    /** The key of the configuration. e.g. {user}guest,{role}guest */
    String SUGGEST_SEARCH_LOG_PERMISSIONS = "suggest.search.log.permissions";

    /** The key of the configuration. e.g. 60 */
    String SUGGEST_SYSTEM_MONITOR_INTERVAL = "suggest.system.monitor.interval";

    /** The key of the configuration. e.g. false */
    String LDAP_ADMIN_ENABLED = "ldap.admin.enabled";

    /** The key of the configuration. e.g. uid=%s */
    String LDAP_ADMIN_USER_FILTER = "ldap.admin.user.filter";

    /** The key of the configuration. e.g. ou=People,dc=fess,dc=codelibs,dc=org */
    String LDAP_ADMIN_USER_BASE_DN = "ldap.admin.user.base.dn";

    /** The key of the configuration. e.g. organizationalPerson,top,person,inetOrgPerson */
    String LDAP_ADMIN_USER_OBJECT_CLASSES = "ldap.admin.user.object.classes";

    /** The key of the configuration. e.g. cn=%s */
    String LDAP_ADMIN_ROLE_FILTER = "ldap.admin.role.filter";

    /** The key of the configuration. e.g. ou=Role,dc=fess,dc=codelibs,dc=org */
    String LDAP_ADMIN_ROLE_BASE_DN = "ldap.admin.role.base.dn";

    /** The key of the configuration. e.g. groupOfNames */
    String LDAP_ADMIN_ROLE_OBJECT_CLASSES = "ldap.admin.role.object.classes";

    /** The key of the configuration. e.g. cn=%s */
    String LDAP_ADMIN_GROUP_FILTER = "ldap.admin.group.filter";

    /** The key of the configuration. e.g. ou=Group,dc=fess,dc=codelibs,dc=org */
    String LDAP_ADMIN_GROUP_BASE_DN = "ldap.admin.group.base.dn";

    /** The key of the configuration. e.g. groupOfNames */
    String LDAP_ADMIN_GROUP_OBJECT_CLASSES = "ldap.admin.group.object.classes";

    /** The key of the configuration. e.g. true */
    String LDAP_ADMIN_SYNC_PASSWORD = "ldap.admin.sync.password";

    /** The key of the configuration. e.g. true */
    String LDAP_AUTH_VALIDATION = "ldap.auth.validation";

    /** The key of the configuration. e.g. 10000 */
    String LDAP_CONNECT_TIMEOUT = "ldap.connect.timeout";

    /** The key of the configuration. e.g. 30000 */
    String LDAP_READ_TIMEOUT = "ldap.read.timeout";

    /** The key of the configuration. e.g. 60000 */
    String LDAP_SEARCH_TIME_LIMIT = "ldap.search.time.limit";

    /** The key of the configuration. e.g. -1 */
    String LDAP_MAX_USERNAME_LENGTH = "ldap.max.username.length";

    /** The key of the configuration. e.g. true */
    String LDAP_IGNORE_NETBIOS_NAME = "ldap.ignore.netbios.name";

    /** The key of the configuration. e.g. false */
    String LDAP_GROUP_NAME_WITH_UNDERSCORES = "ldap.group.name.with.underscores";

    /** The key of the configuration. e.g. false */
    String LDAP_LOWERCASE_PERMISSION_NAME = "ldap.lowercase.permission.name";

    /** The key of the configuration. e.g. true */
    String LDAP_ALLOW_EMPTY_PERMISSION = "ldap.allow.empty.permission";

    /** The key of the configuration. e.g. false */
    String LDAP_SAMACCOUNTNAME_GROUP = "ldap.samaccountname.group";

    /** The key of the configuration. e.g. true */
    String LDAP_ROLE_SEARCH_USER_ENABLED = "ldap.role.search.user.enabled";

    /** The key of the configuration. e.g. true */
    String LDAP_ROLE_SEARCH_GROUP_ENABLED = "ldap.role.search.group.enabled";

    /** The key of the configuration. e.g. true */
    String LDAP_ROLE_SEARCH_ROLE_ENABLED = "ldap.role.search.role.enabled";

    /** The key of the configuration. e.g. sn */
    String LDAP_ATTR_SURNAME = "ldap.attr.surname";

    /** The key of the configuration. e.g. givenName */
    String LDAP_ATTR_GIVEN_NAME = "ldap.attr.givenName";

    /** The key of the configuration. e.g. employeeNumber */
    String LDAP_ATTR_EMPLOYEE_NUMBER = "ldap.attr.employeeNumber";

    /** The key of the configuration. e.g. mail */
    String LDAP_ATTR_MAIL = "ldap.attr.mail";

    /** The key of the configuration. e.g. telephoneNumber */
    String LDAP_ATTR_TELEPHONE_NUMBER = "ldap.attr.telephoneNumber";

    /** The key of the configuration. e.g. homePhone */
    String LDAP_ATTR_HOME_PHONE = "ldap.attr.homePhone";

    /** The key of the configuration. e.g. homePostalAddress */
    String LDAP_ATTR_HOME_POSTAL_ADDRESS = "ldap.attr.homePostalAddress";

    /** The key of the configuration. e.g. labeledURI */
    String LDAP_ATTR_LABELED_U_R_I = "ldap.attr.labeledURI";

    /** The key of the configuration. e.g. roomNumber */
    String LDAP_ATTR_ROOM_NUMBER = "ldap.attr.roomNumber";

    /** The key of the configuration. e.g. description */
    String LDAP_ATTR_DESCRIPTION = "ldap.attr.description";

    /** The key of the configuration. e.g. title */
    String LDAP_ATTR_TITLE = "ldap.attr.title";

    /** The key of the configuration. e.g. pager */
    String LDAP_ATTR_PAGER = "ldap.attr.pager";

    /** The key of the configuration. e.g. street */
    String LDAP_ATTR_STREET = "ldap.attr.street";

    /** The key of the configuration. e.g. postalCode */
    String LDAP_ATTR_POSTAL_CODE = "ldap.attr.postalCode";

    /** The key of the configuration. e.g. physicalDeliveryOfficeName */
    String LDAP_ATTR_PHYSICAL_DELIVERY_OFFICE_NAME = "ldap.attr.physicalDeliveryOfficeName";

    /** The key of the configuration. e.g. destinationIndicator */
    String LDAP_ATTR_DESTINATION_INDICATOR = "ldap.attr.destinationIndicator";

    /** The key of the configuration. e.g. internationaliSDNNumber */
    String LDAP_ATTR_INTERNATIONALI_S_D_N_NUMBER = "ldap.attr.internationaliSDNNumber";

    /** The key of the configuration. e.g. st */
    String LDAP_ATTR_STATE = "ldap.attr.state";

    /** The key of the configuration. e.g. employeeType */
    String LDAP_ATTR_EMPLOYEE_TYPE = "ldap.attr.employeeType";

    /** The key of the configuration. e.g. facsimileTelephoneNumber */
    String LDAP_ATTR_FACSIMILE_TELEPHONE_NUMBER = "ldap.attr.facsimileTelephoneNumber";

    /** The key of the configuration. e.g. postOfficeBox */
    String LDAP_ATTR_POST_OFFICE_BOX = "ldap.attr.postOfficeBox";

    /** The key of the configuration. e.g. initials */
    String LDAP_ATTR_INITIALS = "ldap.attr.initials";

    /** The key of the configuration. e.g. carLicense */
    String LDAP_ATTR_CAR_LICENSE = "ldap.attr.carLicense";

    /** The key of the configuration. e.g. mobile */
    String LDAP_ATTR_MOBILE = "ldap.attr.mobile";

    /** The key of the configuration. e.g. postalAddress */
    String LDAP_ATTR_POSTAL_ADDRESS = "ldap.attr.postalAddress";

    /** The key of the configuration. e.g. l */
    String LDAP_ATTR_CITY = "ldap.attr.city";

    /** The key of the configuration. e.g. teletexTerminalIdentifier */
    String LDAP_ATTR_TELETEX_TERMINAL_IDENTIFIER = "ldap.attr.teletexTerminalIdentifier";

    /** The key of the configuration. e.g. x121Address */
    String LDAP_ATTR_X121_ADDRESS = "ldap.attr.x121Address";

    /** The key of the configuration. e.g. businessCategory */
    String LDAP_ATTR_BUSINESS_CATEGORY = "ldap.attr.businessCategory";

    /** The key of the configuration. e.g. registeredAddress */
    String LDAP_ATTR_REGISTERED_ADDRESS = "ldap.attr.registeredAddress";

    /** The key of the configuration. e.g. displayName */
    String LDAP_ATTR_DISPLAY_NAME = "ldap.attr.displayName";

    /** The key of the configuration. e.g. preferredLanguage */
    String LDAP_ATTR_PREFERRED_LANGUAGE = "ldap.attr.preferredLanguage";

    /** The key of the configuration. e.g. departmentNumber */
    String LDAP_ATTR_DEPARTMENT_NUMBER = "ldap.attr.departmentNumber";

    /** The key of the configuration. e.g. uidNumber */
    String LDAP_ATTR_UID_NUMBER = "ldap.attr.uidNumber";

    /** The key of the configuration. e.g. gidNumber */
    String LDAP_ATTR_GID_NUMBER = "ldap.attr.gidNumber";

    /** The key of the configuration. e.g. homeDirectory */
    String LDAP_ATTR_HOME_DIRECTORY = "ldap.attr.homeDirectory";

    /** The key of the configuration. e.g. https://maven.codelibs.org/release/org/codelibs/fess/,https://repo.maven.apache.org/maven2/org/codelibs/fess/,https://fess.codelibs.org/plugin/artifacts.yaml */
    String PLUGIN_REPOSITORIES = "plugin.repositories";

    /** The key of the configuration. e.g.  */
    String PLUGIN_VERSION_FILTER = "plugin.version.filter";

    /** The key of the configuration. e.g. 1000 */
    String STORAGE_MAX_ITEMS_IN_PAGE = "storage.max.items.in.page";

    /** The key of the configuration. e.g. admin */
    String PASSWORD_INVALID_ADMIN_PASSWORDS = "password.invalid.admin.passwords";

    /** The key of the configuration. e.g. 8 */
    String PASSWORD_MIN_LENGTH = "password.min.length";

    /** The key of the configuration. e.g. 100 */
    String PASSWORD_MAX_LENGTH = "password.max.length";

    /** The key of the configuration. e.g. false */
    String PASSWORD_REQUIRE_UPPERCASE = "password.require.uppercase";

    /** The key of the configuration. e.g. false */
    String PASSWORD_REQUIRE_LOWERCASE = "password.require.lowercase";

    /** The key of the configuration. e.g. false */
    String PASSWORD_REQUIRE_DIGIT = "password.require.digit";

    /** The key of the configuration. e.g. false */
    String PASSWORD_REQUIRE_SPECIAL_CHAR = "password.require.special.char";

    /** The key of the configuration. e.g. 10 */
    String PASSWORD_CHANGED_CHECK_INTERVAL = "password.changed.check.interval";

    /** The key of the configuration. e.g. false */
    String RAG_CHAT_ENABLED = "rag.chat.enabled";

    /** The key of the configuration. e.g. true */
    String RAG_CHAT_LOG_ENABLED = "rag.chat.log.enabled";

    /** The key of the configuration. e.g. 5 */
    String RAG_CHAT_CONTEXT_MAX_DOCUMENTS = "rag.chat.context.max.documents";

    /** The key of the configuration. e.g. 2 */
    String RAG_CHAT_QUERY_REGENERATION_MAX_COUNT = "rag.chat.query.regeneration.max.count";

    /** The key of the configuration. e.g. 30 */
    String RAG_CHAT_SESSION_TIMEOUT_MINUTES = "rag.chat.session.timeout.minutes";

    /** The key of the configuration. e.g. 10000 */
    String RAG_CHAT_SESSION_MAX_SIZE = "rag.chat.session.max.size";

    /** The key of the configuration. e.g. 30 */
    String RAG_CHAT_HISTORY_MAX_MESSAGES = "rag.chat.history.max.messages";

    /** The key of the configuration. e.g. title,url,content,doc_id,content_title,content_description */
    String RAG_CHAT_CONTENT_FIELDS = "rag.chat.content.fields";

    /** The key of the configuration. e.g. 500 */
    String RAG_CHAT_HIGHLIGHT_FRAGMENT_SIZE = "rag.chat.highlight.fragment.size";

    /** The key of the configuration. e.g. 3 */
    String RAG_CHAT_HIGHLIGHT_NUMBER_OF_FRAGMENTS = "rag.chat.highlight.number.of.fragments";

    /** The key of the configuration. e.g. 3000 */
    String RAG_CHAT_CONTENT_FULLTEXT_MAX_LENGTH = "rag.chat.content.fulltext.max.length";

    /** The key of the configuration. e.g. 1000 */
    String RAG_CHAT_ANSWER_HIGHLIGHT_FRAGMENT_SIZE = "rag.chat.answer.highlight.fragment.size";

    /** The key of the configuration. e.g. 5 */
    String RAG_CHAT_ANSWER_HIGHLIGHT_NUMBER_OF_FRAGMENTS = "rag.chat.answer.highlight.number.of.fragments";

    /** The key of the configuration. e.g. smart_summary */
    String RAG_CHAT_HISTORY_ASSISTANT_CONTENT = "rag.chat.history.assistant.content";

    /** The key of the configuration. e.g. 5 */
    String RAG_CHAT_HISTORY_TITLES_MAX_COUNT = "rag.chat.history.titles.max.count";

    /** The key of the configuration. e.g. 10 */
    String RAG_CHAT_DOCUMENT_MAX_PARTS = "rag.chat.document.max.parts";

    /** The key of the configuration. e.g. browser */
    String RAG_CHAT_RESPONSE_LANGUAGE = "rag.chat.response.language";

    /** The key of the configuration. e.g. false */
    String RAG_SUMMARY_ENABLED = "rag.summary.enabled";

    /** The key of the configuration. e.g. true */
    String RAG_SUMMARY_LOG_ENABLED = "rag.summary.log.enabled";

    /** The key of the configuration. e.g. 5 */
    String RAG_SUMMARY_CONTEXT_MAX_DOCUMENTS = "rag.summary.context.max.documents";

    /** The key of the configuration. e.g. 1500 */
    String RAG_SUMMARY_CONTEXT_MAX_CHARS = "rag.summary.context.max.chars";

    /** The key of the configuration. e.g. 60 */
    String RAG_SUMMARY_CIRCUIT_BREAKER_SECONDS = "rag.summary.circuit.breaker.seconds";

    /** The key of the configuration. e.g. true */
    String RAG_SUMMARY_RATE_LIMIT_NOTICE_ENABLED = "rag.summary.rate.limit.notice.enabled";

    /** The key of the configuration. e.g. 1000 */
    String RAG_SUMMARY_CACHE_MAX_ENTRIES = "rag.summary.cache.max.entries";

    /** The key of the configuration. e.g. 3600 */
    String RAG_SUMMARY_CACHE_TTL_SECONDS = "rag.summary.cache.ttl.seconds";

    /** The key of the configuration. e.g. 2048 */
    String RAG_SUMMARY_MAX_TOKENS = "rag.summary.max.tokens";

    /** The key of the configuration. e.g. 30 */
    String API_SUMMARY_RATE_LIMIT_PER_USER_PER_MINUTE = "api.summary.rate.limit.per.user.per.minute";

    /** The key of the configuration. e.g. 15000 */
    String API_SUMMARY_STREAM_KEEPALIVE_INTERVAL_MS = "api.summary.stream.keepalive.interval.ms";

    /** The key of the configuration. e.g. /var/lib/fess/export */
    String INDEX_EXPORT_PATH = "index.export.path";

    /** The key of the configuration. e.g. cache,tag */
    String INDEX_EXPORT_EXCLUDE_FIELDS = "index.export.exclude.fields";

    /** The key of the configuration. e.g. 100 */
    String INDEX_EXPORT_SCROLL_SIZE = "index.export.scroll.size";

    /** The key of the configuration. e.g. html */
    String INDEX_EXPORT_FORMAT = "index.export.format";

    /** The key of the configuration. e.g. 30 */
    String LOG_NOTIFICATION_FLUSH_INTERVAL = "log.notification.flush.interval";

    /** The key of the configuration. e.g. 3000 */
    String LOG_NOTIFICATION_MAX_DETAILS_LENGTH = "log.notification.max.details.length";

    /** The key of the configuration. e.g. 50 */
    String LOG_NOTIFICATION_MAX_DISPLAY_EVENTS = "log.notification.max.display.events";

    /** The key of the configuration. e.g. 200 */
    String LOG_NOTIFICATION_MAX_MESSAGE_LENGTH = "log.notification.max.message.length";

    /** The key of the configuration. e.g. 1000 */
    String LOG_NOTIFICATION_SEARCH_SIZE = "log.notification.search.size";

    /** The key of the configuration. e.g. 1000 */
    String LOG_NOTIFICATION_BUFFER_SIZE = "log.notification.buffer.size";

    /** The key of the configuration. e.g. 300 */
    String LOG_NOTIFICATION_INTERVAL = "log.notification.interval";

    /** The key of the configuration. e.g. themes */
    String THEME_DIRECTORY_PATH = "theme.directory.path";

    /** The key of the configuration. e.g. 52428800 */
    String THEME_UPLOAD_MAX_SIZE = "theme.upload.max.size";

    /** The key of the configuration. e.g. 209715200 */
    String THEME_UPLOAD_MAX_EXTRACTED_SIZE = "theme.upload.max.extracted.size";

    /** The key of the configuration. e.g. 1000 */
    String THEME_UPLOAD_MAX_ENTRIES = "theme.upload.max.entries";

    /** The key of the configuration. e.g. 100 */
    String THEME_UPLOAD_MAX_COMPRESSION_RATIO = "theme.upload.max.compression.ratio";

    /** The key of the configuration. e.g. 50 */
    String THEME_UPLOAD_ZIP_RATIO_MAX = "theme.upload.zip.ratio.max";

    /** The key of the configuration. e.g. 65536 */
    String THEME_UPLOAD_ZIP_RATIO_CHECK_THRESHOLD_BYTES = "theme.upload.zip.ratio.check.threshold.bytes";

    /** The key of the configuration. e.g. 7 */
    String THEME_UPLOAD_ATTIC_RETENTION_DAYS = "theme.upload.attic.retention.days";

    /** The key of the configuration. e.g. https://maven.codelibs.org/release/org/codelibs/fess/themes/ */
    String THEME_REPOSITORIES = "theme.repositories";

    /** The key of the configuration. e.g. 'none' */
    String THEME_INDEX_FRAME_ANCESTORS = "theme.index.frame.ancestors";

    /** The key of the configuration. e.g.  */
    String THEME_API_CSRF_SERVER_ORIGINS = "theme.api.csrf.server.origins";

    /** The key of the configuration. e.g. 10 */
    String THEME_API_LOGIN_RATE_LIMIT_PER_IP_PER_MINUTE = "theme.api.login.rate.limit.per.ip.per.minute";

    /** The key of the configuration. e.g. 5 */
    String THEME_API_LOGIN_RATE_LIMIT_PER_USER_PER_MINUTE = "theme.api.login.rate.limit.per.user.per.minute";

    /** The key of the configuration. e.g. 900 */
    String THEME_API_LOGIN_LOCKOUT_SECONDS = "theme.api.login.lockout.seconds";

    /** The key of the configuration. e.g. 100000 */
    String THEME_API_LOGIN_RATE_LIMIT_MAX_ENTRIES = "theme.api.login.rate.limit.max.entries";

    /** The key of the configuration. e.g. 300 */
    String THEME_API_LOGIN_RATE_LIMIT_SWEEP_INTERVAL_SECONDS = "theme.api.login.rate.limit.sweep.interval.seconds";

    /** The key of the configuration. e.g. 300 */
    String THEME_API_LOGIN_RATE_LIMIT_IDLE_WINDOW_SECONDS = "theme.api.login.rate.limit.idle.window.seconds";

    /** The key of the configuration. e.g. 15000 */
    String API_CHAT_STREAM_KEEPALIVE_INTERVAL_MS = "api.chat.stream.keepalive.interval.ms";

    /** The key of the configuration. e.g. false */
    String PASSKEY_ENABLED = "passkey.enabled";

    /** The key of the configuration. e.g.  */
    String PASSKEY_RP_ID = "passkey.rp.id";

    /** The key of the configuration. e.g. Fess */
    String PASSKEY_RP_NAME = "passkey.rp.name";

    /** The key of the configuration. e.g.  */
    String PASSKEY_ORIGINS = "passkey.origins";

    /**
     * Get the value of property as {@link String}.
     * @param propertyKey The key of the property. (NotNull)
     * @return The value of found property. (NotNull: if not found, exception)
     * @throws ConfigPropertyNotFoundException When the property is not found.
     */
    String get(String propertyKey);

    /**
     * Is the property true?
     * @param propertyKey The key of the property which is boolean type. (NotNull)
     * @return The determination, true or false. (if not found, exception)
     * @throws ConfigPropertyNotFoundException When the property is not found.
     */
    boolean is(String propertyKey);

    /**
     * Get the value for the key 'domain.title'. <br>
     * The value is, e.g. Fess <br>
     * comment: The title of the domain for logging and display.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getDomainTitle();

    /**
     * Get the value for the key 'search_engine.type'. <br>
     * The value is, e.g. default <br>
     * comment: <br>
     * The type of search engine backend.<br>
     * Valid values: default (OpenSearch with the CodeLibs plugins), vanilla (OpenSearch without the CodeLibs plugins),<br>
     * aws (vanilla with AWS-specific handling). cloud is a deprecated alias of vanilla.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEngineType();

    /**
     * Get the value for the key 'search_engine.http.url'. <br>
     * The value is, e.g. http://localhost:9200 <br>
     * comment: <br>
     * The URL of the search engine HTTP endpoint.<br>
     * For IPv6 environments, use brackets around the IPv6 address (e.g., http://[::1]:9200)
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEngineHttpUrl();

    /**
     * Get the value for the key 'search_engine.http.ssl.certificate_authorities'. <br>
     * The value is, e.g.  <br>
     * comment: Path to SSL certificate authorities for secure HTTP connections.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEngineHttpSslCertificateAuthorities();

    /**
     * Get the value for the key 'search_engine.http.ssl.certificate_authorities' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Path to SSL certificate authorities for secure HTTP connections.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchEngineHttpSslCertificateAuthoritiesAsInteger();

    /**
     * Get the value for the key 'search_engine.username'. <br>
     * The value is, e.g.  <br>
     * comment: Username for authenticating to the search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEngineUsername();

    /**
     * Get the value for the key 'search_engine.username' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Username for authenticating to the search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchEngineUsernameAsInteger();

    /**
     * Get the value for the key 'search_engine.password'. <br>
     * The value is, e.g.  <br>
     * comment: Password for authenticating to the search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEnginePassword();

    /**
     * Get the value for the key 'search_engine.password' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Password for authenticating to the search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchEnginePasswordAsInteger();

    /**
     * Get the value for the key 'search_engine.heartbeat_interval'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Interval (ms) for heartbeat checks to the search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEngineHeartbeatInterval();

    /**
     * Get the value for the key 'search_engine.heartbeat_interval' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Interval (ms) for heartbeat checks to the search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchEngineHeartbeatIntervalAsInteger();

    /**
     * Get the value for the key 'search_engine.http.connection_timeout'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Timeout (ms) for connecting to the search engine. 0 means no timeout.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEngineHttpConnectionTimeout();

    /**
     * Get the value for the key 'search_engine.http.connection_timeout' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Timeout (ms) for connecting to the search engine. 0 means no timeout.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchEngineHttpConnectionTimeoutAsInteger();

    /**
     * Get the value for the key 'search_engine.http.socket_timeout'. <br>
     * The value is, e.g. 300000 <br>
     * comment: Timeout (ms) for waiting for data from the search engine. 0 means no timeout. Keep it longer than the index.*.timeout values, except index.health.timeout.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchEngineHttpSocketTimeout();

    /**
     * Get the value for the key 'search_engine.http.socket_timeout' as {@link Integer}. <br>
     * The value is, e.g. 300000 <br>
     * comment: Timeout (ms) for waiting for data from the search engine. 0 means no timeout. Keep it longer than the index.*.timeout values, except index.health.timeout.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchEngineHttpSocketTimeoutAsInteger();

    /**
     * Get the value for the key 'app.cipher.algorithm'. <br>
     * The value is, e.g. aes <br>
     * comment: Cipher algorithm used for encryption.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppCipherAlgorithm();

    /**
     * Get the value for the key 'app.cipher.key'. <br>
     * The value is, e.g. ___change__me___ <br>
     * comment: Secret key for encryption (change this value for production).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppCipherKey();

    /**
     * Get the value for the key 'app.digest.algorithm'. <br>
     * The value is, e.g. sha256 <br>
     * comment: Algorithm for digest calculation.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppDigestAlgorithm();

    /**
     * Get the value for the key 'app.password.algorithm'. <br>
     * The value is, e.g. bcrypt <br>
     * comment: <br>
     * Password hashing (new mechanism, Spring Security v5.8 compatible).<br>
     * Supported: bcrypt (built in), or the id of a PasswordEncoder component named {id}PasswordEncoder that a plugin supplies
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppPasswordAlgorithm();

    /**
     * Get the value for the key 'app.password.bcrypt.cost'. <br>
     * The value is, e.g. 10 <br>
     * comment: BCrypt cost (log rounds). 10 matches Spring Security v5.8 default. Range: 4-31.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppPasswordBcryptCost();

    /**
     * Get the value for the key 'app.password.bcrypt.cost' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: BCrypt cost (log rounds). 10 matches Spring Security v5.8 default. Range: 4-31.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getAppPasswordBcryptCostAsInteger();

    /**
     * Get the value for the key 'app.password.upgrade.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Lazy re-hashing on successful login for legacy hashes.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppPasswordUpgradeEnabled();

    /**
     * Is the property for the key 'app.password.upgrade.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Lazy re-hashing on successful login for legacy hashes.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isAppPasswordUpgradeEnabled();

    /**
     * Get the value for the key 'app.encrypt.property.pattern'. <br>
     * The value is, e.g. (?i).*password|.*passphrase|.*key|.*token|.*secret <br>
     * comment: <br>
     * NOTE: app.digest.algorithm is kept for LEGACY password verification only<br>
     * (pre-upgrade hashes that have no {id} prefix). Do not use for new passwords.<br>
     * Regex pattern for properties to encrypt. (?i) makes the match ignore letter case.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppEncryptPropertyPattern();

    /**
     * Get the value for the key 'app.log.sensitive.property.pattern'. <br>
     * The value is, e.g. .*password.*|.*secret.*|.*key.*|.*token.*|.*credential.*|.*auth.*|.*private.* <br>
     * comment: Regex pattern for sensitive values to mask in debug logs (case-insensitive match against property/env keys).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppLogSensitivePropertyPattern();

    /**
     * Get the value for the key 'app.extension.names'. <br>
     * The value is, e.g.  <br>
     * comment: Extension names for application customization.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppExtensionNames();

    /**
     * Get the value for the key 'app.extension.names' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Extension names for application customization.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getAppExtensionNamesAsInteger();

    /**
     * Get the value for the key 'app.audit.log.format'. <br>
     * The value is, e.g.  <br>
     * comment: Audit log format.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAppAuditLogFormat();

    /**
     * Get the value for the key 'app.audit.log.format' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Audit log format.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getAppAuditLogFormatAsInteger();

    /**
     * Get the value for the key 'script.audit.log.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Script audit log settings.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getScriptAuditLogEnabled();

    /**
     * Is the property for the key 'script.audit.log.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Script audit log settings.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isScriptAuditLogEnabled();

    /**
     * Get the value for the key 'script.audit.log.max.length'. <br>
     * The value is, e.g. 100 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getScriptAuditLogMaxLength();

    /**
     * Get the value for the key 'script.audit.log.max.length' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getScriptAuditLogMaxLengthAsInteger();

    /**
     * Get the value for the key 'jvm.crawler.options'. <br>
     * The value is, e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Dhttp.maxConnections=20<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx512m<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:-OmitStackTraceInFastThrow<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=1m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=5<br>
     * -Djcifs.client.responseTimeout=30000<br>
     * -Djcifs.client.soTimeout=35000<br>
     * -Djcifs.client.connTimeout=60000<br>
     * -Djcifs.client.sessionTimeout=60000<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j.skipJansi=true<br>
     * -Dsun.java2d.cmm=sun.java2d.cmm.kcms.KcmsServiceProvider<br>
     * -Dorg.apache.pdfbox.rendering.UsePureJavaCMYKConversion=true<br>
     *  <br>
     * comment: JVM options for the crawler process.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJvmCrawlerOptions();

    /**
     * Get the value for the key 'jvm.suggest.options'. <br>
     * The value is, e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx256m<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=1m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=30<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j.skipJansi=true<br>
     *  <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJvmSuggestOptions();

    /**
     * Get the value for the key 'jvm.chunk.options'. <br>
     * The value is, e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx1g<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=1m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=30<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j.skipJansi=true<br>
     *  <br>
     * comment: <br>
     * With the shipped defaults the worst case is roughly 190-250 MB live (and ~235 MB of vectors alone<br>
     * at dimension=1536), which does not fit a 256 MB heap with any GC headroom. Raise -Xmx further if<br>
     * you raise bulk_size, max_chunks_per_document, concurrency, or the embedding dimension.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJvmChunkOptions();

    /**
     * Get the value for the key 'jvm.thumbnail.options'. <br>
     * The value is, e.g. -Djava.awt.headless=true<br>
     * -Dfile.encoding=UTF-8<br>
     * -Djna.nosys=true<br>
     * -Djdk.io.permissionsUseCanonicalPath=true<br>
     * -Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager<br>
     * -server<br>
     * -Xms128m<br>
     * -Xmx256m<br>
     * -XX:MaxMetaspaceSize=128m<br>
     * -XX:CompressedClassSpaceSize=32m<br>
     * -XX:-UseGCOverheadLimit<br>
     * -XX:+UseTLAB<br>
     * -XX:+DisableExplicitGC<br>
     * -XX:-HeapDumpOnOutOfMemoryError<br>
     * -XX:-OmitStackTraceInFastThrow<br>
     * -XX:+UnlockExperimentalVMOptions<br>
     * -XX:+UseG1GC<br>
     * -XX:InitiatingHeapOccupancyPercent=45<br>
     * -XX:G1HeapRegionSize=4m<br>
     * -XX:MaxGCPauseMillis=60000<br>
     * -XX:G1NewSizePercent=5<br>
     * -XX:G1MaxNewSizePercent=50<br>
     * -Djcifs.client.responseTimeout=30000<br>
     * -Djcifs.client.soTimeout=35000<br>
     * -Djcifs.client.connTimeout=60000<br>
     * -Djcifs.client.sessionTimeout=60000<br>
     * -Dio.netty.noUnsafe=true<br>
     * -Dio.netty.noKeySetOptimization=true<br>
     * -Dio.netty.recycler.maxCapacityPerThread=0<br>
     * -Dlog4j.shutdownHookEnabled=false<br>
     * -Dlog4j2.disable.jmx=true<br>
     * -Dlog4j2.formatMsgNoLookups=true<br>
     * -Dlog4j.skipJansi=true<br>
     * -Dsun.java2d.cmm=sun.java2d.cmm.kcms.KcmsServiceProvider<br>
     * -Dorg.apache.pdfbox.rendering.UsePureJavaCMYKConversion=true<br>
     *  <br>
     * comment: JVM options for the thumbnail process.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJvmThumbnailOptions();

    /**
     * Get the value for the key 'job.system.job.ids'. <br>
     * The value is, e.g. default_crawler <br>
     * comment: System job IDs for scheduled jobs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobSystemJobIds();

    /**
     * Get the value for the key 'job.template.title.web'. <br>
     * The value is, e.g. Web Crawler - {0} <br>
     * comment: Template for web crawler job title.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobTemplateTitleWeb();

    /**
     * Get the value for the key 'job.template.title.file'. <br>
     * The value is, e.g. File Crawler - {0} <br>
     * comment: Template for file crawler job title.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobTemplateTitleFile();

    /**
     * Get the value for the key 'job.template.title.data'. <br>
     * The value is, e.g. Data Crawler - {0} <br>
     * comment: Template for data crawler job title.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobTemplateTitleData();

    /**
     * Get the value for the key 'job.template.script'. <br>
     * The value is, e.g. return container.getComponent("crawlJob").logLevel("info").webConfigIds([{0}]).fileConfigIds([{1}]).dataConfigIds([{2}]).jobExecutor(executor).execute(); <br>
     * comment: Script template for job execution.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobTemplateScript();

    /**
     * Get the value for the key 'job.max.crawler.processes'. <br>
     * The value is, e.g. 0 <br>
     * comment: Maximum number of crawler processes.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobMaxCrawlerProcesses();

    /**
     * Get the value for the key 'job.max.crawler.processes' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Maximum number of crawler processes.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getJobMaxCrawlerProcessesAsInteger();

    /**
     * Get the value for the key 'job.default.script'. <br>
     * The value is, e.g. javascript <br>
     * comment: Default script language for jobs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobDefaultScript();

    /**
     * Get the value for the key 'job.system.property.filter.pattern'. <br>
     * The value is, e.g.  <br>
     * comment: Pattern to filter system properties for jobs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobSystemPropertyFilterPattern();

    /**
     * Get the value for the key 'job.system.property.filter.pattern' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Pattern to filter system properties for jobs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getJobSystemPropertyFilterPatternAsInteger();

    /**
     * Get the value for the key 'job.stop.processes.on.shutdown'. <br>
     * The value is, e.g. true <br>
     * comment: Whether Fess stops the processes of its jobs (crawler, suggest, thumbnail and so on) when it is shut down.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJobStopProcessesOnShutdown();

    /**
     * Is the property for the key 'job.stop.processes.on.shutdown' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether Fess stops the processes of its jobs (crawler, suggest, thumbnail and so on) when it is shut down.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isJobStopProcessesOnShutdown();

    /**
     * Get the value for the key 'processors'. <br>
     * The value is, e.g. 0 <br>
     * comment: Number of processors to use.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getProcessors();

    /**
     * Get the value for the key 'processors' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Number of processors to use.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getProcessorsAsInteger();

    /**
     * Get the value for the key 'java.command.path'. <br>
     * The value is, e.g. java <br>
     * comment: Path to Java command.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getJavaCommandPath();

    /**
     * Get the value for the key 'python.command.path'. <br>
     * The value is, e.g. python <br>
     * comment: Path to Python command.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPythonCommandPath();

    /**
     * Get the value for the key 'path.encoding'. <br>
     * The value is, e.g. UTF-8 <br>
     * comment: Encoding for file paths.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPathEncoding();

    /**
     * Get the value for the key 'use.own.tmp.dir'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to use a dedicated temporary directory.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUseOwnTmpDir();

    /**
     * Is the property for the key 'use.own.tmp.dir' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to use a dedicated temporary directory.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isUseOwnTmpDir();

    /**
     * Get the value for the key 'max.log.output.length'. <br>
     * The value is, e.g. 4000 <br>
     * comment: Maximum length of log output.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getMaxLogOutputLength();

    /**
     * Get the value for the key 'max.log.output.length' as {@link Integer}. <br>
     * The value is, e.g. 4000 <br>
     * comment: Maximum length of log output.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getMaxLogOutputLengthAsInteger();

    /**
     * Get the value for the key 'adaptive.load.control'. <br>
     * The value is, e.g. 50 <br>
     * comment: Adaptive load control value.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAdaptiveLoadControl();

    /**
     * Get the value for the key 'adaptive.load.control' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * comment: Adaptive load control value.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getAdaptiveLoadControlAsInteger();

    /**
     * Get the value for the key 'web.load.control'. <br>
     * The value is, e.g. 100 <br>
     * comment: CPU threshold (%) for web request load control. Returns 429 when CPU &gt;= this value. (100: disabled)
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getWebLoadControl();

    /**
     * Get the value for the key 'web.load.control' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: CPU threshold (%) for web request load control. Returns 429 when CPU &gt;= this value. (100: disabled)
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getWebLoadControlAsInteger();

    /**
     * Get the value for the key 'api.load.control'. <br>
     * The value is, e.g. 100 <br>
     * comment: CPU threshold (%) for API request load control. Returns 429 when CPU &gt;= this value. (100: disabled)
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiLoadControl();

    /**
     * Get the value for the key 'api.load.control' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: CPU threshold (%) for API request load control. Returns 429 when CPU &gt;= this value. (100: disabled)
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiLoadControlAsInteger();

    /**
     * Get the value for the key 'load.control.monitor.interval'. <br>
     * The value is, e.g. 1 <br>
     * comment: Interval (seconds) for monitoring OpenSearch CPU load.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoadControlMonitorInterval();

    /**
     * Get the value for the key 'load.control.monitor.interval' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Interval (seconds) for monitoring OpenSearch CPU load.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLoadControlMonitorIntervalAsInteger();

    /**
     * Get the value for the key 'supported.languages'. <br>
     * The value is, e.g. ar,bg,bn,ca,ckb_IQ,cs,da,de,el,en_IE,en,es,et,eu,fa,fi,fr,gl,gu,he,hi,hr,hu,hy,id,it,ja,ko,lt,lv,mk,ml,nl,no,pa,pl,pt_BR,pt,ro,ru,si,sq,sv,ta,te,th,tl,tr,uk,ur,vi,zh_CN,zh_TW,zh <br>
     * comment: Supported languages.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSupportedLanguages();

    /**
     * Get the value for the key 'api.access.token.length'. <br>
     * The value is, e.g. 60 <br>
     * comment: Length of API access token.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiAccessTokenLength();

    /**
     * Get the value for the key 'api.access.token.length' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Length of API access token.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiAccessTokenLengthAsInteger();

    /**
     * Get the value for the key 'api.access.token.request.parameter'. <br>
     * The value is, e.g.  <br>
     * comment: API access token request parameter.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiAccessTokenRequestParameter();

    /**
     * Get the value for the key 'api.access.token.request.parameter' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: API access token request parameter.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiAccessTokenRequestParameterAsInteger();

    /**
     * Get the value for the key 'api.admin.access.permissions'. <br>
     * The value is, e.g. Radmin-api <br>
     * comment: Permissions for API admin access.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiAdminAccessPermissions();

    /**
     * Get the value for the key 'api.search.accept.referers'. <br>
     * The value is, e.g.  <br>
     * comment: Accepted referers for API search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchAcceptReferers();

    /**
     * Get the value for the key 'api.search.accept.referers' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Accepted referers for API search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSearchAcceptReferersAsInteger();

    /**
     * Get the value for the key 'api.search.scroll'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable scroll for API search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchScroll();

    /**
     * Is the property for the key 'api.search.scroll' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable scroll for API search.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isApiSearchScroll();

    /**
     * Get the value for the key 'api.search.export'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable the end-user export of search results (CSV/JSON) at /api/v2/documents/export.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchExport();

    /**
     * Is the property for the key 'api.search.export' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable the end-user export of search results (CSV/JSON) at /api/v2/documents/export.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isApiSearchExport();

    /**
     * Get the value for the key 'api.search.export.max.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of documents written by one search result export.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchExportMaxSize();

    /**
     * Get the value for the key 'api.search.export.max.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of documents written by one search result export.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSearchExportMaxSizeAsInteger();

    /**
     * Get the value for the key 'api.search.export.fields'. <br>
     * The value is, e.g. title,url_link,last_modified,content_length,filetype <br>
     * comment: Fields written by the search result export (comma-separated). A field that is not an API response field is ignored.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchExportFields();

    /**
     * Get the value for the key 'api.search.export.fields' as {@link Integer}. <br>
     * The value is, e.g. title,url_link,last_modified,content_length,filetype <br>
     * comment: Fields written by the search result export (comma-separated). A field that is not an API response field is ignored.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSearchExportFieldsAsInteger();

    /**
     * Get the value for the key 'api.search.export.rate.limit.per.minute'. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of search result exports per minute for each user (each client IP for a guest). 0 or less disables the limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchExportRateLimitPerMinute();

    /**
     * Get the value for the key 'api.search.export.rate.limit.per.minute' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of search result exports per minute for each user (each client IP for a guest). 0 or less disables the limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSearchExportRateLimitPerMinuteAsInteger();

    /**
     * Get the value for the key 'api.search.similar'. <br>
     * The value is, e.g. false <br>
     * comment: [Experimental] Whether to enable the similar-documents API (/api/v2/documents/{docId}/similar).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchSimilar();

    /**
     * Is the property for the key 'api.search.similar' true? <br>
     * The value is, e.g. false <br>
     * comment: [Experimental] Whether to enable the similar-documents API (/api/v2/documents/{docId}/similar).
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isApiSearchSimilar();

    /**
     * Get the value for the key 'api.search.similar.rate.limit.per.minute'. <br>
     * The value is, e.g. 30 <br>
     * comment: Maximum number of similar-document requests (/api/v2/documents/{docId}/similar) per minute for each user (each client IP for a guest). 0 or less disables the limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSearchSimilarRateLimitPerMinute();

    /**
     * Get the value for the key 'api.search.similar.rate.limit.per.minute' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * comment: Maximum number of similar-document requests (/api/v2/documents/{docId}/similar) per minute for each user (each client IP for a guest). 0 or less disables the limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSearchSimilarRateLimitPerMinuteAsInteger();

    /**
     * Get the value for the key 'api.json.response.headers'. <br>
     * The value is, e.g. Referrer-Policy:strict-origin-when-cross-origin <br>
     * comment: Headers for API JSON response. Access-Control-* and Timing-Allow-Origin are ignored here (CORS is controlled by api.cors.* / CorsFilter). Do not set Vary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiJsonResponseHeaders();

    /**
     * Get the value for the key 'api.json.response.exception.included'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to include exceptions in API JSON response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiJsonResponseExceptionIncluded();

    /**
     * Is the property for the key 'api.json.response.exception.included' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to include exceptions in API JSON response.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isApiJsonResponseExceptionIncluded();

    /**
     * Get the value for the key 'api.gsa.response.headers'. <br>
     * The value is, e.g. Referrer-Policy:strict-origin-when-cross-origin <br>
     * comment: Headers for API GSA response. Access-Control-* and Timing-Allow-Origin are ignored here (CORS is controlled by api.cors.* / CorsFilter). Do not set Vary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiGsaResponseHeaders();

    /**
     * Get the value for the key 'api.gsa.response.exception.included'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to include exceptions in API GSA response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiGsaResponseExceptionIncluded();

    /**
     * Is the property for the key 'api.gsa.response.exception.included' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to include exceptions in API GSA response.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isApiGsaResponseExceptionIncluded();

    /**
     * Get the value for the key 'api.dashboard.response.headers'. <br>
     * The value is, e.g. Referrer-Policy:strict-origin-when-cross-origin <br>
     * comment: Headers for API dashboard response. Access-Control-* and Timing-Allow-Origin are ignored here (CORS is controlled by api.cors.* / CorsFilter). Do not set Vary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiDashboardResponseHeaders();

    /**
     * Get the value for the key 'api.cors.allow.origin'. <br>
     * The value is, e.g. * <br>
     * comment: Allowed origins for CORS. "*" returns a literal "*" (the request Origin is NOT reflected) and disables credentials. Set explicit origins (newline- or comma-separated) to allow credentialed cross-origin access.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiCorsAllowOrigin();

    /**
     * Get the value for the key 'api.cors.allow.methods'. <br>
     * The value is, e.g. GET, POST, OPTIONS, DELETE, PUT <br>
     * comment: Allowed HTTP methods for CORS.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiCorsAllowMethods();

    /**
     * Get the value for the key 'api.cors.max.age'. <br>
     * The value is, e.g. 3600 <br>
     * comment: Max age for CORS preflight requests.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiCorsMaxAge();

    /**
     * Get the value for the key 'api.cors.max.age' as {@link Integer}. <br>
     * The value is, e.g. 3600 <br>
     * comment: Max age for CORS preflight requests.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiCorsMaxAgeAsInteger();

    /**
     * Get the value for the key 'api.cors.allow.headers'. <br>
     * The value is, e.g. Origin, Content-Type, Accept, Authorization, X-Requested-With, X-Fess-CSRF-Token <br>
     * comment: Allowed request headers for CORS preflight. A static list is returned (Access-Control-Request-Headers is not reflected). Includes X-Fess-CSRF-Token for cross-origin SPAs sending the CSRF token.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiCorsAllowHeaders();

    /**
     * Get the value for the key 'api.cors.allow.credentials'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow credentials for CORS. Honored only for an exact match of an explicit Origin; ignored when api.cors.allow.origin is "*".
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiCorsAllowCredentials();

    /**
     * Is the property for the key 'api.cors.allow.credentials' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow credentials for CORS. Honored only for an exact match of an explicit Origin; ignored when api.cors.allow.origin is "*".
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isApiCorsAllowCredentials();

    /**
     * Get the value for the key 'api.jsonp.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable JSONP for API.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiJsonpEnabled();

    /**
     * Is the property for the key 'api.jsonp.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable JSONP for API.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isApiJsonpEnabled();

    /**
     * Get the value for the key 'api.ping.search_engine.fields'. <br>
     * The value is, e.g. status,timed_out <br>
     * comment: Fields for API ping to search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiPingSearchEngineFields();

    /**
     * Get the value for the key 'rate.limit.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether rate limiting is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitEnabled();

    /**
     * Is the property for the key 'rate.limit.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether rate limiting is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isRateLimitEnabled();

    /**
     * Get the value for the key 'rate.limit.requests.per.window'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of requests allowed per window.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitRequestsPerWindow();

    /**
     * Get the value for the key 'rate.limit.requests.per.window' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of requests allowed per window.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRateLimitRequestsPerWindowAsInteger();

    /**
     * Get the value for the key 'rate.limit.window.ms'. <br>
     * The value is, e.g. 60000 <br>
     * comment: Window size in milliseconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitWindowMs();

    /**
     * Get the value for the key 'rate.limit.window.ms' as {@link Integer}. <br>
     * The value is, e.g. 60000 <br>
     * comment: Window size in milliseconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRateLimitWindowMsAsInteger();

    /**
     * Get the value for the key 'rate.limit.block.duration.ms'. <br>
     * The value is, e.g. 300000 <br>
     * comment: Duration in milliseconds to block IP when limit exceeded.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitBlockDurationMs();

    /**
     * Get the value for the key 'rate.limit.block.duration.ms' as {@link Integer}. <br>
     * The value is, e.g. 300000 <br>
     * comment: Duration in milliseconds to block IP when limit exceeded.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRateLimitBlockDurationMsAsInteger();

    /**
     * Get the value for the key 'rate.limit.retry.after.seconds'. <br>
     * The value is, e.g. 60 <br>
     * comment: Retry-After header value in seconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitRetryAfterSeconds();

    /**
     * Get the value for the key 'rate.limit.retry.after.seconds' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Retry-After header value in seconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRateLimitRetryAfterSecondsAsInteger();

    /**
     * Get the value for the key 'rate.limit.whitelist.ips'. <br>
     * The value is, e.g. 127.0.0.1,::1 <br>
     * comment: Comma-separated list of whitelisted IPs (e.g., 127.0.0.1,::1).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitWhitelistIps();

    /**
     * Get the value for the key 'rate.limit.blocked.ips'. <br>
     * The value is, e.g.  <br>
     * comment: Comma-separated list of blocked IPs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitBlockedIps();

    /**
     * Get the value for the key 'rate.limit.blocked.ips' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Comma-separated list of blocked IPs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRateLimitBlockedIpsAsInteger();

    /**
     * Get the value for the key 'rate.limit.trusted.proxies'. <br>
     * The value is, e.g. 127.0.0.1,::1 <br>
     * comment: Comma-separated list of trusted proxy IPs. Only trust X-Forwarded-For/X-Real-IP from these IPs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitTrustedProxies();

    /**
     * Get the value for the key 'rate.limit.cleanup.interval'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Number of requests between cleanup operations to prevent memory leaks.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitCleanupInterval();

    /**
     * Get the value for the key 'rate.limit.cleanup.interval' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Number of requests between cleanup operations to prevent memory leaks.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRateLimitCleanupIntervalAsInteger();

    /**
     * Get the value for the key 'rate.limit.ipv6.prefix.length'. <br>
     * The value is, e.g. 64 <br>
     * comment: IPv6 addresses with this many leading bits in common count as one client in the rate limits (1-128, 128 counts each address).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRateLimitIpv6PrefixLength();

    /**
     * Get the value for the key 'rate.limit.ipv6.prefix.length' as {@link Integer}. <br>
     * The value is, e.g. 64 <br>
     * comment: IPv6 addresses with this many leading bits in common count as one client in the rate limits (1-128, 128 counts each address).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRateLimitIpv6PrefixLengthAsInteger();

    /**
     * Get the value for the key 'bot.challenge.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether the bot challenge (a proof-of-work check before search requests) is enabled. Experimental.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getBotChallengeEnabled();

    /**
     * Is the property for the key 'bot.challenge.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether the bot challenge (a proof-of-work check before search requests) is enabled. Experimental.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isBotChallengeEnabled();

    /**
     * Get the value for the key 'bot.challenge.secret'. <br>
     * The value is, e.g.  <br>
     * comment: Secret used to sign the pass cookie and the challenge. When empty, a random one is generated per process, so set the same value on every node of a cluster.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getBotChallengeSecret();

    /**
     * Get the value for the key 'bot.challenge.ttl.seconds'. <br>
     * The value is, e.g. 1800 <br>
     * comment: Validity period (seconds) of the pass cookie issued after a challenge is solved.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getBotChallengeTtlSeconds();

    /**
     * Get the value for the key 'bot.challenge.ttl.seconds' as {@link Integer}. <br>
     * The value is, e.g. 1800 <br>
     * comment: Validity period (seconds) of the pass cookie issued after a challenge is solved.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getBotChallengeTtlSecondsAsInteger();

    /**
     * Get the value for the key 'bot.challenge.pow.difficulty.bits'. <br>
     * The value is, e.g. 16 <br>
     * comment: Number of leading zero bits the proof-of-work hash must have. Each additional bit doubles the average work. 0 disables the proof-of-work and checks only what the browser reports.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getBotChallengePowDifficultyBits();

    /**
     * Get the value for the key 'bot.challenge.pow.difficulty.bits' as {@link Integer}. <br>
     * The value is, e.g. 16 <br>
     * comment: Number of leading zero bits the proof-of-work hash must have. Each additional bit doubles the average work. 0 disables the proof-of-work and checks only what the browser reports.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getBotChallengePowDifficultyBitsAsInteger();

    /**
     * Get the value for the key 'bot.challenge.paths'. <br>
     * The value is, e.g. /search,/chat,/api/v2/search,/api/v2/chat,/api/v2/documents,/api/v2/related-content,/api/v2/related-queries,/api/v1,/json,/suggest <br>
     * comment: Comma-separated path prefixes (without the context path) that require the pass cookie. The health checks (/api/v1/health, /api/v2/health) never require it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getBotChallengePaths();

    /**
     * Get the value for the key 'bot.challenge.exempt.ips'. <br>
     * The value is, e.g.  <br>
     * comment: Comma-separated list of client IPs that skip the challenge (e.g., monitoring). Empty by default: behind a reverse proxy that does not send X-Forwarded-For, every client appears as the proxy's address.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getBotChallengeExemptIps();

    /**
     * Get the value for the key 'bot.challenge.exempt.user.agents'. <br>
     * The value is, e.g. Googlebot,bingbot <br>
     * comment: Comma-separated list of case-insensitive User-Agent substrings that skip the challenge. The User-Agent can be forged.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getBotChallengeExemptUserAgents();

    /**
     * Get the value for the key 'virtual.host.headers'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Virtual hosts, one per line, as NAME:VALUE=KEY (header name, header value, virtual host key), e.g. Host:fess.codelibs.org=fess.<br>
     * A request whose header has that value is served as that virtual host. Only letters, digits and underscores of the key are kept; admin, common, error, login and profile are not accepted.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getVirtualHostHeaders();

    /**
     * Get the value for the key 'virtual.host.headers' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Virtual hosts, one per line, as NAME:VALUE=KEY (header name, header value, virtual host key), e.g. Host:fess.codelibs.org=fess.<br>
     * A request whose header has that value is served as that virtual host. Only letters, digits and underscores of the key are kept; admin, common, error, login and profile are not accepted.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getVirtualHostHeadersAsInteger();

    /**
     * Get the value for the key 'http.proxy.host'. <br>
     * The value is, e.g.  <br>
     * comment: Hostname for the HTTP proxy server.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getHttpProxyHost();

    /**
     * Get the value for the key 'http.proxy.host' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Hostname for the HTTP proxy server.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getHttpProxyHostAsInteger();

    /**
     * Get the value for the key 'http.proxy.port'. <br>
     * The value is, e.g. 8080 <br>
     * comment: Port number for the HTTP proxy server (e.g., 8080).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getHttpProxyPort();

    /**
     * Get the value for the key 'http.proxy.port' as {@link Integer}. <br>
     * The value is, e.g. 8080 <br>
     * comment: Port number for the HTTP proxy server (e.g., 8080).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getHttpProxyPortAsInteger();

    /**
     * Get the value for the key 'http.proxy.username'. <br>
     * The value is, e.g.  <br>
     * comment: Username for HTTP proxy authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getHttpProxyUsername();

    /**
     * Get the value for the key 'http.proxy.username' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Username for HTTP proxy authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getHttpProxyUsernameAsInteger();

    /**
     * Get the value for the key 'http.proxy.password'. <br>
     * The value is, e.g.  <br>
     * comment: Password for HTTP proxy authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getHttpProxyPassword();

    /**
     * Get the value for the key 'http.proxy.password' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Password for HTTP proxy authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getHttpProxyPasswordAsInteger();

    /**
     * Get the value for the key 'http.fileupload.max.size'. <br>
     * The value is, e.g. 262144000 <br>
     * comment: Maximum size (bytes) for HTTP file uploads.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getHttpFileuploadMaxSize();

    /**
     * Get the value for the key 'http.fileupload.max.size' as {@link Integer}. <br>
     * The value is, e.g. 262144000 <br>
     * comment: Maximum size (bytes) for HTTP file uploads.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getHttpFileuploadMaxSizeAsInteger();

    /**
     * Get the value for the key 'http.fileupload.threshold.size'. <br>
     * The value is, e.g. 262144 <br>
     * comment: Threshold size (bytes) for HTTP file upload buffering.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getHttpFileuploadThresholdSize();

    /**
     * Get the value for the key 'http.fileupload.threshold.size' as {@link Integer}. <br>
     * The value is, e.g. 262144 <br>
     * comment: Threshold size (bytes) for HTTP file upload buffering.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getHttpFileuploadThresholdSizeAsInteger();

    /**
     * Get the value for the key 'http.fileupload.max.file.count'. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of files allowed per HTTP upload.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getHttpFileuploadMaxFileCount();

    /**
     * Get the value for the key 'http.fileupload.max.file.count' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of files allowed per HTTP upload.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getHttpFileuploadMaxFileCountAsInteger();

    /**
     * Get the value for the key 'crawler.http.thread_pool.size'. <br>
     * The value is, e.g. 0 <br>
     * comment: Number of threads for HTTP crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerHttpThreadPoolSize();

    /**
     * Get the value for the key 'crawler.http.thread_pool.size' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Number of threads for HTTP crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerHttpThreadPoolSizeAsInteger();

    /**
     * Get the value for the key 'crawler.data.serializer'. <br>
     * The value is, e.g. kryo <br>
     * comment: Serializer type for crawler data (e.g., kryo).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDataSerializer();

    /**
     * Get the value for the key 'crawler.data.max.bytes'. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes of the data kept for a document until it is indexed. Blank means 37000000. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDataMaxBytes();

    /**
     * Get the value for the key 'crawler.data.max.bytes' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes of the data kept for a document until it is indexed. Blank means 37000000. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDataMaxBytesAsInteger();

    /**
     * Get the value for the key 'crawler.document.max.content.length'. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes of a file or page that the crawler reads. Blank keeps crawler/contentlength.xml. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentMaxContentLength();

    /**
     * Get the value for the key 'crawler.document.max.content.length' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes of a file or page that the crawler reads. Blank keeps crawler/contentlength.xml. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentMaxContentLengthAsInteger();

    /**
     * Get the value for the key 'crawler.document.max.content.length.mimetypes'. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes for MIME types, one mimetype=bytes per line. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentMaxContentLengthMimetypes();

    /**
     * Get the value for the key 'crawler.document.max.content.length.mimetypes' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes for MIME types, one mimetype=bytes per line. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentMaxContentLengthMimetypesAsInteger();

    /**
     * Get the value for the key 'crawler.document.max.site.length'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of site name in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentMaxSiteLength();

    /**
     * Get the value for the key 'crawler.document.max.site.length' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of site name in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentMaxSiteLengthAsInteger();

    /**
     * Get the value for the key 'crawler.document.site.encoding'. <br>
     * The value is, e.g. UTF-8 <br>
     * comment: Encoding for site names in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentSiteEncoding();

    /**
     * Get the value for the key 'crawler.document.unknown.hostname'. <br>
     * The value is, e.g. unknown <br>
     * comment: Hostname to use when unknown in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentUnknownHostname();

    /**
     * Get the value for the key 'crawler.document.use.site.encoding.on.english'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to use site encoding for English documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentUseSiteEncodingOnEnglish();

    /**
     * Is the property for the key 'crawler.document.use.site.encoding.on.english' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to use site encoding for English documents.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentUseSiteEncodingOnEnglish();

    /**
     * Get the value for the key 'crawler.document.append.data'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to append data to documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentAppendData();

    /**
     * Is the property for the key 'crawler.document.append.data' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to append data to documents.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentAppendData();

    /**
     * Get the value for the key 'crawler.document.append.filename'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to append filename to documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentAppendFilename();

    /**
     * Is the property for the key 'crawler.document.append.filename' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to append filename to documents.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentAppendFilename();

    /**
     * Get the value for the key 'crawler.document.max.alphanum.term.size'. <br>
     * The value is, e.g. 20 <br>
     * comment: Maximum size of alphanumeric terms in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentMaxAlphanumTermSize();

    /**
     * Get the value for the key 'crawler.document.max.alphanum.term.size' as {@link Integer}. <br>
     * The value is, e.g. 20 <br>
     * comment: Maximum size of alphanumeric terms in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentMaxAlphanumTermSizeAsInteger();

    /**
     * Get the value for the key 'crawler.document.max.symbol.term.size'. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum size of symbol terms in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentMaxSymbolTermSize();

    /**
     * Get the value for the key 'crawler.document.max.symbol.term.size' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum size of symbol terms in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentMaxSymbolTermSizeAsInteger();

    /**
     * Get the value for the key 'crawler.document.duplicate.term.removed'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to remove duplicate terms in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentDuplicateTermRemoved();

    /**
     * Is the property for the key 'crawler.document.duplicate.term.removed' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to remove duplicate terms in documents.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentDuplicateTermRemoved();

    /**
     * Get the value for the key 'crawler.document.space.chars'. <br>
     * The value is, e.g. u0009u000Au000Bu000Cu000Du001Cu001Du001Eu001Fu0020u00A0u1680u180Eu2000u2001u2002u2003u2004u2005u2006u2007u2008u2009u200Au200Bu200Cu202Fu205Fu3000uFEFFuFFFDu00B6 <br>
     * comment: Unicode space characters for document parsing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentSpaceChars();

    /**
     * Get the value for the key 'crawler.document.fullstop.chars'. <br>
     * The value is, e.g. u002eu06d4u2e3cu3002 <br>
     * comment: Unicode full stop characters for document parsing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFullstopChars();

    /**
     * Get the value for the key 'crawler.crawling.data.encoding'. <br>
     * The value is, e.g. UTF-8 <br>
     * comment: Encoding for crawling data.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerCrawlingDataEncoding();

    /**
     * Get the value for the key 'crawler.web.protocols'. <br>
     * The value is, e.g. http,https <br>
     * comment: Supported web protocols for crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerWebProtocols();

    /**
     * Get the value for the key 'crawler.file.protocols'. <br>
     * The value is, e.g. file,smb,smb1,ftp <br>
     * comment: Supported file protocols for crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerFileProtocols();

    /**
     * Get the value for the key 'crawler.data.env.param.key.pattern'. <br>
     * The value is, e.g. ^FESS_ENV_.* <br>
     * comment: Pattern for environment variable keys in crawling data.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDataEnvParamKeyPattern();

    /**
     * Get the value for the key 'crawler.ignore.robots.txt'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to ignore robots.txt during crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerIgnoreRobotsTxt();

    /**
     * Is the property for the key 'crawler.ignore.robots.txt' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to ignore robots.txt during crawling.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerIgnoreRobotsTxt();

    /**
     * Get the value for the key 'crawler.ignore.robots.tags'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to ignore robots meta tags during crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerIgnoreRobotsTags();

    /**
     * Is the property for the key 'crawler.ignore.robots.tags' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to ignore robots meta tags during crawling.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerIgnoreRobotsTags();

    /**
     * Get the value for the key 'crawler.ignore.content.exception'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to ignore content exceptions during crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerIgnoreContentException();

    /**
     * Is the property for the key 'crawler.ignore.content.exception' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to ignore content exceptions during crawling.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerIgnoreContentException();

    /**
     * Get the value for the key 'crawler.ignore.max.content.length.exception'. <br>
     * The value is, e.g. true <br>
     * comment: Whether a file or page over the maximum content length is indexed by its name (true) or recorded as a failure URL (false). <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerIgnoreMaxContentLengthException();

    /**
     * Is the property for the key 'crawler.ignore.max.content.length.exception' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether a file or page over the maximum content length is indexed by its name (true) or recorded as a failure URL (false). <br>
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerIgnoreMaxContentLengthException();

    /**
     * Get the value for the key 'crawler.ignore.zip.bomb.exception'. <br>
     * The value is, e.g. true <br>
     * comment: Whether a document that is taken for a zip bomb is indexed with the first 1,000,000 characters of its text, <br>
     * or without content when they hold none (true), or recorded as a failure URL (false). <br>
     * It is also recorded as a failure URL when crawler.ignore.content.exception is false. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerIgnoreZipBombException();

    /**
     * Is the property for the key 'crawler.ignore.zip.bomb.exception' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether a document that is taken for a zip bomb is indexed with the first 1,000,000 characters of its text, <br>
     * or without content when they hold none (true), or recorded as a failure URL (false). <br>
     * It is also recorded as a failure URL when crawler.ignore.content.exception is false. <br>
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerIgnoreZipBombException();

    /**
     * Get the value for the key 'crawler.document.tika.max.compression.ratio'. <br>
     * The value is, e.g. 2 <br>
     * comment: The extractor of Office documents, archives and text takes a document for a zip bomb when its text is <br>
     * longer than max.uncompression.size characters and than max.compression.ratio times its size in bytes. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentTikaMaxCompressionRatio();

    /**
     * Get the value for the key 'crawler.document.tika.max.compression.ratio' as {@link Integer}. <br>
     * The value is, e.g. 2 <br>
     * comment: The extractor of Office documents, archives and text takes a document for a zip bomb when its text is <br>
     * longer than max.uncompression.size characters and than max.compression.ratio times its size in bytes. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentTikaMaxCompressionRatioAsInteger();

    /**
     * Get the value for the key 'crawler.document.tika.max.uncompression.size'. <br>
     * The value is, e.g. 10000000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentTikaMaxUncompressionSize();

    /**
     * Get the value for the key 'crawler.document.tika.max.uncompression.size' as {@link Integer}. <br>
     * The value is, e.g. 10000000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentTikaMaxUncompressionSizeAsInteger();

    /**
     * Get the value for the key 'crawler.document.tika.max.text.bytes'. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes (UTF-8) of the text that the extractor keeps; the rest is cut. Blank means 36000000. <br>
     * A crawl data over 37000000 bytes is not indexed, so a larger value, or 0 (no limit), can lose documents. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentTikaMaxTextBytes();

    /**
     * Get the value for the key 'crawler.document.tika.max.text.bytes' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Maximum size in bytes (UTF-8) of the text that the extractor keeps; the rest is cut. Blank means 36000000. <br>
     * A crawl data over 37000000 bytes is not indexed, so a larger value, or 0 (no limit), can lose documents. <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentTikaMaxTextBytesAsInteger();

    /**
     * Get the value for the key 'crawler.failure.url.status.codes'. <br>
     * The value is, e.g. 404,403,410,401,5xx <br>
     * comment: HTTP status codes considered as failure URLs. 5xx stands for 500 to 599.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerFailureUrlStatusCodes();

    /**
     * Get the value for the key 'crawler.failure.url.status.codes' as {@link Integer}. <br>
     * The value is, e.g. 404,403,410,401,5xx <br>
     * comment: HTTP status codes considered as failure URLs. 5xx stands for 500 to 599.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerFailureUrlStatusCodesAsInteger();

    /**
     * Get the value for the key 'crawler.system.monitor.interval'. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval (seconds) for system monitor during crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerSystemMonitorInterval();

    /**
     * Get the value for the key 'crawler.system.monitor.interval' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval (seconds) for system monitor during crawling.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerSystemMonitorIntervalAsInteger();

    /**
     * Get the value for the key 'crawler.progress.interval'. <br>
     * The value is, e.g. 10 <br>
     * comment: Interval (seconds) for writing the progress of running crawls to the crawl configurations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerProgressInterval();

    /**
     * Get the value for the key 'crawler.progress.interval' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Interval (seconds) for writing the progress of running crawls to the crawl configurations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerProgressIntervalAsInteger();

    /**
     * Get the value for the key 'crawler.hotthread.ignore_idle_threads'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to ignore idle threads in hot thread monitoring.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerHotthreadIgnoreIdleThreads();

    /**
     * Is the property for the key 'crawler.hotthread.ignore_idle_threads' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to ignore idle threads in hot thread monitoring.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerHotthreadIgnoreIdleThreads();

    /**
     * Get the value for the key 'crawler.hotthread.interval'. <br>
     * The value is, e.g. 500ms <br>
     * comment: Interval for hot thread monitoring (e.g., 500ms).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerHotthreadInterval();

    /**
     * Get the value for the key 'crawler.hotthread.snapshots'. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of snapshots for hot thread monitoring.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerHotthreadSnapshots();

    /**
     * Get the value for the key 'crawler.hotthread.snapshots' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of snapshots for hot thread monitoring.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerHotthreadSnapshotsAsInteger();

    /**
     * Get the value for the key 'crawler.hotthread.threads'. <br>
     * The value is, e.g. 3 <br>
     * comment: Number of threads for hot thread monitoring.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerHotthreadThreads();

    /**
     * Get the value for the key 'crawler.hotthread.threads' as {@link Integer}. <br>
     * The value is, e.g. 3 <br>
     * comment: Number of threads for hot thread monitoring.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerHotthreadThreadsAsInteger();

    /**
     * Get the value for the key 'crawler.hotthread.timeout'. <br>
     * The value is, e.g. 30s <br>
     * comment: Timeout for hot thread monitoring (e.g., 30s).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerHotthreadTimeout();

    /**
     * Get the value for the key 'crawler.hotthread.type'. <br>
     * The value is, e.g. cpu <br>
     * comment: Type of hot thread monitoring (e.g., cpu).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerHotthreadType();

    /**
     * Get the value for the key 'crawler.metadata.content.excludes'. <br>
     * The value is, e.g. resourceName,X-Parsed-By,Content-Encoding.*,Content-Type.*,X-TIKA.*,tk:.*,X-FESS.*,Content-Length <br>
     * comment: Metadata fields to exclude from document content.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerMetadataContentExcludes();

    /**
     * Get the value for the key 'crawler.metadata.content.image.includes'. <br>
     * The value is, e.g. dc:title,dc:description,dc:creator,dc:subject,dc:rights,w:Comments,Exif IFD0:Image Description,Exif IFD0:Artist,Exif IFD0:Copyright,Exif IFD0:Windows XP .*,Exif SubIFD:User Comment,Object Name,Headline,Caption/Abstract,By-line,By-line Title,Credit,Source,Copyright Notice,Sub-location,City,Province/State,Country/Primary Location Name,Special Instructions,tEXt tEXtEntry,iTXt iTXtEntry,zTXt zTXtEntry <br>
     * comment: Metadata fields to add to the content of an image document (image/*). Other metadata of an image, such as its size and camera settings, is not added.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerMetadataContentImageIncludes();

    /**
     * Get the value for the key 'crawler.metadata.name.mapping'. <br>
     * The value is, e.g. title=title:string<br>
     * Title=title:string<br>
     * dc:title=title:string<br>
     * frontmatter.title=title:string<br>
     *  <br>
     * comment: Mapping for document metadata names.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerMetadataNameMapping();

    /**
     * Get the value for the key 'crawler.document.html.content.xpath'. <br>
     * The value is, e.g. //BODY <br>
     * comment: XPath to extract main content from HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlContentXpath();

    /**
     * Get the value for the key 'crawler.document.html.lang.xpath'. <br>
     * The value is, e.g. //HTML/@lang <br>
     * comment: XPath to extract language attribute from HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlLangXpath();

    /**
     * Get the value for the key 'crawler.document.html.digest.xpath'. <br>
     * The value is, e.g. //META[@name='description']/@content <br>
     * comment: XPath to extract digest (description) from HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlDigestXpath();

    /**
     * Get the value for the key 'crawler.document.html.canonical.xpath'. <br>
     * The value is, e.g. //LINK[@rel='canonical'][1]/@href <br>
     * comment: XPath to extract canonical URL from HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlCanonicalXpath();

    /**
     * Get the value for the key 'crawler.document.html.pruned.tags'. <br>
     * The value is, e.g. noscript,script,style,template,header,footer,aside,nav,a[rel=nofollow] <br>
     * comment: HTML tags to prune (remove) during document processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlPrunedTags();

    /**
     * Get the value for the key 'crawler.document.html.max.digest.length'. <br>
     * The value is, e.g. 120 <br>
     * comment: Maximum length of digest extracted from HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlMaxDigestLength();

    /**
     * Get the value for the key 'crawler.document.html.max.digest.length' as {@link Integer}. <br>
     * The value is, e.g. 120 <br>
     * comment: Maximum length of digest extracted from HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentHtmlMaxDigestLengthAsInteger();

    /**
     * Get the value for the key 'crawler.document.html.default.lang'. <br>
     * The value is, e.g.  <br>
     * comment: Default language for HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlDefaultLang();

    /**
     * Get the value for the key 'crawler.document.html.default.lang' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Default language for HTML documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentHtmlDefaultLangAsInteger();

    /**
     * Get the value for the key 'crawler.document.html.default.include.index.patterns'. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for HTML index processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlDefaultIncludeIndexPatterns();

    /**
     * Get the value for the key 'crawler.document.html.default.include.index.patterns' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for HTML index processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentHtmlDefaultIncludeIndexPatternsAsInteger();

    /**
     * Get the value for the key 'crawler.document.html.default.exclude.index.patterns'. <br>
     * The value is, e.g. (?i).*(css|js|jpeg|jpg|gif|png|bmp|wmv|xml|ico|exe) <br>
     * comment: Patterns to exclude for HTML index processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlDefaultExcludeIndexPatterns();

    /**
     * Get the value for the key 'crawler.document.html.default.include.search.patterns'. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for HTML search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlDefaultIncludeSearchPatterns();

    /**
     * Get the value for the key 'crawler.document.html.default.include.search.patterns' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for HTML search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentHtmlDefaultIncludeSearchPatternsAsInteger();

    /**
     * Get the value for the key 'crawler.document.html.default.exclude.search.patterns'. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to exclude for HTML search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentHtmlDefaultExcludeSearchPatterns();

    /**
     * Get the value for the key 'crawler.document.html.default.exclude.search.patterns' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to exclude for HTML search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentHtmlDefaultExcludeSearchPatternsAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.name.encoding'. <br>
     * The value is, e.g.  <br>
     * comment: Encoding for file names in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileNameEncoding();

    /**
     * Get the value for the key 'crawler.document.file.name.encoding' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Encoding for file names in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileNameEncodingAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.no.title.label'. <br>
     * The value is, e.g. No title. <br>
     * comment: Label to use when a file has no title.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileNoTitleLabel();

    /**
     * Get the value for the key 'crawler.document.file.ignore.empty.content'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to ignore files with empty content.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileIgnoreEmptyContent();

    /**
     * Is the property for the key 'crawler.document.file.ignore.empty.content' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to ignore files with empty content.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentFileIgnoreEmptyContent();

    /**
     * Get the value for the key 'crawler.document.file.max.title.length'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of file title in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileMaxTitleLength();

    /**
     * Get the value for the key 'crawler.document.file.max.title.length' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of file title in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileMaxTitleLengthAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.max.digest.length'. <br>
     * The value is, e.g. 200 <br>
     * comment: Maximum length of file digest in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileMaxDigestLength();

    /**
     * Get the value for the key 'crawler.document.file.max.digest.length' as {@link Integer}. <br>
     * The value is, e.g. 200 <br>
     * comment: Maximum length of file digest in documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileMaxDigestLengthAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.append.meta.content'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to append meta content from files.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileAppendMetaContent();

    /**
     * Is the property for the key 'crawler.document.file.append.meta.content' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to append meta content from files.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentFileAppendMetaContent();

    /**
     * Get the value for the key 'crawler.document.file.append.body.content'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to append body content from files.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileAppendBodyContent();

    /**
     * Is the property for the key 'crawler.document.file.append.body.content' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to append body content from files.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentFileAppendBodyContent();

    /**
     * Get the value for the key 'crawler.document.file.default.lang'. <br>
     * The value is, e.g.  <br>
     * comment: Default language for file documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileDefaultLang();

    /**
     * Get the value for the key 'crawler.document.file.default.lang' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Default language for file documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileDefaultLangAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.default.include.index.patterns'. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for file index processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileDefaultIncludeIndexPatterns();

    /**
     * Get the value for the key 'crawler.document.file.default.include.index.patterns' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for file index processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileDefaultIncludeIndexPatternsAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.default.exclude.index.patterns'. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to exclude for file index processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileDefaultExcludeIndexPatterns();

    /**
     * Get the value for the key 'crawler.document.file.default.exclude.index.patterns' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to exclude for file index processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileDefaultExcludeIndexPatternsAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.default.include.search.patterns'. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for file search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileDefaultIncludeSearchPatterns();

    /**
     * Get the value for the key 'crawler.document.file.default.include.search.patterns' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to include for file search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileDefaultIncludeSearchPatternsAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.default.exclude.search.patterns'. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to exclude for file search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileDefaultExcludeSearchPatterns();

    /**
     * Get the value for the key 'crawler.document.file.default.exclude.search.patterns' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Patterns to exclude for file search processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentFileDefaultExcludeSearchPatternsAsInteger();

    /**
     * Get the value for the key 'crawler.document.file.owner.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to index the owner of crawled files (SMB, local file system and FTP). The crawl config parameter config.owner.enabled overrides it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileOwnerEnabled();

    /**
     * Is the property for the key 'crawler.document.file.owner.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to index the owner of crawled files (SMB, local file system and FTP). The crawl config parameter config.owner.enabled overrides it.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentFileOwnerEnabled();

    /**
     * Get the value for the key 'crawler.document.file.last.modifier.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to index the last modifier of crawled files, read from the document metadata and falling back to the file owner. The crawl config parameter config.last.modifier.enabled overrides it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentFileLastModifierEnabled();

    /**
     * Is the property for the key 'crawler.document.file.last.modifier.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to index the last modifier of crawled files, read from the document metadata and falling back to the file owner. The crawl config parameter config.last.modifier.enabled overrides it.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentFileLastModifierEnabled();

    /**
     * Get the value for the key 'crawler.document.cache.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether document cache is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentCacheEnabled();

    /**
     * Is the property for the key 'crawler.document.cache.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether document cache is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentCacheEnabled();

    /**
     * Get the value for the key 'crawler.document.cache.max.size'. <br>
     * The value is, e.g. 2621440 <br>
     * comment: Maximum size (bytes) for document cache.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentCacheMaxSize();

    /**
     * Get the value for the key 'crawler.document.cache.max.size' as {@link Integer}. <br>
     * The value is, e.g. 2621440 <br>
     * comment: Maximum size (bytes) for document cache.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentCacheMaxSizeAsInteger();

    /**
     * Get the value for the key 'crawler.document.cache.supported.mimetypes'. <br>
     * The value is, e.g. text/html <br>
     * comment: Supported MIME types for document cache.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentCacheSupportedMimetypes();

    /**
     * Get the value for the key 'crawler.document.cache.html.mimetypes'. <br>
     * The value is, e.g. text/html <br>
     * comment: <br>
     * ,text/plain,application/xml,application/pdf,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document,application/vnd.ms-excel,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,application/vnd.ms-powerpoint,application/vnd.openxmlformats-officedocument.presentationml.presentation<br>
     * MIME types for HTML document cache.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentCacheHtmlMimetypes();

    /**
     * Get the value for the key 'crawler.document.mimetype.extension.overrides'. <br>
     * The value is, e.g.  <br>
     * comment: Extension-to-MIME-type override mappings for MIME type detection (one per line: .ext=mime/type).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentMimetypeExtensionOverrides();

    /**
     * Get the value for the key 'crawler.document.mimetype.extension.overrides' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Extension-to-MIME-type override mappings for MIME type detection (one per line: .ext=mime/type).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentMimetypeExtensionOverridesAsInteger();

    /**
     * Get the value for the key 'crawler.document.ocr.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to extract text from images and scanned PDFs with Tesseract OCR (requires the tesseract command).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentOcrEnabled();

    /**
     * Is the property for the key 'crawler.document.ocr.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to extract text from images and scanned PDFs with Tesseract OCR (requires the tesseract command).
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCrawlerDocumentOcrEnabled();

    /**
     * Get the value for the key 'crawler.document.ocr.language'. <br>
     * The value is, e.g. eng <br>
     * comment: Tesseract OCR languages, joined with '+' (e.g. jpn+eng).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentOcrLanguage();

    /**
     * Get the value for the key 'crawler.document.ocr.timeout'. <br>
     * The value is, e.g. 120 <br>
     * comment: Timeout in seconds for one Tesseract OCR run.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentOcrTimeout();

    /**
     * Get the value for the key 'crawler.document.ocr.timeout' as {@link Integer}. <br>
     * The value is, e.g. 120 <br>
     * comment: Timeout in seconds for one Tesseract OCR run.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentOcrTimeoutAsInteger();

    /**
     * Get the value for the key 'crawler.document.ocr.pdf.max.size'. <br>
     * The value is, e.g. 0 <br>
     * comment: Maximum size in bytes of a PDF to be OCR'd. A larger PDF is indexed without OCR (0 for no limit).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCrawlerDocumentOcrPdfMaxSize();

    /**
     * Get the value for the key 'crawler.document.ocr.pdf.max.size' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Maximum size in bytes of a PDF to be OCR'd. A larger PDF is indexed without OCR (0 for no limit).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCrawlerDocumentOcrPdfMaxSizeAsInteger();

    /**
     * Get the value for the key 'indexer.thread.dump.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable thread dump for the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerThreadDumpEnabled();

    /**
     * Is the property for the key 'indexer.thread.dump.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable thread dump for the indexer.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isIndexerThreadDumpEnabled();

    /**
     * Get the value for the key 'indexer.unprocessed.document.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of unprocessed documents for the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerUnprocessedDocumentSize();

    /**
     * Get the value for the key 'indexer.unprocessed.document.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of unprocessed documents for the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerUnprocessedDocumentSizeAsInteger();

    /**
     * Get the value for the key 'indexer.click.count.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable click count tracking in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerClickCountEnabled();

    /**
     * Is the property for the key 'indexer.click.count.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable click count tracking in the indexer.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isIndexerClickCountEnabled();

    /**
     * Get the value for the key 'indexer.favorite.count.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable favorite count tracking in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerFavoriteCountEnabled();

    /**
     * Is the property for the key 'indexer.favorite.count.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable favorite count tracking in the indexer.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isIndexerFavoriteCountEnabled();

    /**
     * Get the value for the key 'indexer.webfs.commit.margin.time'. <br>
     * The value is, e.g. 5000 <br>
     * comment: Commit margin time (ms) for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerWebfsCommitMarginTime();

    /**
     * Get the value for the key 'indexer.webfs.commit.margin.time' as {@link Integer}. <br>
     * The value is, e.g. 5000 <br>
     * comment: Commit margin time (ms) for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerWebfsCommitMarginTimeAsInteger();

    /**
     * Get the value for the key 'indexer.webfs.max.empty.list.count'. <br>
     * The value is, e.g. 3600 <br>
     * comment: Maximum number of empty lists for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerWebfsMaxEmptyListCount();

    /**
     * Get the value for the key 'indexer.webfs.max.empty.list.count' as {@link Integer}. <br>
     * The value is, e.g. 3600 <br>
     * comment: Maximum number of empty lists for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerWebfsMaxEmptyListCountAsInteger();

    /**
     * Get the value for the key 'indexer.webfs.update.interval'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Update interval (ms) for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerWebfsUpdateInterval();

    /**
     * Get the value for the key 'indexer.webfs.update.interval' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Update interval (ms) for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerWebfsUpdateIntervalAsInteger();

    /**
     * Get the value for the key 'indexer.webfs.max.document.cache.size'. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum document cache size for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerWebfsMaxDocumentCacheSize();

    /**
     * Get the value for the key 'indexer.webfs.max.document.cache.size' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum document cache size for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerWebfsMaxDocumentCacheSizeAsInteger();

    /**
     * Get the value for the key 'indexer.webfs.max.document.request.size'. <br>
     * The value is, e.g. 1048576 <br>
     * comment: Maximum document request size (bytes) for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerWebfsMaxDocumentRequestSize();

    /**
     * Get the value for the key 'indexer.webfs.max.document.request.size' as {@link Integer}. <br>
     * The value is, e.g. 1048576 <br>
     * comment: Maximum document request size (bytes) for webfs in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerWebfsMaxDocumentRequestSizeAsInteger();

    /**
     * Get the value for the key 'indexer.data.max.document.cache.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum document cache size for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerDataMaxDocumentCacheSize();

    /**
     * Get the value for the key 'indexer.data.max.document.cache.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum document cache size for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerDataMaxDocumentCacheSizeAsInteger();

    /**
     * Get the value for the key 'indexer.data.max.document.request.size'. <br>
     * The value is, e.g. 1048576 <br>
     * comment: Maximum document request size (bytes) for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerDataMaxDocumentRequestSize();

    /**
     * Get the value for the key 'indexer.data.max.document.request.size' as {@link Integer}. <br>
     * The value is, e.g. 1048576 <br>
     * comment: Maximum document request size (bytes) for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerDataMaxDocumentRequestSizeAsInteger();

    /**
     * Get the value for the key 'indexer.data.max.delete.cache.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum delete cache size for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerDataMaxDeleteCacheSize();

    /**
     * Get the value for the key 'indexer.data.max.delete.cache.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum delete cache size for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerDataMaxDeleteCacheSizeAsInteger();

    /**
     * Get the value for the key 'indexer.data.max.redirect.count'. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum redirect count for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerDataMaxRedirectCount();

    /**
     * Get the value for the key 'indexer.data.max.redirect.count' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum redirect count for data in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerDataMaxRedirectCountAsInteger();

    /**
     * Get the value for the key 'indexer.language.fields'. <br>
     * The value is, e.g. content,important_content,title <br>
     * comment: Fields used for language detection in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerLanguageFields();

    /**
     * Get the value for the key 'indexer.language.detect.length'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Length of text for language detection in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerLanguageDetectLength();

    /**
     * Get the value for the key 'indexer.language.detect.length' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Length of text for language detection in the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerLanguageDetectLengthAsInteger();

    /**
     * Get the value for the key 'indexer.max.result.window.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum result window size for the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerMaxResultWindowSize();

    /**
     * Get the value for the key 'indexer.max.result.window.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum result window size for the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerMaxResultWindowSizeAsInteger();

    /**
     * Get the value for the key 'indexer.max.search.doc.size'. <br>
     * The value is, e.g. 50000 <br>
     * comment: Maximum number of search documents for the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexerMaxSearchDocSize();

    /**
     * Get the value for the key 'indexer.max.search.doc.size' as {@link Integer}. <br>
     * The value is, e.g. 50000 <br>
     * comment: Maximum number of search documents for the indexer.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexerMaxSearchDocSizeAsInteger();

    /**
     * Get the value for the key 'index.codec'. <br>
     * The value is, e.g. default <br>
     * comment: Codec type for the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexCodec();

    /**
     * Get the value for the key 'index.number_of_shards'. <br>
     * The value is, e.g. 5 <br>
     * comment: Number of primary shards for the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexNumberOfShards();

    /**
     * Get the value for the key 'index.number_of_shards' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Number of primary shards for the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexNumberOfShardsAsInteger();

    /**
     * Get the value for the key 'index.auto_expand_replicas'. <br>
     * The value is, e.g. 0-1 <br>
     * comment: Auto expand replicas setting for the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAutoExpandReplicas();

    /**
     * Get the value for the key 'index.id.digest.algorithm'. <br>
     * The value is, e.g. SHA-512 <br>
     * comment: Digest algorithm for index IDs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexIdDigestAlgorithm();

    /**
     * Get the value for the key 'index.user.initial_password'. <br>
     * The value is, e.g. admin <br>
     * comment: Initial password for the index user.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexUserInitialPassword();

    /**
     * Get the value for the key 'index.field.favorite_count'. <br>
     * The value is, e.g. favorite_count <br>
     * comment: Field name for favorite count in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldFavoriteCount();

    /**
     * Get the value for the key 'index.field.click_count'. <br>
     * The value is, e.g. click_count <br>
     * comment: Field name for click count in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldClickCount();

    /**
     * Get the value for the key 'index.field.config_id'. <br>
     * The value is, e.g. config_id <br>
     * comment: Field name for config ID in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldConfigId();

    /**
     * Get the value for the key 'index.field.expires'. <br>
     * The value is, e.g. expires <br>
     * comment: Field name for expiration date in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldExpires();

    /**
     * Get the value for the key 'index.field.url'. <br>
     * The value is, e.g. url <br>
     * comment: Field name for URL in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldUrl();

    /**
     * Get the value for the key 'index.field.doc_id'. <br>
     * The value is, e.g. doc_id <br>
     * comment: Field name for document ID in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldDocId();

    /**
     * Get the value for the key 'index.field.id'. <br>
     * The value is, e.g. _id <br>
     * comment: Field name for internal ID in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldId();

    /**
     * Get the value for the key 'index.field.version'. <br>
     * The value is, e.g. _version <br>
     * comment: Field name for version in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldVersion();

    /**
     * Get the value for the key 'index.field.seq_no'. <br>
     * The value is, e.g. _seq_no <br>
     * comment: Field name for sequence number in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldSeqNo();

    /**
     * Get the value for the key 'index.field.primary_term'. <br>
     * The value is, e.g. _primary_term <br>
     * comment: Field name for primary term in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldPrimaryTerm();

    /**
     * Get the value for the key 'index.field.lang'. <br>
     * The value is, e.g. lang <br>
     * comment: Field name for language in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldLang();

    /**
     * Get the value for the key 'index.field.has_cache'. <br>
     * The value is, e.g. has_cache <br>
     * comment: Field name for cache status in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldHasCache();

    /**
     * Get the value for the key 'index.field.last_modified'. <br>
     * The value is, e.g. last_modified <br>
     * comment: Field name for last modified date in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldLastModified();

    /**
     * Get the value for the key 'index.field.etag'. <br>
     * The value is, e.g. etag <br>
     * comment: Field name for the ETag response header of the crawled document in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldEtag();

    /**
     * Get the value for the key 'index.field.owner'. <br>
     * The value is, e.g. owner <br>
     * comment: Field name for the owner of the crawled file in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldOwner();

    /**
     * Get the value for the key 'index.field.last_modifier'. <br>
     * The value is, e.g. last_modifier <br>
     * comment: Field name for the last modifier of the crawled file in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldLastModifier();

    /**
     * Get the value for the key 'index.field.anchor'. <br>
     * The value is, e.g. anchor <br>
     * comment: Field name for anchor in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldAnchor();

    /**
     * Get the value for the key 'index.field.segment'. <br>
     * The value is, e.g. segment <br>
     * comment: Field name for segment in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldSegment();

    /**
     * Get the value for the key 'index.field.role'. <br>
     * The value is, e.g. role <br>
     * comment: Field name for role in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldRole();

    /**
     * Get the value for the key 'index.field.boost'. <br>
     * The value is, e.g. boost <br>
     * comment: Field name for boost value in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldBoost();

    /**
     * Get the value for the key 'index.field.created'. <br>
     * The value is, e.g. created <br>
     * comment: Field name for creation date in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldCreated();

    /**
     * Get the value for the key 'index.field.timestamp'. <br>
     * The value is, e.g. timestamp <br>
     * comment: Field name for timestamp in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldTimestamp();

    /**
     * Get the value for the key 'index.field.label'. <br>
     * The value is, e.g. label <br>
     * comment: Field name for label in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldLabel();

    /**
     * Get the value for the key 'index.field.tag'. <br>
     * The value is, e.g. tag <br>
     * comment: Field name for the user tags of the document in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldTag();

    /**
     * Get the value for the key 'index.field.mimetype'. <br>
     * The value is, e.g. mimetype <br>
     * comment: Field name for MIME type in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldMimetype();

    /**
     * Get the value for the key 'index.field.parent_id'. <br>
     * The value is, e.g. parent_id <br>
     * comment: Field name for parent ID in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldParentId();

    /**
     * Get the value for the key 'index.field.important_content'. <br>
     * The value is, e.g. important_content <br>
     * comment: Field name for important content in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldImportantContent();

    /**
     * Get the value for the key 'index.field.content'. <br>
     * The value is, e.g. content <br>
     * comment: Field name for content in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldContent();

    /**
     * Get the value for the key 'index.field.content_minhash_bits'. <br>
     * The value is, e.g. content_minhash_bits <br>
     * comment: Field name for content minhash bits in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldContentMinhashBits();

    /**
     * Get the value for the key 'index.field.cache'. <br>
     * The value is, e.g. cache <br>
     * comment: Field name for cache in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldCache();

    /**
     * Get the value for the key 'index.field.digest'. <br>
     * The value is, e.g. digest <br>
     * comment: Field name for digest in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldDigest();

    /**
     * Get the value for the key 'index.field.title'. <br>
     * The value is, e.g. title <br>
     * comment: Field name for title in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldTitle();

    /**
     * Get the value for the key 'index.field.host'. <br>
     * The value is, e.g. host <br>
     * comment: Field name for host in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldHost();

    /**
     * Get the value for the key 'index.field.site'. <br>
     * The value is, e.g. site <br>
     * comment: Field name for site in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldSite();

    /**
     * Get the value for the key 'index.field.content_length'. <br>
     * The value is, e.g. content_length <br>
     * comment: Field name for content length in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldContentLength();

    /**
     * Get the value for the key 'index.field.filetype'. <br>
     * The value is, e.g. filetype <br>
     * comment: Field name for file type in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldFiletype();

    /**
     * Get the value for the key 'index.field.filename'. <br>
     * The value is, e.g. filename <br>
     * comment: Field name for file name in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldFilename();

    /**
     * Get the value for the key 'index.field.thumbnail'. <br>
     * The value is, e.g. thumbnail <br>
     * comment: Field name for thumbnail in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldThumbnail();

    /**
     * Get the value for the key 'index.field.virtual_host'. <br>
     * The value is, e.g. virtual_host <br>
     * comment: Field name for virtual host in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFieldVirtualHost();

    /**
     * Get the value for the key 'response.field.content_title'. <br>
     * The value is, e.g. content_title <br>
     * comment: Field name for content title in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseFieldContentTitle();

    /**
     * Get the value for the key 'response.field.content_description'. <br>
     * The value is, e.g. content_description <br>
     * comment: Field name for content description in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseFieldContentDescription();

    /**
     * Get the value for the key 'response.field.url_link'. <br>
     * The value is, e.g. url_link <br>
     * comment: Field name for URL link in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseFieldUrlLink();

    /**
     * Get the value for the key 'response.field.site_path'. <br>
     * The value is, e.g. site_path <br>
     * comment: Field name for site path in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseFieldSitePath();

    /**
     * Get the value for the key 'response.max.title.length'. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum length of content title in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseMaxTitleLength();

    /**
     * Get the value for the key 'response.max.title.length' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum length of content title in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getResponseMaxTitleLengthAsInteger();

    /**
     * Get the value for the key 'response.max.site.path.length'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of site path in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseMaxSitePathLength();

    /**
     * Get the value for the key 'response.max.site.path.length' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of site path in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getResponseMaxSitePathLengthAsInteger();

    /**
     * Get the value for the key 'response.highlight.content_title.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable content title highlighting in the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseHighlightContentTitleEnabled();

    /**
     * Is the property for the key 'response.highlight.content_title.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable content title highlighting in the response.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isResponseHighlightContentTitleEnabled();

    /**
     * Get the value for the key 'response.inline.mimetypes'. <br>
     * The value is, e.g. application/pdf,text/plain <br>
     * comment: Inline MIME types for the response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseInlineMimetypes();

    /**
     * Get the value for the key 'response.headers'. <br>
     * The value is, e.g. text/html=X-XSS-Protection: 1; mode=block<br>
     * text/html=X-Frame-Options: SAMEORIGIN<br>
     *  <br>
     * comment: HTTP headers for the response. Access-Control-* and Timing-Allow-Origin are ignored (CORS is controlled by api.cors.* / CorsFilter). Do not set Vary here.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getResponseHeaders();

    /**
     * Get the value for the key 'index.document.search.index'. <br>
     * The value is, e.g. fess.search <br>
     * comment: Index name for search documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentSearchIndex();

    /**
     * Get the value for the key 'index.document.update.index'. <br>
     * The value is, e.g. fess.update <br>
     * comment: Index name for update documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentUpdateIndex();

    /**
     * Get the value for the key 'index.document.suggest.index'. <br>
     * The value is, e.g. fess <br>
     * comment: Index name for suggest documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentSuggestIndex();

    /**
     * Get the value for the key 'index.document.crawler.index'. <br>
     * The value is, e.g. fess_crawler <br>
     * comment: Index name for crawler documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentCrawlerIndex();

    /**
     * Get the value for the key 'index.document.crawler.queue.number_of_shards'. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of primary shards for crawler queue index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentCrawlerQueueNumberOfShards();

    /**
     * Get the value for the key 'index.document.crawler.queue.number_of_shards' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of primary shards for crawler queue index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexDocumentCrawlerQueueNumberOfShardsAsInteger();

    /**
     * Get the value for the key 'index.document.crawler.data.number_of_shards'. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of primary shards for crawler data index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentCrawlerDataNumberOfShards();

    /**
     * Get the value for the key 'index.document.crawler.data.number_of_shards' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of primary shards for crawler data index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexDocumentCrawlerDataNumberOfShardsAsInteger();

    /**
     * Get the value for the key 'index.document.crawler.filter.number_of_shards'. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of primary shards for crawler filter index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentCrawlerFilterNumberOfShards();

    /**
     * Get the value for the key 'index.document.crawler.filter.number_of_shards' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of primary shards for crawler filter index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexDocumentCrawlerFilterNumberOfShardsAsInteger();

    /**
     * Get the value for the key 'index.document.crawler.queue.number_of_replicas'. <br>
     * The value is, e.g. 1 <br>
     * comment: Number of replicas for crawler queue index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentCrawlerQueueNumberOfReplicas();

    /**
     * Get the value for the key 'index.document.crawler.queue.number_of_replicas' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Number of replicas for crawler queue index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexDocumentCrawlerQueueNumberOfReplicasAsInteger();

    /**
     * Get the value for the key 'index.document.crawler.data.number_of_replicas'. <br>
     * The value is, e.g. 1 <br>
     * comment: Number of replicas for crawler data index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentCrawlerDataNumberOfReplicas();

    /**
     * Get the value for the key 'index.document.crawler.data.number_of_replicas' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Number of replicas for crawler data index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexDocumentCrawlerDataNumberOfReplicasAsInteger();

    /**
     * Get the value for the key 'index.document.crawler.filter.number_of_replicas'. <br>
     * The value is, e.g. 1 <br>
     * comment: Number of replicas for crawler filter index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDocumentCrawlerFilterNumberOfReplicas();

    /**
     * Get the value for the key 'index.document.crawler.filter.number_of_replicas' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Number of replicas for crawler filter index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexDocumentCrawlerFilterNumberOfReplicasAsInteger();

    /**
     * Get the value for the key 'index.config.index'. <br>
     * The value is, e.g. fess_config <br>
     * comment: Index name for configuration data.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexConfigIndex();

    /**
     * Get the value for the key 'index.user.index'. <br>
     * The value is, e.g. fess_user <br>
     * comment: Index name for user data.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexUserIndex();

    /**
     * Get the value for the key 'index.log.index'. <br>
     * The value is, e.g. fess_log <br>
     * comment: Index name for log data.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexLogIndex();

    /**
     * Get the value for the key 'index.dictionary.prefix'. <br>
     * The value is, e.g.  <br>
     * comment: Prefix for dictionary index names.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDictionaryPrefix();

    /**
     * Get the value for the key 'index.dictionary.prefix' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Prefix for dictionary index names.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexDictionaryPrefixAsInteger();

    /**
     * Get the value for the key 'index.admin.array.fields'. <br>
     * The value is, e.g. lang,role,label,anchor,virtual_host <br>
     * comment: Array-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAdminArrayFields();

    /**
     * Get the value for the key 'index.admin.date.fields'. <br>
     * The value is, e.g. expires,created,timestamp,last_modified <br>
     * comment: Date-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAdminDateFields();

    /**
     * Get the value for the key 'index.admin.integer.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Integer-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAdminIntegerFields();

    /**
     * Get the value for the key 'index.admin.integer.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Integer-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexAdminIntegerFieldsAsInteger();

    /**
     * Get the value for the key 'index.admin.long.fields'. <br>
     * The value is, e.g. content_length,favorite_count,click_count <br>
     * comment: Long-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAdminLongFields();

    /**
     * Get the value for the key 'index.admin.float.fields'. <br>
     * The value is, e.g. boost <br>
     * comment: Float-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAdminFloatFields();

    /**
     * Get the value for the key 'index.admin.double.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Double-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAdminDoubleFields();

    /**
     * Get the value for the key 'index.admin.double.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Double-type fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexAdminDoubleFieldsAsInteger();

    /**
     * Get the value for the key 'index.admin.required.fields'. <br>
     * The value is, e.g. url,title,role,boost <br>
     * comment: Required fields for admin in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexAdminRequiredFields();

    /**
     * Get the value for the key 'index.search.timeout'. <br>
     * The value is, e.g. 3m <br>
     * comment: Timeout for index search operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexSearchTimeout();

    /**
     * Get the value for the key 'index.scroll.search.timeout'. <br>
     * The value is, e.g. 3m <br>
     * comment: Timeout for scroll search operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexScrollSearchTimeout();

    /**
     * Get the value for the key 'index.index.timeout'. <br>
     * The value is, e.g. 3m <br>
     * comment: Timeout for index operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexIndexTimeout();

    /**
     * Get the value for the key 'index.bulk.timeout'. <br>
     * The value is, e.g. 3m <br>
     * comment: Timeout for bulk index operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexBulkTimeout();

    /**
     * Get the value for the key 'index.delete.timeout'. <br>
     * The value is, e.g. 3m <br>
     * comment: Timeout for delete operations in the index.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexDeleteTimeout();

    /**
     * Get the value for the key 'index.health.timeout'. <br>
     * The value is, e.g. 10m <br>
     * comment: Timeout for index health checks.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexHealthTimeout();

    /**
     * Get the value for the key 'index.indices.timeout'. <br>
     * The value is, e.g. 1m <br>
     * comment: Timeout for index indices operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexIndicesTimeout();

    /**
     * Get the value for the key 'index.filetype'. <br>
     * The value is, e.g. text/html=html<br>
     * application/msword=word<br>
     * application/vnd.openxmlformats-officedocument.wordprocessingml.document=word<br>
     * application/vnd.ms-excel=excel<br>
     * application/vnd.ms-excel.sheet.2=excel<br>
     * application/vnd.ms-excel.sheet.3=excel<br>
     * application/vnd.ms-excel.sheet.4=excel<br>
     * application/vnd.ms-excel.workspace.3=excel<br>
     * application/vnd.ms-excel.workspace.4=excel<br>
     * application/vnd.openxmlformats-officedocument.spreadsheetml.sheet=excel<br>
     * application/vnd.ms-powerpoint=powerpoint<br>
     * application/vnd.openxmlformats-officedocument.presentationml.presentation=powerpoint<br>
     * application/vnd.oasis.opendocument.text=odt<br>
     * application/vnd.oasis.opendocument.spreadsheet=ods<br>
     * application/vnd.oasis.opendocument.presentation=odp<br>
     * application/pdf=pdf<br>
     * application/x-fictionbook+xml=fb2<br>
     * application/e-pub+zip=epub<br>
     * application/x-ibooks+zip=ibooks<br>
     * text/plain=txt<br>
     * application/rtf=rtf<br>
     * application/vnd.ms-htmlhelp=chm<br>
     * application/zip=zip<br>
     * application/x-7z-comressed=7z<br>
     * application/x-bzip=bz<br>
     * application/x-bzip2=bz2<br>
     * application/x-tar=tar<br>
     * application/x-rar-compressed=rar<br>
     * video/3gp=3gp<br>
     * video/3g2=3g2<br>
     * video/x-msvideo=avi<br>
     * video/x-flv=flv<br>
     * video/mpeg=mpeg<br>
     * video/mp4=mp4<br>
     * video/ogv=ogv<br>
     * video/quicktime=qt<br>
     * video/x-m4v=m4v<br>
     * audio/x-aif=aif<br>
     * audio/midi=midi<br>
     * audio/mpga=mpga<br>
     * audio/mp4=mp4a<br>
     * audio/ogg=oga<br>
     * audio/x-wav=wav<br>
     * image/webp=webp<br>
     * image/bmp=bmp<br>
     * image/x-icon=ico<br>
     * image/x-icon=ico<br>
     * image/png=png<br>
     * image/svg+xml=svg<br>
     * image/tiff=tiff<br>
     * image/jpeg=jpg<br>
     *  <br>
     * comment: Mapping of MIME types to filetype labels for indexing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexFiletype();

    /**
     * Get the value for the key 'index.reindex.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Number of documents to process per reindex operation.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexReindexSize();

    /**
     * Get the value for the key 'index.reindex.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Number of documents to process per reindex operation.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexReindexSizeAsInteger();

    /**
     * Get the value for the key 'index.reindex.body'. <br>
     * The value is, e.g. {"source":{"index":"__SOURCE_INDEX__","size":__SIZE__},"dest":{"index":"__DEST_INDEX__"},"script":{"source":"__SCRIPT_SOURCE__"}} <br>
     * comment: Request body template for reindex operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexReindexBody();

    /**
     * Get the value for the key 'index.reindex.requests_per_second'. <br>
     * The value is, e.g. adaptive <br>
     * comment: Requests per second for reindex operations ("adaptive" for auto).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexReindexRequestsPerSecond();

    /**
     * Get the value for the key 'index.reindex.refresh'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to refresh the index after reindexing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexReindexRefresh();

    /**
     * Is the property for the key 'index.reindex.refresh' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to refresh the index after reindexing.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isIndexReindexRefresh();

    /**
     * Get the value for the key 'index.reindex.timeout'. <br>
     * The value is, e.g. 1m <br>
     * comment: Timeout for reindex operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexReindexTimeout();

    /**
     * Get the value for the key 'index.reindex.scroll'. <br>
     * The value is, e.g. 5m <br>
     * comment: Scroll timeout for reindex operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexReindexScroll();

    /**
     * Get the value for the key 'index.reindex.max_docs'. <br>
     * The value is, e.g.  <br>
     * comment: Maximum number of documents for reindex operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexReindexMaxDocs();

    /**
     * Get the value for the key 'index.reindex.max_docs' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Maximum number of documents for reindex operations.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexReindexMaxDocsAsInteger();

    /**
     * Get the value for the key 'query.max.length'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum length of search queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryMaxLength();

    /**
     * Get the value for the key 'query.max.length' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum length of search queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryMaxLengthAsInteger();

    /**
     * Get the value for the key 'query.timeout'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Timeout (ms) for search queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryTimeout();

    /**
     * Get the value for the key 'query.timeout' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Timeout (ms) for search queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryTimeoutAsInteger();

    /**
     * Get the value for the key 'query.timeout.logging'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to log searches whose results are incomplete because the query timed out or a shard failed.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryTimeoutLogging();

    /**
     * Is the property for the key 'query.timeout.logging' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to log searches whose results are incomplete because the query timed out or a shard failed.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryTimeoutLogging();

    /**
     * Get the value for the key 'query.track.total.hits'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of total hits to track in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryTrackTotalHits();

    /**
     * Get the value for the key 'query.track.total.hits' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of total hits to track in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryTrackTotalHitsAsInteger();

    /**
     * Get the value for the key 'query.geo.fields'. <br>
     * The value is, e.g. location <br>
     * comment: Fields used for geo search queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGeoFields();

    /**
     * Get the value for the key 'query.browser.lang.parameter.name'. <br>
     * The value is, e.g. browser_lang <br>
     * comment: Parameter name for browser language in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBrowserLangParameterName();

    /**
     * Get the value for the key 'query.replace.term.with.prefix.query'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to replace term with prefix query.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryReplaceTermWithPrefixQuery();

    /**
     * Is the property for the key 'query.replace.term.with.prefix.query' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to replace term with prefix query.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryReplaceTermWithPrefixQuery();

    /**
     * Get the value for the key 'query.orsearch.min.hit.count'. <br>
     * The value is, e.g. -1 <br>
     * comment: Minimum hit count for OR search queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryOrsearchMinHitCount();

    /**
     * Get the value for the key 'query.orsearch.min.hit.count' as {@link Integer}. <br>
     * The value is, e.g. -1 <br>
     * comment: Minimum hit count for OR search queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryOrsearchMinHitCountAsInteger();

    /**
     * Get the value for the key 'query.highlight.terminal.chars'. <br>
     * The value is, e.g. u0021u002Cu002Eu003Fu0589u061Fu06D4u0700u0701u0702u0964u104Au104Bu1362u1367u1368u166Eu1803u1809u203Cu203Du2047u2048u2049u3002uFE52uFE57uFF01uFF0EuFF1FuFF61 <br>
     * comment: Unicode terminal characters for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightTerminalChars();

    /**
     * Get the value for the key 'query.highlight.fragment.size'. <br>
     * The value is, e.g. 60 <br>
     * comment: Fragment size for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightFragmentSize();

    /**
     * Get the value for the key 'query.highlight.fragment.size' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Fragment size for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightFragmentSizeAsInteger();

    /**
     * Get the value for the key 'query.highlight.number.of.fragments'. <br>
     * The value is, e.g. 2 <br>
     * comment: Number of fragments for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightNumberOfFragments();

    /**
     * Get the value for the key 'query.highlight.number.of.fragments' as {@link Integer}. <br>
     * The value is, e.g. 2 <br>
     * comment: Number of fragments for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightNumberOfFragmentsAsInteger();

    /**
     * Get the value for the key 'query.highlight.type'. <br>
     * The value is, e.g. fvh <br>
     * comment: Type of query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightType();

    /**
     * Get the value for the key 'query.highlight.tag.pre'. <br>
     * The value is, e.g. &lt;strong&gt; <br>
     * comment: Tag to use before highlighted text.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightTagPre();

    /**
     * Get the value for the key 'query.highlight.tag.post'. <br>
     * The value is, e.g. &lt;/strong&gt; <br>
     * comment: Tag to use after highlighted text.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightTagPost();

    /**
     * Get the value for the key 'query.highlight.boundary.chars'. <br>
     * The value is, e.g. u0009u000Au0013u0020 <br>
     * comment: Boundary characters for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightBoundaryChars();

    /**
     * Get the value for the key 'query.highlight.boundary.max.scan'. <br>
     * The value is, e.g. 20 <br>
     * comment: Maximum scan for query highlight boundaries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightBoundaryMaxScan();

    /**
     * Get the value for the key 'query.highlight.boundary.max.scan' as {@link Integer}. <br>
     * The value is, e.g. 20 <br>
     * comment: Maximum scan for query highlight boundaries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightBoundaryMaxScanAsInteger();

    /**
     * Get the value for the key 'query.highlight.boundary.scanner'. <br>
     * The value is, e.g. chars <br>
     * comment: Scanner type for query highlight boundaries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightBoundaryScanner();

    /**
     * Get the value for the key 'query.highlight.encoder'. <br>
     * The value is, e.g. default <br>
     * comment: Encoder type for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightEncoder();

    /**
     * Get the value for the key 'query.highlight.force.source'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to force source for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightForceSource();

    /**
     * Is the property for the key 'query.highlight.force.source' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to force source for query highlighting.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryHighlightForceSource();

    /**
     * Get the value for the key 'query.highlight.fragmenter'. <br>
     * The value is, e.g. span <br>
     * comment: Fragmenter type for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightFragmenter();

    /**
     * Get the value for the key 'query.highlight.fragment.offset'. <br>
     * The value is, e.g. -1 <br>
     * comment: Offset for query highlight fragments.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightFragmentOffset();

    /**
     * Get the value for the key 'query.highlight.fragment.offset' as {@link Integer}. <br>
     * The value is, e.g. -1 <br>
     * comment: Offset for query highlight fragments.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightFragmentOffsetAsInteger();

    /**
     * Get the value for the key 'query.highlight.no.match.size'. <br>
     * The value is, e.g. 0 <br>
     * comment: Size for no-match query highlight.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightNoMatchSize();

    /**
     * Get the value for the key 'query.highlight.no.match.size' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Size for no-match query highlight.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightNoMatchSizeAsInteger();

    /**
     * Get the value for the key 'query.highlight.order'. <br>
     * The value is, e.g. score <br>
     * comment: Order for query highlight fragments.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightOrder();

    /**
     * Get the value for the key 'query.highlight.phrase.limit'. <br>
     * The value is, e.g. 256 <br>
     * comment: Phrase limit for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightPhraseLimit();

    /**
     * Get the value for the key 'query.highlight.phrase.limit' as {@link Integer}. <br>
     * The value is, e.g. 256 <br>
     * comment: Phrase limit for query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightPhraseLimitAsInteger();

    /**
     * Get the value for the key 'query.highlight.content.description.fields'. <br>
     * The value is, e.g. hl_content,digest <br>
     * comment: Fields for content description in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightContentDescriptionFields();

    /**
     * Get the value for the key 'query.highlight.boundary.position.detect'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to detect boundary position in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightBoundaryPositionDetect();

    /**
     * Is the property for the key 'query.highlight.boundary.position.detect' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to detect boundary position in query highlighting.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryHighlightBoundaryPositionDetect();

    /**
     * Get the value for the key 'query.highlight.text.fragment.type'. <br>
     * The value is, e.g. query <br>
     * comment: Type for text fragment in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightTextFragmentType();

    /**
     * Get the value for the key 'query.highlight.text.fragment.size'. <br>
     * The value is, e.g. 3 <br>
     * comment: Size for text fragment in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightTextFragmentSize();

    /**
     * Get the value for the key 'query.highlight.text.fragment.size' as {@link Integer}. <br>
     * The value is, e.g. 3 <br>
     * comment: Size for text fragment in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightTextFragmentSizeAsInteger();

    /**
     * Get the value for the key 'query.highlight.text.fragment.prefix.length'. <br>
     * The value is, e.g. 5 <br>
     * comment: Prefix length for text fragment in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightTextFragmentPrefixLength();

    /**
     * Get the value for the key 'query.highlight.text.fragment.prefix.length' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Prefix length for text fragment in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightTextFragmentPrefixLengthAsInteger();

    /**
     * Get the value for the key 'query.highlight.text.fragment.suffix.length'. <br>
     * The value is, e.g. 5 <br>
     * comment: Suffix length for text fragment in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryHighlightTextFragmentSuffixLength();

    /**
     * Get the value for the key 'query.highlight.text.fragment.suffix.length' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Suffix length for text fragment in query highlighting.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryHighlightTextFragmentSuffixLengthAsInteger();

    /**
     * Get the value for the key 'query.max.search.result.offset'. <br>
     * The value is, e.g. 100000 <br>
     * comment: Maximum search result offset for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryMaxSearchResultOffset();

    /**
     * Get the value for the key 'query.max.search.result.offset' as {@link Integer}. <br>
     * The value is, e.g. 100000 <br>
     * comment: Maximum search result offset for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryMaxSearchResultOffsetAsInteger();

    /**
     * Get the value for the key 'query.additional.default.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional default fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalDefaultFields();

    /**
     * Get the value for the key 'query.additional.default.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional default fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalDefaultFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.response.fields'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Additional fields fetched from the index for search results.<br>
     * The search API returns a field added here only if it is also listed in<br>
     * query.additional.api.response.fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalResponseFields();

    /**
     * Get the value for the key 'query.additional.response.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Additional fields fetched from the index for search results.<br>
     * The search API returns a field added here only if it is also listed in<br>
     * query.additional.api.response.fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalResponseFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.api.response.fields'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Additional API response fields for queries.<br>
     * This key only appends fields to the v2 API response allow-list (add-only); it<br>
     * does not fetch them. A field must also be fetched: add it to<br>
     * query.additional.response.fields for the search API, or to<br>
     * query.additional.scroll.response.fields for the scroll API.<br>
     * Do not add ACL or internal fields (for example role, virtual_host); adding<br>
     * them would expose access-control information in the search API response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalApiResponseFields();

    /**
     * Get the value for the key 'query.additional.api.response.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Additional API response fields for queries.<br>
     * This key only appends fields to the v2 API response allow-list (add-only); it<br>
     * does not fetch them. A field must also be fetched: add it to<br>
     * query.additional.response.fields for the search API, or to<br>
     * query.additional.scroll.response.fields for the scroll API.<br>
     * Do not add ACL or internal fields (for example role, virtual_host); adding<br>
     * them would expose access-control information in the search API response.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalApiResponseFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.scroll.response.fields'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Additional fields fetched from the index for scroll search results.<br>
     * The scroll API returns a field added here only if it is also listed in<br>
     * query.additional.api.response.fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalScrollResponseFields();

    /**
     * Get the value for the key 'query.additional.scroll.response.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Additional fields fetched from the index for scroll search results.<br>
     * The scroll API returns a field added here only if it is also listed in<br>
     * query.additional.api.response.fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalScrollResponseFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.cache.response.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional cache response fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalCacheResponseFields();

    /**
     * Get the value for the key 'query.additional.cache.response.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional cache response fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalCacheResponseFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.highlighted.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional highlighted fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalHighlightedFields();

    /**
     * Get the value for the key 'query.additional.highlighted.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional highlighted fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalHighlightedFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.search.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional search fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalSearchFields();

    /**
     * Get the value for the key 'query.additional.search.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional search fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalSearchFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.facet.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional facet fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalFacetFields();

    /**
     * Get the value for the key 'query.additional.facet.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional facet fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalFacetFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.sort.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional sort fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalSortFields();

    /**
     * Get the value for the key 'query.additional.sort.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional sort fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalSortFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.analyzed.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional analyzed fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalAnalyzedFields();

    /**
     * Get the value for the key 'query.additional.analyzed.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional analyzed fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalAnalyzedFieldsAsInteger();

    /**
     * Get the value for the key 'query.additional.not.analyzed.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Additional not-analyzed fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryAdditionalNotAnalyzedFields();

    /**
     * Get the value for the key 'query.additional.not.analyzed.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Additional not-analyzed fields for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryAdditionalNotAnalyzedFieldsAsInteger();

    /**
     * Get the value for the key 'query.gsa.response.fields'. <br>
     * The value is, e.g. UE,U,T,RK,S,LANG <br>
     * comment: Fields for GSA response in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGsaResponseFields();

    /**
     * Get the value for the key 'query.gsa.default.lang'. <br>
     * The value is, e.g. en <br>
     * comment: Default language for GSA queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGsaDefaultLang();

    /**
     * Get the value for the key 'query.gsa.default.sort'. <br>
     * The value is, e.g.  <br>
     * comment: Default sort for GSA queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGsaDefaultSort();

    /**
     * Get the value for the key 'query.gsa.default.sort' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Default sort for GSA queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryGsaDefaultSortAsInteger();

    /**
     * Get the value for the key 'query.gsa.meta.prefix'. <br>
     * The value is, e.g. MT_ <br>
     * comment: Meta prefix for GSA queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGsaMetaPrefix();

    /**
     * Get the value for the key 'query.gsa.index.field.charset'. <br>
     * The value is, e.g. charset <br>
     * comment: Charset field for GSA index queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGsaIndexFieldCharset();

    /**
     * Get the value for the key 'query.gsa.index.field.content_type.'. <br>
     * The value is, e.g. content_type <br>
     * comment: Content type field for GSA index queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGsaIndexFieldContentType();

    /**
     * Get the value for the key 'query.collapse.max.concurrent.group.results'. <br>
     * The value is, e.g. 4 <br>
     * comment: Maximum concurrent group results for collapse queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryCollapseMaxConcurrentGroupResults();

    /**
     * Get the value for the key 'query.collapse.max.concurrent.group.results' as {@link Integer}. <br>
     * The value is, e.g. 4 <br>
     * comment: Maximum concurrent group results for collapse queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryCollapseMaxConcurrentGroupResultsAsInteger();

    /**
     * Get the value for the key 'query.collapse.inner.hits.name'. <br>
     * The value is, e.g. collapsed_docs <br>
     * comment: Inner hits name for collapse queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryCollapseInnerHitsName();

    /**
     * Get the value for the key 'query.collapse.inner.hits.size'. <br>
     * The value is, e.g. 0 <br>
     * comment: Inner hits size for collapse queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryCollapseInnerHitsSize();

    /**
     * Get the value for the key 'query.collapse.inner.hits.size' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Inner hits size for collapse queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryCollapseInnerHitsSizeAsInteger();

    /**
     * Get the value for the key 'query.collapse.inner.hits.sorts'. <br>
     * The value is, e.g.  <br>
     * comment: Sorts for inner hits in collapse queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryCollapseInnerHitsSorts();

    /**
     * Get the value for the key 'query.collapse.inner.hits.sorts' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Sorts for inner hits in collapse queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryCollapseInnerHitsSortsAsInteger();

    /**
     * Get the value for the key 'query.default.languages'. <br>
     * The value is, e.g.  <br>
     * comment: Default languages for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryDefaultLanguages();

    /**
     * Get the value for the key 'query.default.languages' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Default languages for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryDefaultLanguagesAsInteger();

    /**
     * Get the value for the key 'query.json.default.preference'. <br>
     * The value is, e.g. _query <br>
     * comment: Default preference for JSON queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryJsonDefaultPreference();

    /**
     * Get the value for the key 'query.gsa.default.preference'. <br>
     * The value is, e.g. _query <br>
     * comment: Default preference for GSA queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryGsaDefaultPreference();

    /**
     * Get the value for the key 'query.language.mapping'. <br>
     * The value is, e.g. ar=ar<br>
     * bg=bg<br>
     * bn=bn<br>
     * ca=ca<br>
     * ckb-iq=ckb-iq<br>
     * ckb_IQ=ckb-iq<br>
     * cs=cs<br>
     * da=da<br>
     * de=de<br>
     * el=el<br>
     * en=en<br>
     * en-ie=en-ie<br>
     * en_IE=en-ie<br>
     * es=es<br>
     * et=et<br>
     * eu=eu<br>
     * fa=fa<br>
     * fi=fi<br>
     * fr=fr<br>
     * gl=gl<br>
     * gu=gu<br>
     * he=he<br>
     * hi=hi<br>
     * hr=hr<br>
     * hu=hu<br>
     * hy=hy<br>
     * id=id<br>
     * it=it<br>
     * ja=ja<br>
     * ko=ko<br>
     * lt=lt<br>
     * lv=lv<br>
     * mk=mk<br>
     * ml=ml<br>
     * nl=nl<br>
     * no=no<br>
     * pa=pa<br>
     * pl=pl<br>
     * pt=pt<br>
     * pt-br=pt-br<br>
     * pt_BR=pt-br<br>
     * ro=ro<br>
     * ru=ru<br>
     * si=si<br>
     * sq=sq<br>
     * sv=sv<br>
     * ta=ta<br>
     * te=te<br>
     * th=th<br>
     * tl=tl<br>
     * tr=tr<br>
     * uk=uk<br>
     * ur=ur<br>
     * vi=vi<br>
     * zh-cn=zh-cn<br>
     * zh_CN=zh-cn<br>
     * zh-sg=zh-cn<br>
     * zh-tw=zh-tw<br>
     * zh_TW=zh-tw<br>
     * zh-hk=zh-tw<br>
     * zh-mo=zh-tw<br>
     * zh=zh<br>
     *  <br>
     * comment: Language mapping for queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryLanguageMapping();

    /**
     * Get the value for the key 'query.boost.title'. <br>
     * The value is, e.g. 0.5 <br>
     * comment: Boost value for title field in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostTitle();

    /**
     * Get the value for the key 'query.boost.title' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 0.5 <br>
     * comment: Boost value for title field in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostTitleAsDecimal();

    /**
     * Get the value for the key 'query.boost.title.lang'. <br>
     * The value is, e.g. 1.0 <br>
     * comment: Boost value for title field with language in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostTitleLang();

    /**
     * Get the value for the key 'query.boost.title.lang' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 1.0 <br>
     * comment: Boost value for title field with language in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostTitleLangAsDecimal();

    /**
     * Get the value for the key 'query.boost.content'. <br>
     * The value is, e.g. 0.05 <br>
     * comment: Boost value for content field in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostContent();

    /**
     * Get the value for the key 'query.boost.content' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 0.05 <br>
     * comment: Boost value for content field in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostContentAsDecimal();

    /**
     * Get the value for the key 'query.boost.content.lang'. <br>
     * The value is, e.g. 0.1 <br>
     * comment: Boost value for content field with language in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostContentLang();

    /**
     * Get the value for the key 'query.boost.content.lang' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 0.1 <br>
     * comment: Boost value for content field with language in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostContentLangAsDecimal();

    /**
     * Get the value for the key 'query.boost.important_content'. <br>
     * The value is, e.g. -1.0 <br>
     * comment: Boost value for important content field in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostImportantContent();

    /**
     * Get the value for the key 'query.boost.important_content' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. -1.0 <br>
     * comment: Boost value for important content field in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostImportantContentAsDecimal();

    /**
     * Get the value for the key 'query.boost.important_content.lang'. <br>
     * The value is, e.g. -1.0 <br>
     * comment: Boost value for important content field with language in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostImportantContentLang();

    /**
     * Get the value for the key 'query.boost.important_content.lang' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. -1.0 <br>
     * comment: Boost value for important content field with language in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostImportantContentLangAsDecimal();

    /**
     * Get the value for the key 'query.boost.fuzzy.min.length'. <br>
     * The value is, e.g. 4 <br>
     * comment: Minimum length for fuzzy boosting in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyMinLength();

    /**
     * Get the value for the key 'query.boost.fuzzy.min.length' as {@link Integer}. <br>
     * The value is, e.g. 4 <br>
     * comment: Minimum length for fuzzy boosting in queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryBoostFuzzyMinLengthAsInteger();

    /**
     * Get the value for the key 'query.boost.fuzzy.cjk.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to add the fuzzy clause for text containing Han, Hiragana, Katakana or Hangul characters.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyCjkEnabled();

    /**
     * Is the property for the key 'query.boost.fuzzy.cjk.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to add the fuzzy clause for text containing Han, Hiragana, Katakana or Hangul characters.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryBoostFuzzyCjkEnabled();

    /**
     * Get the value for the key 'query.boost.fuzzy.digit.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to add the fuzzy clause for text containing a digit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyDigitEnabled();

    /**
     * Is the property for the key 'query.boost.fuzzy.digit.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to add the fuzzy clause for text containing a digit.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryBoostFuzzyDigitEnabled();

    /**
     * Get the value for the key 'query.boost.fuzzy.title'. <br>
     * The value is, e.g. 0.01 <br>
     * comment: Boost value for fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyTitle();

    /**
     * Get the value for the key 'query.boost.fuzzy.title' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 0.01 <br>
     * comment: Boost value for fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostFuzzyTitleAsDecimal();

    /**
     * Get the value for the key 'query.boost.fuzzy.title.fuzziness'. <br>
     * The value is, e.g. AUTO <br>
     * comment: Fuzziness for fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyTitleFuzziness();

    /**
     * Get the value for the key 'query.boost.fuzzy.title.expansions'. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of expansions for fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyTitleExpansions();

    /**
     * Get the value for the key 'query.boost.fuzzy.title.expansions' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of expansions for fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryBoostFuzzyTitleExpansionsAsInteger();

    /**
     * Get the value for the key 'query.boost.fuzzy.title.prefix_length'. <br>
     * The value is, e.g. 0 <br>
     * comment: Prefix length for fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyTitlePrefixLength();

    /**
     * Get the value for the key 'query.boost.fuzzy.title.prefix_length' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Prefix length for fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryBoostFuzzyTitlePrefixLengthAsInteger();

    /**
     * Get the value for the key 'query.boost.fuzzy.title.transpositions'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow transpositions in fuzzy title queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyTitleTranspositions();

    /**
     * Is the property for the key 'query.boost.fuzzy.title.transpositions' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow transpositions in fuzzy title queries.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryBoostFuzzyTitleTranspositions();

    /**
     * Get the value for the key 'query.boost.fuzzy.content'. <br>
     * The value is, e.g. 0.005 <br>
     * comment: Boost value for fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyContent();

    /**
     * Get the value for the key 'query.boost.fuzzy.content' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 0.005 <br>
     * comment: Boost value for fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryBoostFuzzyContentAsDecimal();

    /**
     * Get the value for the key 'query.boost.fuzzy.content.fuzziness'. <br>
     * The value is, e.g. AUTO <br>
     * comment: Fuzziness for fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyContentFuzziness();

    /**
     * Get the value for the key 'query.boost.fuzzy.content.expansions'. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of expansions for fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyContentExpansions();

    /**
     * Get the value for the key 'query.boost.fuzzy.content.expansions' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of expansions for fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryBoostFuzzyContentExpansionsAsInteger();

    /**
     * Get the value for the key 'query.boost.fuzzy.content.prefix_length'. <br>
     * The value is, e.g. 0 <br>
     * comment: Prefix length for fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyContentPrefixLength();

    /**
     * Get the value for the key 'query.boost.fuzzy.content.prefix_length' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Prefix length for fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryBoostFuzzyContentPrefixLengthAsInteger();

    /**
     * Get the value for the key 'query.boost.fuzzy.content.transpositions'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow transpositions in fuzzy content queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoostFuzzyContentTranspositions();

    /**
     * Is the property for the key 'query.boost.fuzzy.content.transpositions' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow transpositions in fuzzy content queries.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryBoostFuzzyContentTranspositions();

    /**
     * Get the value for the key 'query.default.query_type'. <br>
     * The value is, e.g. bool <br>
     * comment: Default query type.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryDefaultQueryType();

    /**
     * Get the value for the key 'query.dismax.tie_breaker'. <br>
     * The value is, e.g. 0.1 <br>
     * comment: Tie breaker value for dismax queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryDismaxTieBreaker();

    /**
     * Get the value for the key 'query.dismax.tie_breaker' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 0.1 <br>
     * comment: Tie breaker value for dismax queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getQueryDismaxTieBreakerAsDecimal();

    /**
     * Get the value for the key 'query.bool.minimum_should_match'. <br>
     * The value is, e.g.  <br>
     * comment: Minimum should match value for boolean queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryBoolMinimumShouldMatch();

    /**
     * Get the value for the key 'query.bool.minimum_should_match' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Minimum should match value for boolean queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryBoolMinimumShouldMatchAsInteger();

    /**
     * Get the value for the key 'query.prefix.expansions'. <br>
     * The value is, e.g. 50 <br>
     * comment: Number of expansions for prefix queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryPrefixExpansions();

    /**
     * Get the value for the key 'query.prefix.expansions' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * comment: Number of expansions for prefix queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryPrefixExpansionsAsInteger();

    /**
     * Get the value for the key 'query.prefix.slop'. <br>
     * The value is, e.g. 0 <br>
     * comment: Slop value for prefix queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryPrefixSlop();

    /**
     * Get the value for the key 'query.prefix.slop' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Slop value for prefix queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryPrefixSlopAsInteger();

    /**
     * Get the value for the key 'query.fuzzy.prefix_length'. <br>
     * The value is, e.g. 0 <br>
     * comment: Prefix length for fuzzy queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFuzzyPrefixLength();

    /**
     * Get the value for the key 'query.fuzzy.prefix_length' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Prefix length for fuzzy queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryFuzzyPrefixLengthAsInteger();

    /**
     * Get the value for the key 'query.fuzzy.expansions'. <br>
     * The value is, e.g. 50 <br>
     * comment: Number of expansions for fuzzy queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFuzzyExpansions();

    /**
     * Get the value for the key 'query.fuzzy.expansions' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * comment: Number of expansions for fuzzy queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryFuzzyExpansionsAsInteger();

    /**
     * Get the value for the key 'query.fuzzy.transpositions'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow transpositions in fuzzy queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFuzzyTranspositions();

    /**
     * Is the property for the key 'query.fuzzy.transpositions' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow transpositions in fuzzy queries.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isQueryFuzzyTranspositions();

    /**
     * Get the value for the key 'query.facet.fields'. <br>
     * The value is, e.g. label <br>
     * comment: Fields for facet queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetFields();

    /**
     * Get the value for the key 'query.facet.fields.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Size of facet fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetFieldsSize();

    /**
     * Get the value for the key 'query.facet.fields.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Size of facet fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryFacetFieldsSizeAsInteger();

    /**
     * Get the value for the key 'query.facet.fields.size.max'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Upper clamp for facet.size (applied at the search chokepoint).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetFieldsSizeMax();

    /**
     * Get the value for the key 'query.facet.fields.size.max' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Upper clamp for facet.size (applied at the search chokepoint).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryFacetFieldsSizeMaxAsInteger();

    /**
     * Get the value for the key 'query.facet.fields.min_doc_count'. <br>
     * The value is, e.g. 1 <br>
     * comment: Minimum document count for facet fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetFieldsMinDocCount();

    /**
     * Get the value for the key 'query.facet.fields.min_doc_count' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Minimum document count for facet fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryFacetFieldsMinDocCountAsInteger();

    /**
     * Get the value for the key 'query.facet.fields.min_doc_count.max'. <br>
     * The value is, e.g. 2147483647 <br>
     * comment: Upper clamp for facet.minDocCount (applied at the search chokepoint).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetFieldsMinDocCountMax();

    /**
     * Get the value for the key 'query.facet.fields.min_doc_count.max' as {@link Integer}. <br>
     * The value is, e.g. 2147483647 <br>
     * comment: Upper clamp for facet.minDocCount (applied at the search chokepoint).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryFacetFieldsMinDocCountMaxAsInteger();

    /**
     * Get the value for the key 'query.facet.fields.sort'. <br>
     * The value is, e.g. count.desc <br>
     * comment: Sort order for facet fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetFieldsSort();

    /**
     * Get the value for the key 'query.facet.fields.missing'. <br>
     * The value is, e.g.  <br>
     * comment: Value for missing facet fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetFieldsMissing();

    /**
     * Get the value for the key 'query.facet.fields.missing' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Value for missing facet fields.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getQueryFacetFieldsMissingAsInteger();

    /**
     * Get the value for the key 'query.facet.queries'. <br>
     * The value is, e.g. labels.facet_timestamp_title:labels.facet_timestamp_1day=timestamp:[now/d-1d TO *]	labels.facet_timestamp_1week=timestamp:[now/d-7d TO *]	labels.facet_timestamp_1month=timestamp:[now/d-1M TO *]	labels.facet_timestamp_1year=timestamp:[now/d-1y TO *]<br>
     * labels.facet_contentLength_title:labels.facet_contentLength_10k=content_length:[0 TO 9999]	labels.facet_contentLength_10kto100k=content_length:[10000 TO 99999]	labels.facet_contentLength_100kto500k=content_length:[100000 TO 499999]	labels.facet_contentLength_500kto1m=content_length:[500000 TO 999999]	labels.facet_contentLength_1m=content_length:[1000000 TO *]<br>
     * labels.facet_filetype_title:labels.facet_filetype_html=filetype:html	labels.facet_filetype_word=filetype:word	labels.facet_filetype_excel=filetype:excel	labels.facet_filetype_powerpoint=filetype:powerpoint	labels.facet_filetype_odt=filetype:odt	labels.facet_filetype_ods=filetype:ods	labels.facet_filetype_odp=filetype:odp	labels.facet_filetype_pdf=filetype:pdf	labels.facet_filetype_txt=filetype:txt	labels.facet_filetype_others=filetype:others<br>
     *  <br>
     * comment: Facet queries definition.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getQueryFacetQueries();

    /**
     * Get the value for the key 'rank.fusion.mode'. <br>
     * The value is, e.g. keyword <br>
     * comment: How a document search combines the keyword search with vector search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionMode();

    /**
     * Get the value for the key 'rank.fusion.window_size'. <br>
     * The value is, e.g. 200 <br>
     * comment: Window size for rank fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionWindowSize();

    /**
     * Get the value for the key 'rank.fusion.window_size' as {@link Integer}. <br>
     * The value is, e.g. 200 <br>
     * comment: Window size for rank fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRankFusionWindowSizeAsInteger();

    /**
     * Get the value for the key 'rank.fusion.rank_constant'. <br>
     * The value is, e.g. 20 <br>
     * comment: Rank constant for rank fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionRankConstant();

    /**
     * Get the value for the key 'rank.fusion.rank_constant' as {@link Integer}. <br>
     * The value is, e.g. 20 <br>
     * comment: Rank constant for rank fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRankFusionRankConstantAsInteger();

    /**
     * Get the value for the key 'rank.fusion.threads'. <br>
     * The value is, e.g. -1 <br>
     * comment: Number of threads for rank fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionThreads();

    /**
     * Get the value for the key 'rank.fusion.threads' as {@link Integer}. <br>
     * The value is, e.g. -1 <br>
     * comment: Number of threads for rank fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRankFusionThreadsAsInteger();

    /**
     * Get the value for the key 'rank.fusion.timeout'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum time (milliseconds) to wait for the searchers other than the main one when Fess fuses their results itself.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionTimeout();

    /**
     * Get the value for the key 'rank.fusion.timeout' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum time (milliseconds) to wait for the searchers other than the main one when Fess fuses their results itself.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRankFusionTimeoutAsInteger();

    /**
     * Get the value for the key 'rank.fusion.score_field'. <br>
     * The value is, e.g. rf_score <br>
     * comment: Score field for rank fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionScoreField();

    /**
     * Get the value for the key 'rank.fusion.combination.technique'. <br>
     * The value is, e.g. rrf <br>
     * comment: How the search engine combines the fused scores.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionCombinationTechnique();

    /**
     * Get the value for the key 'rank.fusion.normalization.technique'. <br>
     * The value is, e.g. min_max <br>
     * comment: How scores are normalized before they are combined.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionNormalizationTechnique();

    /**
     * Get the value for the key 'rank.fusion.combination.weights'. <br>
     * The value is, e.g.  <br>
     * comment: Weight per searcher for engine-side fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionCombinationWeights();

    /**
     * Get the value for the key 'rank.fusion.pagination_depth'. <br>
     * The value is, e.g. 1000 <br>
     * comment: How many results each searcher contributes per shard to engine-side fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRankFusionPaginationDepth();

    /**
     * Get the value for the key 'rank.fusion.pagination_depth' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: How many results each searcher contributes per shard to engine-side fusion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRankFusionPaginationDepthAsInteger();

    /**
     * Get the value for the key 'smb.role.from.file'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to get SMB roles from a file.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSmbRoleFromFile();

    /**
     * Is the property for the key 'smb.role.from.file' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to get SMB roles from a file.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isSmbRoleFromFile();

    /**
     * Get the value for the key 'smb.available.sid.types'. <br>
     * The value is, e.g. 1,2,4:2,5:1 <br>
     * comment: Available SID types for SMB.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSmbAvailableSidTypes();

    /**
     * Get the value for the key 'file.role.from.file'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to get file roles from a file.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getFileRoleFromFile();

    /**
     * Is the property for the key 'file.role.from.file' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to get file roles from a file.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isFileRoleFromFile();

    /**
     * Get the value for the key 'ftp.role.from.file'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to get FTP roles from a file.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getFtpRoleFromFile();

    /**
     * Is the property for the key 'ftp.role.from.file' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to get FTP roles from a file.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isFtpRoleFromFile();

    /**
     * Get the value for the key 'index.backup.targets'. <br>
     * The value is, e.g. fess_basic_config.bulk,fess_config.bulk,fess_user.bulk,system.properties,fess.json,doc.json <br>
     * comment: Target files for index backup.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexBackupTargets();

    /**
     * Get the value for the key 'index.backup.log.targets'. <br>
     * The value is, e.g. chat_log.ndjson,click_log.ndjson,favorite_log.ndjson,search_log.ndjson,user_info.ndjson <br>
     * comment: Target log files for index backup.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexBackupLogTargets();

    /**
     * Get the value for the key 'index.backup.log.load.timeout'. <br>
     * The value is, e.g. 60000 <br>
     * comment: Timeout for loading index backup logs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexBackupLogLoadTimeout();

    /**
     * Get the value for the key 'index.backup.log.load.timeout' as {@link Integer}. <br>
     * The value is, e.g. 60000 <br>
     * comment: Timeout for loading index backup logs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexBackupLogLoadTimeoutAsInteger();

    /**
     * Get the value for the key 'logging.app.packages'. <br>
     * The value is, e.g. org.codelibs,org.dbflute,org.lastaflute <br>
     * comment: Application packages for logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoggingAppPackages();

    /**
     * Get the value for the key 'logging.search.docs.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable search docs logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoggingSearchDocsEnabled();

    /**
     * Is the property for the key 'logging.search.docs.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable search docs logging.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLoggingSearchDocsEnabled();

    /**
     * Get the value for the key 'logging.search.docs.fields'. <br>
     * The value is, e.g. filetype,created,click_count,title,doc_id,url,score,site,filename,host,digest,boost,mimetype,favorite_count,_id,lang,last_modified,content_length,timestamp <br>
     * comment: Fields to log for search docs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoggingSearchDocsFields();

    /**
     * Get the value for the key 'logging.search.use.logfile'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to use a log file for search logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoggingSearchUseLogfile();

    /**
     * Is the property for the key 'logging.search.use.logfile' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to use a log file for search logging.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLoggingSearchUseLogfile();

    /**
     * Get the value for the key 'logging.search.max.queue.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum queue size for search logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoggingSearchMaxQueueSize();

    /**
     * Get the value for the key 'logging.search.max.queue.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum queue size for search logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLoggingSearchMaxQueueSizeAsInteger();

    /**
     * Get the value for the key 'logging.click.max.queue.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum queue size for click logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoggingClickMaxQueueSize();

    /**
     * Get the value for the key 'logging.click.max.queue.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum queue size for click logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLoggingClickMaxQueueSizeAsInteger();

    /**
     * Get the value for the key 'logging.chat.max.queue.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum queue size for chat usage logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLoggingChatMaxQueueSize();

    /**
     * Get the value for the key 'logging.chat.max.queue.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum queue size for chat usage logging.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLoggingChatMaxQueueSizeAsInteger();

    /**
     * Get the value for the key 'search.history.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to record the search conditions of logged-in users for the search history.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchHistoryEnabled();

    /**
     * Is the property for the key 'search.history.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to record the search conditions of logged-in users for the search history.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isSearchHistoryEnabled();

    /**
     * Get the value for the key 'search.history.size'. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of search history entries returned per user.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchHistorySize();

    /**
     * Get the value for the key 'search.history.size' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of search history entries returned per user.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchHistorySizeAsInteger();

    /**
     * Get the value for the key 'user.tag.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: [Experimental] Whether logged-in users can tag documents. Each tag belongs to the user who created it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserTagEnabled();

    /**
     * Is the property for the key 'user.tag.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: [Experimental] Whether logged-in users can tag documents. Each tag belongs to the user who created it.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isUserTagEnabled();

    /**
     * Get the value for the key 'user.tag.name.max.length'. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum length of a tag name, in code points.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserTagNameMaxLength();

    /**
     * Get the value for the key 'user.tag.name.max.length' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum length of a tag name, in code points.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserTagNameMaxLengthAsInteger();

    /**
     * Get the value for the key 'user.tag.max.tags'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of tags one user can own.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserTagMaxTags();

    /**
     * Get the value for the key 'user.tag.max.tags' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of tags one user can own.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserTagMaxTagsAsInteger();

    /**
     * Get the value for the key 'user.tag.max.paths'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of URLs one tag can be put on.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserTagMaxPaths();

    /**
     * Get the value for the key 'user.tag.max.paths' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of URLs one tag can be put on.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserTagMaxPathsAsInteger();

    /**
     * Get the value for the key 'user.tag.queue.max.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of pending tag changes held in memory until they are applied to the documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserTagQueueMaxSize();

    /**
     * Get the value for the key 'user.tag.queue.max.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of pending tag changes held in memory until they are applied to the documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserTagQueueMaxSizeAsInteger();

    /**
     * Get the value for the key 'user.tag.process.batch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Number of URLs updated per bulk request when tag changes are applied to the documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserTagProcessBatchSize();

    /**
     * Get the value for the key 'user.tag.process.batch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Number of URLs updated per bulk request when tag changes are applied to the documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserTagProcessBatchSizeAsInteger();

    /**
     * Get the value for the key 'user.tag.visible.max.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of tags visible to one user in a search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserTagVisibleMaxSize();

    /**
     * Get the value for the key 'user.tag.visible.max.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of tags visible to one user in a search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserTagVisibleMaxSizeAsInteger();

    /**
     * Get the value for the key 'form.admin.max.input.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum input size for admin forms.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getFormAdminMaxInputSize();

    /**
     * Get the value for the key 'form.admin.max.input.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum input size for admin forms.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getFormAdminMaxInputSizeAsInteger();

    /**
     * Get the value for the key 'form.admin.label.in.config.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable label in admin config forms.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getFormAdminLabelInConfigEnabled();

    /**
     * Is the property for the key 'form.admin.label.in.config.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to enable label in admin config forms.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isFormAdminLabelInConfigEnabled();

    /**
     * Get the value for the key 'form.admin.default.template.name'. <br>
     * The value is, e.g. __TEMPLATE__ <br>
     * comment: Default template name for admin forms.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getFormAdminDefaultTemplateName();

    /**
     * Get the value for the key 'osdd.link.enabled'. <br>
     * The value is, e.g. auto <br>
     * comment: Whether to enable OSDD link (OpenSearch Description Document).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOsddLinkEnabled();

    /**
     * Get the value for the key 'clipboard.copy.icon.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable the clipboard copy icon.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getClipboardCopyIconEnabled();

    /**
     * Is the property for the key 'clipboard.copy.icon.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to enable the clipboard copy icon.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isClipboardCopyIconEnabled();

    /**
     * Get the value for the key 'search.result.link.schemes'. <br>
     * The value is, e.g. http,https,ftp,ftps,file,smb,smb1,storage,s3,gcs <br>
     * comment: URL schemes a search result may link to and /go/ may redirect to (comma-separated, no ":"). Do not list javascript, data or vbscript. A blank value allows none.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchResultLinkSchemes();

    /**
     * Get the value for the key 'authentication.admin.users'. <br>
     * The value is, e.g. admin <br>
     * comment: Admin user names for authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAuthenticationAdminUsers();

    /**
     * Get the value for the key 'authentication.admin.users.ignore.case'. <br>
     * The value is, e.g. auto <br>
     * comment: Whether to match authentication.admin.users without regard to case: auto, true or false. auto ignores case when ldap.provider.url is set.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAuthenticationAdminUsersIgnoreCase();

    /**
     * Get the value for the key 'authentication.local.username.policy'. <br>
     * The value is, e.g. preserved <br>
     * comment: Whether creating or renaming a local user also refuses a name that differs from another name only in case, width or Unicode composition: preserved or mapped. preserved compares names exactly as typed. mapped refuses a name that equals the name of another user or of an authentication.admin.users entry (other than the entry as written) once folded (Alice and alice, fullwidth and ASCII letters). Login, user IDs, stored names and permissions are not changed. An unknown value is treated as preserved.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAuthenticationLocalUsernamePolicy();

    /**
     * Get the value for the key 'authentication.admin.roles'. <br>
     * The value is, e.g. admin <br>
     * comment: Admin role names for authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getAuthenticationAdminRoles();

    /**
     * Get the value for the key 'role.search.default.permissions'. <br>
     * The value is, e.g.  <br>
     * comment: Default permissions for search roles.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRoleSearchDefaultPermissions();

    /**
     * Get the value for the key 'role.search.default.permissions' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Default permissions for search roles.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRoleSearchDefaultPermissionsAsInteger();

    /**
     * Get the value for the key 'role.search.default.display.permissions'. <br>
     * The value is, e.g. {role}guest <br>
     * comment: Default display permissions for search roles.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRoleSearchDefaultDisplayPermissions();

    /**
     * Get the value for the key 'role.search.guest.permissions'. <br>
     * The value is, e.g. {role}guest <br>
     * comment: <br>
     * Roles given to an anonymous search, comma-separated. The user-prefix guest<br>
     * role (role.search.user.prefix + guest) is always added to them, so an empty<br>
     * value does not leave the anonymous role set empty and the role filter is<br>
     * still applied; it only drops the permissions configured here.<br>
     * Guest permissions for search roles.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRoleSearchGuestPermissions();

    /**
     * Get the value for the key 'role.search.user.prefix'. <br>
     * The value is, e.g. 1 <br>
     * comment: Prefix for user roles in search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRoleSearchUserPrefix();

    /**
     * Get the value for the key 'role.search.user.prefix' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Prefix for user roles in search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRoleSearchUserPrefixAsInteger();

    /**
     * Get the value for the key 'role.search.group.prefix'. <br>
     * The value is, e.g. 2 <br>
     * comment: Prefix for group roles in search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRoleSearchGroupPrefix();

    /**
     * Get the value for the key 'role.search.group.prefix' as {@link Integer}. <br>
     * The value is, e.g. 2 <br>
     * comment: Prefix for group roles in search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRoleSearchGroupPrefixAsInteger();

    /**
     * Get the value for the key 'role.search.role.prefix'. <br>
     * The value is, e.g. R <br>
     * comment: Prefix for role roles in search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRoleSearchRolePrefix();

    /**
     * Get the value for the key 'role.search.denied.prefix'. <br>
     * The value is, e.g. D <br>
     * comment: Prefix for denied roles in search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRoleSearchDeniedPrefix();

    /**
     * Get the value for the key 'cookie.default.path'. <br>
     * The value is, e.g. / <br>
     * comment: The default path of cookie (basically '/' if no context path)
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieDefaultPath();

    /**
     * Get the value for the key 'cookie.default.expire'. <br>
     * The value is, e.g. 3600 <br>
     * comment: The default expire of cookie in seconds e.g. 31556926: one year, 86400: one day
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieDefaultExpire();

    /**
     * Get the value for the key 'cookie.default.expire' as {@link Integer}. <br>
     * The value is, e.g. 3600 <br>
     * comment: The default expire of cookie in seconds e.g. 31556926: one year, 86400: one day
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCookieDefaultExpireAsInteger();

    /**
     * Get the value for the key 'session.tracking.modes'. <br>
     * The value is, e.g. cookie <br>
     * comment: Session tracking modes of the servlet container, comma-separated (cookie, url, ssl).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSessionTrackingModes();

    /**
     * Get the value for the key 'session.cookie.secure'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Whether to add the Secure attribute to the session cookie (JSESSIONID) at startup.<br>
     * When blank (default), Tomcat's automatic behavior is used (Secure is added only for HTTPS requests).<br>
     * Set to true for production HTTPS deployments, especially when TLS is terminated at a reverse proxy.<br>
     * When true, the cookie is not sent over HTTP, so sessions will not be established for plain HTTP;<br>
     * keep it blank for localhost development. The Secure attribute is also required when SameSite=none is used.<br>
     * Changing this value requires a restart.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSessionCookieSecure();

    /**
     * Get the value for the key 'session.cookie.secure' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Whether to add the Secure attribute to the session cookie (JSESSIONID) at startup.<br>
     * When blank (default), Tomcat's automatic behavior is used (Secure is added only for HTTPS requests).<br>
     * Set to true for production HTTPS deployments, especially when TLS is terminated at a reverse proxy.<br>
     * When true, the cookie is not sent over HTTP, so sessions will not be established for plain HTTP;<br>
     * keep it blank for localhost development. The Secure attribute is also required when SameSite=none is used.<br>
     * Changing this value requires a restart.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSessionCookieSecureAsInteger();

    /**
     * Get the value for the key 'session.cookie.name'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Name of the session cookie. When blank (default), it is JSESSIONID. A browser shares cookies between<br>
     * the ports of a host, so give each one its own name when several Fess run on one host name.<br>
     * Changing this value requires a restart.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSessionCookieName();

    /**
     * Get the value for the key 'session.cookie.name' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Name of the session cookie. When blank (default), it is JSESSIONID. A browser shares cookies between<br>
     * the ports of a host, so give each one its own name when several Fess run on one host name.<br>
     * Changing this value requires a restart.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSessionCookieNameAsInteger();

    /**
     * Get the value for the key 'session.timeout'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Minutes without a request after which an HTTP session, including the login, expires.<br>
     * When blank (default), it is 30 minutes.<br>
     * Changing this value requires a restart.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSessionTimeout();

    /**
     * Get the value for the key 'session.timeout' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Minutes without a request after which an HTTP session, including the login, expires.<br>
     * When blank (default), it is 30 minutes.<br>
     * Changing this value requires a restart.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSessionTimeoutAsInteger();

    /**
     * Get the value for the key 'cookie.search.parameter.keys'. <br>
     * The value is, e.g. q,num,sort <br>
     * comment: Comma-separated list of request parameter keys to store in cookies before SSO login.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterKeys();

    /**
     * Get the value for the key 'cookie.search.parameter.required_keys'. <br>
     * The value is, e.g. q <br>
     * comment: Comma-separated list of required parameter keys that must be present to store in cookies.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterRequiredKeys();

    /**
     * Get the value for the key 'cookie.search.parameter.max.length'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum length of the encoded search parameters stored in cookies.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterMaxLength();

    /**
     * Get the value for the key 'cookie.search.parameter.max.length' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum length of the encoded search parameters stored in cookies.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCookieSearchParameterMaxLengthAsInteger();

    /**
     * Get the value for the key 'cookie.search.parameter.max.decompressed.length'. <br>
     * The value is, e.g. 65536 <br>
     * comment: Maximum size in bytes the stored search parameters may decompress to.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterMaxDecompressedLength();

    /**
     * Get the value for the key 'cookie.search.parameter.max.decompressed.length' as {@link Integer}. <br>
     * The value is, e.g. 65536 <br>
     * comment: Maximum size in bytes the stored search parameters may decompress to.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCookieSearchParameterMaxDecompressedLengthAsInteger();

    /**
     * Get the value for the key 'cookie.search.parameter.max.restored.length'. <br>
     * The value is, e.g. 4096 <br>
     * comment: Maximum length of the query string built when restoring the stored search parameters after login.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterMaxRestoredLength();

    /**
     * Get the value for the key 'cookie.search.parameter.max.restored.length' as {@link Integer}. <br>
     * The value is, e.g. 4096 <br>
     * comment: Maximum length of the query string built when restoring the stored search parameters after login.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCookieSearchParameterMaxRestoredLengthAsInteger();

    /**
     * Get the value for the key 'cookie.search.parameter.name'. <br>
     * The value is, e.g. fsrp <br>
     * comment: Cookie name used to store encoded search parameters before SSO login.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterName();

    /**
     * Get the value for the key 'cookie.search.parameter.http_only'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to set HttpOnly attribute to the search parameter cookie.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterHttpOnly();

    /**
     * Is the property for the key 'cookie.search.parameter.http_only' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to set HttpOnly attribute to the search parameter cookie.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isCookieSearchParameterHttpOnly();

    /**
     * Get the value for the key 'cookie.search.parameter.secure'. <br>
     * The value is, e.g.  <br>
     * comment: Whether to set Secure attribute to the search parameter cookie. Should be true in production environments using HTTPS.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterSecure();

    /**
     * Get the value for the key 'cookie.search.parameter.secure' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Whether to set Secure attribute to the search parameter cookie. Should be true in production environments using HTTPS.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCookieSearchParameterSecureAsInteger();

    /**
     * Get the value for the key 'cookie.search.parameter.max_age'. <br>
     * The value is, e.g. 60 <br>
     * comment: Max-Age (in seconds) for the search parameter cookie. Use -1 for session-only cookies.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterMaxAge();

    /**
     * Get the value for the key 'cookie.search.parameter.max_age' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Max-Age (in seconds) for the search parameter cookie. Use -1 for session-only cookies.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCookieSearchParameterMaxAgeAsInteger();

    /**
     * Get the value for the key 'cookie.search.parameter.domain'. <br>
     * The value is, e.g.  <br>
     * comment: Domain attribute for the search parameter cookie. Set to the domain scope you want the cookie to be available on (e.g., example.com).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterDomain();

    /**
     * Get the value for the key 'cookie.search.parameter.domain' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Domain attribute for the search parameter cookie. Set to the domain scope you want the cookie to be available on (e.g., example.com).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCookieSearchParameterDomainAsInteger();

    /**
     * Get the value for the key 'cookie.search.parameter.path'. <br>
     * The value is, e.g. / <br>
     * comment: Path attribute for the search parameter cookie. Typically set to "/" or the context path of the app.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterPath();

    /**
     * Get the value for the key 'cookie.search.parameter.same_site'. <br>
     * The value is, e.g. Lax <br>
     * comment: SameSite attribute for the search parameter cookie. Valid values: Lax, Strict, None
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCookieSearchParameterSameSite();

    /**
     * Get the value for the key 'paging.page.size'. <br>
     * The value is, e.g. 25 <br>
     * comment: The size of one page for paging
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPagingPageSize();

    /**
     * Get the value for the key 'paging.page.size' as {@link Integer}. <br>
     * The value is, e.g. 25 <br>
     * comment: The size of one page for paging
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPagingPageSizeAsInteger();

    /**
     * Get the value for the key 'paging.page.range.size'. <br>
     * The value is, e.g. 5 <br>
     * comment: The size of page range for paging
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPagingPageRangeSize();

    /**
     * Get the value for the key 'paging.page.range.size' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: The size of page range for paging
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPagingPageRangeSizeAsInteger();

    /**
     * Get the value for the key 'paging.page.range.fill.limit'. <br>
     * The value is, e.g. true <br>
     * comment: The option 'fillLimit' of page range for paging
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPagingPageRangeFillLimit();

    /**
     * Is the property for the key 'paging.page.range.fill.limit' true? <br>
     * The value is, e.g. true <br>
     * comment: The option 'fillLimit' of page range for paging
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isPagingPageRangeFillLimit();

    /**
     * Get the value for the key 'page.docboost.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of docboost records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageDocboostMaxFetchSize();

    /**
     * Get the value for the key 'page.docboost.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of docboost records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageDocboostMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.keymatch.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of keymatch records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageKeymatchMaxFetchSize();

    /**
     * Get the value for the key 'page.keymatch.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of keymatch records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageKeymatchMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.labeltype.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of labeltype records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageLabeltypeMaxFetchSize();

    /**
     * Get the value for the key 'page.labeltype.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of labeltype records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageLabeltypeMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.tagtype.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of tagtype records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageTagtypeMaxFetchSize();

    /**
     * Get the value for the key 'page.tagtype.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of tagtype records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageTagtypeMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.roletype.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of roletype records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageRoletypeMaxFetchSize();

    /**
     * Get the value for the key 'page.roletype.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of roletype records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageRoletypeMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.user.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of user records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageUserMaxFetchSize();

    /**
     * Get the value for the key 'page.user.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of user records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageUserMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.role.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of role records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageRoleMaxFetchSize();

    /**
     * Get the value for the key 'page.role.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of role records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageRoleMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.group.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of group records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageGroupMaxFetchSize();

    /**
     * Get the value for the key 'page.group.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of group records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageGroupMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.crawling.info.param.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of crawling info parameters to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageCrawlingInfoParamMaxFetchSize();

    /**
     * Get the value for the key 'page.crawling.info.param.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of crawling info parameters to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageCrawlingInfoParamMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.crawling.info.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of crawling info records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageCrawlingInfoMaxFetchSize();

    /**
     * Get the value for the key 'page.crawling.info.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of crawling info records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageCrawlingInfoMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.data.config.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of data configs loaded in total for crawling (not per page). Configs beyond this number are ignored and not crawled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageDataConfigMaxFetchSize();

    /**
     * Get the value for the key 'page.data.config.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of data configs loaded in total for crawling (not per page). Configs beyond this number are ignored and not crawled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageDataConfigMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.web.config.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of web configs loaded in total for crawling (not per page). Configs beyond this number are ignored and not crawled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageWebConfigMaxFetchSize();

    /**
     * Get the value for the key 'page.web.config.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of web configs loaded in total for crawling (not per page). Configs beyond this number are ignored and not crawled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageWebConfigMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.file.config.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of file configs loaded in total for crawling (not per page). Configs beyond this number are ignored and not crawled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageFileConfigMaxFetchSize();

    /**
     * Get the value for the key 'page.file.config.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of file configs loaded in total for crawling (not per page). Configs beyond this number are ignored and not crawled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageFileConfigMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.duplicate.host.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of duplicate host records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageDuplicateHostMaxFetchSize();

    /**
     * Get the value for the key 'page.duplicate.host.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of duplicate host records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageDuplicateHostMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.failure.url.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of failure URL records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageFailureUrlMaxFetchSize();

    /**
     * Get the value for the key 'page.failure.url.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of failure URL records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageFailureUrlMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.favorite.log.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of favorite log records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageFavoriteLogMaxFetchSize();

    /**
     * Get the value for the key 'page.favorite.log.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of favorite log records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageFavoriteLogMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.file.auth.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of file auth records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageFileAuthMaxFetchSize();

    /**
     * Get the value for the key 'page.file.auth.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of file auth records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageFileAuthMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.web.auth.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of web auth records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageWebAuthMaxFetchSize();

    /**
     * Get the value for the key 'page.web.auth.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of web auth records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageWebAuthMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.path.mapping.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of path mapping records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPagePathMappingMaxFetchSize();

    /**
     * Get the value for the key 'page.path.mapping.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of path mapping records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPagePathMappingMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.request.header.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of request header records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageRequestHeaderMaxFetchSize();

    /**
     * Get the value for the key 'page.request.header.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of request header records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageRequestHeaderMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.scheduled.job.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of scheduled job records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageScheduledJobMaxFetchSize();

    /**
     * Get the value for the key 'page.scheduled.job.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of scheduled job records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageScheduledJobMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.dictionary.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of dictionary records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageDictionaryMaxFetchSize();

    /**
     * Get the value for the key 'page.dictionary.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of dictionary records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageDictionaryMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.relatedcontent.max.fetch.size'. <br>
     * The value is, e.g. 5000 <br>
     * comment: Maximum number of related content records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageRelatedcontentMaxFetchSize();

    /**
     * Get the value for the key 'page.relatedcontent.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 5000 <br>
     * comment: Maximum number of related content records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageRelatedcontentMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.relatedquery.max.fetch.size'. <br>
     * The value is, e.g. 5000 <br>
     * comment: Maximum number of related query records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageRelatedqueryMaxFetchSize();

    /**
     * Get the value for the key 'page.relatedquery.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 5000 <br>
     * comment: Maximum number of related query records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageRelatedqueryMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.thumbnail.queue.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of thumbnail queue records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageThumbnailQueueMaxFetchSize();

    /**
     * Get the value for the key 'page.thumbnail.queue.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of thumbnail queue records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageThumbnailQueueMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.thumbnail.purge.max.fetch.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of thumbnail purge records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageThumbnailPurgeMaxFetchSize();

    /**
     * Get the value for the key 'page.thumbnail.purge.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of thumbnail purge records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageThumbnailPurgeMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.score.booster.max.fetch.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of score booster records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageScoreBoosterMaxFetchSize();

    /**
     * Get the value for the key 'page.score.booster.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of score booster records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageScoreBoosterMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.searchlog.max.fetch.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of search log records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageSearchlogMaxFetchSize();

    /**
     * Get the value for the key 'page.searchlog.max.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of search log records to fetch per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageSearchlogMaxFetchSizeAsInteger();

    /**
     * Get the value for the key 'page.searchlist.track.total.hits'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to track total hits in search list page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageSearchlistTrackTotalHits();

    /**
     * Is the property for the key 'page.searchlist.track.total.hits' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to track total hits in search list page.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isPageSearchlistTrackTotalHits();

    /**
     * Get the value for the key 'page.searchlist.content.max.length'. <br>
     * The value is, e.g. 100000 <br>
     * comment: Maximum content length (in characters) rendered on the search list edit page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPageSearchlistContentMaxLength();

    /**
     * Get the value for the key 'page.searchlist.content.max.length' as {@link Integer}. <br>
     * The value is, e.g. 100000 <br>
     * comment: Maximum content length (in characters) rendered on the search list edit page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPageSearchlistContentMaxLengthAsInteger();

    /**
     * Get the value for the key 'paging.search.page.start'. <br>
     * The value is, e.g. 0 <br>
     * comment: Default start page for search results.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPagingSearchPageStart();

    /**
     * Get the value for the key 'paging.search.page.start' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Default start page for search results.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPagingSearchPageStartAsInteger();

    /**
     * Get the value for the key 'paging.search.page.size'. <br>
     * The value is, e.g. 10 <br>
     * comment: Default size of search results per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPagingSearchPageSize();

    /**
     * Get the value for the key 'paging.search.page.size' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Default size of search results per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPagingSearchPageSizeAsInteger();

    /**
     * Get the value for the key 'paging.search.page.max.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum size of search results per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPagingSearchPageMaxSize();

    /**
     * Get the value for the key 'paging.search.page.max.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum size of search results per page.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPagingSearchPageMaxSizeAsInteger();

    /**
     * Get the value for the key 'api.param.max.length'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum length of a v2 API string query parameter (q, sort, collapse_group) and of q of /api/v1 and the classic API. OWASP API4:2023.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiParamMaxLength();

    /**
     * Get the value for the key 'api.param.max.length' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum length of a v2 API string query parameter (q, sort, collapse_group) and of q of /api/v1 and the classic API. OWASP API4:2023.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiParamMaxLengthAsInteger();

    /**
     * Get the value for the key 'api.param.max.array.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of values for a v2 API repeatable query parameter.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiParamMaxArraySize();

    /**
     * Get the value for the key 'api.param.max.array.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of values for a v2 API repeatable query parameter.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiParamMaxArraySizeAsInteger();

    /**
     * Get the value for the key 'api.click.max.timestamp'. <br>
     * The value is, e.g. 9999999999999 <br>
     * comment: Maximum click-log timestamp (rt, epoch ms) accepted by the v2 click API. OWASP API4:2023.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiClickMaxTimestamp();

    /**
     * Get the value for the key 'api.click.max.timestamp' as {@link Long}. <br>
     * The value is, e.g. 9999999999999 <br>
     * comment: Maximum click-log timestamp (rt, epoch ms) accepted by the v2 click API. OWASP API4:2023.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not long.
     */
    Long getApiClickMaxTimestampAsLong();

    /**
     * Get the value for the key 'api.suggest.max.terms'. <br>
     * The value is, e.g. 20 <br>
     * comment: Maximum number of space-separated terms in the q parameter of the v2 suggest-words API.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSuggestMaxTerms();

    /**
     * Get the value for the key 'api.suggest.max.terms' as {@link Integer}. <br>
     * The value is, e.g. 20 <br>
     * comment: Maximum number of space-separated terms in the q parameter of the v2 suggest-words API.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSuggestMaxTermsAsInteger();

    /**
     * Get the value for the key 'api.suggest.max.languages'. <br>
     * The value is, e.g. 5 <br>
     * comment: Maximum number of distinct lang values accepted by the v2 suggest-words API.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSuggestMaxLanguages();

    /**
     * Get the value for the key 'api.suggest.max.languages' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Maximum number of distinct lang values accepted by the v2 suggest-words API.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSuggestMaxLanguagesAsInteger();

    /**
     * Get the value for the key 'searchlog.agg.shard.size'. <br>
     * The value is, e.g. -1 <br>
     * comment: Shard size of the terms aggregations of the search log, chat log and related query analytics. -1 leaves the size to OpenSearch.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchlogAggShardSize();

    /**
     * Get the value for the key 'searchlog.agg.shard.size' as {@link Integer}. <br>
     * The value is, e.g. -1 <br>
     * comment: Shard size of the terms aggregations of the search log, chat log and related query analytics. -1 leaves the size to OpenSearch.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchlogAggShardSizeAsInteger();

    /**
     * Get the value for the key 'searchlog.request.headers'. <br>
     * The value is, e.g.  <br>
     * comment: Request headers to include in search log.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchlogRequestHeaders();

    /**
     * Get the value for the key 'searchlog.request.headers' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Request headers to include in search log.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchlogRequestHeadersAsInteger();

    /**
     * Get the value for the key 'searchlog.process.batch_size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Batch size for search log processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSearchlogProcessBatchSize();

    /**
     * Get the value for the key 'searchlog.process.batch_size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Batch size for search log processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSearchlogProcessBatchSizeAsInteger();

    /**
     * Get the value for the key 'related_query.generate.days'. <br>
     * The value is, e.g. 30 <br>
     * comment: Number of days of search logs read when generating related queries from search logs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateDays();

    /**
     * Get the value for the key 'related_query.generate.days' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * comment: Number of days of search logs read when generating related queries from search logs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateDaysAsInteger();

    /**
     * Get the value for the key 'related_query.generate.term.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of terms generated per virtual host.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateTermSize();

    /**
     * Get the value for the key 'related_query.generate.term.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of terms generated per virtual host.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateTermSizeAsInteger();

    /**
     * Get the value for the key 'related_query.generate.query.size'. <br>
     * The value is, e.g. 5 <br>
     * comment: Maximum number of related queries generated per term.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateQuerySize();

    /**
     * Get the value for the key 'related_query.generate.query.size' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Maximum number of related queries generated per term.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateQuerySizeAsInteger();

    /**
     * Get the value for the key 'related_query.generate.min.sessions'. <br>
     * The value is, e.g. 3 <br>
     * comment: Minimum number of distinct user sessions required for a term and for each of its related queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateMinSessions();

    /**
     * Get the value for the key 'related_query.generate.min.sessions' as {@link Integer}. <br>
     * The value is, e.g. 3 <br>
     * comment: Minimum number of distinct user sessions required for a term and for each of its related queries.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateMinSessionsAsInteger();

    /**
     * Get the value for the key 'related_query.generate.session.interval'. <br>
     * The value is, e.g. 10 <br>
     * comment: Interval (minutes) after a search within which a follow-up search of the same session counts as a refinement.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateSessionInterval();

    /**
     * Get the value for the key 'related_query.generate.session.interval' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Interval (minutes) after a search within which a follow-up search of the same session counts as a refinement.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateSessionIntervalAsInteger();

    /**
     * Get the value for the key 'related_query.generate.seed.log.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of search logs of a term read to find the sessions that searched it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateSeedLogSize();

    /**
     * Get the value for the key 'related_query.generate.seed.log.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of search logs of a term read to find the sessions that searched it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateSeedLogSizeAsInteger();

    /**
     * Get the value for the key 'related_query.generate.seed.session.size'. <br>
     * The value is, e.g. 200 <br>
     * comment: Maximum number of sessions per term whose follow-up searches are read.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateSeedSessionSize();

    /**
     * Get the value for the key 'related_query.generate.seed.session.size' as {@link Integer}. <br>
     * The value is, e.g. 200 <br>
     * comment: Maximum number of sessions per term whose follow-up searches are read.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateSeedSessionSizeAsInteger();

    /**
     * Get the value for the key 'related_query.generate.log.fetch.size'. <br>
     * The value is, e.g. 2000 <br>
     * comment: Maximum number of follow-up search logs read per term.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateLogFetchSize();

    /**
     * Get the value for the key 'related_query.generate.log.fetch.size' as {@link Integer}. <br>
     * The value is, e.g. 2000 <br>
     * comment: Maximum number of follow-up search logs read per term.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateLogFetchSizeAsInteger();

    /**
     * Get the value for the key 'related_query.generate.query.min.length'. <br>
     * The value is, e.g. 2 <br>
     * comment: Minimum length (in characters) of a generated term or related query.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateQueryMinLength();

    /**
     * Get the value for the key 'related_query.generate.query.min.length' as {@link Integer}. <br>
     * The value is, e.g. 2 <br>
     * comment: Minimum length (in characters) of a generated term or related query.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateQueryMinLengthAsInteger();

    /**
     * Get the value for the key 'related_query.generate.query.max.length'. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum length (in characters) of a generated term or related query.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRelatedQueryGenerateQueryMaxLength();

    /**
     * Get the value for the key 'related_query.generate.query.max.length' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum length (in characters) of a generated term or related query.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRelatedQueryGenerateQueryMaxLengthAsInteger();

    /**
     * Get the value for the key 'docreport.duplicate.group.size'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of duplicate groups the document report screen shows, largest first.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getDocreportDuplicateGroupSize();

    /**
     * Get the value for the key 'docreport.duplicate.group.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum number of duplicate groups the document report screen shows, largest first.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getDocreportDuplicateGroupSizeAsInteger();

    /**
     * Get the value for the key 'docreport.duplicate.docs.size'. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of documents the document report screen lists for each duplicate group.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getDocreportDuplicateDocsSize();

    /**
     * Get the value for the key 'docreport.duplicate.docs.size' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Maximum number of documents the document report screen lists for each duplicate group.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getDocreportDuplicateDocsSizeAsInteger();

    /**
     * Get the value for the key 'docreport.duplicate.export.page.size'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Number of content signatures read per request when the duplicate report is downloaded as CSV.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getDocreportDuplicateExportPageSize();

    /**
     * Get the value for the key 'docreport.duplicate.export.page.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Number of content signatures read per request when the duplicate report is downloaded as CSV.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getDocreportDuplicateExportPageSizeAsInteger();

    /**
     * Get the value for the key 'docreport.dormant.days'. <br>
     * The value is, e.g. 365 <br>
     * comment: Default number of days since the last modification after which a document counts as dormant.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getDocreportDormantDays();

    /**
     * Get the value for the key 'docreport.dormant.days' as {@link Integer}. <br>
     * The value is, e.g. 365 <br>
     * comment: Default number of days since the last modification after which a document counts as dormant.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getDocreportDormantDaysAsInteger();

    /**
     * Get the value for the key 'thumbnail.html.image.min.width'. <br>
     * The value is, e.g. 100 <br>
     * comment: Minimum width for HTML images in thumbnails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageMinWidth();

    /**
     * Get the value for the key 'thumbnail.html.image.min.width' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Minimum width for HTML images in thumbnails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThumbnailHtmlImageMinWidthAsInteger();

    /**
     * Get the value for the key 'thumbnail.html.image.min.height'. <br>
     * The value is, e.g. 100 <br>
     * comment: Minimum height for HTML images in thumbnails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageMinHeight();

    /**
     * Get the value for the key 'thumbnail.html.image.min.height' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Minimum height for HTML images in thumbnails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThumbnailHtmlImageMinHeightAsInteger();

    /**
     * Get the value for the key 'thumbnail.html.image.max.aspect.ratio'. <br>
     * The value is, e.g. 3.0 <br>
     * comment: Maximum aspect ratio for HTML images in thumbnails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageMaxAspectRatio();

    /**
     * Get the value for the key 'thumbnail.html.image.max.aspect.ratio' as {@link java.math.BigDecimal}. <br>
     * The value is, e.g. 3.0 <br>
     * comment: Maximum aspect ratio for HTML images in thumbnails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not decimal.
     */
    java.math.BigDecimal getThumbnailHtmlImageMaxAspectRatioAsDecimal();

    /**
     * Get the value for the key 'thumbnail.html.image.max.pixels'. <br>
     * The value is, e.g. 100000000 <br>
     * comment: Maximum number of pixels of an HTML image to make a thumbnail from.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageMaxPixels();

    /**
     * Get the value for the key 'thumbnail.html.image.max.pixels' as {@link Integer}. <br>
     * The value is, e.g. 100000000 <br>
     * comment: Maximum number of pixels of an HTML image to make a thumbnail from.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThumbnailHtmlImageMaxPixelsAsInteger();

    /**
     * Get the value for the key 'thumbnail.html.image.thumbnail.width'. <br>
     * The value is, e.g. 100 <br>
     * comment: Width of generated thumbnail images.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageThumbnailWidth();

    /**
     * Get the value for the key 'thumbnail.html.image.thumbnail.width' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Width of generated thumbnail images.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThumbnailHtmlImageThumbnailWidthAsInteger();

    /**
     * Get the value for the key 'thumbnail.html.image.thumbnail.height'. <br>
     * The value is, e.g. 100 <br>
     * comment: Height of generated thumbnail images.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageThumbnailHeight();

    /**
     * Get the value for the key 'thumbnail.html.image.thumbnail.height' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Height of generated thumbnail images.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThumbnailHtmlImageThumbnailHeightAsInteger();

    /**
     * Get the value for the key 'thumbnail.html.image.format'. <br>
     * The value is, e.g. png <br>
     * comment: Format of generated thumbnail images.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageFormat();

    /**
     * Get the value for the key 'thumbnail.html.image.xpath'. <br>
     * The value is, e.g. //IMG <br>
     * comment: XPath to select images for thumbnails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageXpath();

    /**
     * Get the value for the key 'thumbnail.html.image.exclude.extensions'. <br>
     * The value is, e.g. svg,html,css,js <br>
     * comment: File extensions to exclude from thumbnail generation.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailHtmlImageExcludeExtensions();

    /**
     * Get the value for the key 'thumbnail.generator.interval'. <br>
     * The value is, e.g. 0 <br>
     * comment: Interval for thumbnail generator.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailGeneratorInterval();

    /**
     * Get the value for the key 'thumbnail.generator.interval' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Interval for thumbnail generator.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThumbnailGeneratorIntervalAsInteger();

    /**
     * Get the value for the key 'thumbnail.generator.targets'. <br>
     * The value is, e.g. all <br>
     * comment: Targets for thumbnail generator (e.g., all).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailGeneratorTargets();

    /**
     * Get the value for the key 'thumbnail.crawler.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether the thumbnail crawler is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailCrawlerEnabled();

    /**
     * Is the property for the key 'thumbnail.crawler.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether the thumbnail crawler is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isThumbnailCrawlerEnabled();

    /**
     * Get the value for the key 'thumbnail.fetch.other.host.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether a thumbnail image on a host other than the one of its document is fetched. When true, it is <br>
     * fetched over http or https without the request headers, authentication and cookies of the crawl configuration. <br>
     * This lets Fess request any http or https address that a crawled page names, including ones that only the server <br>
     * can reach.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailFetchOtherHostEnabled();

    /**
     * Is the property for the key 'thumbnail.fetch.other.host.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether a thumbnail image on a host other than the one of its document is fetched. When true, it is <br>
     * fetched over http or https without the request headers, authentication and cookies of the crawl configuration. <br>
     * This lets Fess request any http or https address that a crawled page names, including ones that only the server <br>
     * can reach.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isThumbnailFetchOtherHostEnabled();

    /**
     * Get the value for the key 'thumbnail.system.monitor.interval'. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval for system monitor in thumbnail processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThumbnailSystemMonitorInterval();

    /**
     * Get the value for the key 'thumbnail.system.monitor.interval' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval for system monitor in thumbnail processing.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThumbnailSystemMonitorIntervalAsInteger();

    /**
     * Get the value for the key 'user.code.request.parameter'. <br>
     * The value is, e.g. userCode <br>
     * comment: Name of the request parameter that carries the user code.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserCodeRequestParameter();

    /**
     * Get the value for the key 'user.code.min.length'. <br>
     * The value is, e.g. 20 <br>
     * comment: User code minimum length.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserCodeMinLength();

    /**
     * Get the value for the key 'user.code.min.length' as {@link Integer}. <br>
     * The value is, e.g. 20 <br>
     * comment: User code minimum length.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserCodeMinLengthAsInteger();

    /**
     * Get the value for the key 'user.code.max.length'. <br>
     * The value is, e.g. 100 <br>
     * comment: User code maximum length.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserCodeMaxLength();

    /**
     * Get the value for the key 'user.code.max.length' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: User code maximum length.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getUserCodeMaxLengthAsInteger();

    /**
     * Get the value for the key 'user.code.pattern'. <br>
     * The value is, e.g. [a-zA-Z0-9_]+ <br>
     * comment: User code pattern for validation.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getUserCodePattern();

    /**
     * Get the value for the key 'mail.from.name'. <br>
     * The value is, e.g. Administrator <br>
     * comment: Name to display in the From field of emails.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getMailFromName();

    /**
     * Get the value for the key 'mail.from.address'. <br>
     * The value is, e.g. root@localhost <br>
     * comment: Email address to use in the From field.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getMailFromAddress();

    /**
     * Get the value for the key 'mail.hostname'. <br>
     * The value is, e.g.  <br>
     * comment: Hostname for the mail server.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getMailHostname();

    /**
     * Get the value for the key 'mail.hostname' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Hostname for the mail server.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getMailHostnameAsInteger();

    /**
     * Get the value for the key 'scheduler.target.name'. <br>
     * The value is, e.g.  <br>
     * comment: Target name for the scheduler.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSchedulerTargetName();

    /**
     * Get the value for the key 'scheduler.target.name' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Target name for the scheduler.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSchedulerTargetNameAsInteger();

    /**
     * Get the value for the key 'scheduler.job.class'. <br>
     * The value is, e.g. org.codelibs.fess.app.job.ScriptExecutorJob <br>
     * comment: Job class for the scheduler.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSchedulerJobClass();

    /**
     * Get the value for the key 'scheduler.concurrent.exec.mode'. <br>
     * The value is, e.g. QUIT <br>
     * comment: Mode for concurrent execution in the scheduler.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSchedulerConcurrentExecMode();

    /**
     * Get the value for the key 'scheduler.monitor.interval'. <br>
     * The value is, e.g. 30 <br>
     * comment: Interval for scheduler monitoring.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSchedulerMonitorInterval();

    /**
     * Get the value for the key 'scheduler.monitor.interval' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * comment: Interval for scheduler monitoring.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSchedulerMonitorIntervalAsInteger();

    /**
     * Get the value for the key 'coordinator.poll.interval'. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval (seconds) for polling heartbeats and events.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCoordinatorPollInterval();

    /**
     * Get the value for the key 'coordinator.poll.interval' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval (seconds) for polling heartbeats and events.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCoordinatorPollIntervalAsInteger();

    /**
     * Get the value for the key 'coordinator.heartbeat.ttl'. <br>
     * The value is, e.g. 180000 <br>
     * comment: Time-to-live (ms) for instance heartbeat documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCoordinatorHeartbeatTtl();

    /**
     * Get the value for the key 'coordinator.heartbeat.ttl' as {@link Integer}. <br>
     * The value is, e.g. 180000 <br>
     * comment: Time-to-live (ms) for instance heartbeat documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCoordinatorHeartbeatTtlAsInteger();

    /**
     * Get the value for the key 'coordinator.operation.ttl'. <br>
     * The value is, e.g. 7200000 <br>
     * comment: Time-to-live (ms) for operation lock documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCoordinatorOperationTtl();

    /**
     * Get the value for the key 'coordinator.operation.ttl' as {@link Integer}. <br>
     * The value is, e.g. 7200000 <br>
     * comment: Time-to-live (ms) for operation lock documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCoordinatorOperationTtlAsInteger();

    /**
     * Get the value for the key 'coordinator.operation.retry'. <br>
     * The value is, e.g. 3 <br>
     * comment: Maximum number of retries for acquiring an operation lock.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCoordinatorOperationRetry();

    /**
     * Get the value for the key 'coordinator.operation.retry' as {@link Integer}. <br>
     * The value is, e.g. 3 <br>
     * comment: Maximum number of retries for acquiring an operation lock.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCoordinatorOperationRetryAsInteger();

    /**
     * Get the value for the key 'coordinator.event.ttl'. <br>
     * The value is, e.g. 600000 <br>
     * comment: Time-to-live (ms) for event notification documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getCoordinatorEventTtl();

    /**
     * Get the value for the key 'coordinator.event.ttl' as {@link Integer}. <br>
     * The value is, e.g. 600000 <br>
     * comment: Time-to-live (ms) for event notification documents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getCoordinatorEventTtlAsInteger();

    /**
     * Get the value for the key 'online.help.base.link'. <br>
     * The value is, e.g. https://fess.codelibs.org/{lang}/{version}/admin/ <br>
     * comment: Base link for online help.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpBaseLink();

    /**
     * Get the value for the key 'online.help.installation'. <br>
     * The value is, e.g. https://fess.codelibs.org/{lang}/{version}/install/install.html <br>
     * comment: Installation guide link for online help.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpInstallation();

    /**
     * Get the value for the key 'online.help.eol'. <br>
     * The value is, e.g. https://fess.codelibs.org/{lang}/eol.html <br>
     * comment: End-of-life information link for online help.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpEol();

    /**
     * Get the value for the key 'online.help.name.failureurl'. <br>
     * The value is, e.g. failureurl <br>
     * comment: Online help key for failure URL.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameFailureurl();

    /**
     * Get the value for the key 'online.help.name.elevateword'. <br>
     * The value is, e.g. elevateword <br>
     * comment: Online help key for elevate word.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameElevateword();

    /**
     * Get the value for the key 'online.help.name.reqheader'. <br>
     * The value is, e.g. reqheader <br>
     * comment: Online help key for request header.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameReqheader();

    /**
     * Get the value for the key 'online.help.name.dict.synonym'. <br>
     * The value is, e.g. synonym <br>
     * comment: Online help key for synonym dictionary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDictSynonym();

    /**
     * Get the value for the key 'online.help.name.dict'. <br>
     * The value is, e.g. dict <br>
     * comment: Online help key for dictionary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDict();

    /**
     * Get the value for the key 'online.help.name.dict.kuromoji'. <br>
     * The value is, e.g. kuromoji <br>
     * comment: Online help key for Kuromoji dictionary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDictKuromoji();

    /**
     * Get the value for the key 'online.help.name.dict.protwords'. <br>
     * The value is, e.g. protwords <br>
     * comment: Online help key for protected words dictionary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDictProtwords();

    /**
     * Get the value for the key 'online.help.name.dict.stopwords'. <br>
     * The value is, e.g. stopwords <br>
     * comment: Online help key for stopwords dictionary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDictStopwords();

    /**
     * Get the value for the key 'online.help.name.dict.stemmeroverride'. <br>
     * The value is, e.g. stemmeroverride <br>
     * comment: Online help key for stemmer override dictionary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDictStemmeroverride();

    /**
     * Get the value for the key 'online.help.name.dict.mapping'. <br>
     * The value is, e.g. mapping <br>
     * comment: Online help key for mapping dictionary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDictMapping();

    /**
     * Get the value for the key 'online.help.name.webconfig'. <br>
     * The value is, e.g. webconfig <br>
     * comment: Online help key for web config.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameWebconfig();

    /**
     * Get the value for the key 'online.help.name.searchlist'. <br>
     * The value is, e.g. searchlist <br>
     * comment: Online help key for search list.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameSearchlist();

    /**
     * Get the value for the key 'online.help.name.log'. <br>
     * The value is, e.g. log <br>
     * comment: Online help key for log.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameLog();

    /**
     * Get the value for the key 'online.help.name.general'. <br>
     * The value is, e.g. general <br>
     * comment: Online help key for general settings.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameGeneral();

    /**
     * Get the value for the key 'online.help.name.role'. <br>
     * The value is, e.g. role <br>
     * comment: Online help key for role.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameRole();

    /**
     * Get the value for the key 'online.help.name.joblog'. <br>
     * The value is, e.g. joblog <br>
     * comment: Online help key for job log.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameJoblog();

    /**
     * Get the value for the key 'online.help.name.keymatch'. <br>
     * The value is, e.g. keymatch <br>
     * comment: Online help key for keymatch.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameKeymatch();

    /**
     * Get the value for the key 'online.help.name.relatedquery'. <br>
     * The value is, e.g. relatedquery <br>
     * comment: Online help key for related query.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameRelatedquery();

    /**
     * Get the value for the key 'online.help.name.relatedcontent'. <br>
     * The value is, e.g. relatedcontent <br>
     * comment: Online help key for related content.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameRelatedcontent();

    /**
     * Get the value for the key 'online.help.name.wizard'. <br>
     * The value is, e.g. wizard <br>
     * comment: Online help key for wizard.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameWizard();

    /**
     * Get the value for the key 'online.help.name.badword'. <br>
     * The value is, e.g. badword <br>
     * comment: Online help key for bad word.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameBadword();

    /**
     * Get the value for the key 'online.help.name.pathmap'. <br>
     * The value is, e.g. pathmap <br>
     * comment: Online help key for path mapping.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNamePathmap();

    /**
     * Get the value for the key 'online.help.name.boostdoc'. <br>
     * The value is, e.g. boostdoc <br>
     * comment: Online help key for boost document.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameBoostdoc();

    /**
     * Get the value for the key 'online.help.name.dataconfig'. <br>
     * The value is, e.g. dataconfig <br>
     * comment: Online help key for data config.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDataconfig();

    /**
     * Get the value for the key 'online.help.name.systeminfo'. <br>
     * The value is, e.g. systeminfo <br>
     * comment: Online help key for system info.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameSysteminfo();

    /**
     * Get the value for the key 'online.help.name.user'. <br>
     * The value is, e.g. user <br>
     * comment: Online help key for user.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameUser();

    /**
     * Get the value for the key 'online.help.name.group'. <br>
     * The value is, e.g. group <br>
     * comment: Online help key for group.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameGroup();

    /**
     * Get the value for the key 'online.help.name.dashboard'. <br>
     * The value is, e.g. dashboard <br>
     * comment: Online help key for dashboard.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDashboard();

    /**
     * Get the value for the key 'online.help.name.webauth'. <br>
     * The value is, e.g. webauth <br>
     * comment: Online help key for web authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameWebauth();

    /**
     * Get the value for the key 'online.help.name.fileconfig'. <br>
     * The value is, e.g. fileconfig <br>
     * comment: Online help key for file config.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameFileconfig();

    /**
     * Get the value for the key 'online.help.name.fileauth'. <br>
     * The value is, e.g. fileauth <br>
     * comment: Online help key for file authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameFileauth();

    /**
     * Get the value for the key 'online.help.name.labeltype'. <br>
     * The value is, e.g. labeltype <br>
     * comment: Online help key for label type.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameLabeltype();

    /**
     * Get the value for the key 'online.help.name.tagtype'. <br>
     * The value is, e.g. tagtype <br>
     * comment: Online help key for tag type.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameTagtype();

    /**
     * Get the value for the key 'online.help.name.duplicatehost'. <br>
     * The value is, e.g. duplicatehost <br>
     * comment: Online help key for duplicate host.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDuplicatehost();

    /**
     * Get the value for the key 'online.help.name.scheduler'. <br>
     * The value is, e.g. scheduler <br>
     * comment: Online help key for scheduler.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameScheduler();

    /**
     * Get the value for the key 'online.help.name.crawlinginfo'. <br>
     * The value is, e.g. crawlinginfo <br>
     * comment: Online help key for crawling info.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameCrawlinginfo();

    /**
     * Get the value for the key 'online.help.name.backup'. <br>
     * The value is, e.g. backup <br>
     * comment: Online help key for backup.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameBackup();

    /**
     * Get the value for the key 'online.help.name.upgrade'. <br>
     * The value is, e.g. upgrade <br>
     * comment: Online help key for upgrade.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameUpgrade();

    /**
     * Get the value for the key 'online.help.name.sereq'. <br>
     * The value is, e.g. esreq <br>
     * comment: Online help key for search request.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameSereq();

    /**
     * Get the value for the key 'online.help.name.accesstoken'. <br>
     * The value is, e.g. accesstoken <br>
     * comment: Online help key for access token.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameAccesstoken();

    /**
     * Get the value for the key 'online.help.name.suggest'. <br>
     * The value is, e.g. suggest <br>
     * comment: Online help key for suggest.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameSuggest();

    /**
     * Get the value for the key 'online.help.name.searchlog'. <br>
     * The value is, e.g. searchlog <br>
     * comment: Online help key for search log.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameSearchlog();

    /**
     * Get the value for the key 'online.help.name.maintenance'. <br>
     * The value is, e.g. maintenance <br>
     * comment: Online help key for maintenance.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameMaintenance();

    /**
     * Get the value for the key 'online.help.name.plugin'. <br>
     * The value is, e.g. plugin <br>
     * comment: Online help key for plugin.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNamePlugin();

    /**
     * Get the value for the key 'online.help.name.storage'. <br>
     * The value is, e.g. storage <br>
     * comment: Online help key for storage.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameStorage();

    /**
     * Get the value for the key 'online.help.name.docreport'. <br>
     * The value is, e.g. docreport <br>
     * comment: Online help key for document report.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpNameDocreport();

    /**
     * Get the value for the key 'online.help.supported.langs'. <br>
     * The value is, e.g. de,es,fr,ja,ko,zh-cn <br>
     * comment: Supported languages for online help.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getOnlineHelpSupportedLangs();

    /**
     * Get the value for the key 'forum.link'. <br>
     * The value is, e.g. https://discuss.codelibs.org/c/Fess{lang}/ <br>
     * comment: Forum link for user support.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getForumLink();

    /**
     * Get the value for the key 'forum.supported.langs'. <br>
     * The value is, e.g. en,ja <br>
     * comment: Supported languages for the forum.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getForumSupportedLangs();

    /**
     * Get the value for the key 'suggest.popular.word.seed'. <br>
     * The value is, e.g. 0 <br>
     * comment: Seed value for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordSeed();

    /**
     * Get the value for the key 'suggest.popular.word.seed' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Seed value for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordSeedAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.tags'. <br>
     * The value is, e.g.  <br>
     * comment: Tags for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordTags();

    /**
     * Get the value for the key 'suggest.popular.word.tags' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Tags for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordTagsAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.fields'. <br>
     * The value is, e.g.  <br>
     * comment: Fields for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordFields();

    /**
     * Get the value for the key 'suggest.popular.word.fields' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Fields for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordFieldsAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.excludes'. <br>
     * The value is, e.g.  <br>
     * comment: Excluded words for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordExcludes();

    /**
     * Get the value for the key 'suggest.popular.word.excludes' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Excluded words for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordExcludesAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.size'. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of popular words to suggest.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordSize();

    /**
     * Get the value for the key 'suggest.popular.word.size' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Number of popular words to suggest.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordSizeAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.window.size'. <br>
     * The value is, e.g. 30 <br>
     * comment: Window size for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordWindowSize();

    /**
     * Get the value for the key 'suggest.popular.word.window.size' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * comment: Window size for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordWindowSizeAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.query.freq'. <br>
     * The value is, e.g. 10 <br>
     * comment: Query frequency for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordQueryFreq();

    /**
     * Get the value for the key 'suggest.popular.word.query.freq' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: Query frequency for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordQueryFreqAsInteger();

    /**
     * Get the value for the key 'suggest.min.hit.count'. <br>
     * The value is, e.g. 1 <br>
     * comment: Minimum hit count for suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestMinHitCount();

    /**
     * Get the value for the key 'suggest.min.hit.count' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Minimum hit count for suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestMinHitCountAsInteger();

    /**
     * Get the value for the key 'suggest.field.contents'. <br>
     * The value is, e.g. _default <br>
     * comment: Field for suggestion contents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestFieldContents();

    /**
     * Get the value for the key 'suggest.field.tags'. <br>
     * The value is, e.g. label <br>
     * comment: Field for suggestion tags.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestFieldTags();

    /**
     * Get the value for the key 'suggest.field.roles'. <br>
     * The value is, e.g. role <br>
     * comment: Field for suggestion roles.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestFieldRoles();

    /**
     * Get the value for the key 'suggest.field.index.contents'. <br>
     * The value is, e.g. content,title <br>
     * comment: Index contents for suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestFieldIndexContents();

    /**
     * Get the value for the key 'suggest.update.request.interval'. <br>
     * The value is, e.g. 0 <br>
     * comment: Interval for suggestion update requests.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestUpdateRequestInterval();

    /**
     * Get the value for the key 'suggest.update.request.interval' as {@link Integer}. <br>
     * The value is, e.g. 0 <br>
     * comment: Interval for suggestion update requests.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestUpdateRequestIntervalAsInteger();

    /**
     * Get the value for the key 'suggest.update.doc.per.request'. <br>
     * The value is, e.g. 2 <br>
     * comment: Number of documents per suggestion update request.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestUpdateDocPerRequest();

    /**
     * Get the value for the key 'suggest.update.doc.per.request' as {@link Integer}. <br>
     * The value is, e.g. 2 <br>
     * comment: Number of documents per suggestion update request.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestUpdateDocPerRequestAsInteger();

    /**
     * Get the value for the key 'suggest.update.contents.limit.num.percentage'. <br>
     * The value is, e.g. 50% <br>
     * comment: Percentage limit for suggestion update contents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestUpdateContentsLimitNumPercentage();

    /**
     * Get the value for the key 'suggest.update.contents.limit.num'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of suggestion update contents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestUpdateContentsLimitNum();

    /**
     * Get the value for the key 'suggest.update.contents.limit.num' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Maximum number of suggestion update contents.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestUpdateContentsLimitNumAsInteger();

    /**
     * Get the value for the key 'suggest.update.contents.limit.doc.size'. <br>
     * The value is, e.g. 50000 <br>
     * comment: Maximum document size for suggestion update.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestUpdateContentsLimitDocSize();

    /**
     * Get the value for the key 'suggest.update.contents.limit.doc.size' as {@link Integer}. <br>
     * The value is, e.g. 50000 <br>
     * comment: Maximum document size for suggestion update.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestUpdateContentsLimitDocSizeAsInteger();

    /**
     * Get the value for the key 'suggest.source.reader.scroll.size'. <br>
     * The value is, e.g. 1 <br>
     * comment: Scroll size for suggestion source reader.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestSourceReaderScrollSize();

    /**
     * Get the value for the key 'suggest.source.reader.scroll.size' as {@link Integer}. <br>
     * The value is, e.g. 1 <br>
     * comment: Scroll size for suggestion source reader.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestSourceReaderScrollSizeAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.cache.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Cache size for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordCacheSize();

    /**
     * Get the value for the key 'suggest.popular.word.cache.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Cache size for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordCacheSizeAsInteger();

    /**
     * Get the value for the key 'suggest.popular.word.cache.expire'. <br>
     * The value is, e.g. 60 <br>
     * comment: Cache expiration (seconds) for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestPopularWordCacheExpire();

    /**
     * Get the value for the key 'suggest.popular.word.cache.expire' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Cache expiration (seconds) for popular word suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestPopularWordCacheExpireAsInteger();

    /**
     * Get the value for the key 'suggest.search.log.permissions'. <br>
     * The value is, e.g. {user}guest,{role}guest <br>
     * comment: Permissions for suggestion search log.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestSearchLogPermissions();

    /**
     * Get the value for the key 'suggest.system.monitor.interval'. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval for system monitor in suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getSuggestSystemMonitorInterval();

    /**
     * Get the value for the key 'suggest.system.monitor.interval' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Interval for system monitor in suggestion.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getSuggestSystemMonitorIntervalAsInteger();

    /**
     * Get the value for the key 'ldap.admin.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: Whether LDAP admin is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminEnabled();

    /**
     * Is the property for the key 'ldap.admin.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether LDAP admin is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapAdminEnabled();

    /**
     * Get the value for the key 'ldap.admin.user.filter'. <br>
     * The value is, e.g. uid=%s <br>
     * comment: User filter for LDAP admin.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminUserFilter();

    /**
     * Get the value for the key 'ldap.admin.user.base.dn'. <br>
     * The value is, e.g. ou=People,dc=fess,dc=codelibs,dc=org <br>
     * comment: Base DN for LDAP admin user.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminUserBaseDn();

    /**
     * Get the value for the key 'ldap.admin.user.object.classes'. <br>
     * The value is, e.g. organizationalPerson,top,person,inetOrgPerson <br>
     * comment: Object classes for LDAP admin user.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminUserObjectClasses();

    /**
     * Get the value for the key 'ldap.admin.role.filter'. <br>
     * The value is, e.g. cn=%s <br>
     * comment: Role filter for LDAP admin.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminRoleFilter();

    /**
     * Get the value for the key 'ldap.admin.role.base.dn'. <br>
     * The value is, e.g. ou=Role,dc=fess,dc=codelibs,dc=org <br>
     * comment: Base DN for LDAP admin role.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminRoleBaseDn();

    /**
     * Get the value for the key 'ldap.admin.role.object.classes'. <br>
     * The value is, e.g. groupOfNames <br>
     * comment: Object classes for LDAP admin role.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminRoleObjectClasses();

    /**
     * Get the value for the key 'ldap.admin.group.filter'. <br>
     * The value is, e.g. cn=%s <br>
     * comment: Group filter for LDAP admin.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminGroupFilter();

    /**
     * Get the value for the key 'ldap.admin.group.base.dn'. <br>
     * The value is, e.g. ou=Group,dc=fess,dc=codelibs,dc=org <br>
     * comment: Base DN for LDAP admin group.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminGroupBaseDn();

    /**
     * Get the value for the key 'ldap.admin.group.object.classes'. <br>
     * The value is, e.g. groupOfNames <br>
     * comment: Object classes for LDAP admin group.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminGroupObjectClasses();

    /**
     * Get the value for the key 'ldap.admin.sync.password'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to sync password for LDAP admin.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAdminSyncPassword();

    /**
     * Is the property for the key 'ldap.admin.sync.password' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to sync password for LDAP admin.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapAdminSyncPassword();

    /**
     * Get the value for the key 'ldap.auth.validation'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to validate LDAP authentication.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAuthValidation();

    /**
     * Is the property for the key 'ldap.auth.validation' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to validate LDAP authentication.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapAuthValidation();

    /**
     * Get the value for the key 'ldap.connect.timeout'. <br>
     * The value is, e.g. 10000 <br>
     * comment: Timeout (milliseconds) to establish an LDAP connection. This also bounds the TLS handshake and the initial bind response. 0 or less leaves it to the JDK/OS default.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapConnectTimeout();

    /**
     * Get the value for the key 'ldap.connect.timeout' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * comment: Timeout (milliseconds) to establish an LDAP connection. This also bounds the TLS handshake and the initial bind response. 0 or less leaves it to the JDK/OS default.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLdapConnectTimeoutAsInteger();

    /**
     * Get the value for the key 'ldap.read.timeout'. <br>
     * The value is, e.g. 30000 <br>
     * comment: Timeout (milliseconds) to wait for an LDAP response after the connection is bound. 0 or less waits indefinitely.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapReadTimeout();

    /**
     * Get the value for the key 'ldap.read.timeout' as {@link Integer}. <br>
     * The value is, e.g. 30000 <br>
     * comment: Timeout (milliseconds) to wait for an LDAP response after the connection is bound. 0 or less waits indefinitely.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLdapReadTimeoutAsInteger();

    /**
     * Get the value for the key 'ldap.search.time.limit'. <br>
     * The value is, e.g. 60000 <br>
     * comment: Server side time limit (milliseconds) for an LDAP search. 0 or less means no limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapSearchTimeLimit();

    /**
     * Get the value for the key 'ldap.search.time.limit' as {@link Integer}. <br>
     * The value is, e.g. 60000 <br>
     * comment: Server side time limit (milliseconds) for an LDAP search. 0 or less means no limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLdapSearchTimeLimitAsInteger();

    /**
     * Get the value for the key 'ldap.max.username.length'. <br>
     * The value is, e.g. -1 <br>
     * comment: Maximum length of the login name for LDAP, for a directory whose logon names are shorter (20 characters in an old Active Directory).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapMaxUsernameLength();

    /**
     * Get the value for the key 'ldap.max.username.length' as {@link Integer}. <br>
     * The value is, e.g. -1 <br>
     * comment: Maximum length of the login name for LDAP, for a directory whose logon names are shorter (20 characters in an old Active Directory).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLdapMaxUsernameLengthAsInteger();

    /**
     * Get the value for the key 'ldap.ignore.netbios.name'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to ignore NetBIOS name in LDAP.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapIgnoreNetbiosName();

    /**
     * Is the property for the key 'ldap.ignore.netbios.name' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to ignore NetBIOS name in LDAP.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapIgnoreNetbiosName();

    /**
     * Get the value for the key 'ldap.group.name.with.underscores'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to allow underscores in LDAP group names.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapGroupNameWithUnderscores();

    /**
     * Is the property for the key 'ldap.group.name.with.underscores' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to allow underscores in LDAP group names.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapGroupNameWithUnderscores();

    /**
     * Get the value for the key 'ldap.lowercase.permission.name'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to use lowercase for LDAP permission names.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapLowercasePermissionName();

    /**
     * Is the property for the key 'ldap.lowercase.permission.name' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to use lowercase for LDAP permission names.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapLowercasePermissionName();

    /**
     * Get the value for the key 'ldap.allow.empty.permission'. <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow empty permissions in LDAP.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAllowEmptyPermission();

    /**
     * Is the property for the key 'ldap.allow.empty.permission' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether to allow empty permissions in LDAP.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapAllowEmptyPermission();

    /**
     * Get the value for the key 'ldap.samaccountname.group'. <br>
     * The value is, e.g. false <br>
     * comment: Whether to use samAccountName for LDAP group.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapSamaccountnameGroup();

    /**
     * Is the property for the key 'ldap.samaccountname.group' true? <br>
     * The value is, e.g. false <br>
     * comment: Whether to use samAccountName for LDAP group.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapSamaccountnameGroup();

    /**
     * Get the value for the key 'ldap.role.search.user.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether LDAP role search for user is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapRoleSearchUserEnabled();

    /**
     * Is the property for the key 'ldap.role.search.user.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether LDAP role search for user is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapRoleSearchUserEnabled();

    /**
     * Get the value for the key 'ldap.role.search.group.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether LDAP role search for group is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapRoleSearchGroupEnabled();

    /**
     * Is the property for the key 'ldap.role.search.group.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether LDAP role search for group is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapRoleSearchGroupEnabled();

    /**
     * Get the value for the key 'ldap.role.search.role.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: Whether LDAP role search for role is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapRoleSearchRoleEnabled();

    /**
     * Is the property for the key 'ldap.role.search.role.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: Whether LDAP role search for role is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isLdapRoleSearchRoleEnabled();

    /**
     * Get the value for the key 'ldap.attr.surname'. <br>
     * The value is, e.g. sn <br>
     * comment: LDAP attribute for surname.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrSurname();

    /**
     * Get the value for the key 'ldap.attr.givenName'. <br>
     * The value is, e.g. givenName <br>
     * comment: LDAP attribute for given name.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrGivenName();

    /**
     * Get the value for the key 'ldap.attr.employeeNumber'. <br>
     * The value is, e.g. employeeNumber <br>
     * comment: LDAP attribute for employee number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrEmployeeNumber();

    /**
     * Get the value for the key 'ldap.attr.mail'. <br>
     * The value is, e.g. mail <br>
     * comment: LDAP attribute for mail.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrMail();

    /**
     * Get the value for the key 'ldap.attr.telephoneNumber'. <br>
     * The value is, e.g. telephoneNumber <br>
     * comment: LDAP attribute for telephone number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrTelephoneNumber();

    /**
     * Get the value for the key 'ldap.attr.homePhone'. <br>
     * The value is, e.g. homePhone <br>
     * comment: LDAP attribute for home phone.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrHomePhone();

    /**
     * Get the value for the key 'ldap.attr.homePostalAddress'. <br>
     * The value is, e.g. homePostalAddress <br>
     * comment: LDAP attribute for home postal address.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrHomePostalAddress();

    /**
     * Get the value for the key 'ldap.attr.labeledURI'. <br>
     * The value is, e.g. labeledURI <br>
     * comment: LDAP attribute for labeled URI.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrLabeledURI();

    /**
     * Get the value for the key 'ldap.attr.roomNumber'. <br>
     * The value is, e.g. roomNumber <br>
     * comment: LDAP attribute for room number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrRoomNumber();

    /**
     * Get the value for the key 'ldap.attr.description'. <br>
     * The value is, e.g. description <br>
     * comment: LDAP attribute for description.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrDescription();

    /**
     * Get the value for the key 'ldap.attr.title'. <br>
     * The value is, e.g. title <br>
     * comment: LDAP attribute for title.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrTitle();

    /**
     * Get the value for the key 'ldap.attr.pager'. <br>
     * The value is, e.g. pager <br>
     * comment: LDAP attribute for pager.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrPager();

    /**
     * Get the value for the key 'ldap.attr.street'. <br>
     * The value is, e.g. street <br>
     * comment: LDAP attribute for street.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrStreet();

    /**
     * Get the value for the key 'ldap.attr.postalCode'. <br>
     * The value is, e.g. postalCode <br>
     * comment: LDAP attribute for postal code.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrPostalCode();

    /**
     * Get the value for the key 'ldap.attr.physicalDeliveryOfficeName'. <br>
     * The value is, e.g. physicalDeliveryOfficeName <br>
     * comment: LDAP attribute for physical delivery office name.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrPhysicalDeliveryOfficeName();

    /**
     * Get the value for the key 'ldap.attr.destinationIndicator'. <br>
     * The value is, e.g. destinationIndicator <br>
     * comment: LDAP attribute for destination indicator.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrDestinationIndicator();

    /**
     * Get the value for the key 'ldap.attr.internationaliSDNNumber'. <br>
     * The value is, e.g. internationaliSDNNumber <br>
     * comment: LDAP attribute for international ISDN number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrInternationaliSDNNumber();

    /**
     * Get the value for the key 'ldap.attr.state'. <br>
     * The value is, e.g. st <br>
     * comment: LDAP attribute for state.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrState();

    /**
     * Get the value for the key 'ldap.attr.employeeType'. <br>
     * The value is, e.g. employeeType <br>
     * comment: LDAP attribute for employee type.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrEmployeeType();

    /**
     * Get the value for the key 'ldap.attr.facsimileTelephoneNumber'. <br>
     * The value is, e.g. facsimileTelephoneNumber <br>
     * comment: LDAP attribute for facsimile telephone number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrFacsimileTelephoneNumber();

    /**
     * Get the value for the key 'ldap.attr.postOfficeBox'. <br>
     * The value is, e.g. postOfficeBox <br>
     * comment: LDAP attribute for post office box.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrPostOfficeBox();

    /**
     * Get the value for the key 'ldap.attr.initials'. <br>
     * The value is, e.g. initials <br>
     * comment: LDAP attribute for initials.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrInitials();

    /**
     * Get the value for the key 'ldap.attr.carLicense'. <br>
     * The value is, e.g. carLicense <br>
     * comment: LDAP attribute for car license.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrCarLicense();

    /**
     * Get the value for the key 'ldap.attr.mobile'. <br>
     * The value is, e.g. mobile <br>
     * comment: LDAP attribute for mobile.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrMobile();

    /**
     * Get the value for the key 'ldap.attr.postalAddress'. <br>
     * The value is, e.g. postalAddress <br>
     * comment: LDAP attribute for postal address.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrPostalAddress();

    /**
     * Get the value for the key 'ldap.attr.city'. <br>
     * The value is, e.g. l <br>
     * comment: LDAP attribute for city.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrCity();

    /**
     * Get the value for the key 'ldap.attr.teletexTerminalIdentifier'. <br>
     * The value is, e.g. teletexTerminalIdentifier <br>
     * comment: LDAP attribute for teletex terminal identifier.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrTeletexTerminalIdentifier();

    /**
     * Get the value for the key 'ldap.attr.x121Address'. <br>
     * The value is, e.g. x121Address <br>
     * comment: LDAP attribute for X.121 address.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrX121Address();

    /**
     * Get the value for the key 'ldap.attr.businessCategory'. <br>
     * The value is, e.g. businessCategory <br>
     * comment: LDAP attribute for business category.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrBusinessCategory();

    /**
     * Get the value for the key 'ldap.attr.registeredAddress'. <br>
     * The value is, e.g. registeredAddress <br>
     * comment: LDAP attribute for registered address.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrRegisteredAddress();

    /**
     * Get the value for the key 'ldap.attr.displayName'. <br>
     * The value is, e.g. displayName <br>
     * comment: LDAP attribute for display name.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrDisplayName();

    /**
     * Get the value for the key 'ldap.attr.preferredLanguage'. <br>
     * The value is, e.g. preferredLanguage <br>
     * comment: LDAP attribute for preferred language.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrPreferredLanguage();

    /**
     * Get the value for the key 'ldap.attr.departmentNumber'. <br>
     * The value is, e.g. departmentNumber <br>
     * comment: LDAP attribute for department number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrDepartmentNumber();

    /**
     * Get the value for the key 'ldap.attr.uidNumber'. <br>
     * The value is, e.g. uidNumber <br>
     * comment: LDAP attribute for UID number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrUidNumber();

    /**
     * Get the value for the key 'ldap.attr.gidNumber'. <br>
     * The value is, e.g. gidNumber <br>
     * comment: LDAP attribute for GID number.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrGidNumber();

    /**
     * Get the value for the key 'ldap.attr.homeDirectory'. <br>
     * The value is, e.g. homeDirectory <br>
     * comment: LDAP attribute for home directory.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLdapAttrHomeDirectory();

    /**
     * Get the value for the key 'plugin.repositories'. <br>
     * The value is, e.g. https://maven.codelibs.org/release/org/codelibs/fess/,https://repo.maven.apache.org/maven2/org/codelibs/fess/,https://fess.codelibs.org/plugin/artifacts.yaml <br>
     * comment: Plugin repository URLs.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPluginRepositories();

    /**
     * Get the value for the key 'plugin.version.filter'. <br>
     * The value is, e.g.  <br>
     * comment: Version filter for plugins.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPluginVersionFilter();

    /**
     * Get the value for the key 'plugin.version.filter' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: Version filter for plugins.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPluginVersionFilterAsInteger();

    /**
     * Get the value for the key 'storage.max.items.in.page'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of items per page in storage.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getStorageMaxItemsInPage();

    /**
     * Get the value for the key 'storage.max.items.in.page' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of items per page in storage.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getStorageMaxItemsInPageAsInteger();

    /**
     * Get the value for the key 'password.invalid.admin.passwords'. <br>
     * The value is, e.g. admin <br>
     * comment: List of invalid admin passwords.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordInvalidAdminPasswords();

    /**
     * Get the value for the key 'password.min.length'. <br>
     * The value is, e.g. 8 <br>
     * comment: Minimum password length (0 to disable).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordMinLength();

    /**
     * Get the value for the key 'password.min.length' as {@link Integer}. <br>
     * The value is, e.g. 8 <br>
     * comment: Minimum password length (0 to disable).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPasswordMinLengthAsInteger();

    /**
     * Get the value for the key 'password.max.length'. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of a password field.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordMaxLength();

    /**
     * Get the value for the key 'password.max.length' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * comment: Maximum length of a password field.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPasswordMaxLengthAsInteger();

    /**
     * Get the value for the key 'password.require.uppercase'. <br>
     * The value is, e.g. false <br>
     * comment: Require uppercase letters in password.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordRequireUppercase();

    /**
     * Is the property for the key 'password.require.uppercase' true? <br>
     * The value is, e.g. false <br>
     * comment: Require uppercase letters in password.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isPasswordRequireUppercase();

    /**
     * Get the value for the key 'password.require.lowercase'. <br>
     * The value is, e.g. false <br>
     * comment: Require lowercase letters in password.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordRequireLowercase();

    /**
     * Is the property for the key 'password.require.lowercase' true? <br>
     * The value is, e.g. false <br>
     * comment: Require lowercase letters in password.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isPasswordRequireLowercase();

    /**
     * Get the value for the key 'password.require.digit'. <br>
     * The value is, e.g. false <br>
     * comment: Require digits in password.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordRequireDigit();

    /**
     * Is the property for the key 'password.require.digit' true? <br>
     * The value is, e.g. false <br>
     * comment: Require digits in password.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isPasswordRequireDigit();

    /**
     * Get the value for the key 'password.require.special.char'. <br>
     * The value is, e.g. false <br>
     * comment: Require special characters in password.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordRequireSpecialChar();

    /**
     * Is the property for the key 'password.require.special.char' true? <br>
     * The value is, e.g. false <br>
     * comment: Require special characters in password.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isPasswordRequireSpecialChar();

    /**
     * Get the value for the key 'password.changed.check.interval'. <br>
     * The value is, e.g. 60 <br>
     * comment: Seconds between two looks of a login session of a local user at its user document in the user index, for a password change, a change of the roles or the groups, or a deletion (the name of the key mentions only the password).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasswordChangedCheckInterval();

    /**
     * Get the value for the key 'password.changed.check.interval' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Seconds between two looks of a login session of a local user at its user document in the user index, for a password change, a change of the roles or the groups, or a deletion (the name of the key mentions only the password).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPasswordChangedCheckIntervalAsInteger();

    /**
     * Get the value for the key 'rag.chat.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: [Experimental] Whether RAG chat feature is enabled.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatEnabled();

    /**
     * Is the property for the key 'rag.chat.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: [Experimental] Whether RAG chat feature is enabled.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isRagChatEnabled();

    /**
     * Get the value for the key 'rag.chat.log.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: <br>
     * Whether to record the usage of each RAG chat request (user, time, LLM calls and tokens) in the chat log.<br>
     * The question and the answer are never recorded.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatLogEnabled();

    /**
     * Is the property for the key 'rag.chat.log.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: <br>
     * Whether to record the usage of each RAG chat request (user, time, LLM calls and tokens) in the chat log.<br>
     * The question and the answer are never recorded.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isRagChatLogEnabled();

    /**
     * Get the value for the key 'rag.chat.context.max.documents'. <br>
     * The value is, e.g. 5 <br>
     * comment: Chat generation settings.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatContextMaxDocuments();

    /**
     * Get the value for the key 'rag.chat.context.max.documents' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Chat generation settings.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatContextMaxDocumentsAsInteger();

    /**
     * Get the value for the key 'rag.chat.query.regeneration.max.count'. <br>
     * The value is, e.g. 2 <br>
     * comment: <br>
     * Maximum number of times one chat request regenerates its search query and searches again<br>
     * when the search finds no documents or, in the streaming chat, none of the hits is judged relevant.<br>
     * Each regeneration makes one LLM call, plus one relevance evaluation call when the new search has hits (0 disables).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatQueryRegenerationMaxCount();

    /**
     * Get the value for the key 'rag.chat.query.regeneration.max.count' as {@link Integer}. <br>
     * The value is, e.g. 2 <br>
     * comment: <br>
     * Maximum number of times one chat request regenerates its search query and searches again<br>
     * when the search finds no documents or, in the streaming chat, none of the hits is judged relevant.<br>
     * Each regeneration makes one LLM call, plus one relevance evaluation call when the new search has hits (0 disables).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatQueryRegenerationMaxCountAsInteger();

    /**
     * Get the value for the key 'rag.chat.session.timeout.minutes'. <br>
     * The value is, e.g. 30 <br>
     * comment: Session settings.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatSessionTimeoutMinutes();

    /**
     * Get the value for the key 'rag.chat.session.timeout.minutes' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * comment: Session settings.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatSessionTimeoutMinutesAsInteger();

    /**
     * Get the value for the key 'rag.chat.session.max.size'. <br>
     * The value is, e.g. 10000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatSessionMaxSize();

    /**
     * Get the value for the key 'rag.chat.session.max.size' as {@link Integer}. <br>
     * The value is, e.g. 10000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatSessionMaxSizeAsInteger();

    /**
     * Get the value for the key 'rag.chat.history.max.messages'. <br>
     * The value is, e.g. 30 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatHistoryMaxMessages();

    /**
     * Get the value for the key 'rag.chat.history.max.messages' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatHistoryMaxMessagesAsInteger();

    /**
     * Get the value for the key 'rag.chat.content.fields'. <br>
     * The value is, e.g. title,url,content,doc_id,content_title,content_description <br>
     * comment: <br>
     * Enhanced RAG flow settings.<br>
     * Fields to retrieve for full document content.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatContentFields();

    /**
     * Get the value for the key 'rag.chat.highlight.fragment.size'. <br>
     * The value is, e.g. 500 <br>
     * comment: Highlight settings for RAG search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatHighlightFragmentSize();

    /**
     * Get the value for the key 'rag.chat.highlight.fragment.size' as {@link Integer}. <br>
     * The value is, e.g. 500 <br>
     * comment: Highlight settings for RAG search.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatHighlightFragmentSizeAsInteger();

    /**
     * Get the value for the key 'rag.chat.highlight.number.of.fragments'. <br>
     * The value is, e.g. 3 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatHighlightNumberOfFragments();

    /**
     * Get the value for the key 'rag.chat.highlight.number.of.fragments' as {@link Integer}. <br>
     * The value is, e.g. 3 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatHighlightNumberOfFragmentsAsInteger();

    /**
     * Get the value for the key 'rag.chat.content.fulltext.max.length'. <br>
     * The value is, e.g. 3000 <br>
     * comment: <br>
     * Large-document handling for answer generation.<br>
     * Documents whose content_length exceeds this value use highlighted passages<br>
     * instead of full content in the answer context.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatContentFulltextMaxLength();

    /**
     * Get the value for the key 'rag.chat.content.fulltext.max.length' as {@link Integer}. <br>
     * The value is, e.g. 3000 <br>
     * comment: <br>
     * Large-document handling for answer generation.<br>
     * Documents whose content_length exceeds this value use highlighted passages<br>
     * instead of full content in the answer context.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatContentFulltextMaxLengthAsInteger();

    /**
     * Get the value for the key 'rag.chat.answer.highlight.fragment.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Highlight settings used when extracting passages from large documents for the answer context.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatAnswerHighlightFragmentSize();

    /**
     * Get the value for the key 'rag.chat.answer.highlight.fragment.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Highlight settings used when extracting passages from large documents for the answer context.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatAnswerHighlightFragmentSizeAsInteger();

    /**
     * Get the value for the key 'rag.chat.answer.highlight.number.of.fragments'. <br>
     * The value is, e.g. 5 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatAnswerHighlightNumberOfFragments();

    /**
     * Get the value for the key 'rag.chat.answer.highlight.number.of.fragments' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatAnswerHighlightNumberOfFragmentsAsInteger();

    /**
     * Get the value for the key 'rag.chat.history.assistant.content'. <br>
     * The value is, e.g. smart_summary <br>
     * comment: <br>
     * History content mode for assistant messages.<br>
     * smart_summary           - drop assistant body, keep only past search query + referenced titles per turn (default, recommended)<br>
     * full                    - send the whole assistant response<br>
     * source_titles           - body + referenced titles suffix<br>
     * source_titles_and_urls  - "[References: title (url), ...]" only<br>
     * truncated               - truncate assistant response at history.assistant.max.chars<br>
     * none                    - drop assistant turns from history
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatHistoryAssistantContent();

    /**
     * Get the value for the key 'rag.chat.history.titles.max.count'. <br>
     * The value is, e.g. 5 <br>
     * comment: Maximum number of referenced document titles included per turn in smart_summary history mode.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatHistoryTitlesMaxCount();

    /**
     * Get the value for the key 'rag.chat.history.titles.max.count' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Maximum number of referenced document titles included per turn in smart_summary history mode.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatHistoryTitlesMaxCountAsInteger();

    /**
     * Get the value for the key 'rag.chat.document.max.parts'. <br>
     * The value is, e.g. 10 <br>
     * comment: <br>
     * Maximum number of parts a document is split into when chatting about a single document longer than the LLM context budget.<br>
     * Each part is summarized separately and the summaries are combined into the answer; parts beyond this number are not used.<br>
     * A request about such a document makes up to this many LLM calls plus one for the answer, on every turn.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatDocumentMaxParts();

    /**
     * Get the value for the key 'rag.chat.document.max.parts' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * comment: <br>
     * Maximum number of parts a document is split into when chatting about a single document longer than the LLM context budget.<br>
     * Each part is summarized separately and the summaries are combined into the answer; parts beyond this number are not used.<br>
     * A request about such a document makes up to this many LLM calls plus one for the answer, on every turn.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagChatDocumentMaxPartsAsInteger();

    /**
     * Get the value for the key 'rag.chat.response.language'. <br>
     * The value is, e.g. browser <br>
     * comment: <br>
     * Language the LLM is asked to answer in.<br>
     * browser  - the language of the user's browser or UI locale; no instruction for English (default)<br>
     * none     - no language instruction; the LLM usually answers in the language of the question<br>
     * en, ja.. - always answer in this language
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagChatResponseLanguage();

    /**
     * Get the value for the key 'rag.summary.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: <br>
     * [Experimental] Whether the AI summary above the search results (POST /api/v2/search/summary) is enabled.<br>
     * It needs a configured LLM (rag.llm.name) but not rag.chat.enabled, so the chat is not exposed by it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryEnabled();

    /**
     * Is the property for the key 'rag.summary.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: <br>
     * [Experimental] Whether the AI summary above the search results (POST /api/v2/search/summary) is enabled.<br>
     * It needs a configured LLM (rag.llm.name) but not rag.chat.enabled, so the chat is not exposed by it.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isRagSummaryEnabled();

    /**
     * Get the value for the key 'rag.summary.log.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: <br>
     * Whether to record the usage of each AI summary request (user, time, LLM calls and tokens) in the chat log.<br>
     * The question and the answer are never recorded.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryLogEnabled();

    /**
     * Is the property for the key 'rag.summary.log.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: <br>
     * Whether to record the usage of each AI summary request (user, time, LLM calls and tokens) in the chat log.<br>
     * The question and the answer are never recorded.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isRagSummaryLogEnabled();

    /**
     * Get the value for the key 'rag.summary.context.max.documents'. <br>
     * The value is, e.g. 5 <br>
     * comment: Number of top search hits the AI summary is written from (and cites as [1], [2], ...).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryContextMaxDocuments();

    /**
     * Get the value for the key 'rag.summary.context.max.documents' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * comment: Number of top search hits the AI summary is written from (and cites as [1], [2], ...).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagSummaryContextMaxDocumentsAsInteger();

    /**
     * Get the value for the key 'rag.summary.context.max.chars'. <br>
     * The value is, e.g. 1500 <br>
     * comment: Maximum number of characters of each hit that is given to the LLM for the AI summary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryContextMaxChars();

    /**
     * Get the value for the key 'rag.summary.context.max.chars' as {@link Integer}. <br>
     * The value is, e.g. 1500 <br>
     * comment: Maximum number of characters of each hit that is given to the LLM for the AI summary.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagSummaryContextMaxCharsAsInteger();

    /**
     * Get the value for the key 'rag.summary.circuit.breaker.seconds'. <br>
     * The value is, e.g. 60 <br>
     * comment: Seconds the AI summary skips the LLM after it was rate limited, unavailable, unauthorized, unreachable or without the model (0 or less disables).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryCircuitBreakerSeconds();

    /**
     * Get the value for the key 'rag.summary.circuit.breaker.seconds' as {@link Integer}. <br>
     * The value is, e.g. 60 <br>
     * comment: Seconds the AI summary skips the LLM after it was rate limited, unavailable, unauthorized, unreachable or without the model (0 or less disables).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagSummaryCircuitBreakerSecondsAsInteger();

    /**
     * Get the value for the key 'rag.summary.rate.limit.notice.enabled'. <br>
     * The value is, e.g. true <br>
     * comment: <br>
     * Whether a theme tells the user that the AI summary is unavailable when it was rate limited (by the LLM or by<br>
     * api.summary.rate.limit.per.user.per.minute), instead of only hiding it.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryRateLimitNoticeEnabled();

    /**
     * Is the property for the key 'rag.summary.rate.limit.notice.enabled' true? <br>
     * The value is, e.g. true <br>
     * comment: <br>
     * Whether a theme tells the user that the AI summary is unavailable when it was rate limited (by the LLM or by<br>
     * api.summary.rate.limit.per.user.per.minute), instead of only hiding it.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isRagSummaryRateLimitNoticeEnabled();

    /**
     * Get the value for the key 'rag.summary.cache.max.entries'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum cached AI summaries; least recently used are evicted above it (0 or less disables the cache).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryCacheMaxEntries();

    /**
     * Get the value for the key 'rag.summary.cache.max.entries' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum cached AI summaries; least recently used are evicted above it (0 or less disables the cache).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagSummaryCacheMaxEntriesAsInteger();

    /**
     * Get the value for the key 'rag.summary.cache.ttl.seconds'. <br>
     * The value is, e.g. 3600 <br>
     * comment: Seconds a cached AI summary is served (0 or less disables the cache).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryCacheTtlSeconds();

    /**
     * Get the value for the key 'rag.summary.cache.ttl.seconds' as {@link Integer}. <br>
     * The value is, e.g. 3600 <br>
     * comment: Seconds a cached AI summary is served (0 or less disables the cache).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagSummaryCacheTtlSecondsAsInteger();

    /**
     * Get the value for the key 'rag.summary.max.tokens'. <br>
     * The value is, e.g. 2048 <br>
     * comment: Upper bound of the tokens the LLM may generate for one AI summary (0 or less keeps what the LLM plugin sets for the searchsummary prompt type).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getRagSummaryMaxTokens();

    /**
     * Get the value for the key 'rag.summary.max.tokens' as {@link Integer}. <br>
     * The value is, e.g. 2048 <br>
     * comment: Upper bound of the tokens the LLM may generate for one AI summary (0 or less keeps what the LLM plugin sets for the searchsummary prompt type).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getRagSummaryMaxTokensAsInteger();

    /**
     * Get the value for the key 'api.summary.rate.limit.per.user.per.minute'. <br>
     * The value is, e.g. 30 <br>
     * comment: Maximum number of AI summary requests per minute for each user (each client IP for a guest). 0 or less disables the limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSummaryRateLimitPerUserPerMinute();

    /**
     * Get the value for the key 'api.summary.rate.limit.per.user.per.minute' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * comment: Maximum number of AI summary requests per minute for each user (each client IP for a guest). 0 or less disables the limit.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSummaryRateLimitPerUserPerMinuteAsInteger();

    /**
     * Get the value for the key 'api.summary.stream.keepalive.interval.ms'. <br>
     * The value is, e.g. 15000 <br>
     * comment: <br>
     * Interval between SSE keep-alive pings of POST /api/v2/search/summary, like api.chat.stream.keepalive.interval.ms<br>
     * of the chat. Set &lt;=0 to disable. Unit: milliseconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiSummaryStreamKeepaliveIntervalMs();

    /**
     * Get the value for the key 'api.summary.stream.keepalive.interval.ms' as {@link Integer}. <br>
     * The value is, e.g. 15000 <br>
     * comment: <br>
     * Interval between SSE keep-alive pings of POST /api/v2/search/summary, like api.chat.stream.keepalive.interval.ms<br>
     * of the chat. Set &lt;=0 to disable. Unit: milliseconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiSummaryStreamKeepaliveIntervalMsAsInteger();

    /**
     * Get the value for the key 'index.export.path'. <br>
     * The value is, e.g. /var/lib/fess/export <br>
     * comment: Directory the index export job writes its files to.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexExportPath();

    /**
     * Get the value for the key 'index.export.exclude.fields'. <br>
     * The value is, e.g. cache,tag <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexExportExcludeFields();

    /**
     * Get the value for the key 'index.export.scroll.size'. <br>
     * The value is, e.g. 100 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexExportScrollSize();

    /**
     * Get the value for the key 'index.export.scroll.size' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getIndexExportScrollSizeAsInteger();

    /**
     * Get the value for the key 'index.export.format'. <br>
     * The value is, e.g. html <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getIndexExportFormat();

    /**
     * Get the value for the key 'log.notification.flush.interval'. <br>
     * The value is, e.g. 30 <br>
     * comment: <br>
     * Log Notification<br>
     * Interval (seconds) for flushing log notification buffer to search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLogNotificationFlushInterval();

    /**
     * Get the value for the key 'log.notification.flush.interval' as {@link Integer}. <br>
     * The value is, e.g. 30 <br>
     * comment: <br>
     * Log Notification<br>
     * Interval (seconds) for flushing log notification buffer to search engine.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLogNotificationFlushIntervalAsInteger();

    /**
     * Get the value for the key 'log.notification.max.details.length'. <br>
     * The value is, e.g. 3000 <br>
     * comment: Maximum length of notification details text.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLogNotificationMaxDetailsLength();

    /**
     * Get the value for the key 'log.notification.max.details.length' as {@link Integer}. <br>
     * The value is, e.g. 3000 <br>
     * comment: Maximum length of notification details text.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLogNotificationMaxDetailsLengthAsInteger();

    /**
     * Get the value for the key 'log.notification.max.display.events'. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum number of events to display in notification.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLogNotificationMaxDisplayEvents();

    /**
     * Get the value for the key 'log.notification.max.display.events' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * comment: Maximum number of events to display in notification.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLogNotificationMaxDisplayEventsAsInteger();

    /**
     * Get the value for the key 'log.notification.max.message.length'. <br>
     * The value is, e.g. 200 <br>
     * comment: Maximum length of each log message in notification.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLogNotificationMaxMessageLength();

    /**
     * Get the value for the key 'log.notification.max.message.length' as {@link Integer}. <br>
     * The value is, e.g. 200 <br>
     * comment: Maximum length of each log message in notification.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLogNotificationMaxMessageLengthAsInteger();

    /**
     * Get the value for the key 'log.notification.search.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of events to fetch from search engine per notification job.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLogNotificationSearchSize();

    /**
     * Get the value for the key 'log.notification.search.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of events to fetch from search engine per notification job.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLogNotificationSearchSizeAsInteger();

    /**
     * Get the value for the key 'log.notification.buffer.size'. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of events to buffer in memory.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLogNotificationBufferSize();

    /**
     * Get the value for the key 'log.notification.buffer.size' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * comment: Maximum number of events to buffer in memory.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLogNotificationBufferSizeAsInteger();

    /**
     * Get the value for the key 'log.notification.interval'. <br>
     * The value is, e.g. 300 <br>
     * comment: Interval (seconds) for the notification job cycle, used in notification messages.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getLogNotificationInterval();

    /**
     * Get the value for the key 'log.notification.interval' as {@link Integer}. <br>
     * The value is, e.g. 300 <br>
     * comment: Interval (seconds) for the notification job cycle, used in notification messages.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getLogNotificationIntervalAsInteger();

    /**
     * Get the value for the key 'theme.directory.path'. <br>
     * The value is, e.g. themes <br>
     * comment: Directory that holds the installed themes. A relative path is resolved against the web application root.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeDirectoryPath();

    /**
     * Get the value for the key 'theme.upload.max.size'. <br>
     * The value is, e.g. 52428800 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeUploadMaxSize();

    /**
     * Get the value for the key 'theme.upload.max.size' as {@link Integer}. <br>
     * The value is, e.g. 52428800 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeUploadMaxSizeAsInteger();

    /**
     * Get the value for the key 'theme.upload.max.extracted.size'. <br>
     * The value is, e.g. 209715200 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeUploadMaxExtractedSize();

    /**
     * Get the value for the key 'theme.upload.max.extracted.size' as {@link Integer}. <br>
     * The value is, e.g. 209715200 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeUploadMaxExtractedSizeAsInteger();

    /**
     * Get the value for the key 'theme.upload.max.entries'. <br>
     * The value is, e.g. 1000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeUploadMaxEntries();

    /**
     * Get the value for the key 'theme.upload.max.entries' as {@link Integer}. <br>
     * The value is, e.g. 1000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeUploadMaxEntriesAsInteger();

    /**
     * Get the value for the key 'theme.upload.max.compression.ratio'. <br>
     * The value is, e.g. 100 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeUploadMaxCompressionRatio();

    /**
     * Get the value for the key 'theme.upload.max.compression.ratio' as {@link Integer}. <br>
     * The value is, e.g. 100 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeUploadMaxCompressionRatioAsInteger();

    /**
     * Get the value for the key 'theme.upload.zip.ratio.max'. <br>
     * The value is, e.g. 50 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeUploadZipRatioMax();

    /**
     * Get the value for the key 'theme.upload.zip.ratio.max' as {@link Integer}. <br>
     * The value is, e.g. 50 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeUploadZipRatioMaxAsInteger();

    /**
     * Get the value for the key 'theme.upload.zip.ratio.check.threshold.bytes'. <br>
     * The value is, e.g. 65536 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeUploadZipRatioCheckThresholdBytes();

    /**
     * Get the value for the key 'theme.upload.zip.ratio.check.threshold.bytes' as {@link Integer}. <br>
     * The value is, e.g. 65536 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeUploadZipRatioCheckThresholdBytesAsInteger();

    /**
     * Get the value for the key 'theme.upload.attic.retention.days'. <br>
     * The value is, e.g. 7 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeUploadAtticRetentionDays();

    /**
     * Get the value for the key 'theme.repositories'. <br>
     * The value is, e.g. https://maven.codelibs.org/release/org/codelibs/fess/themes/ <br>
     * comment: Repository URLs (comma separated) that themes are downloaded from.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeRepositories();

    /**
     * Get the value for the key 'theme.index.frame.ancestors'. <br>
     * The value is, e.g. 'none' <br>
     * comment: Value of the frame-ancestors directive in the Content-Security-Policy of the theme's HTML<br>
     * pages: the origins that may embed them in a frame. The default 'none' lets no page embed them.<br>
     * WebKit (Safari) applies frame-ancestors to the blob: frames that the file preview of a theme<br>
     * uses, so it shows them blank while the value is 'none'. Leave the value empty to<br>
     * drop the directive; X-Frame-Options: DENY is sent either way and then keeps the pages out of<br>
     * frames in every browser (a browser that honors frame-ancestors ignores that header).
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeIndexFrameAncestors();

    /**
     * Get the value for the key 'theme.upload.attic.retention.days' as {@link Integer}. <br>
     * The value is, e.g. 7 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeUploadAtticRetentionDaysAsInteger();

    /**
     * Get the value for the key 'theme.api.csrf.server.origins'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Optional: canonical external origin(s) of this Fess instance (comma/newline separated),<br>
     * e.g. https://fess.example.com. When set, these are treated as same-origin for the v2 CSRF<br>
     * Origin check WITHOUT trusting forwarded headers. Recommended behind reverse proxies that are<br>
     * not listed in rate.limit.trusted.proxies. When empty, the target origin is reconstructed from<br>
     * trusted-proxy X-Forwarded-* headers, then from the servlet request.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeApiCsrfServerOrigins();

    /**
     * Get the value for the key 'theme.api.csrf.server.origins' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Optional: canonical external origin(s) of this Fess instance (comma/newline separated),<br>
     * e.g. https://fess.example.com. When set, these are treated as same-origin for the v2 CSRF<br>
     * Origin check WITHOUT trusting forwarded headers. Recommended behind reverse proxies that are<br>
     * not listed in rate.limit.trusted.proxies. When empty, the target origin is reconstructed from<br>
     * trusted-proxy X-Forwarded-* headers, then from the servlet request.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeApiCsrfServerOriginsAsInteger();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.per.ip.per.minute'. <br>
     * The value is, e.g. 10 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeApiLoginRateLimitPerIpPerMinute();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.per.ip.per.minute' as {@link Integer}. <br>
     * The value is, e.g. 10 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeApiLoginRateLimitPerIpPerMinuteAsInteger();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.per.user.per.minute'. <br>
     * The value is, e.g. 5 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeApiLoginRateLimitPerUserPerMinute();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.per.user.per.minute' as {@link Integer}. <br>
     * The value is, e.g. 5 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeApiLoginRateLimitPerUserPerMinuteAsInteger();

    /**
     * Get the value for the key 'theme.api.login.lockout.seconds'. <br>
     * The value is, e.g. 900 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeApiLoginLockoutSeconds();

    /**
     * Get the value for the key 'theme.api.login.lockout.seconds' as {@link Integer}. <br>
     * The value is, e.g. 900 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeApiLoginLockoutSecondsAsInteger();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.max.entries'. <br>
     * The value is, e.g. 100000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeApiLoginRateLimitMaxEntries();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.max.entries' as {@link Integer}. <br>
     * The value is, e.g. 100000 <br>
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeApiLoginRateLimitMaxEntriesAsInteger();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.sweep.interval.seconds'. <br>
     * The value is, e.g. 300 <br>
     * comment: Interval at which idle rate-limit buckets are removed from memory; 0 or less means 300.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeApiLoginRateLimitSweepIntervalSeconds();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.sweep.interval.seconds' as {@link Integer}. <br>
     * The value is, e.g. 300 <br>
     * comment: Interval at which idle rate-limit buckets are removed from memory; 0 or less means 300.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeApiLoginRateLimitSweepIntervalSecondsAsInteger();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.idle.window.seconds'. <br>
     * The value is, e.g. 300 <br>
     * comment: Age at which a recorded attempt no longer keeps a bucket in memory; 1 to 59 are read as 60, 0 or less as 300.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getThemeApiLoginRateLimitIdleWindowSeconds();

    /**
     * Get the value for the key 'theme.api.login.rate.limit.idle.window.seconds' as {@link Integer}. <br>
     * The value is, e.g. 300 <br>
     * comment: Age at which a recorded attempt no longer keeps a bucket in memory; 1 to 59 are read as 60, 0 or less as 300.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getThemeApiLoginRateLimitIdleWindowSecondsAsInteger();

    /**
     * Get the value for the key 'api.chat.stream.keepalive.interval.ms'. <br>
     * The value is, e.g. 15000 <br>
     * comment: <br>
     * Interval between SSE keep-alive pings emitted by /api/v2/chat/stream. The<br>
     * ping is a comment-only line (": keepalive<br>
     * <br>
     * ") that does not affect the<br>
     * event stream but defeats intermediaries (nginx default proxy_read_timeout<br>
     * is 60s) that drop idle connections during long LLM phases. Set &lt;=0 to<br>
     * disable. Unit: milliseconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getApiChatStreamKeepaliveIntervalMs();

    /**
     * Get the value for the key 'api.chat.stream.keepalive.interval.ms' as {@link Integer}. <br>
     * The value is, e.g. 15000 <br>
     * comment: <br>
     * Interval between SSE keep-alive pings emitted by /api/v2/chat/stream. The<br>
     * ping is a comment-only line (": keepalive<br>
     * <br>
     * ") that does not affect the<br>
     * event stream but defeats intermediaries (nginx default proxy_read_timeout<br>
     * is 60s) that drop idle connections during long LLM phases. Set &lt;=0 to<br>
     * disable. Unit: milliseconds.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getApiChatStreamKeepaliveIntervalMsAsInteger();

    /**
     * Get the value for the key 'passkey.enabled'. <br>
     * The value is, e.g. false <br>
     * comment: <br>
     * [Experimental] Passkey (WebAuthn) login for local users. The feature is off by default. It also stays off when<br>
     * it is enabled but passkey.rp.id or passkey.origins is empty (a warning is logged once), so<br>
     * the relying party has to be named explicitly.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasskeyEnabled();

    /**
     * Is the property for the key 'passkey.enabled' true? <br>
     * The value is, e.g. false <br>
     * comment: <br>
     * [Experimental] Passkey (WebAuthn) login for local users. The feature is off by default. It also stays off when<br>
     * it is enabled but passkey.rp.id or passkey.origins is empty (a warning is logged once), so<br>
     * the relying party has to be named explicitly.
     * @return The determination, true or false. (if not found, exception but basically no way)
     */
    boolean isPasskeyEnabled();

    /**
     * Get the value for the key 'passkey.rp.id'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Relying party ID: the registrable domain the passkeys are bound to, e.g. example.com. A passkey<br>
     * works on this host and its subdomains only, and cannot be moved to another ID later.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasskeyRpId();

    /**
     * Get the value for the key 'passkey.rp.id' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Relying party ID: the registrable domain the passkeys are bound to, e.g. example.com. A passkey<br>
     * works on this host and its subdomains only, and cannot be moved to another ID later.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPasskeyRpIdAsInteger();

    /**
     * Get the value for the key 'passkey.rp.name'. <br>
     * The value is, e.g. Fess <br>
     * comment: Relying party name shown by the browser when a passkey is created.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasskeyRpName();

    /**
     * Get the value for the key 'passkey.origins'. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Origins (comma separated) a passkey ceremony is accepted from, e.g. https://fess.example.com.<br>
     * Each is an http or https origin with a host name; with none, or an entry that is not, the feature stays off.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     */
    String getPasskeyOrigins();

    /**
     * Get the value for the key 'passkey.origins' as {@link Integer}. <br>
     * The value is, e.g.  <br>
     * comment: <br>
     * Origins (comma separated) a passkey ceremony is accepted from, e.g. https://fess.example.com.<br>
     * Each is an http or https origin with a host name; with none, or an entry that is not, the feature stays off.
     * @return The value of found property. (NotNull: if not found, exception but basically no way)
     * @throws NumberFormatException When the property is not integer.
     */
    Integer getPasskeyOriginsAsInteger();

    /**
     * The simple implementation for configuration.
     * @author FreeGen
     */
    public static class SimpleImpl extends FessEnv.SimpleImpl implements FessConfig {

        /** The serial version UID for object serialization. (Default) */
        private static final long serialVersionUID = 1L;

        public String getDomainTitle() {
            return get(FessConfig.DOMAIN_TITLE);
        }

        public String getSearchEngineType() {
            return get(FessConfig.search_engine_TYPE);
        }

        public String getSearchEngineHttpUrl() {
            return get(FessConfig.search_engine_HTTP_URL);
        }

        public String getSearchEngineHttpSslCertificateAuthorities() {
            return get(FessConfig.search_engine_HTTP_SSL_certificate_authorities);
        }

        public Integer getSearchEngineHttpSslCertificateAuthoritiesAsInteger() {
            return getAsInteger(FessConfig.search_engine_HTTP_SSL_certificate_authorities);
        }

        public String getSearchEngineUsername() {
            return get(FessConfig.search_engine_USERNAME);
        }

        public Integer getSearchEngineUsernameAsInteger() {
            return getAsInteger(FessConfig.search_engine_USERNAME);
        }

        public String getSearchEnginePassword() {
            return get(FessConfig.search_engine_PASSWORD);
        }

        public Integer getSearchEnginePasswordAsInteger() {
            return getAsInteger(FessConfig.search_engine_PASSWORD);
        }

        public String getSearchEngineHeartbeatInterval() {
            return get(FessConfig.search_engine_heartbeat_interval);
        }

        public Integer getSearchEngineHeartbeatIntervalAsInteger() {
            return getAsInteger(FessConfig.search_engine_heartbeat_interval);
        }

        public String getSearchEngineHttpConnectionTimeout() {
            return get(FessConfig.search_engine_http_connection_timeout);
        }

        public Integer getSearchEngineHttpConnectionTimeoutAsInteger() {
            return getAsInteger(FessConfig.search_engine_http_connection_timeout);
        }

        public String getSearchEngineHttpSocketTimeout() {
            return get(FessConfig.search_engine_http_socket_timeout);
        }

        public Integer getSearchEngineHttpSocketTimeoutAsInteger() {
            return getAsInteger(FessConfig.search_engine_http_socket_timeout);
        }

        public String getAppCipherAlgorithm() {
            return get(FessConfig.APP_CIPHER_ALGORITHM);
        }

        public String getAppCipherKey() {
            return get(FessConfig.APP_CIPHER_KEY);
        }

        public String getAppDigestAlgorithm() {
            return get(FessConfig.APP_DIGEST_ALGORITHM);
        }

        public String getAppPasswordAlgorithm() {
            return get(FessConfig.APP_PASSWORD_ALGORITHM);
        }

        public String getAppPasswordBcryptCost() {
            return get(FessConfig.APP_PASSWORD_BCRYPT_COST);
        }

        public Integer getAppPasswordBcryptCostAsInteger() {
            return getAsInteger(FessConfig.APP_PASSWORD_BCRYPT_COST);
        }

        public String getAppPasswordUpgradeEnabled() {
            return get(FessConfig.APP_PASSWORD_UPGRADE_ENABLED);
        }

        public boolean isAppPasswordUpgradeEnabled() {
            return is(FessConfig.APP_PASSWORD_UPGRADE_ENABLED);
        }

        public String getAppEncryptPropertyPattern() {
            return get(FessConfig.APP_ENCRYPT_PROPERTY_PATTERN);
        }

        public String getAppLogSensitivePropertyPattern() {
            return get(FessConfig.APP_LOG_SENSITIVE_PROPERTY_PATTERN);
        }

        public String getAppExtensionNames() {
            return get(FessConfig.APP_EXTENSION_NAMES);
        }

        public Integer getAppExtensionNamesAsInteger() {
            return getAsInteger(FessConfig.APP_EXTENSION_NAMES);
        }

        public String getAppAuditLogFormat() {
            return get(FessConfig.APP_AUDIT_LOG_FORMAT);
        }

        public Integer getAppAuditLogFormatAsInteger() {
            return getAsInteger(FessConfig.APP_AUDIT_LOG_FORMAT);
        }

        public String getScriptAuditLogEnabled() {
            return get(FessConfig.SCRIPT_AUDIT_LOG_ENABLED);
        }

        public boolean isScriptAuditLogEnabled() {
            return is(FessConfig.SCRIPT_AUDIT_LOG_ENABLED);
        }

        public String getScriptAuditLogMaxLength() {
            return get(FessConfig.SCRIPT_AUDIT_LOG_MAX_LENGTH);
        }

        public Integer getScriptAuditLogMaxLengthAsInteger() {
            return getAsInteger(FessConfig.SCRIPT_AUDIT_LOG_MAX_LENGTH);
        }

        public String getJvmCrawlerOptions() {
            return get(FessConfig.JVM_CRAWLER_OPTIONS);
        }

        public String getJvmSuggestOptions() {
            return get(FessConfig.JVM_SUGGEST_OPTIONS);
        }

        public String getJvmChunkOptions() {
            return get(FessConfig.JVM_CHUNK_OPTIONS);
        }

        public String getJvmThumbnailOptions() {
            return get(FessConfig.JVM_THUMBNAIL_OPTIONS);
        }

        public String getJobSystemJobIds() {
            return get(FessConfig.JOB_SYSTEM_JOB_IDS);
        }

        public String getJobTemplateTitleWeb() {
            return get(FessConfig.JOB_TEMPLATE_TITLE_WEB);
        }

        public String getJobTemplateTitleFile() {
            return get(FessConfig.JOB_TEMPLATE_TITLE_FILE);
        }

        public String getJobTemplateTitleData() {
            return get(FessConfig.JOB_TEMPLATE_TITLE_DATA);
        }

        public String getJobTemplateScript() {
            return get(FessConfig.JOB_TEMPLATE_SCRIPT);
        }

        public String getJobMaxCrawlerProcesses() {
            return get(FessConfig.JOB_MAX_CRAWLER_PROCESSES);
        }

        public Integer getJobMaxCrawlerProcessesAsInteger() {
            return getAsInteger(FessConfig.JOB_MAX_CRAWLER_PROCESSES);
        }

        public String getJobDefaultScript() {
            return get(FessConfig.JOB_DEFAULT_SCRIPT);
        }

        public String getJobSystemPropertyFilterPattern() {
            return get(FessConfig.JOB_SYSTEM_PROPERTY_FILTER_PATTERN);
        }

        public Integer getJobSystemPropertyFilterPatternAsInteger() {
            return getAsInteger(FessConfig.JOB_SYSTEM_PROPERTY_FILTER_PATTERN);
        }

        public String getJobStopProcessesOnShutdown() {
            return get(FessConfig.JOB_STOP_PROCESSES_ON_SHUTDOWN);
        }

        public boolean isJobStopProcessesOnShutdown() {
            return is(FessConfig.JOB_STOP_PROCESSES_ON_SHUTDOWN);
        }

        public String getProcessors() {
            return get(FessConfig.PROCESSORS);
        }

        public Integer getProcessorsAsInteger() {
            return getAsInteger(FessConfig.PROCESSORS);
        }

        public String getJavaCommandPath() {
            return get(FessConfig.JAVA_COMMAND_PATH);
        }

        public String getPythonCommandPath() {
            return get(FessConfig.PYTHON_COMMAND_PATH);
        }

        public String getPathEncoding() {
            return get(FessConfig.PATH_ENCODING);
        }

        public String getUseOwnTmpDir() {
            return get(FessConfig.USE_OWN_TMP_DIR);
        }

        public boolean isUseOwnTmpDir() {
            return is(FessConfig.USE_OWN_TMP_DIR);
        }

        public String getMaxLogOutputLength() {
            return get(FessConfig.MAX_LOG_OUTPUT_LENGTH);
        }

        public Integer getMaxLogOutputLengthAsInteger() {
            return getAsInteger(FessConfig.MAX_LOG_OUTPUT_LENGTH);
        }

        public String getAdaptiveLoadControl() {
            return get(FessConfig.ADAPTIVE_LOAD_CONTROL);
        }

        public Integer getAdaptiveLoadControlAsInteger() {
            return getAsInteger(FessConfig.ADAPTIVE_LOAD_CONTROL);
        }

        public String getWebLoadControl() {
            return get(FessConfig.WEB_LOAD_CONTROL);
        }

        public Integer getWebLoadControlAsInteger() {
            return getAsInteger(FessConfig.WEB_LOAD_CONTROL);
        }

        public String getApiLoadControl() {
            return get(FessConfig.API_LOAD_CONTROL);
        }

        public Integer getApiLoadControlAsInteger() {
            return getAsInteger(FessConfig.API_LOAD_CONTROL);
        }

        public String getLoadControlMonitorInterval() {
            return get(FessConfig.LOAD_CONTROL_MONITOR_INTERVAL);
        }

        public Integer getLoadControlMonitorIntervalAsInteger() {
            return getAsInteger(FessConfig.LOAD_CONTROL_MONITOR_INTERVAL);
        }

        public String getSupportedLanguages() {
            return get(FessConfig.SUPPORTED_LANGUAGES);
        }

        public String getApiAccessTokenLength() {
            return get(FessConfig.API_ACCESS_TOKEN_LENGTH);
        }

        public Integer getApiAccessTokenLengthAsInteger() {
            return getAsInteger(FessConfig.API_ACCESS_TOKEN_LENGTH);
        }

        public String getApiAccessTokenRequestParameter() {
            return get(FessConfig.API_ACCESS_TOKEN_REQUEST_PARAMETER);
        }

        public Integer getApiAccessTokenRequestParameterAsInteger() {
            return getAsInteger(FessConfig.API_ACCESS_TOKEN_REQUEST_PARAMETER);
        }

        public String getApiAdminAccessPermissions() {
            return get(FessConfig.API_ADMIN_ACCESS_PERMISSIONS);
        }

        public String getApiSearchAcceptReferers() {
            return get(FessConfig.API_SEARCH_ACCEPT_REFERERS);
        }

        public Integer getApiSearchAcceptReferersAsInteger() {
            return getAsInteger(FessConfig.API_SEARCH_ACCEPT_REFERERS);
        }

        public String getApiSearchScroll() {
            return get(FessConfig.API_SEARCH_SCROLL);
        }

        public boolean isApiSearchScroll() {
            return is(FessConfig.API_SEARCH_SCROLL);
        }

        public String getApiSearchExport() {
            return get(FessConfig.API_SEARCH_EXPORT);
        }

        public boolean isApiSearchExport() {
            return is(FessConfig.API_SEARCH_EXPORT);
        }

        public String getApiSearchExportMaxSize() {
            return get(FessConfig.API_SEARCH_EXPORT_MAX_SIZE);
        }

        public Integer getApiSearchExportMaxSizeAsInteger() {
            return getAsInteger(FessConfig.API_SEARCH_EXPORT_MAX_SIZE);
        }

        public String getApiSearchExportFields() {
            return get(FessConfig.API_SEARCH_EXPORT_FIELDS);
        }

        public Integer getApiSearchExportFieldsAsInteger() {
            return getAsInteger(FessConfig.API_SEARCH_EXPORT_FIELDS);
        }

        public String getApiSearchExportRateLimitPerMinute() {
            return get(FessConfig.API_SEARCH_EXPORT_RATE_LIMIT_PER_MINUTE);
        }

        public Integer getApiSearchExportRateLimitPerMinuteAsInteger() {
            return getAsInteger(FessConfig.API_SEARCH_EXPORT_RATE_LIMIT_PER_MINUTE);
        }

        public String getApiSearchSimilar() {
            return get(FessConfig.API_SEARCH_SIMILAR);
        }

        public boolean isApiSearchSimilar() {
            return is(FessConfig.API_SEARCH_SIMILAR);
        }

        public String getApiSearchSimilarRateLimitPerMinute() {
            return get(FessConfig.API_SEARCH_SIMILAR_RATE_LIMIT_PER_MINUTE);
        }

        public Integer getApiSearchSimilarRateLimitPerMinuteAsInteger() {
            return getAsInteger(FessConfig.API_SEARCH_SIMILAR_RATE_LIMIT_PER_MINUTE);
        }

        public String getApiJsonResponseHeaders() {
            return get(FessConfig.API_JSON_RESPONSE_HEADERS);
        }

        public String getApiJsonResponseExceptionIncluded() {
            return get(FessConfig.API_JSON_RESPONSE_EXCEPTION_INCLUDED);
        }

        public boolean isApiJsonResponseExceptionIncluded() {
            return is(FessConfig.API_JSON_RESPONSE_EXCEPTION_INCLUDED);
        }

        public String getApiGsaResponseHeaders() {
            return get(FessConfig.API_GSA_RESPONSE_HEADERS);
        }

        public String getApiGsaResponseExceptionIncluded() {
            return get(FessConfig.API_GSA_RESPONSE_EXCEPTION_INCLUDED);
        }

        public boolean isApiGsaResponseExceptionIncluded() {
            return is(FessConfig.API_GSA_RESPONSE_EXCEPTION_INCLUDED);
        }

        public String getApiDashboardResponseHeaders() {
            return get(FessConfig.API_DASHBOARD_RESPONSE_HEADERS);
        }

        public String getApiCorsAllowOrigin() {
            return get(FessConfig.API_CORS_ALLOW_ORIGIN);
        }

        public String getApiCorsAllowMethods() {
            return get(FessConfig.API_CORS_ALLOW_METHODS);
        }

        public String getApiCorsMaxAge() {
            return get(FessConfig.API_CORS_MAX_AGE);
        }

        public Integer getApiCorsMaxAgeAsInteger() {
            return getAsInteger(FessConfig.API_CORS_MAX_AGE);
        }

        public String getApiCorsAllowHeaders() {
            return get(FessConfig.API_CORS_ALLOW_HEADERS);
        }

        public String getApiCorsAllowCredentials() {
            return get(FessConfig.API_CORS_ALLOW_CREDENTIALS);
        }

        public boolean isApiCorsAllowCredentials() {
            return is(FessConfig.API_CORS_ALLOW_CREDENTIALS);
        }

        public String getApiJsonpEnabled() {
            return get(FessConfig.API_JSONP_ENABLED);
        }

        public boolean isApiJsonpEnabled() {
            return is(FessConfig.API_JSONP_ENABLED);
        }

        public String getApiPingSearchEngineFields() {
            return get(FessConfig.API_PING_search_engine_FIELDS);
        }

        public String getRateLimitEnabled() {
            return get(FessConfig.RATE_LIMIT_ENABLED);
        }

        public boolean isRateLimitEnabled() {
            return is(FessConfig.RATE_LIMIT_ENABLED);
        }

        public String getRateLimitRequestsPerWindow() {
            return get(FessConfig.RATE_LIMIT_REQUESTS_PER_WINDOW);
        }

        public Integer getRateLimitRequestsPerWindowAsInteger() {
            return getAsInteger(FessConfig.RATE_LIMIT_REQUESTS_PER_WINDOW);
        }

        public String getRateLimitWindowMs() {
            return get(FessConfig.RATE_LIMIT_WINDOW_MS);
        }

        public Integer getRateLimitWindowMsAsInteger() {
            return getAsInteger(FessConfig.RATE_LIMIT_WINDOW_MS);
        }

        public String getRateLimitBlockDurationMs() {
            return get(FessConfig.RATE_LIMIT_BLOCK_DURATION_MS);
        }

        public Integer getRateLimitBlockDurationMsAsInteger() {
            return getAsInteger(FessConfig.RATE_LIMIT_BLOCK_DURATION_MS);
        }

        public String getRateLimitRetryAfterSeconds() {
            return get(FessConfig.RATE_LIMIT_RETRY_AFTER_SECONDS);
        }

        public Integer getRateLimitRetryAfterSecondsAsInteger() {
            return getAsInteger(FessConfig.RATE_LIMIT_RETRY_AFTER_SECONDS);
        }

        public String getRateLimitWhitelistIps() {
            return get(FessConfig.RATE_LIMIT_WHITELIST_IPS);
        }

        public String getRateLimitBlockedIps() {
            return get(FessConfig.RATE_LIMIT_BLOCKED_IPS);
        }

        public Integer getRateLimitBlockedIpsAsInteger() {
            return getAsInteger(FessConfig.RATE_LIMIT_BLOCKED_IPS);
        }

        public String getRateLimitTrustedProxies() {
            return get(FessConfig.RATE_LIMIT_TRUSTED_PROXIES);
        }

        public String getRateLimitCleanupInterval() {
            return get(FessConfig.RATE_LIMIT_CLEANUP_INTERVAL);
        }

        public Integer getRateLimitCleanupIntervalAsInteger() {
            return getAsInteger(FessConfig.RATE_LIMIT_CLEANUP_INTERVAL);
        }

        public String getRateLimitIpv6PrefixLength() {
            return get(FessConfig.RATE_LIMIT_IPV6_PREFIX_LENGTH);
        }

        public Integer getRateLimitIpv6PrefixLengthAsInteger() {
            return getAsInteger(FessConfig.RATE_LIMIT_IPV6_PREFIX_LENGTH);
        }

        public String getBotChallengeEnabled() {
            return get(FessConfig.BOT_CHALLENGE_ENABLED);
        }

        public boolean isBotChallengeEnabled() {
            return is(FessConfig.BOT_CHALLENGE_ENABLED);
        }

        public String getBotChallengeSecret() {
            return get(FessConfig.BOT_CHALLENGE_SECRET);
        }

        public String getBotChallengeTtlSeconds() {
            return get(FessConfig.BOT_CHALLENGE_TTL_SECONDS);
        }

        public Integer getBotChallengeTtlSecondsAsInteger() {
            return getAsInteger(FessConfig.BOT_CHALLENGE_TTL_SECONDS);
        }

        public String getBotChallengePowDifficultyBits() {
            return get(FessConfig.BOT_CHALLENGE_POW_DIFFICULTY_BITS);
        }

        public Integer getBotChallengePowDifficultyBitsAsInteger() {
            return getAsInteger(FessConfig.BOT_CHALLENGE_POW_DIFFICULTY_BITS);
        }

        public String getBotChallengePaths() {
            return get(FessConfig.BOT_CHALLENGE_PATHS);
        }

        public String getBotChallengeExemptIps() {
            return get(FessConfig.BOT_CHALLENGE_EXEMPT_IPS);
        }

        public String getBotChallengeExemptUserAgents() {
            return get(FessConfig.BOT_CHALLENGE_EXEMPT_USER_AGENTS);
        }

        public String getVirtualHostHeaders() {
            return get(FessConfig.VIRTUAL_HOST_HEADERS);
        }

        public Integer getVirtualHostHeadersAsInteger() {
            return getAsInteger(FessConfig.VIRTUAL_HOST_HEADERS);
        }

        public String getHttpProxyHost() {
            return get(FessConfig.HTTP_PROXY_HOST);
        }

        public Integer getHttpProxyHostAsInteger() {
            return getAsInteger(FessConfig.HTTP_PROXY_HOST);
        }

        public String getHttpProxyPort() {
            return get(FessConfig.HTTP_PROXY_PORT);
        }

        public Integer getHttpProxyPortAsInteger() {
            return getAsInteger(FessConfig.HTTP_PROXY_PORT);
        }

        public String getHttpProxyUsername() {
            return get(FessConfig.HTTP_PROXY_USERNAME);
        }

        public Integer getHttpProxyUsernameAsInteger() {
            return getAsInteger(FessConfig.HTTP_PROXY_USERNAME);
        }

        public String getHttpProxyPassword() {
            return get(FessConfig.HTTP_PROXY_PASSWORD);
        }

        public Integer getHttpProxyPasswordAsInteger() {
            return getAsInteger(FessConfig.HTTP_PROXY_PASSWORD);
        }

        public String getHttpFileuploadMaxSize() {
            return get(FessConfig.HTTP_FILEUPLOAD_MAX_SIZE);
        }

        public Integer getHttpFileuploadMaxSizeAsInteger() {
            return getAsInteger(FessConfig.HTTP_FILEUPLOAD_MAX_SIZE);
        }

        public String getHttpFileuploadThresholdSize() {
            return get(FessConfig.HTTP_FILEUPLOAD_THRESHOLD_SIZE);
        }

        public Integer getHttpFileuploadThresholdSizeAsInteger() {
            return getAsInteger(FessConfig.HTTP_FILEUPLOAD_THRESHOLD_SIZE);
        }

        public String getHttpFileuploadMaxFileCount() {
            return get(FessConfig.HTTP_FILEUPLOAD_MAX_FILE_COUNT);
        }

        public Integer getHttpFileuploadMaxFileCountAsInteger() {
            return getAsInteger(FessConfig.HTTP_FILEUPLOAD_MAX_FILE_COUNT);
        }

        public String getCrawlerHttpThreadPoolSize() {
            return get(FessConfig.CRAWLER_HTTP_thread_pool_SIZE);
        }

        public Integer getCrawlerHttpThreadPoolSizeAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_HTTP_thread_pool_SIZE);
        }

        public String getCrawlerDataSerializer() {
            return get(FessConfig.CRAWLER_DATA_SERIALIZER);
        }

        public String getCrawlerDataMaxBytes() {
            return get(FessConfig.CRAWLER_DATA_MAX_BYTES);
        }

        public Integer getCrawlerDataMaxBytesAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DATA_MAX_BYTES);
        }

        public String getCrawlerDocumentMaxContentLength() {
            return get(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH);
        }

        public Integer getCrawlerDocumentMaxContentLengthAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH);
        }

        public String getCrawlerDocumentMaxContentLengthMimetypes() {
            return get(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH_MIMETYPES);
        }

        public Integer getCrawlerDocumentMaxContentLengthMimetypesAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH_MIMETYPES);
        }

        public String getCrawlerDocumentMaxSiteLength() {
            return get(FessConfig.CRAWLER_DOCUMENT_MAX_SITE_LENGTH);
        }

        public Integer getCrawlerDocumentMaxSiteLengthAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_MAX_SITE_LENGTH);
        }

        public String getCrawlerDocumentSiteEncoding() {
            return get(FessConfig.CRAWLER_DOCUMENT_SITE_ENCODING);
        }

        public String getCrawlerDocumentUnknownHostname() {
            return get(FessConfig.CRAWLER_DOCUMENT_UNKNOWN_HOSTNAME);
        }

        public String getCrawlerDocumentUseSiteEncodingOnEnglish() {
            return get(FessConfig.CRAWLER_DOCUMENT_USE_SITE_ENCODING_ON_ENGLISH);
        }

        public boolean isCrawlerDocumentUseSiteEncodingOnEnglish() {
            return is(FessConfig.CRAWLER_DOCUMENT_USE_SITE_ENCODING_ON_ENGLISH);
        }

        public String getCrawlerDocumentAppendData() {
            return get(FessConfig.CRAWLER_DOCUMENT_APPEND_DATA);
        }

        public boolean isCrawlerDocumentAppendData() {
            return is(FessConfig.CRAWLER_DOCUMENT_APPEND_DATA);
        }

        public String getCrawlerDocumentAppendFilename() {
            return get(FessConfig.CRAWLER_DOCUMENT_APPEND_FILENAME);
        }

        public boolean isCrawlerDocumentAppendFilename() {
            return is(FessConfig.CRAWLER_DOCUMENT_APPEND_FILENAME);
        }

        public String getCrawlerDocumentMaxAlphanumTermSize() {
            return get(FessConfig.CRAWLER_DOCUMENT_MAX_ALPHANUM_TERM_SIZE);
        }

        public Integer getCrawlerDocumentMaxAlphanumTermSizeAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_MAX_ALPHANUM_TERM_SIZE);
        }

        public String getCrawlerDocumentMaxSymbolTermSize() {
            return get(FessConfig.CRAWLER_DOCUMENT_MAX_SYMBOL_TERM_SIZE);
        }

        public Integer getCrawlerDocumentMaxSymbolTermSizeAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_MAX_SYMBOL_TERM_SIZE);
        }

        public String getCrawlerDocumentDuplicateTermRemoved() {
            return get(FessConfig.CRAWLER_DOCUMENT_DUPLICATE_TERM_REMOVED);
        }

        public boolean isCrawlerDocumentDuplicateTermRemoved() {
            return is(FessConfig.CRAWLER_DOCUMENT_DUPLICATE_TERM_REMOVED);
        }

        public String getCrawlerDocumentSpaceChars() {
            return get(FessConfig.CRAWLER_DOCUMENT_SPACE_CHARS);
        }

        public String getCrawlerDocumentFullstopChars() {
            return get(FessConfig.CRAWLER_DOCUMENT_FULLSTOP_CHARS);
        }

        public String getCrawlerCrawlingDataEncoding() {
            return get(FessConfig.CRAWLER_CRAWLING_DATA_ENCODING);
        }

        public String getCrawlerWebProtocols() {
            return get(FessConfig.CRAWLER_WEB_PROTOCOLS);
        }

        public String getCrawlerFileProtocols() {
            return get(FessConfig.CRAWLER_FILE_PROTOCOLS);
        }

        public String getCrawlerDataEnvParamKeyPattern() {
            return get(FessConfig.CRAWLER_DATA_ENV_PARAM_KEY_PATTERN);
        }

        public String getCrawlerIgnoreRobotsTxt() {
            return get(FessConfig.CRAWLER_IGNORE_ROBOTS_TXT);
        }

        public boolean isCrawlerIgnoreRobotsTxt() {
            return is(FessConfig.CRAWLER_IGNORE_ROBOTS_TXT);
        }

        public String getCrawlerIgnoreRobotsTags() {
            return get(FessConfig.CRAWLER_IGNORE_ROBOTS_TAGS);
        }

        public boolean isCrawlerIgnoreRobotsTags() {
            return is(FessConfig.CRAWLER_IGNORE_ROBOTS_TAGS);
        }

        public String getCrawlerIgnoreContentException() {
            return get(FessConfig.CRAWLER_IGNORE_CONTENT_EXCEPTION);
        }

        public boolean isCrawlerIgnoreContentException() {
            return is(FessConfig.CRAWLER_IGNORE_CONTENT_EXCEPTION);
        }

        public String getCrawlerIgnoreMaxContentLengthException() {
            return get(FessConfig.CRAWLER_IGNORE_MAX_CONTENT_LENGTH_EXCEPTION);
        }

        public boolean isCrawlerIgnoreMaxContentLengthException() {
            return is(FessConfig.CRAWLER_IGNORE_MAX_CONTENT_LENGTH_EXCEPTION);
        }

        public String getCrawlerIgnoreZipBombException() {
            return get(FessConfig.CRAWLER_IGNORE_ZIP_BOMB_EXCEPTION);
        }

        public boolean isCrawlerIgnoreZipBombException() {
            return is(FessConfig.CRAWLER_IGNORE_ZIP_BOMB_EXCEPTION);
        }

        public String getCrawlerDocumentTikaMaxCompressionRatio() {
            return get(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_COMPRESSION_RATIO);
        }

        public Integer getCrawlerDocumentTikaMaxCompressionRatioAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_COMPRESSION_RATIO);
        }

        public String getCrawlerDocumentTikaMaxUncompressionSize() {
            return get(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_UNCOMPRESSION_SIZE);
        }

        public Integer getCrawlerDocumentTikaMaxUncompressionSizeAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_UNCOMPRESSION_SIZE);
        }

        public String getCrawlerDocumentTikaMaxTextBytes() {
            return get(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_TEXT_BYTES);
        }

        public Integer getCrawlerDocumentTikaMaxTextBytesAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_TEXT_BYTES);
        }

        public String getCrawlerFailureUrlStatusCodes() {
            return get(FessConfig.CRAWLER_FAILURE_URL_STATUS_CODES);
        }

        public Integer getCrawlerFailureUrlStatusCodesAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_FAILURE_URL_STATUS_CODES);
        }

        public String getCrawlerSystemMonitorInterval() {
            return get(FessConfig.CRAWLER_SYSTEM_MONITOR_INTERVAL);
        }

        public Integer getCrawlerSystemMonitorIntervalAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_SYSTEM_MONITOR_INTERVAL);
        }

        public String getCrawlerProgressInterval() {
            return get(FessConfig.CRAWLER_PROGRESS_INTERVAL);
        }

        public Integer getCrawlerProgressIntervalAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_PROGRESS_INTERVAL);
        }

        public String getCrawlerHotthreadIgnoreIdleThreads() {
            return get(FessConfig.CRAWLER_HOTTHREAD_ignore_idle_threads);
        }

        public boolean isCrawlerHotthreadIgnoreIdleThreads() {
            return is(FessConfig.CRAWLER_HOTTHREAD_ignore_idle_threads);
        }

        public String getCrawlerHotthreadInterval() {
            return get(FessConfig.CRAWLER_HOTTHREAD_INTERVAL);
        }

        public String getCrawlerHotthreadSnapshots() {
            return get(FessConfig.CRAWLER_HOTTHREAD_SNAPSHOTS);
        }

        public Integer getCrawlerHotthreadSnapshotsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_HOTTHREAD_SNAPSHOTS);
        }

        public String getCrawlerHotthreadThreads() {
            return get(FessConfig.CRAWLER_HOTTHREAD_THREADS);
        }

        public Integer getCrawlerHotthreadThreadsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_HOTTHREAD_THREADS);
        }

        public String getCrawlerHotthreadTimeout() {
            return get(FessConfig.CRAWLER_HOTTHREAD_TIMEOUT);
        }

        public String getCrawlerHotthreadType() {
            return get(FessConfig.CRAWLER_HOTTHREAD_TYPE);
        }

        public String getCrawlerMetadataContentExcludes() {
            return get(FessConfig.CRAWLER_METADATA_CONTENT_EXCLUDES);
        }

        public String getCrawlerMetadataContentImageIncludes() {
            return get(FessConfig.CRAWLER_METADATA_CONTENT_IMAGE_INCLUDES);
        }

        public String getCrawlerMetadataNameMapping() {
            return get(FessConfig.CRAWLER_METADATA_NAME_MAPPING);
        }

        public String getCrawlerDocumentHtmlContentXpath() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_CONTENT_XPATH);
        }

        public String getCrawlerDocumentHtmlLangXpath() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_LANG_XPATH);
        }

        public String getCrawlerDocumentHtmlDigestXpath() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_DIGEST_XPATH);
        }

        public String getCrawlerDocumentHtmlCanonicalXpath() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_CANONICAL_XPATH);
        }

        public String getCrawlerDocumentHtmlPrunedTags() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_PRUNED_TAGS);
        }

        public String getCrawlerDocumentHtmlMaxDigestLength() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_MAX_DIGEST_LENGTH);
        }

        public Integer getCrawlerDocumentHtmlMaxDigestLengthAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_HTML_MAX_DIGEST_LENGTH);
        }

        public String getCrawlerDocumentHtmlDefaultLang() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_LANG);
        }

        public Integer getCrawlerDocumentHtmlDefaultLangAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_LANG);
        }

        public String getCrawlerDocumentHtmlDefaultIncludeIndexPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_INDEX_PATTERNS);
        }

        public Integer getCrawlerDocumentHtmlDefaultIncludeIndexPatternsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_INDEX_PATTERNS);
        }

        public String getCrawlerDocumentHtmlDefaultExcludeIndexPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_EXCLUDE_INDEX_PATTERNS);
        }

        public String getCrawlerDocumentHtmlDefaultIncludeSearchPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_SEARCH_PATTERNS);
        }

        public Integer getCrawlerDocumentHtmlDefaultIncludeSearchPatternsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_SEARCH_PATTERNS);
        }

        public String getCrawlerDocumentHtmlDefaultExcludeSearchPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_EXCLUDE_SEARCH_PATTERNS);
        }

        public Integer getCrawlerDocumentHtmlDefaultExcludeSearchPatternsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_EXCLUDE_SEARCH_PATTERNS);
        }

        public String getCrawlerDocumentFileNameEncoding() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_NAME_ENCODING);
        }

        public Integer getCrawlerDocumentFileNameEncodingAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_NAME_ENCODING);
        }

        public String getCrawlerDocumentFileNoTitleLabel() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_NO_TITLE_LABEL);
        }

        public String getCrawlerDocumentFileIgnoreEmptyContent() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_IGNORE_EMPTY_CONTENT);
        }

        public boolean isCrawlerDocumentFileIgnoreEmptyContent() {
            return is(FessConfig.CRAWLER_DOCUMENT_FILE_IGNORE_EMPTY_CONTENT);
        }

        public String getCrawlerDocumentFileMaxTitleLength() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_MAX_TITLE_LENGTH);
        }

        public Integer getCrawlerDocumentFileMaxTitleLengthAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_MAX_TITLE_LENGTH);
        }

        public String getCrawlerDocumentFileMaxDigestLength() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_MAX_DIGEST_LENGTH);
        }

        public Integer getCrawlerDocumentFileMaxDigestLengthAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_MAX_DIGEST_LENGTH);
        }

        public String getCrawlerDocumentFileAppendMetaContent() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_APPEND_META_CONTENT);
        }

        public boolean isCrawlerDocumentFileAppendMetaContent() {
            return is(FessConfig.CRAWLER_DOCUMENT_FILE_APPEND_META_CONTENT);
        }

        public String getCrawlerDocumentFileAppendBodyContent() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_APPEND_BODY_CONTENT);
        }

        public boolean isCrawlerDocumentFileAppendBodyContent() {
            return is(FessConfig.CRAWLER_DOCUMENT_FILE_APPEND_BODY_CONTENT);
        }

        public String getCrawlerDocumentFileDefaultLang() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_LANG);
        }

        public Integer getCrawlerDocumentFileDefaultLangAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_LANG);
        }

        public String getCrawlerDocumentFileDefaultIncludeIndexPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_INDEX_PATTERNS);
        }

        public Integer getCrawlerDocumentFileDefaultIncludeIndexPatternsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_INDEX_PATTERNS);
        }

        public String getCrawlerDocumentFileDefaultExcludeIndexPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_INDEX_PATTERNS);
        }

        public Integer getCrawlerDocumentFileDefaultExcludeIndexPatternsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_INDEX_PATTERNS);
        }

        public String getCrawlerDocumentFileDefaultIncludeSearchPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_SEARCH_PATTERNS);
        }

        public Integer getCrawlerDocumentFileDefaultIncludeSearchPatternsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_SEARCH_PATTERNS);
        }

        public String getCrawlerDocumentFileDefaultExcludeSearchPatterns() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_SEARCH_PATTERNS);
        }

        public Integer getCrawlerDocumentFileDefaultExcludeSearchPatternsAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_SEARCH_PATTERNS);
        }

        public String getCrawlerDocumentFileOwnerEnabled() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_OWNER_ENABLED);
        }

        public boolean isCrawlerDocumentFileOwnerEnabled() {
            return is(FessConfig.CRAWLER_DOCUMENT_FILE_OWNER_ENABLED);
        }

        public String getCrawlerDocumentFileLastModifierEnabled() {
            return get(FessConfig.CRAWLER_DOCUMENT_FILE_LAST_MODIFIER_ENABLED);
        }

        public boolean isCrawlerDocumentFileLastModifierEnabled() {
            return is(FessConfig.CRAWLER_DOCUMENT_FILE_LAST_MODIFIER_ENABLED);
        }

        public String getCrawlerDocumentCacheEnabled() {
            return get(FessConfig.CRAWLER_DOCUMENT_CACHE_ENABLED);
        }

        public boolean isCrawlerDocumentCacheEnabled() {
            return is(FessConfig.CRAWLER_DOCUMENT_CACHE_ENABLED);
        }

        public String getCrawlerDocumentCacheMaxSize() {
            return get(FessConfig.CRAWLER_DOCUMENT_CACHE_MAX_SIZE);
        }

        public Integer getCrawlerDocumentCacheMaxSizeAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_CACHE_MAX_SIZE);
        }

        public String getCrawlerDocumentCacheSupportedMimetypes() {
            return get(FessConfig.CRAWLER_DOCUMENT_CACHE_SUPPORTED_MIMETYPES);
        }

        public String getCrawlerDocumentCacheHtmlMimetypes() {
            return get(FessConfig.CRAWLER_DOCUMENT_CACHE_HTML_MIMETYPES);
        }

        public String getCrawlerDocumentMimetypeExtensionOverrides() {
            return get(FessConfig.CRAWLER_DOCUMENT_MIMETYPE_EXTENSION_OVERRIDES);
        }

        public Integer getCrawlerDocumentMimetypeExtensionOverridesAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_MIMETYPE_EXTENSION_OVERRIDES);
        }

        public String getCrawlerDocumentOcrEnabled() {
            return get(FessConfig.CRAWLER_DOCUMENT_OCR_ENABLED);
        }

        public boolean isCrawlerDocumentOcrEnabled() {
            return is(FessConfig.CRAWLER_DOCUMENT_OCR_ENABLED);
        }

        public String getCrawlerDocumentOcrLanguage() {
            return get(FessConfig.CRAWLER_DOCUMENT_OCR_LANGUAGE);
        }

        public String getCrawlerDocumentOcrTimeout() {
            return get(FessConfig.CRAWLER_DOCUMENT_OCR_TIMEOUT);
        }

        public Integer getCrawlerDocumentOcrTimeoutAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_OCR_TIMEOUT);
        }

        public String getCrawlerDocumentOcrPdfMaxSize() {
            return get(FessConfig.CRAWLER_DOCUMENT_OCR_PDF_MAX_SIZE);
        }

        public Integer getCrawlerDocumentOcrPdfMaxSizeAsInteger() {
            return getAsInteger(FessConfig.CRAWLER_DOCUMENT_OCR_PDF_MAX_SIZE);
        }

        public String getIndexerThreadDumpEnabled() {
            return get(FessConfig.INDEXER_THREAD_DUMP_ENABLED);
        }

        public boolean isIndexerThreadDumpEnabled() {
            return is(FessConfig.INDEXER_THREAD_DUMP_ENABLED);
        }

        public String getIndexerUnprocessedDocumentSize() {
            return get(FessConfig.INDEXER_UNPROCESSED_DOCUMENT_SIZE);
        }

        public Integer getIndexerUnprocessedDocumentSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_UNPROCESSED_DOCUMENT_SIZE);
        }

        public String getIndexerClickCountEnabled() {
            return get(FessConfig.INDEXER_CLICK_COUNT_ENABLED);
        }

        public boolean isIndexerClickCountEnabled() {
            return is(FessConfig.INDEXER_CLICK_COUNT_ENABLED);
        }

        public String getIndexerFavoriteCountEnabled() {
            return get(FessConfig.INDEXER_FAVORITE_COUNT_ENABLED);
        }

        public boolean isIndexerFavoriteCountEnabled() {
            return is(FessConfig.INDEXER_FAVORITE_COUNT_ENABLED);
        }

        public String getIndexerWebfsCommitMarginTime() {
            return get(FessConfig.INDEXER_WEBFS_COMMIT_MARGIN_TIME);
        }

        public Integer getIndexerWebfsCommitMarginTimeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_WEBFS_COMMIT_MARGIN_TIME);
        }

        public String getIndexerWebfsMaxEmptyListCount() {
            return get(FessConfig.INDEXER_WEBFS_MAX_EMPTY_LIST_COUNT);
        }

        public Integer getIndexerWebfsMaxEmptyListCountAsInteger() {
            return getAsInteger(FessConfig.INDEXER_WEBFS_MAX_EMPTY_LIST_COUNT);
        }

        public String getIndexerWebfsUpdateInterval() {
            return get(FessConfig.INDEXER_WEBFS_UPDATE_INTERVAL);
        }

        public Integer getIndexerWebfsUpdateIntervalAsInteger() {
            return getAsInteger(FessConfig.INDEXER_WEBFS_UPDATE_INTERVAL);
        }

        public String getIndexerWebfsMaxDocumentCacheSize() {
            return get(FessConfig.INDEXER_WEBFS_MAX_DOCUMENT_CACHE_SIZE);
        }

        public Integer getIndexerWebfsMaxDocumentCacheSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_WEBFS_MAX_DOCUMENT_CACHE_SIZE);
        }

        public String getIndexerWebfsMaxDocumentRequestSize() {
            return get(FessConfig.INDEXER_WEBFS_MAX_DOCUMENT_REQUEST_SIZE);
        }

        public Integer getIndexerWebfsMaxDocumentRequestSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_WEBFS_MAX_DOCUMENT_REQUEST_SIZE);
        }

        public String getIndexerDataMaxDocumentCacheSize() {
            return get(FessConfig.INDEXER_DATA_MAX_DOCUMENT_CACHE_SIZE);
        }

        public Integer getIndexerDataMaxDocumentCacheSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_DATA_MAX_DOCUMENT_CACHE_SIZE);
        }

        public String getIndexerDataMaxDocumentRequestSize() {
            return get(FessConfig.INDEXER_DATA_MAX_DOCUMENT_REQUEST_SIZE);
        }

        public Integer getIndexerDataMaxDocumentRequestSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_DATA_MAX_DOCUMENT_REQUEST_SIZE);
        }

        public String getIndexerDataMaxDeleteCacheSize() {
            return get(FessConfig.INDEXER_DATA_MAX_DELETE_CACHE_SIZE);
        }

        public Integer getIndexerDataMaxDeleteCacheSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_DATA_MAX_DELETE_CACHE_SIZE);
        }

        public String getIndexerDataMaxRedirectCount() {
            return get(FessConfig.INDEXER_DATA_MAX_REDIRECT_COUNT);
        }

        public Integer getIndexerDataMaxRedirectCountAsInteger() {
            return getAsInteger(FessConfig.INDEXER_DATA_MAX_REDIRECT_COUNT);
        }

        public String getIndexerLanguageFields() {
            return get(FessConfig.INDEXER_LANGUAGE_FIELDS);
        }

        public String getIndexerLanguageDetectLength() {
            return get(FessConfig.INDEXER_LANGUAGE_DETECT_LENGTH);
        }

        public Integer getIndexerLanguageDetectLengthAsInteger() {
            return getAsInteger(FessConfig.INDEXER_LANGUAGE_DETECT_LENGTH);
        }

        public String getIndexerMaxResultWindowSize() {
            return get(FessConfig.INDEXER_MAX_RESULT_WINDOW_SIZE);
        }

        public Integer getIndexerMaxResultWindowSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_MAX_RESULT_WINDOW_SIZE);
        }

        public String getIndexerMaxSearchDocSize() {
            return get(FessConfig.INDEXER_MAX_SEARCH_DOC_SIZE);
        }

        public Integer getIndexerMaxSearchDocSizeAsInteger() {
            return getAsInteger(FessConfig.INDEXER_MAX_SEARCH_DOC_SIZE);
        }

        public String getIndexCodec() {
            return get(FessConfig.INDEX_CODEC);
        }

        public String getIndexNumberOfShards() {
            return get(FessConfig.INDEX_number_of_shards);
        }

        public Integer getIndexNumberOfShardsAsInteger() {
            return getAsInteger(FessConfig.INDEX_number_of_shards);
        }

        public String getIndexAutoExpandReplicas() {
            return get(FessConfig.INDEX_auto_expand_replicas);
        }

        public String getIndexIdDigestAlgorithm() {
            return get(FessConfig.INDEX_ID_DIGEST_ALGORITHM);
        }

        public String getIndexUserInitialPassword() {
            return get(FessConfig.INDEX_USER_initial_password);
        }

        public String getIndexFieldFavoriteCount() {
            return get(FessConfig.INDEX_FIELD_favorite_count);
        }

        public String getIndexFieldClickCount() {
            return get(FessConfig.INDEX_FIELD_click_count);
        }

        public String getIndexFieldConfigId() {
            return get(FessConfig.INDEX_FIELD_config_id);
        }

        public String getIndexFieldExpires() {
            return get(FessConfig.INDEX_FIELD_EXPIRES);
        }

        public String getIndexFieldUrl() {
            return get(FessConfig.INDEX_FIELD_URL);
        }

        public String getIndexFieldDocId() {
            return get(FessConfig.INDEX_FIELD_doc_id);
        }

        public String getIndexFieldId() {
            return get(FessConfig.INDEX_FIELD_ID);
        }

        public String getIndexFieldVersion() {
            return get(FessConfig.INDEX_FIELD_VERSION);
        }

        public String getIndexFieldSeqNo() {
            return get(FessConfig.INDEX_FIELD_seq_no);
        }

        public String getIndexFieldPrimaryTerm() {
            return get(FessConfig.INDEX_FIELD_primary_term);
        }

        public String getIndexFieldLang() {
            return get(FessConfig.INDEX_FIELD_LANG);
        }

        public String getIndexFieldHasCache() {
            return get(FessConfig.INDEX_FIELD_has_cache);
        }

        public String getIndexFieldLastModified() {
            return get(FessConfig.INDEX_FIELD_last_modified);
        }

        public String getIndexFieldEtag() {
            return get(FessConfig.INDEX_FIELD_ETAG);
        }

        public String getIndexFieldOwner() {
            return get(FessConfig.INDEX_FIELD_OWNER);
        }

        public String getIndexFieldLastModifier() {
            return get(FessConfig.INDEX_FIELD_last_modifier);
        }

        public String getIndexFieldAnchor() {
            return get(FessConfig.INDEX_FIELD_ANCHOR);
        }

        public String getIndexFieldSegment() {
            return get(FessConfig.INDEX_FIELD_SEGMENT);
        }

        public String getIndexFieldRole() {
            return get(FessConfig.INDEX_FIELD_ROLE);
        }

        public String getIndexFieldBoost() {
            return get(FessConfig.INDEX_FIELD_BOOST);
        }

        public String getIndexFieldCreated() {
            return get(FessConfig.INDEX_FIELD_CREATED);
        }

        public String getIndexFieldTimestamp() {
            return get(FessConfig.INDEX_FIELD_TIMESTAMP);
        }

        public String getIndexFieldLabel() {
            return get(FessConfig.INDEX_FIELD_LABEL);
        }

        public String getIndexFieldTag() {
            return get(FessConfig.INDEX_FIELD_TAG);
        }

        public String getIndexFieldMimetype() {
            return get(FessConfig.INDEX_FIELD_MIMETYPE);
        }

        public String getIndexFieldParentId() {
            return get(FessConfig.INDEX_FIELD_parent_id);
        }

        public String getIndexFieldImportantContent() {
            return get(FessConfig.INDEX_FIELD_important_content);
        }

        public String getIndexFieldContent() {
            return get(FessConfig.INDEX_FIELD_CONTENT);
        }

        public String getIndexFieldContentMinhashBits() {
            return get(FessConfig.INDEX_FIELD_content_minhash_bits);
        }

        public String getIndexFieldCache() {
            return get(FessConfig.INDEX_FIELD_CACHE);
        }

        public String getIndexFieldDigest() {
            return get(FessConfig.INDEX_FIELD_DIGEST);
        }

        public String getIndexFieldTitle() {
            return get(FessConfig.INDEX_FIELD_TITLE);
        }

        public String getIndexFieldHost() {
            return get(FessConfig.INDEX_FIELD_HOST);
        }

        public String getIndexFieldSite() {
            return get(FessConfig.INDEX_FIELD_SITE);
        }

        public String getIndexFieldContentLength() {
            return get(FessConfig.INDEX_FIELD_content_length);
        }

        public String getIndexFieldFiletype() {
            return get(FessConfig.INDEX_FIELD_FILETYPE);
        }

        public String getIndexFieldFilename() {
            return get(FessConfig.INDEX_FIELD_FILENAME);
        }

        public String getIndexFieldThumbnail() {
            return get(FessConfig.INDEX_FIELD_THUMBNAIL);
        }

        public String getIndexFieldVirtualHost() {
            return get(FessConfig.INDEX_FIELD_virtual_host);
        }

        public String getResponseFieldContentTitle() {
            return get(FessConfig.RESPONSE_FIELD_content_title);
        }

        public String getResponseFieldContentDescription() {
            return get(FessConfig.RESPONSE_FIELD_content_description);
        }

        public String getResponseFieldUrlLink() {
            return get(FessConfig.RESPONSE_FIELD_url_link);
        }

        public String getResponseFieldSitePath() {
            return get(FessConfig.RESPONSE_FIELD_site_path);
        }

        public String getResponseMaxTitleLength() {
            return get(FessConfig.RESPONSE_MAX_TITLE_LENGTH);
        }

        public Integer getResponseMaxTitleLengthAsInteger() {
            return getAsInteger(FessConfig.RESPONSE_MAX_TITLE_LENGTH);
        }

        public String getResponseMaxSitePathLength() {
            return get(FessConfig.RESPONSE_MAX_SITE_PATH_LENGTH);
        }

        public Integer getResponseMaxSitePathLengthAsInteger() {
            return getAsInteger(FessConfig.RESPONSE_MAX_SITE_PATH_LENGTH);
        }

        public String getResponseHighlightContentTitleEnabled() {
            return get(FessConfig.RESPONSE_HIGHLIGHT_content_title_ENABLED);
        }

        public boolean isResponseHighlightContentTitleEnabled() {
            return is(FessConfig.RESPONSE_HIGHLIGHT_content_title_ENABLED);
        }

        public String getResponseInlineMimetypes() {
            return get(FessConfig.RESPONSE_INLINE_MIMETYPES);
        }

        public String getResponseHeaders() {
            return get(FessConfig.RESPONSE_HEADERS);
        }

        public String getIndexDocumentSearchIndex() {
            return get(FessConfig.INDEX_DOCUMENT_SEARCH_INDEX);
        }

        public String getIndexDocumentUpdateIndex() {
            return get(FessConfig.INDEX_DOCUMENT_UPDATE_INDEX);
        }

        public String getIndexDocumentSuggestIndex() {
            return get(FessConfig.INDEX_DOCUMENT_SUGGEST_INDEX);
        }

        public String getIndexDocumentCrawlerIndex() {
            return get(FessConfig.INDEX_DOCUMENT_CRAWLER_INDEX);
        }

        public String getIndexDocumentCrawlerQueueNumberOfShards() {
            return get(FessConfig.INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_shards);
        }

        public Integer getIndexDocumentCrawlerQueueNumberOfShardsAsInteger() {
            return getAsInteger(FessConfig.INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_shards);
        }

        public String getIndexDocumentCrawlerDataNumberOfShards() {
            return get(FessConfig.INDEX_DOCUMENT_CRAWLER_DATA_number_of_shards);
        }

        public Integer getIndexDocumentCrawlerDataNumberOfShardsAsInteger() {
            return getAsInteger(FessConfig.INDEX_DOCUMENT_CRAWLER_DATA_number_of_shards);
        }

        public String getIndexDocumentCrawlerFilterNumberOfShards() {
            return get(FessConfig.INDEX_DOCUMENT_CRAWLER_FILTER_number_of_shards);
        }

        public Integer getIndexDocumentCrawlerFilterNumberOfShardsAsInteger() {
            return getAsInteger(FessConfig.INDEX_DOCUMENT_CRAWLER_FILTER_number_of_shards);
        }

        public String getIndexDocumentCrawlerQueueNumberOfReplicas() {
            return get(FessConfig.INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_replicas);
        }

        public Integer getIndexDocumentCrawlerQueueNumberOfReplicasAsInteger() {
            return getAsInteger(FessConfig.INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_replicas);
        }

        public String getIndexDocumentCrawlerDataNumberOfReplicas() {
            return get(FessConfig.INDEX_DOCUMENT_CRAWLER_DATA_number_of_replicas);
        }

        public Integer getIndexDocumentCrawlerDataNumberOfReplicasAsInteger() {
            return getAsInteger(FessConfig.INDEX_DOCUMENT_CRAWLER_DATA_number_of_replicas);
        }

        public String getIndexDocumentCrawlerFilterNumberOfReplicas() {
            return get(FessConfig.INDEX_DOCUMENT_CRAWLER_FILTER_number_of_replicas);
        }

        public Integer getIndexDocumentCrawlerFilterNumberOfReplicasAsInteger() {
            return getAsInteger(FessConfig.INDEX_DOCUMENT_CRAWLER_FILTER_number_of_replicas);
        }

        public String getIndexConfigIndex() {
            return get(FessConfig.INDEX_CONFIG_INDEX);
        }

        public String getIndexUserIndex() {
            return get(FessConfig.INDEX_USER_INDEX);
        }

        public String getIndexLogIndex() {
            return get(FessConfig.INDEX_LOG_INDEX);
        }

        public String getIndexDictionaryPrefix() {
            return get(FessConfig.INDEX_DICTIONARY_PREFIX);
        }

        public Integer getIndexDictionaryPrefixAsInteger() {
            return getAsInteger(FessConfig.INDEX_DICTIONARY_PREFIX);
        }

        public String getIndexAdminArrayFields() {
            return get(FessConfig.INDEX_ADMIN_ARRAY_FIELDS);
        }

        public String getIndexAdminDateFields() {
            return get(FessConfig.INDEX_ADMIN_DATE_FIELDS);
        }

        public String getIndexAdminIntegerFields() {
            return get(FessConfig.INDEX_ADMIN_INTEGER_FIELDS);
        }

        public Integer getIndexAdminIntegerFieldsAsInteger() {
            return getAsInteger(FessConfig.INDEX_ADMIN_INTEGER_FIELDS);
        }

        public String getIndexAdminLongFields() {
            return get(FessConfig.INDEX_ADMIN_LONG_FIELDS);
        }

        public String getIndexAdminFloatFields() {
            return get(FessConfig.INDEX_ADMIN_FLOAT_FIELDS);
        }

        public String getIndexAdminDoubleFields() {
            return get(FessConfig.INDEX_ADMIN_DOUBLE_FIELDS);
        }

        public Integer getIndexAdminDoubleFieldsAsInteger() {
            return getAsInteger(FessConfig.INDEX_ADMIN_DOUBLE_FIELDS);
        }

        public String getIndexAdminRequiredFields() {
            return get(FessConfig.INDEX_ADMIN_REQUIRED_FIELDS);
        }

        public String getIndexSearchTimeout() {
            return get(FessConfig.INDEX_SEARCH_TIMEOUT);
        }

        public String getIndexScrollSearchTimeout() {
            return get(FessConfig.INDEX_SCROLL_SEARCH_TIMEOUT);
        }

        public String getIndexIndexTimeout() {
            return get(FessConfig.INDEX_INDEX_TIMEOUT);
        }

        public String getIndexBulkTimeout() {
            return get(FessConfig.INDEX_BULK_TIMEOUT);
        }

        public String getIndexDeleteTimeout() {
            return get(FessConfig.INDEX_DELETE_TIMEOUT);
        }

        public String getIndexHealthTimeout() {
            return get(FessConfig.INDEX_HEALTH_TIMEOUT);
        }

        public String getIndexIndicesTimeout() {
            return get(FessConfig.INDEX_INDICES_TIMEOUT);
        }

        public String getIndexFiletype() {
            return get(FessConfig.INDEX_FILETYPE);
        }

        public String getIndexReindexSize() {
            return get(FessConfig.INDEX_REINDEX_SIZE);
        }

        public Integer getIndexReindexSizeAsInteger() {
            return getAsInteger(FessConfig.INDEX_REINDEX_SIZE);
        }

        public String getIndexReindexBody() {
            return get(FessConfig.INDEX_REINDEX_BODY);
        }

        public String getIndexReindexRequestsPerSecond() {
            return get(FessConfig.INDEX_REINDEX_requests_per_second);
        }

        public String getIndexReindexRefresh() {
            return get(FessConfig.INDEX_REINDEX_REFRESH);
        }

        public boolean isIndexReindexRefresh() {
            return is(FessConfig.INDEX_REINDEX_REFRESH);
        }

        public String getIndexReindexTimeout() {
            return get(FessConfig.INDEX_REINDEX_TIMEOUT);
        }

        public String getIndexReindexScroll() {
            return get(FessConfig.INDEX_REINDEX_SCROLL);
        }

        public String getIndexReindexMaxDocs() {
            return get(FessConfig.INDEX_REINDEX_max_docs);
        }

        public Integer getIndexReindexMaxDocsAsInteger() {
            return getAsInteger(FessConfig.INDEX_REINDEX_max_docs);
        }

        public String getQueryMaxLength() {
            return get(FessConfig.QUERY_MAX_LENGTH);
        }

        public Integer getQueryMaxLengthAsInteger() {
            return getAsInteger(FessConfig.QUERY_MAX_LENGTH);
        }

        public String getQueryTimeout() {
            return get(FessConfig.QUERY_TIMEOUT);
        }

        public Integer getQueryTimeoutAsInteger() {
            return getAsInteger(FessConfig.QUERY_TIMEOUT);
        }

        public String getQueryTimeoutLogging() {
            return get(FessConfig.QUERY_TIMEOUT_LOGGING);
        }

        public boolean isQueryTimeoutLogging() {
            return is(FessConfig.QUERY_TIMEOUT_LOGGING);
        }

        public String getQueryTrackTotalHits() {
            return get(FessConfig.QUERY_TRACK_TOTAL_HITS);
        }

        public Integer getQueryTrackTotalHitsAsInteger() {
            return getAsInteger(FessConfig.QUERY_TRACK_TOTAL_HITS);
        }

        public String getQueryGeoFields() {
            return get(FessConfig.QUERY_GEO_FIELDS);
        }

        public String getQueryBrowserLangParameterName() {
            return get(FessConfig.QUERY_BROWSER_LANG_PARAMETER_NAME);
        }

        public String getQueryReplaceTermWithPrefixQuery() {
            return get(FessConfig.QUERY_REPLACE_TERM_WITH_PREFIX_QUERY);
        }

        public boolean isQueryReplaceTermWithPrefixQuery() {
            return is(FessConfig.QUERY_REPLACE_TERM_WITH_PREFIX_QUERY);
        }

        public String getQueryOrsearchMinHitCount() {
            return get(FessConfig.QUERY_ORSEARCH_MIN_HIT_COUNT);
        }

        public Integer getQueryOrsearchMinHitCountAsInteger() {
            return getAsInteger(FessConfig.QUERY_ORSEARCH_MIN_HIT_COUNT);
        }

        public String getQueryHighlightTerminalChars() {
            return get(FessConfig.QUERY_HIGHLIGHT_TERMINAL_CHARS);
        }

        public String getQueryHighlightFragmentSize() {
            return get(FessConfig.QUERY_HIGHLIGHT_FRAGMENT_SIZE);
        }

        public Integer getQueryHighlightFragmentSizeAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_FRAGMENT_SIZE);
        }

        public String getQueryHighlightNumberOfFragments() {
            return get(FessConfig.QUERY_HIGHLIGHT_NUMBER_OF_FRAGMENTS);
        }

        public Integer getQueryHighlightNumberOfFragmentsAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_NUMBER_OF_FRAGMENTS);
        }

        public String getQueryHighlightType() {
            return get(FessConfig.QUERY_HIGHLIGHT_TYPE);
        }

        public String getQueryHighlightTagPre() {
            return get(FessConfig.QUERY_HIGHLIGHT_TAG_PRE);
        }

        public String getQueryHighlightTagPost() {
            return get(FessConfig.QUERY_HIGHLIGHT_TAG_POST);
        }

        public String getQueryHighlightBoundaryChars() {
            return get(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_CHARS);
        }

        public String getQueryHighlightBoundaryMaxScan() {
            return get(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_MAX_SCAN);
        }

        public Integer getQueryHighlightBoundaryMaxScanAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_MAX_SCAN);
        }

        public String getQueryHighlightBoundaryScanner() {
            return get(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_SCANNER);
        }

        public String getQueryHighlightEncoder() {
            return get(FessConfig.QUERY_HIGHLIGHT_ENCODER);
        }

        public String getQueryHighlightForceSource() {
            return get(FessConfig.QUERY_HIGHLIGHT_FORCE_SOURCE);
        }

        public boolean isQueryHighlightForceSource() {
            return is(FessConfig.QUERY_HIGHLIGHT_FORCE_SOURCE);
        }

        public String getQueryHighlightFragmenter() {
            return get(FessConfig.QUERY_HIGHLIGHT_FRAGMENTER);
        }

        public String getQueryHighlightFragmentOffset() {
            return get(FessConfig.QUERY_HIGHLIGHT_FRAGMENT_OFFSET);
        }

        public Integer getQueryHighlightFragmentOffsetAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_FRAGMENT_OFFSET);
        }

        public String getQueryHighlightNoMatchSize() {
            return get(FessConfig.QUERY_HIGHLIGHT_NO_MATCH_SIZE);
        }

        public Integer getQueryHighlightNoMatchSizeAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_NO_MATCH_SIZE);
        }

        public String getQueryHighlightOrder() {
            return get(FessConfig.QUERY_HIGHLIGHT_ORDER);
        }

        public String getQueryHighlightPhraseLimit() {
            return get(FessConfig.QUERY_HIGHLIGHT_PHRASE_LIMIT);
        }

        public Integer getQueryHighlightPhraseLimitAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_PHRASE_LIMIT);
        }

        public String getQueryHighlightContentDescriptionFields() {
            return get(FessConfig.QUERY_HIGHLIGHT_CONTENT_DESCRIPTION_FIELDS);
        }

        public String getQueryHighlightBoundaryPositionDetect() {
            return get(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_POSITION_DETECT);
        }

        public boolean isQueryHighlightBoundaryPositionDetect() {
            return is(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_POSITION_DETECT);
        }

        public String getQueryHighlightTextFragmentType() {
            return get(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_TYPE);
        }

        public String getQueryHighlightTextFragmentSize() {
            return get(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_SIZE);
        }

        public Integer getQueryHighlightTextFragmentSizeAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_SIZE);
        }

        public String getQueryHighlightTextFragmentPrefixLength() {
            return get(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_PREFIX_LENGTH);
        }

        public Integer getQueryHighlightTextFragmentPrefixLengthAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_PREFIX_LENGTH);
        }

        public String getQueryHighlightTextFragmentSuffixLength() {
            return get(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_SUFFIX_LENGTH);
        }

        public Integer getQueryHighlightTextFragmentSuffixLengthAsInteger() {
            return getAsInteger(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_SUFFIX_LENGTH);
        }

        public String getQueryMaxSearchResultOffset() {
            return get(FessConfig.QUERY_MAX_SEARCH_RESULT_OFFSET);
        }

        public Integer getQueryMaxSearchResultOffsetAsInteger() {
            return getAsInteger(FessConfig.QUERY_MAX_SEARCH_RESULT_OFFSET);
        }

        public String getQueryAdditionalDefaultFields() {
            return get(FessConfig.QUERY_ADDITIONAL_DEFAULT_FIELDS);
        }

        public Integer getQueryAdditionalDefaultFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_DEFAULT_FIELDS);
        }

        public String getQueryAdditionalResponseFields() {
            return get(FessConfig.QUERY_ADDITIONAL_RESPONSE_FIELDS);
        }

        public Integer getQueryAdditionalResponseFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_RESPONSE_FIELDS);
        }

        public String getQueryAdditionalApiResponseFields() {
            return get(FessConfig.QUERY_ADDITIONAL_API_RESPONSE_FIELDS);
        }

        public Integer getQueryAdditionalApiResponseFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_API_RESPONSE_FIELDS);
        }

        public String getQueryAdditionalScrollResponseFields() {
            return get(FessConfig.QUERY_ADDITIONAL_SCROLL_RESPONSE_FIELDS);
        }

        public Integer getQueryAdditionalScrollResponseFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_SCROLL_RESPONSE_FIELDS);
        }

        public String getQueryAdditionalCacheResponseFields() {
            return get(FessConfig.QUERY_ADDITIONAL_CACHE_RESPONSE_FIELDS);
        }

        public Integer getQueryAdditionalCacheResponseFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_CACHE_RESPONSE_FIELDS);
        }

        public String getQueryAdditionalHighlightedFields() {
            return get(FessConfig.QUERY_ADDITIONAL_HIGHLIGHTED_FIELDS);
        }

        public Integer getQueryAdditionalHighlightedFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_HIGHLIGHTED_FIELDS);
        }

        public String getQueryAdditionalSearchFields() {
            return get(FessConfig.QUERY_ADDITIONAL_SEARCH_FIELDS);
        }

        public Integer getQueryAdditionalSearchFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_SEARCH_FIELDS);
        }

        public String getQueryAdditionalFacetFields() {
            return get(FessConfig.QUERY_ADDITIONAL_FACET_FIELDS);
        }

        public Integer getQueryAdditionalFacetFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_FACET_FIELDS);
        }

        public String getQueryAdditionalSortFields() {
            return get(FessConfig.QUERY_ADDITIONAL_SORT_FIELDS);
        }

        public Integer getQueryAdditionalSortFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_SORT_FIELDS);
        }

        public String getQueryAdditionalAnalyzedFields() {
            return get(FessConfig.QUERY_ADDITIONAL_ANALYZED_FIELDS);
        }

        public Integer getQueryAdditionalAnalyzedFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_ANALYZED_FIELDS);
        }

        public String getQueryAdditionalNotAnalyzedFields() {
            return get(FessConfig.QUERY_ADDITIONAL_NOT_ANALYZED_FIELDS);
        }

        public Integer getQueryAdditionalNotAnalyzedFieldsAsInteger() {
            return getAsInteger(FessConfig.QUERY_ADDITIONAL_NOT_ANALYZED_FIELDS);
        }

        public String getQueryGsaResponseFields() {
            return get(FessConfig.QUERY_GSA_RESPONSE_FIELDS);
        }

        public String getQueryGsaDefaultLang() {
            return get(FessConfig.QUERY_GSA_DEFAULT_LANG);
        }

        public String getQueryGsaDefaultSort() {
            return get(FessConfig.QUERY_GSA_DEFAULT_SORT);
        }

        public Integer getQueryGsaDefaultSortAsInteger() {
            return getAsInteger(FessConfig.QUERY_GSA_DEFAULT_SORT);
        }

        public String getQueryGsaMetaPrefix() {
            return get(FessConfig.QUERY_GSA_META_PREFIX);
        }

        public String getQueryGsaIndexFieldCharset() {
            return get(FessConfig.QUERY_GSA_INDEX_FIELD_CHARSET);
        }

        public String getQueryGsaIndexFieldContentType() {
            return get(FessConfig.QUERY_GSA_INDEX_FIELD_content_type_);
        }

        public String getQueryCollapseMaxConcurrentGroupResults() {
            return get(FessConfig.QUERY_COLLAPSE_MAX_CONCURRENT_GROUP_RESULTS);
        }

        public Integer getQueryCollapseMaxConcurrentGroupResultsAsInteger() {
            return getAsInteger(FessConfig.QUERY_COLLAPSE_MAX_CONCURRENT_GROUP_RESULTS);
        }

        public String getQueryCollapseInnerHitsName() {
            return get(FessConfig.QUERY_COLLAPSE_INNER_HITS_NAME);
        }

        public String getQueryCollapseInnerHitsSize() {
            return get(FessConfig.QUERY_COLLAPSE_INNER_HITS_SIZE);
        }

        public Integer getQueryCollapseInnerHitsSizeAsInteger() {
            return getAsInteger(FessConfig.QUERY_COLLAPSE_INNER_HITS_SIZE);
        }

        public String getQueryCollapseInnerHitsSorts() {
            return get(FessConfig.QUERY_COLLAPSE_INNER_HITS_SORTS);
        }

        public Integer getQueryCollapseInnerHitsSortsAsInteger() {
            return getAsInteger(FessConfig.QUERY_COLLAPSE_INNER_HITS_SORTS);
        }

        public String getQueryDefaultLanguages() {
            return get(FessConfig.QUERY_DEFAULT_LANGUAGES);
        }

        public Integer getQueryDefaultLanguagesAsInteger() {
            return getAsInteger(FessConfig.QUERY_DEFAULT_LANGUAGES);
        }

        public String getQueryJsonDefaultPreference() {
            return get(FessConfig.QUERY_JSON_DEFAULT_PREFERENCE);
        }

        public String getQueryGsaDefaultPreference() {
            return get(FessConfig.QUERY_GSA_DEFAULT_PREFERENCE);
        }

        public String getQueryLanguageMapping() {
            return get(FessConfig.QUERY_LANGUAGE_MAPPING);
        }

        public String getQueryBoostTitle() {
            return get(FessConfig.QUERY_BOOST_TITLE);
        }

        public java.math.BigDecimal getQueryBoostTitleAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_TITLE);
        }

        public String getQueryBoostTitleLang() {
            return get(FessConfig.QUERY_BOOST_TITLE_LANG);
        }

        public java.math.BigDecimal getQueryBoostTitleLangAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_TITLE_LANG);
        }

        public String getQueryBoostContent() {
            return get(FessConfig.QUERY_BOOST_CONTENT);
        }

        public java.math.BigDecimal getQueryBoostContentAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_CONTENT);
        }

        public String getQueryBoostContentLang() {
            return get(FessConfig.QUERY_BOOST_CONTENT_LANG);
        }

        public java.math.BigDecimal getQueryBoostContentLangAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_CONTENT_LANG);
        }

        public String getQueryBoostImportantContent() {
            return get(FessConfig.QUERY_BOOST_important_content);
        }

        public java.math.BigDecimal getQueryBoostImportantContentAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_important_content);
        }

        public String getQueryBoostImportantContentLang() {
            return get(FessConfig.QUERY_BOOST_important_content_LANG);
        }

        public java.math.BigDecimal getQueryBoostImportantContentLangAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_important_content_LANG);
        }

        public String getQueryBoostFuzzyMinLength() {
            return get(FessConfig.QUERY_BOOST_FUZZY_MIN_LENGTH);
        }

        public Integer getQueryBoostFuzzyMinLengthAsInteger() {
            return getAsInteger(FessConfig.QUERY_BOOST_FUZZY_MIN_LENGTH);
        }

        public String getQueryBoostFuzzyCjkEnabled() {
            return get(FessConfig.QUERY_BOOST_FUZZY_CJK_ENABLED);
        }

        public boolean isQueryBoostFuzzyCjkEnabled() {
            return is(FessConfig.QUERY_BOOST_FUZZY_CJK_ENABLED);
        }

        public String getQueryBoostFuzzyDigitEnabled() {
            return get(FessConfig.QUERY_BOOST_FUZZY_DIGIT_ENABLED);
        }

        public boolean isQueryBoostFuzzyDigitEnabled() {
            return is(FessConfig.QUERY_BOOST_FUZZY_DIGIT_ENABLED);
        }

        public String getQueryBoostFuzzyTitle() {
            return get(FessConfig.QUERY_BOOST_FUZZY_TITLE);
        }

        public java.math.BigDecimal getQueryBoostFuzzyTitleAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_FUZZY_TITLE);
        }

        public String getQueryBoostFuzzyTitleFuzziness() {
            return get(FessConfig.QUERY_BOOST_FUZZY_TITLE_FUZZINESS);
        }

        public String getQueryBoostFuzzyTitleExpansions() {
            return get(FessConfig.QUERY_BOOST_FUZZY_TITLE_EXPANSIONS);
        }

        public Integer getQueryBoostFuzzyTitleExpansionsAsInteger() {
            return getAsInteger(FessConfig.QUERY_BOOST_FUZZY_TITLE_EXPANSIONS);
        }

        public String getQueryBoostFuzzyTitlePrefixLength() {
            return get(FessConfig.QUERY_BOOST_FUZZY_TITLE_prefix_length);
        }

        public Integer getQueryBoostFuzzyTitlePrefixLengthAsInteger() {
            return getAsInteger(FessConfig.QUERY_BOOST_FUZZY_TITLE_prefix_length);
        }

        public String getQueryBoostFuzzyTitleTranspositions() {
            return get(FessConfig.QUERY_BOOST_FUZZY_TITLE_TRANSPOSITIONS);
        }

        public boolean isQueryBoostFuzzyTitleTranspositions() {
            return is(FessConfig.QUERY_BOOST_FUZZY_TITLE_TRANSPOSITIONS);
        }

        public String getQueryBoostFuzzyContent() {
            return get(FessConfig.QUERY_BOOST_FUZZY_CONTENT);
        }

        public java.math.BigDecimal getQueryBoostFuzzyContentAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_BOOST_FUZZY_CONTENT);
        }

        public String getQueryBoostFuzzyContentFuzziness() {
            return get(FessConfig.QUERY_BOOST_FUZZY_CONTENT_FUZZINESS);
        }

        public String getQueryBoostFuzzyContentExpansions() {
            return get(FessConfig.QUERY_BOOST_FUZZY_CONTENT_EXPANSIONS);
        }

        public Integer getQueryBoostFuzzyContentExpansionsAsInteger() {
            return getAsInteger(FessConfig.QUERY_BOOST_FUZZY_CONTENT_EXPANSIONS);
        }

        public String getQueryBoostFuzzyContentPrefixLength() {
            return get(FessConfig.QUERY_BOOST_FUZZY_CONTENT_prefix_length);
        }

        public Integer getQueryBoostFuzzyContentPrefixLengthAsInteger() {
            return getAsInteger(FessConfig.QUERY_BOOST_FUZZY_CONTENT_prefix_length);
        }

        public String getQueryBoostFuzzyContentTranspositions() {
            return get(FessConfig.QUERY_BOOST_FUZZY_CONTENT_TRANSPOSITIONS);
        }

        public boolean isQueryBoostFuzzyContentTranspositions() {
            return is(FessConfig.QUERY_BOOST_FUZZY_CONTENT_TRANSPOSITIONS);
        }

        public String getQueryDefaultQueryType() {
            return get(FessConfig.QUERY_DEFAULT_query_type);
        }

        public String getQueryDismaxTieBreaker() {
            return get(FessConfig.QUERY_DISMAX_tie_breaker);
        }

        public java.math.BigDecimal getQueryDismaxTieBreakerAsDecimal() {
            return getAsDecimal(FessConfig.QUERY_DISMAX_tie_breaker);
        }

        public String getQueryBoolMinimumShouldMatch() {
            return get(FessConfig.QUERY_BOOL_minimum_should_match);
        }

        public Integer getQueryBoolMinimumShouldMatchAsInteger() {
            return getAsInteger(FessConfig.QUERY_BOOL_minimum_should_match);
        }

        public String getQueryPrefixExpansions() {
            return get(FessConfig.QUERY_PREFIX_EXPANSIONS);
        }

        public Integer getQueryPrefixExpansionsAsInteger() {
            return getAsInteger(FessConfig.QUERY_PREFIX_EXPANSIONS);
        }

        public String getQueryPrefixSlop() {
            return get(FessConfig.QUERY_PREFIX_SLOP);
        }

        public Integer getQueryPrefixSlopAsInteger() {
            return getAsInteger(FessConfig.QUERY_PREFIX_SLOP);
        }

        public String getQueryFuzzyPrefixLength() {
            return get(FessConfig.QUERY_FUZZY_prefix_length);
        }

        public Integer getQueryFuzzyPrefixLengthAsInteger() {
            return getAsInteger(FessConfig.QUERY_FUZZY_prefix_length);
        }

        public String getQueryFuzzyExpansions() {
            return get(FessConfig.QUERY_FUZZY_EXPANSIONS);
        }

        public Integer getQueryFuzzyExpansionsAsInteger() {
            return getAsInteger(FessConfig.QUERY_FUZZY_EXPANSIONS);
        }

        public String getQueryFuzzyTranspositions() {
            return get(FessConfig.QUERY_FUZZY_TRANSPOSITIONS);
        }

        public boolean isQueryFuzzyTranspositions() {
            return is(FessConfig.QUERY_FUZZY_TRANSPOSITIONS);
        }

        public String getQueryFacetFields() {
            return get(FessConfig.QUERY_FACET_FIELDS);
        }

        public String getQueryFacetFieldsSize() {
            return get(FessConfig.QUERY_FACET_FIELDS_SIZE);
        }

        public Integer getQueryFacetFieldsSizeAsInteger() {
            return getAsInteger(FessConfig.QUERY_FACET_FIELDS_SIZE);
        }

        public String getQueryFacetFieldsSizeMax() {
            return get(FessConfig.QUERY_FACET_FIELDS_SIZE_MAX);
        }

        public Integer getQueryFacetFieldsSizeMaxAsInteger() {
            return getAsInteger(FessConfig.QUERY_FACET_FIELDS_SIZE_MAX);
        }

        public String getQueryFacetFieldsMinDocCount() {
            return get(FessConfig.QUERY_FACET_FIELDS_min_doc_count);
        }

        public Integer getQueryFacetFieldsMinDocCountAsInteger() {
            return getAsInteger(FessConfig.QUERY_FACET_FIELDS_min_doc_count);
        }

        public String getQueryFacetFieldsMinDocCountMax() {
            return get(FessConfig.QUERY_FACET_FIELDS_min_doc_count_MAX);
        }

        public Integer getQueryFacetFieldsMinDocCountMaxAsInteger() {
            return getAsInteger(FessConfig.QUERY_FACET_FIELDS_min_doc_count_MAX);
        }

        public String getQueryFacetFieldsSort() {
            return get(FessConfig.QUERY_FACET_FIELDS_SORT);
        }

        public String getQueryFacetFieldsMissing() {
            return get(FessConfig.QUERY_FACET_FIELDS_MISSING);
        }

        public Integer getQueryFacetFieldsMissingAsInteger() {
            return getAsInteger(FessConfig.QUERY_FACET_FIELDS_MISSING);
        }

        public String getQueryFacetQueries() {
            return get(FessConfig.QUERY_FACET_QUERIES);
        }

        public String getRankFusionMode() {
            return get(FessConfig.RANK_FUSION_MODE);
        }

        public String getRankFusionWindowSize() {
            return get(FessConfig.RANK_FUSION_window_size);
        }

        public Integer getRankFusionWindowSizeAsInteger() {
            return getAsInteger(FessConfig.RANK_FUSION_window_size);
        }

        public String getRankFusionRankConstant() {
            return get(FessConfig.RANK_FUSION_rank_constant);
        }

        public Integer getRankFusionRankConstantAsInteger() {
            return getAsInteger(FessConfig.RANK_FUSION_rank_constant);
        }

        public String getRankFusionThreads() {
            return get(FessConfig.RANK_FUSION_THREADS);
        }

        public Integer getRankFusionThreadsAsInteger() {
            return getAsInteger(FessConfig.RANK_FUSION_THREADS);
        }

        public String getRankFusionTimeout() {
            return get(FessConfig.RANK_FUSION_TIMEOUT);
        }

        public Integer getRankFusionTimeoutAsInteger() {
            return getAsInteger(FessConfig.RANK_FUSION_TIMEOUT);
        }

        public String getRankFusionScoreField() {
            return get(FessConfig.RANK_FUSION_score_field);
        }

        public String getRankFusionCombinationTechnique() {
            return get(FessConfig.RANK_FUSION_COMBINATION_TECHNIQUE);
        }

        public String getRankFusionNormalizationTechnique() {
            return get(FessConfig.RANK_FUSION_NORMALIZATION_TECHNIQUE);
        }

        public String getRankFusionCombinationWeights() {
            return get(FessConfig.RANK_FUSION_COMBINATION_WEIGHTS);
        }

        public String getRankFusionPaginationDepth() {
            return get(FessConfig.RANK_FUSION_pagination_depth);
        }

        public Integer getRankFusionPaginationDepthAsInteger() {
            return getAsInteger(FessConfig.RANK_FUSION_pagination_depth);
        }

        public String getSmbRoleFromFile() {
            return get(FessConfig.SMB_ROLE_FROM_FILE);
        }

        public boolean isSmbRoleFromFile() {
            return is(FessConfig.SMB_ROLE_FROM_FILE);
        }

        public String getSmbAvailableSidTypes() {
            return get(FessConfig.SMB_AVAILABLE_SID_TYPES);
        }

        public String getFileRoleFromFile() {
            return get(FessConfig.FILE_ROLE_FROM_FILE);
        }

        public boolean isFileRoleFromFile() {
            return is(FessConfig.FILE_ROLE_FROM_FILE);
        }

        public String getFtpRoleFromFile() {
            return get(FessConfig.FTP_ROLE_FROM_FILE);
        }

        public boolean isFtpRoleFromFile() {
            return is(FessConfig.FTP_ROLE_FROM_FILE);
        }

        public String getIndexBackupTargets() {
            return get(FessConfig.INDEX_BACKUP_TARGETS);
        }

        public String getIndexBackupLogTargets() {
            return get(FessConfig.INDEX_BACKUP_LOG_TARGETS);
        }

        public String getIndexBackupLogLoadTimeout() {
            return get(FessConfig.INDEX_BACKUP_LOG_LOAD_TIMEOUT);
        }

        public Integer getIndexBackupLogLoadTimeoutAsInteger() {
            return getAsInteger(FessConfig.INDEX_BACKUP_LOG_LOAD_TIMEOUT);
        }

        public String getLoggingAppPackages() {
            return get(FessConfig.LOGGING_APP_PACKAGES);
        }

        public String getLoggingSearchDocsEnabled() {
            return get(FessConfig.LOGGING_SEARCH_DOCS_ENABLED);
        }

        public boolean isLoggingSearchDocsEnabled() {
            return is(FessConfig.LOGGING_SEARCH_DOCS_ENABLED);
        }

        public String getLoggingSearchDocsFields() {
            return get(FessConfig.LOGGING_SEARCH_DOCS_FIELDS);
        }

        public String getLoggingSearchUseLogfile() {
            return get(FessConfig.LOGGING_SEARCH_USE_LOGFILE);
        }

        public boolean isLoggingSearchUseLogfile() {
            return is(FessConfig.LOGGING_SEARCH_USE_LOGFILE);
        }

        public String getLoggingSearchMaxQueueSize() {
            return get(FessConfig.LOGGING_SEARCH_MAX_QUEUE_SIZE);
        }

        public Integer getLoggingSearchMaxQueueSizeAsInteger() {
            return getAsInteger(FessConfig.LOGGING_SEARCH_MAX_QUEUE_SIZE);
        }

        public String getLoggingClickMaxQueueSize() {
            return get(FessConfig.LOGGING_CLICK_MAX_QUEUE_SIZE);
        }

        public Integer getLoggingClickMaxQueueSizeAsInteger() {
            return getAsInteger(FessConfig.LOGGING_CLICK_MAX_QUEUE_SIZE);
        }

        public String getLoggingChatMaxQueueSize() {
            return get(FessConfig.LOGGING_CHAT_MAX_QUEUE_SIZE);
        }

        public Integer getLoggingChatMaxQueueSizeAsInteger() {
            return getAsInteger(FessConfig.LOGGING_CHAT_MAX_QUEUE_SIZE);
        }

        public String getSearchHistoryEnabled() {
            return get(FessConfig.SEARCH_HISTORY_ENABLED);
        }

        public boolean isSearchHistoryEnabled() {
            return is(FessConfig.SEARCH_HISTORY_ENABLED);
        }

        public String getSearchHistorySize() {
            return get(FessConfig.SEARCH_HISTORY_SIZE);
        }

        public Integer getSearchHistorySizeAsInteger() {
            return getAsInteger(FessConfig.SEARCH_HISTORY_SIZE);
        }

        public String getUserTagEnabled() {
            return get(FessConfig.USER_TAG_ENABLED);
        }

        public boolean isUserTagEnabled() {
            return is(FessConfig.USER_TAG_ENABLED);
        }

        public String getUserTagNameMaxLength() {
            return get(FessConfig.USER_TAG_NAME_MAX_LENGTH);
        }

        public Integer getUserTagNameMaxLengthAsInteger() {
            return getAsInteger(FessConfig.USER_TAG_NAME_MAX_LENGTH);
        }

        public String getUserTagMaxTags() {
            return get(FessConfig.USER_TAG_MAX_TAGS);
        }

        public Integer getUserTagMaxTagsAsInteger() {
            return getAsInteger(FessConfig.USER_TAG_MAX_TAGS);
        }

        public String getUserTagMaxPaths() {
            return get(FessConfig.USER_TAG_MAX_PATHS);
        }

        public Integer getUserTagMaxPathsAsInteger() {
            return getAsInteger(FessConfig.USER_TAG_MAX_PATHS);
        }

        public String getUserTagQueueMaxSize() {
            return get(FessConfig.USER_TAG_QUEUE_MAX_SIZE);
        }

        public Integer getUserTagQueueMaxSizeAsInteger() {
            return getAsInteger(FessConfig.USER_TAG_QUEUE_MAX_SIZE);
        }

        public String getUserTagProcessBatchSize() {
            return get(FessConfig.USER_TAG_PROCESS_BATCH_SIZE);
        }

        public Integer getUserTagProcessBatchSizeAsInteger() {
            return getAsInteger(FessConfig.USER_TAG_PROCESS_BATCH_SIZE);
        }

        public String getUserTagVisibleMaxSize() {
            return get(FessConfig.USER_TAG_VISIBLE_MAX_SIZE);
        }

        public Integer getUserTagVisibleMaxSizeAsInteger() {
            return getAsInteger(FessConfig.USER_TAG_VISIBLE_MAX_SIZE);
        }

        public String getFormAdminMaxInputSize() {
            return get(FessConfig.FORM_ADMIN_MAX_INPUT_SIZE);
        }

        public Integer getFormAdminMaxInputSizeAsInteger() {
            return getAsInteger(FessConfig.FORM_ADMIN_MAX_INPUT_SIZE);
        }

        public String getFormAdminLabelInConfigEnabled() {
            return get(FessConfig.FORM_ADMIN_LABEL_IN_CONFIG_ENABLED);
        }

        public boolean isFormAdminLabelInConfigEnabled() {
            return is(FessConfig.FORM_ADMIN_LABEL_IN_CONFIG_ENABLED);
        }

        public String getFormAdminDefaultTemplateName() {
            return get(FessConfig.FORM_ADMIN_DEFAULT_TEMPLATE_NAME);
        }

        public String getOsddLinkEnabled() {
            return get(FessConfig.OSDD_LINK_ENABLED);
        }

        public String getClipboardCopyIconEnabled() {
            return get(FessConfig.CLIPBOARD_COPY_ICON_ENABLED);
        }

        public boolean isClipboardCopyIconEnabled() {
            return is(FessConfig.CLIPBOARD_COPY_ICON_ENABLED);
        }

        public String getSearchResultLinkSchemes() {
            return get(FessConfig.SEARCH_RESULT_LINK_SCHEMES);
        }

        public String getAuthenticationAdminUsers() {
            return get(FessConfig.AUTHENTICATION_ADMIN_USERS);
        }

        public String getAuthenticationAdminUsersIgnoreCase() {
            return get(FessConfig.AUTHENTICATION_ADMIN_USERS_IGNORE_CASE);
        }

        public String getAuthenticationLocalUsernamePolicy() {
            return get(FessConfig.AUTHENTICATION_LOCAL_USERNAME_POLICY);
        }

        public String getAuthenticationAdminRoles() {
            return get(FessConfig.AUTHENTICATION_ADMIN_ROLES);
        }

        public String getRoleSearchDefaultPermissions() {
            return get(FessConfig.ROLE_SEARCH_DEFAULT_PERMISSIONS);
        }

        public Integer getRoleSearchDefaultPermissionsAsInteger() {
            return getAsInteger(FessConfig.ROLE_SEARCH_DEFAULT_PERMISSIONS);
        }

        public String getRoleSearchDefaultDisplayPermissions() {
            return get(FessConfig.ROLE_SEARCH_DEFAULT_DISPLAY_PERMISSIONS);
        }

        public String getRoleSearchGuestPermissions() {
            return get(FessConfig.ROLE_SEARCH_GUEST_PERMISSIONS);
        }

        public String getRoleSearchUserPrefix() {
            return get(FessConfig.ROLE_SEARCH_USER_PREFIX);
        }

        public Integer getRoleSearchUserPrefixAsInteger() {
            return getAsInteger(FessConfig.ROLE_SEARCH_USER_PREFIX);
        }

        public String getRoleSearchGroupPrefix() {
            return get(FessConfig.ROLE_SEARCH_GROUP_PREFIX);
        }

        public Integer getRoleSearchGroupPrefixAsInteger() {
            return getAsInteger(FessConfig.ROLE_SEARCH_GROUP_PREFIX);
        }

        public String getRoleSearchRolePrefix() {
            return get(FessConfig.ROLE_SEARCH_ROLE_PREFIX);
        }

        public String getRoleSearchDeniedPrefix() {
            return get(FessConfig.ROLE_SEARCH_DENIED_PREFIX);
        }

        public String getCookieDefaultPath() {
            return get(FessConfig.COOKIE_DEFAULT_PATH);
        }

        public String getCookieDefaultExpire() {
            return get(FessConfig.COOKIE_DEFAULT_EXPIRE);
        }

        public Integer getCookieDefaultExpireAsInteger() {
            return getAsInteger(FessConfig.COOKIE_DEFAULT_EXPIRE);
        }

        public String getSessionTrackingModes() {
            return get(FessConfig.SESSION_TRACKING_MODES);
        }

        public String getSessionCookieSecure() {
            return get(FessConfig.SESSION_COOKIE_SECURE);
        }

        public Integer getSessionCookieSecureAsInteger() {
            return getAsInteger(FessConfig.SESSION_COOKIE_SECURE);
        }

        public String getSessionCookieName() {
            return get(FessConfig.SESSION_COOKIE_NAME);
        }

        public Integer getSessionCookieNameAsInteger() {
            return getAsInteger(FessConfig.SESSION_COOKIE_NAME);
        }

        public String getSessionTimeout() {
            return get(FessConfig.SESSION_TIMEOUT);
        }

        public Integer getSessionTimeoutAsInteger() {
            return getAsInteger(FessConfig.SESSION_TIMEOUT);
        }

        public String getCookieSearchParameterKeys() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_KEYS);
        }

        public String getCookieSearchParameterRequiredKeys() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_required_keys);
        }

        public String getCookieSearchParameterMaxLength() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_LENGTH);
        }

        public Integer getCookieSearchParameterMaxLengthAsInteger() {
            return getAsInteger(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_LENGTH);
        }

        public String getCookieSearchParameterMaxDecompressedLength() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_DECOMPRESSED_LENGTH);
        }

        public Integer getCookieSearchParameterMaxDecompressedLengthAsInteger() {
            return getAsInteger(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_DECOMPRESSED_LENGTH);
        }

        public String getCookieSearchParameterMaxRestoredLength() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_RESTORED_LENGTH);
        }

        public Integer getCookieSearchParameterMaxRestoredLengthAsInteger() {
            return getAsInteger(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_RESTORED_LENGTH);
        }

        public String getCookieSearchParameterName() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_NAME);
        }

        public String getCookieSearchParameterHttpOnly() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_http_only);
        }

        public boolean isCookieSearchParameterHttpOnly() {
            return is(FessConfig.COOKIE_SEARCH_PARAMETER_http_only);
        }

        public String getCookieSearchParameterSecure() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_SECURE);
        }

        public Integer getCookieSearchParameterSecureAsInteger() {
            return getAsInteger(FessConfig.COOKIE_SEARCH_PARAMETER_SECURE);
        }

        public String getCookieSearchParameterMaxAge() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_max_age);
        }

        public Integer getCookieSearchParameterMaxAgeAsInteger() {
            return getAsInteger(FessConfig.COOKIE_SEARCH_PARAMETER_max_age);
        }

        public String getCookieSearchParameterDomain() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_DOMAIN);
        }

        public Integer getCookieSearchParameterDomainAsInteger() {
            return getAsInteger(FessConfig.COOKIE_SEARCH_PARAMETER_DOMAIN);
        }

        public String getCookieSearchParameterPath() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_PATH);
        }

        public String getCookieSearchParameterSameSite() {
            return get(FessConfig.COOKIE_SEARCH_PARAMETER_same_site);
        }

        public String getPagingPageSize() {
            return get(FessConfig.PAGING_PAGE_SIZE);
        }

        public Integer getPagingPageSizeAsInteger() {
            return getAsInteger(FessConfig.PAGING_PAGE_SIZE);
        }

        public String getPagingPageRangeSize() {
            return get(FessConfig.PAGING_PAGE_RANGE_SIZE);
        }

        public Integer getPagingPageRangeSizeAsInteger() {
            return getAsInteger(FessConfig.PAGING_PAGE_RANGE_SIZE);
        }

        public String getPagingPageRangeFillLimit() {
            return get(FessConfig.PAGING_PAGE_RANGE_FILL_LIMIT);
        }

        public boolean isPagingPageRangeFillLimit() {
            return is(FessConfig.PAGING_PAGE_RANGE_FILL_LIMIT);
        }

        public String getPageDocboostMaxFetchSize() {
            return get(FessConfig.PAGE_DOCBOOST_MAX_FETCH_SIZE);
        }

        public Integer getPageDocboostMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_DOCBOOST_MAX_FETCH_SIZE);
        }

        public String getPageKeymatchMaxFetchSize() {
            return get(FessConfig.PAGE_KEYMATCH_MAX_FETCH_SIZE);
        }

        public Integer getPageKeymatchMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_KEYMATCH_MAX_FETCH_SIZE);
        }

        public String getPageLabeltypeMaxFetchSize() {
            return get(FessConfig.PAGE_LABELTYPE_MAX_FETCH_SIZE);
        }

        public Integer getPageLabeltypeMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_LABELTYPE_MAX_FETCH_SIZE);
        }

        public String getPageTagtypeMaxFetchSize() {
            return get(FessConfig.PAGE_TAGTYPE_MAX_FETCH_SIZE);
        }

        public Integer getPageTagtypeMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_TAGTYPE_MAX_FETCH_SIZE);
        }

        public String getPageRoletypeMaxFetchSize() {
            return get(FessConfig.PAGE_ROLETYPE_MAX_FETCH_SIZE);
        }

        public Integer getPageRoletypeMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_ROLETYPE_MAX_FETCH_SIZE);
        }

        public String getPageUserMaxFetchSize() {
            return get(FessConfig.PAGE_USER_MAX_FETCH_SIZE);
        }

        public Integer getPageUserMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_USER_MAX_FETCH_SIZE);
        }

        public String getPageRoleMaxFetchSize() {
            return get(FessConfig.PAGE_ROLE_MAX_FETCH_SIZE);
        }

        public Integer getPageRoleMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_ROLE_MAX_FETCH_SIZE);
        }

        public String getPageGroupMaxFetchSize() {
            return get(FessConfig.PAGE_GROUP_MAX_FETCH_SIZE);
        }

        public Integer getPageGroupMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_GROUP_MAX_FETCH_SIZE);
        }

        public String getPageCrawlingInfoParamMaxFetchSize() {
            return get(FessConfig.PAGE_CRAWLING_INFO_PARAM_MAX_FETCH_SIZE);
        }

        public Integer getPageCrawlingInfoParamMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_CRAWLING_INFO_PARAM_MAX_FETCH_SIZE);
        }

        public String getPageCrawlingInfoMaxFetchSize() {
            return get(FessConfig.PAGE_CRAWLING_INFO_MAX_FETCH_SIZE);
        }

        public Integer getPageCrawlingInfoMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_CRAWLING_INFO_MAX_FETCH_SIZE);
        }

        public String getPageDataConfigMaxFetchSize() {
            return get(FessConfig.PAGE_DATA_CONFIG_MAX_FETCH_SIZE);
        }

        public Integer getPageDataConfigMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_DATA_CONFIG_MAX_FETCH_SIZE);
        }

        public String getPageWebConfigMaxFetchSize() {
            return get(FessConfig.PAGE_WEB_CONFIG_MAX_FETCH_SIZE);
        }

        public Integer getPageWebConfigMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_WEB_CONFIG_MAX_FETCH_SIZE);
        }

        public String getPageFileConfigMaxFetchSize() {
            return get(FessConfig.PAGE_FILE_CONFIG_MAX_FETCH_SIZE);
        }

        public Integer getPageFileConfigMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_FILE_CONFIG_MAX_FETCH_SIZE);
        }

        public String getPageDuplicateHostMaxFetchSize() {
            return get(FessConfig.PAGE_DUPLICATE_HOST_MAX_FETCH_SIZE);
        }

        public Integer getPageDuplicateHostMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_DUPLICATE_HOST_MAX_FETCH_SIZE);
        }

        public String getPageFailureUrlMaxFetchSize() {
            return get(FessConfig.PAGE_FAILURE_URL_MAX_FETCH_SIZE);
        }

        public Integer getPageFailureUrlMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_FAILURE_URL_MAX_FETCH_SIZE);
        }

        public String getPageFavoriteLogMaxFetchSize() {
            return get(FessConfig.PAGE_FAVORITE_LOG_MAX_FETCH_SIZE);
        }

        public Integer getPageFavoriteLogMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_FAVORITE_LOG_MAX_FETCH_SIZE);
        }

        public String getPageFileAuthMaxFetchSize() {
            return get(FessConfig.PAGE_FILE_AUTH_MAX_FETCH_SIZE);
        }

        public Integer getPageFileAuthMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_FILE_AUTH_MAX_FETCH_SIZE);
        }

        public String getPageWebAuthMaxFetchSize() {
            return get(FessConfig.PAGE_WEB_AUTH_MAX_FETCH_SIZE);
        }

        public Integer getPageWebAuthMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_WEB_AUTH_MAX_FETCH_SIZE);
        }

        public String getPagePathMappingMaxFetchSize() {
            return get(FessConfig.PAGE_PATH_MAPPING_MAX_FETCH_SIZE);
        }

        public Integer getPagePathMappingMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_PATH_MAPPING_MAX_FETCH_SIZE);
        }

        public String getPageRequestHeaderMaxFetchSize() {
            return get(FessConfig.PAGE_REQUEST_HEADER_MAX_FETCH_SIZE);
        }

        public Integer getPageRequestHeaderMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_REQUEST_HEADER_MAX_FETCH_SIZE);
        }

        public String getPageScheduledJobMaxFetchSize() {
            return get(FessConfig.PAGE_SCHEDULED_JOB_MAX_FETCH_SIZE);
        }

        public Integer getPageScheduledJobMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_SCHEDULED_JOB_MAX_FETCH_SIZE);
        }

        public String getPageDictionaryMaxFetchSize() {
            return get(FessConfig.PAGE_DICTIONARY_MAX_FETCH_SIZE);
        }

        public Integer getPageDictionaryMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_DICTIONARY_MAX_FETCH_SIZE);
        }

        public String getPageRelatedcontentMaxFetchSize() {
            return get(FessConfig.PAGE_RELATEDCONTENT_MAX_FETCH_SIZE);
        }

        public Integer getPageRelatedcontentMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_RELATEDCONTENT_MAX_FETCH_SIZE);
        }

        public String getPageRelatedqueryMaxFetchSize() {
            return get(FessConfig.PAGE_RELATEDQUERY_MAX_FETCH_SIZE);
        }

        public Integer getPageRelatedqueryMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_RELATEDQUERY_MAX_FETCH_SIZE);
        }

        public String getPageThumbnailQueueMaxFetchSize() {
            return get(FessConfig.PAGE_THUMBNAIL_QUEUE_MAX_FETCH_SIZE);
        }

        public Integer getPageThumbnailQueueMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_THUMBNAIL_QUEUE_MAX_FETCH_SIZE);
        }

        public String getPageThumbnailPurgeMaxFetchSize() {
            return get(FessConfig.PAGE_THUMBNAIL_PURGE_MAX_FETCH_SIZE);
        }

        public Integer getPageThumbnailPurgeMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_THUMBNAIL_PURGE_MAX_FETCH_SIZE);
        }

        public String getPageScoreBoosterMaxFetchSize() {
            return get(FessConfig.PAGE_SCORE_BOOSTER_MAX_FETCH_SIZE);
        }

        public Integer getPageScoreBoosterMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_SCORE_BOOSTER_MAX_FETCH_SIZE);
        }

        public String getPageSearchlogMaxFetchSize() {
            return get(FessConfig.PAGE_SEARCHLOG_MAX_FETCH_SIZE);
        }

        public Integer getPageSearchlogMaxFetchSizeAsInteger() {
            return getAsInteger(FessConfig.PAGE_SEARCHLOG_MAX_FETCH_SIZE);
        }

        public String getPageSearchlistTrackTotalHits() {
            return get(FessConfig.PAGE_SEARCHLIST_TRACK_TOTAL_HITS);
        }

        public boolean isPageSearchlistTrackTotalHits() {
            return is(FessConfig.PAGE_SEARCHLIST_TRACK_TOTAL_HITS);
        }

        public String getPageSearchlistContentMaxLength() {
            return get(FessConfig.PAGE_SEARCHLIST_CONTENT_MAX_LENGTH);
        }

        public Integer getPageSearchlistContentMaxLengthAsInteger() {
            return getAsInteger(FessConfig.PAGE_SEARCHLIST_CONTENT_MAX_LENGTH);
        }

        public String getPagingSearchPageStart() {
            return get(FessConfig.PAGING_SEARCH_PAGE_START);
        }

        public Integer getPagingSearchPageStartAsInteger() {
            return getAsInteger(FessConfig.PAGING_SEARCH_PAGE_START);
        }

        public String getPagingSearchPageSize() {
            return get(FessConfig.PAGING_SEARCH_PAGE_SIZE);
        }

        public Integer getPagingSearchPageSizeAsInteger() {
            return getAsInteger(FessConfig.PAGING_SEARCH_PAGE_SIZE);
        }

        public String getPagingSearchPageMaxSize() {
            return get(FessConfig.PAGING_SEARCH_PAGE_MAX_SIZE);
        }

        public Integer getPagingSearchPageMaxSizeAsInteger() {
            return getAsInteger(FessConfig.PAGING_SEARCH_PAGE_MAX_SIZE);
        }

        public String getApiParamMaxLength() {
            return get(FessConfig.API_PARAM_MAX_LENGTH);
        }

        public Integer getApiParamMaxLengthAsInteger() {
            return getAsInteger(FessConfig.API_PARAM_MAX_LENGTH);
        }

        public String getApiParamMaxArraySize() {
            return get(FessConfig.API_PARAM_MAX_ARRAY_SIZE);
        }

        public Integer getApiParamMaxArraySizeAsInteger() {
            return getAsInteger(FessConfig.API_PARAM_MAX_ARRAY_SIZE);
        }

        public String getApiClickMaxTimestamp() {
            return get(FessConfig.API_CLICK_MAX_TIMESTAMP);
        }

        public Long getApiClickMaxTimestampAsLong() {
            return getAsLong(FessConfig.API_CLICK_MAX_TIMESTAMP);
        }

        public String getApiSuggestMaxTerms() {
            return get(FessConfig.API_SUGGEST_MAX_TERMS);
        }

        public Integer getApiSuggestMaxTermsAsInteger() {
            return getAsInteger(FessConfig.API_SUGGEST_MAX_TERMS);
        }

        public String getApiSuggestMaxLanguages() {
            return get(FessConfig.API_SUGGEST_MAX_LANGUAGES);
        }

        public Integer getApiSuggestMaxLanguagesAsInteger() {
            return getAsInteger(FessConfig.API_SUGGEST_MAX_LANGUAGES);
        }

        public String getSearchlogAggShardSize() {
            return get(FessConfig.SEARCHLOG_AGG_SHARD_SIZE);
        }

        public Integer getSearchlogAggShardSizeAsInteger() {
            return getAsInteger(FessConfig.SEARCHLOG_AGG_SHARD_SIZE);
        }

        public String getSearchlogRequestHeaders() {
            return get(FessConfig.SEARCHLOG_REQUEST_HEADERS);
        }

        public Integer getSearchlogRequestHeadersAsInteger() {
            return getAsInteger(FessConfig.SEARCHLOG_REQUEST_HEADERS);
        }

        public String getSearchlogProcessBatchSize() {
            return get(FessConfig.SEARCHLOG_PROCESS_batch_size);
        }

        public Integer getSearchlogProcessBatchSizeAsInteger() {
            return getAsInteger(FessConfig.SEARCHLOG_PROCESS_batch_size);
        }

        public String getRelatedQueryGenerateDays() {
            return get(FessConfig.related_query_GENERATE_DAYS);
        }

        public Integer getRelatedQueryGenerateDaysAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_DAYS);
        }

        public String getRelatedQueryGenerateTermSize() {
            return get(FessConfig.related_query_GENERATE_TERM_SIZE);
        }

        public Integer getRelatedQueryGenerateTermSizeAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_TERM_SIZE);
        }

        public String getRelatedQueryGenerateQuerySize() {
            return get(FessConfig.related_query_GENERATE_QUERY_SIZE);
        }

        public Integer getRelatedQueryGenerateQuerySizeAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_QUERY_SIZE);
        }

        public String getRelatedQueryGenerateMinSessions() {
            return get(FessConfig.related_query_GENERATE_MIN_SESSIONS);
        }

        public Integer getRelatedQueryGenerateMinSessionsAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_MIN_SESSIONS);
        }

        public String getRelatedQueryGenerateSessionInterval() {
            return get(FessConfig.related_query_GENERATE_SESSION_INTERVAL);
        }

        public Integer getRelatedQueryGenerateSessionIntervalAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_SESSION_INTERVAL);
        }

        public String getRelatedQueryGenerateSeedLogSize() {
            return get(FessConfig.related_query_GENERATE_SEED_LOG_SIZE);
        }

        public Integer getRelatedQueryGenerateSeedLogSizeAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_SEED_LOG_SIZE);
        }

        public String getRelatedQueryGenerateSeedSessionSize() {
            return get(FessConfig.related_query_GENERATE_SEED_SESSION_SIZE);
        }

        public Integer getRelatedQueryGenerateSeedSessionSizeAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_SEED_SESSION_SIZE);
        }

        public String getRelatedQueryGenerateLogFetchSize() {
            return get(FessConfig.related_query_GENERATE_LOG_FETCH_SIZE);
        }

        public Integer getRelatedQueryGenerateLogFetchSizeAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_LOG_FETCH_SIZE);
        }

        public String getRelatedQueryGenerateQueryMinLength() {
            return get(FessConfig.related_query_GENERATE_QUERY_MIN_LENGTH);
        }

        public Integer getRelatedQueryGenerateQueryMinLengthAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_QUERY_MIN_LENGTH);
        }

        public String getRelatedQueryGenerateQueryMaxLength() {
            return get(FessConfig.related_query_GENERATE_QUERY_MAX_LENGTH);
        }

        public Integer getRelatedQueryGenerateQueryMaxLengthAsInteger() {
            return getAsInteger(FessConfig.related_query_GENERATE_QUERY_MAX_LENGTH);
        }

        public String getDocreportDuplicateGroupSize() {
            return get(FessConfig.DOCREPORT_DUPLICATE_GROUP_SIZE);
        }

        public Integer getDocreportDuplicateGroupSizeAsInteger() {
            return getAsInteger(FessConfig.DOCREPORT_DUPLICATE_GROUP_SIZE);
        }

        public String getDocreportDuplicateDocsSize() {
            return get(FessConfig.DOCREPORT_DUPLICATE_DOCS_SIZE);
        }

        public Integer getDocreportDuplicateDocsSizeAsInteger() {
            return getAsInteger(FessConfig.DOCREPORT_DUPLICATE_DOCS_SIZE);
        }

        public String getDocreportDuplicateExportPageSize() {
            return get(FessConfig.DOCREPORT_DUPLICATE_EXPORT_PAGE_SIZE);
        }

        public Integer getDocreportDuplicateExportPageSizeAsInteger() {
            return getAsInteger(FessConfig.DOCREPORT_DUPLICATE_EXPORT_PAGE_SIZE);
        }

        public String getDocreportDormantDays() {
            return get(FessConfig.DOCREPORT_DORMANT_DAYS);
        }

        public Integer getDocreportDormantDaysAsInteger() {
            return getAsInteger(FessConfig.DOCREPORT_DORMANT_DAYS);
        }

        public String getThumbnailHtmlImageMinWidth() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_MIN_WIDTH);
        }

        public Integer getThumbnailHtmlImageMinWidthAsInteger() {
            return getAsInteger(FessConfig.THUMBNAIL_HTML_IMAGE_MIN_WIDTH);
        }

        public String getThumbnailHtmlImageMinHeight() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_MIN_HEIGHT);
        }

        public Integer getThumbnailHtmlImageMinHeightAsInteger() {
            return getAsInteger(FessConfig.THUMBNAIL_HTML_IMAGE_MIN_HEIGHT);
        }

        public String getThumbnailHtmlImageMaxAspectRatio() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_MAX_ASPECT_RATIO);
        }

        public java.math.BigDecimal getThumbnailHtmlImageMaxAspectRatioAsDecimal() {
            return getAsDecimal(FessConfig.THUMBNAIL_HTML_IMAGE_MAX_ASPECT_RATIO);
        }

        public String getThumbnailHtmlImageMaxPixels() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_MAX_PIXELS);
        }

        public Integer getThumbnailHtmlImageMaxPixelsAsInteger() {
            return getAsInteger(FessConfig.THUMBNAIL_HTML_IMAGE_MAX_PIXELS);
        }

        public String getThumbnailHtmlImageThumbnailWidth() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_THUMBNAIL_WIDTH);
        }

        public Integer getThumbnailHtmlImageThumbnailWidthAsInteger() {
            return getAsInteger(FessConfig.THUMBNAIL_HTML_IMAGE_THUMBNAIL_WIDTH);
        }

        public String getThumbnailHtmlImageThumbnailHeight() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_THUMBNAIL_HEIGHT);
        }

        public Integer getThumbnailHtmlImageThumbnailHeightAsInteger() {
            return getAsInteger(FessConfig.THUMBNAIL_HTML_IMAGE_THUMBNAIL_HEIGHT);
        }

        public String getThumbnailHtmlImageFormat() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_FORMAT);
        }

        public String getThumbnailHtmlImageXpath() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_XPATH);
        }

        public String getThumbnailHtmlImageExcludeExtensions() {
            return get(FessConfig.THUMBNAIL_HTML_IMAGE_EXCLUDE_EXTENSIONS);
        }

        public String getThumbnailGeneratorInterval() {
            return get(FessConfig.THUMBNAIL_GENERATOR_INTERVAL);
        }

        public Integer getThumbnailGeneratorIntervalAsInteger() {
            return getAsInteger(FessConfig.THUMBNAIL_GENERATOR_INTERVAL);
        }

        public String getThumbnailGeneratorTargets() {
            return get(FessConfig.THUMBNAIL_GENERATOR_TARGETS);
        }

        public String getThumbnailCrawlerEnabled() {
            return get(FessConfig.THUMBNAIL_CRAWLER_ENABLED);
        }

        public boolean isThumbnailCrawlerEnabled() {
            return is(FessConfig.THUMBNAIL_CRAWLER_ENABLED);
        }

        public String getThumbnailFetchOtherHostEnabled() {
            return get(FessConfig.THUMBNAIL_FETCH_OTHER_HOST_ENABLED);
        }

        public boolean isThumbnailFetchOtherHostEnabled() {
            return is(FessConfig.THUMBNAIL_FETCH_OTHER_HOST_ENABLED);
        }

        public String getThumbnailSystemMonitorInterval() {
            return get(FessConfig.THUMBNAIL_SYSTEM_MONITOR_INTERVAL);
        }

        public Integer getThumbnailSystemMonitorIntervalAsInteger() {
            return getAsInteger(FessConfig.THUMBNAIL_SYSTEM_MONITOR_INTERVAL);
        }

        public String getUserCodeRequestParameter() {
            return get(FessConfig.USER_CODE_REQUEST_PARAMETER);
        }

        public String getUserCodeMinLength() {
            return get(FessConfig.USER_CODE_MIN_LENGTH);
        }

        public Integer getUserCodeMinLengthAsInteger() {
            return getAsInteger(FessConfig.USER_CODE_MIN_LENGTH);
        }

        public String getUserCodeMaxLength() {
            return get(FessConfig.USER_CODE_MAX_LENGTH);
        }

        public Integer getUserCodeMaxLengthAsInteger() {
            return getAsInteger(FessConfig.USER_CODE_MAX_LENGTH);
        }

        public String getUserCodePattern() {
            return get(FessConfig.USER_CODE_PATTERN);
        }

        public String getMailFromName() {
            return get(FessConfig.MAIL_FROM_NAME);
        }

        public String getMailFromAddress() {
            return get(FessConfig.MAIL_FROM_ADDRESS);
        }

        public String getMailHostname() {
            return get(FessConfig.MAIL_HOSTNAME);
        }

        public Integer getMailHostnameAsInteger() {
            return getAsInteger(FessConfig.MAIL_HOSTNAME);
        }

        public String getSchedulerTargetName() {
            return get(FessConfig.SCHEDULER_TARGET_NAME);
        }

        public Integer getSchedulerTargetNameAsInteger() {
            return getAsInteger(FessConfig.SCHEDULER_TARGET_NAME);
        }

        public String getSchedulerJobClass() {
            return get(FessConfig.SCHEDULER_JOB_CLASS);
        }

        public String getSchedulerConcurrentExecMode() {
            return get(FessConfig.SCHEDULER_CONCURRENT_EXEC_MODE);
        }

        public String getSchedulerMonitorInterval() {
            return get(FessConfig.SCHEDULER_MONITOR_INTERVAL);
        }

        public Integer getSchedulerMonitorIntervalAsInteger() {
            return getAsInteger(FessConfig.SCHEDULER_MONITOR_INTERVAL);
        }

        public String getCoordinatorPollInterval() {
            return get(FessConfig.COORDINATOR_POLL_INTERVAL);
        }

        public Integer getCoordinatorPollIntervalAsInteger() {
            return getAsInteger(FessConfig.COORDINATOR_POLL_INTERVAL);
        }

        public String getCoordinatorHeartbeatTtl() {
            return get(FessConfig.COORDINATOR_HEARTBEAT_TTL);
        }

        public Integer getCoordinatorHeartbeatTtlAsInteger() {
            return getAsInteger(FessConfig.COORDINATOR_HEARTBEAT_TTL);
        }

        public String getCoordinatorOperationTtl() {
            return get(FessConfig.COORDINATOR_OPERATION_TTL);
        }

        public Integer getCoordinatorOperationTtlAsInteger() {
            return getAsInteger(FessConfig.COORDINATOR_OPERATION_TTL);
        }

        public String getCoordinatorOperationRetry() {
            return get(FessConfig.COORDINATOR_OPERATION_RETRY);
        }

        public Integer getCoordinatorOperationRetryAsInteger() {
            return getAsInteger(FessConfig.COORDINATOR_OPERATION_RETRY);
        }

        public String getCoordinatorEventTtl() {
            return get(FessConfig.COORDINATOR_EVENT_TTL);
        }

        public Integer getCoordinatorEventTtlAsInteger() {
            return getAsInteger(FessConfig.COORDINATOR_EVENT_TTL);
        }

        public String getOnlineHelpBaseLink() {
            return get(FessConfig.ONLINE_HELP_BASE_LINK);
        }

        public String getOnlineHelpInstallation() {
            return get(FessConfig.ONLINE_HELP_INSTALLATION);
        }

        public String getOnlineHelpEol() {
            return get(FessConfig.ONLINE_HELP_EOL);
        }

        public String getOnlineHelpNameFailureurl() {
            return get(FessConfig.ONLINE_HELP_NAME_FAILUREURL);
        }

        public String getOnlineHelpNameElevateword() {
            return get(FessConfig.ONLINE_HELP_NAME_ELEVATEWORD);
        }

        public String getOnlineHelpNameReqheader() {
            return get(FessConfig.ONLINE_HELP_NAME_REQHEADER);
        }

        public String getOnlineHelpNameDictSynonym() {
            return get(FessConfig.ONLINE_HELP_NAME_DICT_SYNONYM);
        }

        public String getOnlineHelpNameDict() {
            return get(FessConfig.ONLINE_HELP_NAME_DICT);
        }

        public String getOnlineHelpNameDictKuromoji() {
            return get(FessConfig.ONLINE_HELP_NAME_DICT_KUROMOJI);
        }

        public String getOnlineHelpNameDictProtwords() {
            return get(FessConfig.ONLINE_HELP_NAME_DICT_PROTWORDS);
        }

        public String getOnlineHelpNameDictStopwords() {
            return get(FessConfig.ONLINE_HELP_NAME_DICT_STOPWORDS);
        }

        public String getOnlineHelpNameDictStemmeroverride() {
            return get(FessConfig.ONLINE_HELP_NAME_DICT_STEMMEROVERRIDE);
        }

        public String getOnlineHelpNameDictMapping() {
            return get(FessConfig.ONLINE_HELP_NAME_DICT_MAPPING);
        }

        public String getOnlineHelpNameWebconfig() {
            return get(FessConfig.ONLINE_HELP_NAME_WEBCONFIG);
        }

        public String getOnlineHelpNameSearchlist() {
            return get(FessConfig.ONLINE_HELP_NAME_SEARCHLIST);
        }

        public String getOnlineHelpNameLog() {
            return get(FessConfig.ONLINE_HELP_NAME_LOG);
        }

        public String getOnlineHelpNameGeneral() {
            return get(FessConfig.ONLINE_HELP_NAME_GENERAL);
        }

        public String getOnlineHelpNameRole() {
            return get(FessConfig.ONLINE_HELP_NAME_ROLE);
        }

        public String getOnlineHelpNameJoblog() {
            return get(FessConfig.ONLINE_HELP_NAME_JOBLOG);
        }

        public String getOnlineHelpNameKeymatch() {
            return get(FessConfig.ONLINE_HELP_NAME_KEYMATCH);
        }

        public String getOnlineHelpNameRelatedquery() {
            return get(FessConfig.ONLINE_HELP_NAME_RELATEDQUERY);
        }

        public String getOnlineHelpNameRelatedcontent() {
            return get(FessConfig.ONLINE_HELP_NAME_RELATEDCONTENT);
        }

        public String getOnlineHelpNameWizard() {
            return get(FessConfig.ONLINE_HELP_NAME_WIZARD);
        }

        public String getOnlineHelpNameBadword() {
            return get(FessConfig.ONLINE_HELP_NAME_BADWORD);
        }

        public String getOnlineHelpNamePathmap() {
            return get(FessConfig.ONLINE_HELP_NAME_PATHMAP);
        }

        public String getOnlineHelpNameBoostdoc() {
            return get(FessConfig.ONLINE_HELP_NAME_BOOSTDOC);
        }

        public String getOnlineHelpNameDataconfig() {
            return get(FessConfig.ONLINE_HELP_NAME_DATACONFIG);
        }

        public String getOnlineHelpNameSysteminfo() {
            return get(FessConfig.ONLINE_HELP_NAME_SYSTEMINFO);
        }

        public String getOnlineHelpNameUser() {
            return get(FessConfig.ONLINE_HELP_NAME_USER);
        }

        public String getOnlineHelpNameGroup() {
            return get(FessConfig.ONLINE_HELP_NAME_GROUP);
        }

        public String getOnlineHelpNameDashboard() {
            return get(FessConfig.ONLINE_HELP_NAME_DASHBOARD);
        }

        public String getOnlineHelpNameWebauth() {
            return get(FessConfig.ONLINE_HELP_NAME_WEBAUTH);
        }

        public String getOnlineHelpNameFileconfig() {
            return get(FessConfig.ONLINE_HELP_NAME_FILECONFIG);
        }

        public String getOnlineHelpNameFileauth() {
            return get(FessConfig.ONLINE_HELP_NAME_FILEAUTH);
        }

        public String getOnlineHelpNameLabeltype() {
            return get(FessConfig.ONLINE_HELP_NAME_LABELTYPE);
        }

        public String getOnlineHelpNameTagtype() {
            return get(FessConfig.ONLINE_HELP_NAME_TAGTYPE);
        }

        public String getOnlineHelpNameDuplicatehost() {
            return get(FessConfig.ONLINE_HELP_NAME_DUPLICATEHOST);
        }

        public String getOnlineHelpNameScheduler() {
            return get(FessConfig.ONLINE_HELP_NAME_SCHEDULER);
        }

        public String getOnlineHelpNameCrawlinginfo() {
            return get(FessConfig.ONLINE_HELP_NAME_CRAWLINGINFO);
        }

        public String getOnlineHelpNameBackup() {
            return get(FessConfig.ONLINE_HELP_NAME_BACKUP);
        }

        public String getOnlineHelpNameUpgrade() {
            return get(FessConfig.ONLINE_HELP_NAME_UPGRADE);
        }

        public String getOnlineHelpNameSereq() {
            return get(FessConfig.ONLINE_HELP_NAME_SEREQ);
        }

        public String getOnlineHelpNameAccesstoken() {
            return get(FessConfig.ONLINE_HELP_NAME_ACCESSTOKEN);
        }

        public String getOnlineHelpNameSuggest() {
            return get(FessConfig.ONLINE_HELP_NAME_SUGGEST);
        }

        public String getOnlineHelpNameSearchlog() {
            return get(FessConfig.ONLINE_HELP_NAME_SEARCHLOG);
        }

        public String getOnlineHelpNameMaintenance() {
            return get(FessConfig.ONLINE_HELP_NAME_MAINTENANCE);
        }

        public String getOnlineHelpNamePlugin() {
            return get(FessConfig.ONLINE_HELP_NAME_PLUGIN);
        }

        public String getOnlineHelpNameStorage() {
            return get(FessConfig.ONLINE_HELP_NAME_STORAGE);
        }

        public String getOnlineHelpNameDocreport() {
            return get(FessConfig.ONLINE_HELP_NAME_DOCREPORT);
        }

        public String getOnlineHelpSupportedLangs() {
            return get(FessConfig.ONLINE_HELP_SUPPORTED_LANGS);
        }

        public String getForumLink() {
            return get(FessConfig.FORUM_LINK);
        }

        public String getForumSupportedLangs() {
            return get(FessConfig.FORUM_SUPPORTED_LANGS);
        }

        public String getSuggestPopularWordSeed() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_SEED);
        }

        public Integer getSuggestPopularWordSeedAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_SEED);
        }

        public String getSuggestPopularWordTags() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_TAGS);
        }

        public Integer getSuggestPopularWordTagsAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_TAGS);
        }

        public String getSuggestPopularWordFields() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_FIELDS);
        }

        public Integer getSuggestPopularWordFieldsAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_FIELDS);
        }

        public String getSuggestPopularWordExcludes() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_EXCLUDES);
        }

        public Integer getSuggestPopularWordExcludesAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_EXCLUDES);
        }

        public String getSuggestPopularWordSize() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_SIZE);
        }

        public Integer getSuggestPopularWordSizeAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_SIZE);
        }

        public String getSuggestPopularWordWindowSize() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_WINDOW_SIZE);
        }

        public Integer getSuggestPopularWordWindowSizeAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_WINDOW_SIZE);
        }

        public String getSuggestPopularWordQueryFreq() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_QUERY_FREQ);
        }

        public Integer getSuggestPopularWordQueryFreqAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_QUERY_FREQ);
        }

        public String getSuggestMinHitCount() {
            return get(FessConfig.SUGGEST_MIN_HIT_COUNT);
        }

        public Integer getSuggestMinHitCountAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_MIN_HIT_COUNT);
        }

        public String getSuggestFieldContents() {
            return get(FessConfig.SUGGEST_FIELD_CONTENTS);
        }

        public String getSuggestFieldTags() {
            return get(FessConfig.SUGGEST_FIELD_TAGS);
        }

        public String getSuggestFieldRoles() {
            return get(FessConfig.SUGGEST_FIELD_ROLES);
        }

        public String getSuggestFieldIndexContents() {
            return get(FessConfig.SUGGEST_FIELD_INDEX_CONTENTS);
        }

        public String getSuggestUpdateRequestInterval() {
            return get(FessConfig.SUGGEST_UPDATE_REQUEST_INTERVAL);
        }

        public Integer getSuggestUpdateRequestIntervalAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_UPDATE_REQUEST_INTERVAL);
        }

        public String getSuggestUpdateDocPerRequest() {
            return get(FessConfig.SUGGEST_UPDATE_DOC_PER_REQUEST);
        }

        public Integer getSuggestUpdateDocPerRequestAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_UPDATE_DOC_PER_REQUEST);
        }

        public String getSuggestUpdateContentsLimitNumPercentage() {
            return get(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_NUM_PERCENTAGE);
        }

        public String getSuggestUpdateContentsLimitNum() {
            return get(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_NUM);
        }

        public Integer getSuggestUpdateContentsLimitNumAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_NUM);
        }

        public String getSuggestUpdateContentsLimitDocSize() {
            return get(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_DOC_SIZE);
        }

        public Integer getSuggestUpdateContentsLimitDocSizeAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_DOC_SIZE);
        }

        public String getSuggestSourceReaderScrollSize() {
            return get(FessConfig.SUGGEST_SOURCE_READER_SCROLL_SIZE);
        }

        public Integer getSuggestSourceReaderScrollSizeAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_SOURCE_READER_SCROLL_SIZE);
        }

        public String getSuggestPopularWordCacheSize() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_CACHE_SIZE);
        }

        public Integer getSuggestPopularWordCacheSizeAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_CACHE_SIZE);
        }

        public String getSuggestPopularWordCacheExpire() {
            return get(FessConfig.SUGGEST_POPULAR_WORD_CACHE_EXPIRE);
        }

        public Integer getSuggestPopularWordCacheExpireAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_POPULAR_WORD_CACHE_EXPIRE);
        }

        public String getSuggestSearchLogPermissions() {
            return get(FessConfig.SUGGEST_SEARCH_LOG_PERMISSIONS);
        }

        public String getSuggestSystemMonitorInterval() {
            return get(FessConfig.SUGGEST_SYSTEM_MONITOR_INTERVAL);
        }

        public Integer getSuggestSystemMonitorIntervalAsInteger() {
            return getAsInteger(FessConfig.SUGGEST_SYSTEM_MONITOR_INTERVAL);
        }

        public String getLdapAdminEnabled() {
            return get(FessConfig.LDAP_ADMIN_ENABLED);
        }

        public boolean isLdapAdminEnabled() {
            return is(FessConfig.LDAP_ADMIN_ENABLED);
        }

        public String getLdapAdminUserFilter() {
            return get(FessConfig.LDAP_ADMIN_USER_FILTER);
        }

        public String getLdapAdminUserBaseDn() {
            return get(FessConfig.LDAP_ADMIN_USER_BASE_DN);
        }

        public String getLdapAdminUserObjectClasses() {
            return get(FessConfig.LDAP_ADMIN_USER_OBJECT_CLASSES);
        }

        public String getLdapAdminRoleFilter() {
            return get(FessConfig.LDAP_ADMIN_ROLE_FILTER);
        }

        public String getLdapAdminRoleBaseDn() {
            return get(FessConfig.LDAP_ADMIN_ROLE_BASE_DN);
        }

        public String getLdapAdminRoleObjectClasses() {
            return get(FessConfig.LDAP_ADMIN_ROLE_OBJECT_CLASSES);
        }

        public String getLdapAdminGroupFilter() {
            return get(FessConfig.LDAP_ADMIN_GROUP_FILTER);
        }

        public String getLdapAdminGroupBaseDn() {
            return get(FessConfig.LDAP_ADMIN_GROUP_BASE_DN);
        }

        public String getLdapAdminGroupObjectClasses() {
            return get(FessConfig.LDAP_ADMIN_GROUP_OBJECT_CLASSES);
        }

        public String getLdapAdminSyncPassword() {
            return get(FessConfig.LDAP_ADMIN_SYNC_PASSWORD);
        }

        public boolean isLdapAdminSyncPassword() {
            return is(FessConfig.LDAP_ADMIN_SYNC_PASSWORD);
        }

        public String getLdapAuthValidation() {
            return get(FessConfig.LDAP_AUTH_VALIDATION);
        }

        public boolean isLdapAuthValidation() {
            return is(FessConfig.LDAP_AUTH_VALIDATION);
        }

        public String getLdapConnectTimeout() {
            return get(FessConfig.LDAP_CONNECT_TIMEOUT);
        }

        public Integer getLdapConnectTimeoutAsInteger() {
            return getAsInteger(FessConfig.LDAP_CONNECT_TIMEOUT);
        }

        public String getLdapReadTimeout() {
            return get(FessConfig.LDAP_READ_TIMEOUT);
        }

        public Integer getLdapReadTimeoutAsInteger() {
            return getAsInteger(FessConfig.LDAP_READ_TIMEOUT);
        }

        public String getLdapSearchTimeLimit() {
            return get(FessConfig.LDAP_SEARCH_TIME_LIMIT);
        }

        public Integer getLdapSearchTimeLimitAsInteger() {
            return getAsInteger(FessConfig.LDAP_SEARCH_TIME_LIMIT);
        }

        public String getLdapMaxUsernameLength() {
            return get(FessConfig.LDAP_MAX_USERNAME_LENGTH);
        }

        public Integer getLdapMaxUsernameLengthAsInteger() {
            return getAsInteger(FessConfig.LDAP_MAX_USERNAME_LENGTH);
        }

        public String getLdapIgnoreNetbiosName() {
            return get(FessConfig.LDAP_IGNORE_NETBIOS_NAME);
        }

        public boolean isLdapIgnoreNetbiosName() {
            return is(FessConfig.LDAP_IGNORE_NETBIOS_NAME);
        }

        public String getLdapGroupNameWithUnderscores() {
            return get(FessConfig.LDAP_GROUP_NAME_WITH_UNDERSCORES);
        }

        public boolean isLdapGroupNameWithUnderscores() {
            return is(FessConfig.LDAP_GROUP_NAME_WITH_UNDERSCORES);
        }

        public String getLdapLowercasePermissionName() {
            return get(FessConfig.LDAP_LOWERCASE_PERMISSION_NAME);
        }

        public boolean isLdapLowercasePermissionName() {
            return is(FessConfig.LDAP_LOWERCASE_PERMISSION_NAME);
        }

        public String getLdapAllowEmptyPermission() {
            return get(FessConfig.LDAP_ALLOW_EMPTY_PERMISSION);
        }

        public boolean isLdapAllowEmptyPermission() {
            return is(FessConfig.LDAP_ALLOW_EMPTY_PERMISSION);
        }

        public String getLdapSamaccountnameGroup() {
            return get(FessConfig.LDAP_SAMACCOUNTNAME_GROUP);
        }

        public boolean isLdapSamaccountnameGroup() {
            return is(FessConfig.LDAP_SAMACCOUNTNAME_GROUP);
        }

        public String getLdapRoleSearchUserEnabled() {
            return get(FessConfig.LDAP_ROLE_SEARCH_USER_ENABLED);
        }

        public boolean isLdapRoleSearchUserEnabled() {
            return is(FessConfig.LDAP_ROLE_SEARCH_USER_ENABLED);
        }

        public String getLdapRoleSearchGroupEnabled() {
            return get(FessConfig.LDAP_ROLE_SEARCH_GROUP_ENABLED);
        }

        public boolean isLdapRoleSearchGroupEnabled() {
            return is(FessConfig.LDAP_ROLE_SEARCH_GROUP_ENABLED);
        }

        public String getLdapRoleSearchRoleEnabled() {
            return get(FessConfig.LDAP_ROLE_SEARCH_ROLE_ENABLED);
        }

        public boolean isLdapRoleSearchRoleEnabled() {
            return is(FessConfig.LDAP_ROLE_SEARCH_ROLE_ENABLED);
        }

        public String getLdapAttrSurname() {
            return get(FessConfig.LDAP_ATTR_SURNAME);
        }

        public String getLdapAttrGivenName() {
            return get(FessConfig.LDAP_ATTR_GIVEN_NAME);
        }

        public String getLdapAttrEmployeeNumber() {
            return get(FessConfig.LDAP_ATTR_EMPLOYEE_NUMBER);
        }

        public String getLdapAttrMail() {
            return get(FessConfig.LDAP_ATTR_MAIL);
        }

        public String getLdapAttrTelephoneNumber() {
            return get(FessConfig.LDAP_ATTR_TELEPHONE_NUMBER);
        }

        public String getLdapAttrHomePhone() {
            return get(FessConfig.LDAP_ATTR_HOME_PHONE);
        }

        public String getLdapAttrHomePostalAddress() {
            return get(FessConfig.LDAP_ATTR_HOME_POSTAL_ADDRESS);
        }

        public String getLdapAttrLabeledURI() {
            return get(FessConfig.LDAP_ATTR_LABELED_U_R_I);
        }

        public String getLdapAttrRoomNumber() {
            return get(FessConfig.LDAP_ATTR_ROOM_NUMBER);
        }

        public String getLdapAttrDescription() {
            return get(FessConfig.LDAP_ATTR_DESCRIPTION);
        }

        public String getLdapAttrTitle() {
            return get(FessConfig.LDAP_ATTR_TITLE);
        }

        public String getLdapAttrPager() {
            return get(FessConfig.LDAP_ATTR_PAGER);
        }

        public String getLdapAttrStreet() {
            return get(FessConfig.LDAP_ATTR_STREET);
        }

        public String getLdapAttrPostalCode() {
            return get(FessConfig.LDAP_ATTR_POSTAL_CODE);
        }

        public String getLdapAttrPhysicalDeliveryOfficeName() {
            return get(FessConfig.LDAP_ATTR_PHYSICAL_DELIVERY_OFFICE_NAME);
        }

        public String getLdapAttrDestinationIndicator() {
            return get(FessConfig.LDAP_ATTR_DESTINATION_INDICATOR);
        }

        public String getLdapAttrInternationaliSDNNumber() {
            return get(FessConfig.LDAP_ATTR_INTERNATIONALI_S_D_N_NUMBER);
        }

        public String getLdapAttrState() {
            return get(FessConfig.LDAP_ATTR_STATE);
        }

        public String getLdapAttrEmployeeType() {
            return get(FessConfig.LDAP_ATTR_EMPLOYEE_TYPE);
        }

        public String getLdapAttrFacsimileTelephoneNumber() {
            return get(FessConfig.LDAP_ATTR_FACSIMILE_TELEPHONE_NUMBER);
        }

        public String getLdapAttrPostOfficeBox() {
            return get(FessConfig.LDAP_ATTR_POST_OFFICE_BOX);
        }

        public String getLdapAttrInitials() {
            return get(FessConfig.LDAP_ATTR_INITIALS);
        }

        public String getLdapAttrCarLicense() {
            return get(FessConfig.LDAP_ATTR_CAR_LICENSE);
        }

        public String getLdapAttrMobile() {
            return get(FessConfig.LDAP_ATTR_MOBILE);
        }

        public String getLdapAttrPostalAddress() {
            return get(FessConfig.LDAP_ATTR_POSTAL_ADDRESS);
        }

        public String getLdapAttrCity() {
            return get(FessConfig.LDAP_ATTR_CITY);
        }

        public String getLdapAttrTeletexTerminalIdentifier() {
            return get(FessConfig.LDAP_ATTR_TELETEX_TERMINAL_IDENTIFIER);
        }

        public String getLdapAttrX121Address() {
            return get(FessConfig.LDAP_ATTR_X121_ADDRESS);
        }

        public String getLdapAttrBusinessCategory() {
            return get(FessConfig.LDAP_ATTR_BUSINESS_CATEGORY);
        }

        public String getLdapAttrRegisteredAddress() {
            return get(FessConfig.LDAP_ATTR_REGISTERED_ADDRESS);
        }

        public String getLdapAttrDisplayName() {
            return get(FessConfig.LDAP_ATTR_DISPLAY_NAME);
        }

        public String getLdapAttrPreferredLanguage() {
            return get(FessConfig.LDAP_ATTR_PREFERRED_LANGUAGE);
        }

        public String getLdapAttrDepartmentNumber() {
            return get(FessConfig.LDAP_ATTR_DEPARTMENT_NUMBER);
        }

        public String getLdapAttrUidNumber() {
            return get(FessConfig.LDAP_ATTR_UID_NUMBER);
        }

        public String getLdapAttrGidNumber() {
            return get(FessConfig.LDAP_ATTR_GID_NUMBER);
        }

        public String getLdapAttrHomeDirectory() {
            return get(FessConfig.LDAP_ATTR_HOME_DIRECTORY);
        }

        public String getPluginRepositories() {
            return get(FessConfig.PLUGIN_REPOSITORIES);
        }

        public String getPluginVersionFilter() {
            return get(FessConfig.PLUGIN_VERSION_FILTER);
        }

        public Integer getPluginVersionFilterAsInteger() {
            return getAsInteger(FessConfig.PLUGIN_VERSION_FILTER);
        }

        public String getStorageMaxItemsInPage() {
            return get(FessConfig.STORAGE_MAX_ITEMS_IN_PAGE);
        }

        public Integer getStorageMaxItemsInPageAsInteger() {
            return getAsInteger(FessConfig.STORAGE_MAX_ITEMS_IN_PAGE);
        }

        public String getPasswordInvalidAdminPasswords() {
            return get(FessConfig.PASSWORD_INVALID_ADMIN_PASSWORDS);
        }

        public String getPasswordMinLength() {
            return get(FessConfig.PASSWORD_MIN_LENGTH);
        }

        public Integer getPasswordMinLengthAsInteger() {
            return getAsInteger(FessConfig.PASSWORD_MIN_LENGTH);
        }

        public String getPasswordMaxLength() {
            return get(FessConfig.PASSWORD_MAX_LENGTH);
        }

        public Integer getPasswordMaxLengthAsInteger() {
            return getAsInteger(FessConfig.PASSWORD_MAX_LENGTH);
        }

        public String getPasswordRequireUppercase() {
            return get(FessConfig.PASSWORD_REQUIRE_UPPERCASE);
        }

        public boolean isPasswordRequireUppercase() {
            return is(FessConfig.PASSWORD_REQUIRE_UPPERCASE);
        }

        public String getPasswordRequireLowercase() {
            return get(FessConfig.PASSWORD_REQUIRE_LOWERCASE);
        }

        public boolean isPasswordRequireLowercase() {
            return is(FessConfig.PASSWORD_REQUIRE_LOWERCASE);
        }

        public String getPasswordRequireDigit() {
            return get(FessConfig.PASSWORD_REQUIRE_DIGIT);
        }

        public boolean isPasswordRequireDigit() {
            return is(FessConfig.PASSWORD_REQUIRE_DIGIT);
        }

        public String getPasswordRequireSpecialChar() {
            return get(FessConfig.PASSWORD_REQUIRE_SPECIAL_CHAR);
        }

        public boolean isPasswordRequireSpecialChar() {
            return is(FessConfig.PASSWORD_REQUIRE_SPECIAL_CHAR);
        }

        public String getPasswordChangedCheckInterval() {
            return get(FessConfig.PASSWORD_CHANGED_CHECK_INTERVAL);
        }

        public Integer getPasswordChangedCheckIntervalAsInteger() {
            return getAsInteger(FessConfig.PASSWORD_CHANGED_CHECK_INTERVAL);
        }

        public String getRagChatEnabled() {
            return get(FessConfig.RAG_CHAT_ENABLED);
        }

        public boolean isRagChatEnabled() {
            return is(FessConfig.RAG_CHAT_ENABLED);
        }

        public String getRagChatLogEnabled() {
            return get(FessConfig.RAG_CHAT_LOG_ENABLED);
        }

        public boolean isRagChatLogEnabled() {
            return is(FessConfig.RAG_CHAT_LOG_ENABLED);
        }

        public String getRagChatContextMaxDocuments() {
            return get(FessConfig.RAG_CHAT_CONTEXT_MAX_DOCUMENTS);
        }

        public Integer getRagChatContextMaxDocumentsAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_CONTEXT_MAX_DOCUMENTS);
        }

        public String getRagChatQueryRegenerationMaxCount() {
            return get(FessConfig.RAG_CHAT_QUERY_REGENERATION_MAX_COUNT);
        }

        public Integer getRagChatQueryRegenerationMaxCountAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_QUERY_REGENERATION_MAX_COUNT);
        }

        public String getRagChatSessionTimeoutMinutes() {
            return get(FessConfig.RAG_CHAT_SESSION_TIMEOUT_MINUTES);
        }

        public Integer getRagChatSessionTimeoutMinutesAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_SESSION_TIMEOUT_MINUTES);
        }

        public String getRagChatSessionMaxSize() {
            return get(FessConfig.RAG_CHAT_SESSION_MAX_SIZE);
        }

        public Integer getRagChatSessionMaxSizeAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_SESSION_MAX_SIZE);
        }

        public String getRagChatHistoryMaxMessages() {
            return get(FessConfig.RAG_CHAT_HISTORY_MAX_MESSAGES);
        }

        public Integer getRagChatHistoryMaxMessagesAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_HISTORY_MAX_MESSAGES);
        }

        public String getRagChatContentFields() {
            return get(FessConfig.RAG_CHAT_CONTENT_FIELDS);
        }

        public String getRagChatHighlightFragmentSize() {
            return get(FessConfig.RAG_CHAT_HIGHLIGHT_FRAGMENT_SIZE);
        }

        public Integer getRagChatHighlightFragmentSizeAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_HIGHLIGHT_FRAGMENT_SIZE);
        }

        public String getRagChatHighlightNumberOfFragments() {
            return get(FessConfig.RAG_CHAT_HIGHLIGHT_NUMBER_OF_FRAGMENTS);
        }

        public Integer getRagChatHighlightNumberOfFragmentsAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_HIGHLIGHT_NUMBER_OF_FRAGMENTS);
        }

        public String getRagChatContentFulltextMaxLength() {
            return get(FessConfig.RAG_CHAT_CONTENT_FULLTEXT_MAX_LENGTH);
        }

        public Integer getRagChatContentFulltextMaxLengthAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_CONTENT_FULLTEXT_MAX_LENGTH);
        }

        public String getRagChatAnswerHighlightFragmentSize() {
            return get(FessConfig.RAG_CHAT_ANSWER_HIGHLIGHT_FRAGMENT_SIZE);
        }

        public Integer getRagChatAnswerHighlightFragmentSizeAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_ANSWER_HIGHLIGHT_FRAGMENT_SIZE);
        }

        public String getRagChatAnswerHighlightNumberOfFragments() {
            return get(FessConfig.RAG_CHAT_ANSWER_HIGHLIGHT_NUMBER_OF_FRAGMENTS);
        }

        public Integer getRagChatAnswerHighlightNumberOfFragmentsAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_ANSWER_HIGHLIGHT_NUMBER_OF_FRAGMENTS);
        }

        public String getRagChatHistoryAssistantContent() {
            return get(FessConfig.RAG_CHAT_HISTORY_ASSISTANT_CONTENT);
        }

        public String getRagChatHistoryTitlesMaxCount() {
            return get(FessConfig.RAG_CHAT_HISTORY_TITLES_MAX_COUNT);
        }

        public Integer getRagChatHistoryTitlesMaxCountAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_HISTORY_TITLES_MAX_COUNT);
        }

        public String getRagChatDocumentMaxParts() {
            return get(FessConfig.RAG_CHAT_DOCUMENT_MAX_PARTS);
        }

        public Integer getRagChatDocumentMaxPartsAsInteger() {
            return getAsInteger(FessConfig.RAG_CHAT_DOCUMENT_MAX_PARTS);
        }

        public String getRagChatResponseLanguage() {
            return get(FessConfig.RAG_CHAT_RESPONSE_LANGUAGE);
        }

        public String getRagSummaryEnabled() {
            return get(FessConfig.RAG_SUMMARY_ENABLED);
        }

        public boolean isRagSummaryEnabled() {
            return is(FessConfig.RAG_SUMMARY_ENABLED);
        }

        public String getRagSummaryLogEnabled() {
            return get(FessConfig.RAG_SUMMARY_LOG_ENABLED);
        }

        public boolean isRagSummaryLogEnabled() {
            return is(FessConfig.RAG_SUMMARY_LOG_ENABLED);
        }

        public String getRagSummaryContextMaxDocuments() {
            return get(FessConfig.RAG_SUMMARY_CONTEXT_MAX_DOCUMENTS);
        }

        public Integer getRagSummaryContextMaxDocumentsAsInteger() {
            return getAsInteger(FessConfig.RAG_SUMMARY_CONTEXT_MAX_DOCUMENTS);
        }

        public String getRagSummaryContextMaxChars() {
            return get(FessConfig.RAG_SUMMARY_CONTEXT_MAX_CHARS);
        }

        public Integer getRagSummaryContextMaxCharsAsInteger() {
            return getAsInteger(FessConfig.RAG_SUMMARY_CONTEXT_MAX_CHARS);
        }

        public String getRagSummaryCircuitBreakerSeconds() {
            return get(FessConfig.RAG_SUMMARY_CIRCUIT_BREAKER_SECONDS);
        }

        public Integer getRagSummaryCircuitBreakerSecondsAsInteger() {
            return getAsInteger(FessConfig.RAG_SUMMARY_CIRCUIT_BREAKER_SECONDS);
        }

        public String getRagSummaryRateLimitNoticeEnabled() {
            return get(FessConfig.RAG_SUMMARY_RATE_LIMIT_NOTICE_ENABLED);
        }

        public boolean isRagSummaryRateLimitNoticeEnabled() {
            return is(FessConfig.RAG_SUMMARY_RATE_LIMIT_NOTICE_ENABLED);
        }

        public String getRagSummaryCacheMaxEntries() {
            return get(FessConfig.RAG_SUMMARY_CACHE_MAX_ENTRIES);
        }

        public Integer getRagSummaryCacheMaxEntriesAsInteger() {
            return getAsInteger(FessConfig.RAG_SUMMARY_CACHE_MAX_ENTRIES);
        }

        public String getRagSummaryCacheTtlSeconds() {
            return get(FessConfig.RAG_SUMMARY_CACHE_TTL_SECONDS);
        }

        public Integer getRagSummaryCacheTtlSecondsAsInteger() {
            return getAsInteger(FessConfig.RAG_SUMMARY_CACHE_TTL_SECONDS);
        }

        public String getRagSummaryMaxTokens() {
            return get(FessConfig.RAG_SUMMARY_MAX_TOKENS);
        }

        public Integer getRagSummaryMaxTokensAsInteger() {
            return getAsInteger(FessConfig.RAG_SUMMARY_MAX_TOKENS);
        }

        public String getApiSummaryRateLimitPerUserPerMinute() {
            return get(FessConfig.API_SUMMARY_RATE_LIMIT_PER_USER_PER_MINUTE);
        }

        public Integer getApiSummaryRateLimitPerUserPerMinuteAsInteger() {
            return getAsInteger(FessConfig.API_SUMMARY_RATE_LIMIT_PER_USER_PER_MINUTE);
        }

        public String getApiSummaryStreamKeepaliveIntervalMs() {
            return get(FessConfig.API_SUMMARY_STREAM_KEEPALIVE_INTERVAL_MS);
        }

        public Integer getApiSummaryStreamKeepaliveIntervalMsAsInteger() {
            return getAsInteger(FessConfig.API_SUMMARY_STREAM_KEEPALIVE_INTERVAL_MS);
        }

        public String getIndexExportPath() {
            return get(FessConfig.INDEX_EXPORT_PATH);
        }

        public String getIndexExportExcludeFields() {
            return get(FessConfig.INDEX_EXPORT_EXCLUDE_FIELDS);
        }

        public String getIndexExportScrollSize() {
            return get(FessConfig.INDEX_EXPORT_SCROLL_SIZE);
        }

        public Integer getIndexExportScrollSizeAsInteger() {
            return getAsInteger(FessConfig.INDEX_EXPORT_SCROLL_SIZE);
        }

        public String getIndexExportFormat() {
            return get(FessConfig.INDEX_EXPORT_FORMAT);
        }

        public String getLogNotificationFlushInterval() {
            return get(FessConfig.LOG_NOTIFICATION_FLUSH_INTERVAL);
        }

        public Integer getLogNotificationFlushIntervalAsInteger() {
            return getAsInteger(FessConfig.LOG_NOTIFICATION_FLUSH_INTERVAL);
        }

        public String getLogNotificationMaxDetailsLength() {
            return get(FessConfig.LOG_NOTIFICATION_MAX_DETAILS_LENGTH);
        }

        public Integer getLogNotificationMaxDetailsLengthAsInteger() {
            return getAsInteger(FessConfig.LOG_NOTIFICATION_MAX_DETAILS_LENGTH);
        }

        public String getLogNotificationMaxDisplayEvents() {
            return get(FessConfig.LOG_NOTIFICATION_MAX_DISPLAY_EVENTS);
        }

        public Integer getLogNotificationMaxDisplayEventsAsInteger() {
            return getAsInteger(FessConfig.LOG_NOTIFICATION_MAX_DISPLAY_EVENTS);
        }

        public String getLogNotificationMaxMessageLength() {
            return get(FessConfig.LOG_NOTIFICATION_MAX_MESSAGE_LENGTH);
        }

        public Integer getLogNotificationMaxMessageLengthAsInteger() {
            return getAsInteger(FessConfig.LOG_NOTIFICATION_MAX_MESSAGE_LENGTH);
        }

        public String getLogNotificationSearchSize() {
            return get(FessConfig.LOG_NOTIFICATION_SEARCH_SIZE);
        }

        public Integer getLogNotificationSearchSizeAsInteger() {
            return getAsInteger(FessConfig.LOG_NOTIFICATION_SEARCH_SIZE);
        }

        public String getLogNotificationBufferSize() {
            return get(FessConfig.LOG_NOTIFICATION_BUFFER_SIZE);
        }

        public Integer getLogNotificationBufferSizeAsInteger() {
            return getAsInteger(FessConfig.LOG_NOTIFICATION_BUFFER_SIZE);
        }

        public String getLogNotificationInterval() {
            return get(FessConfig.LOG_NOTIFICATION_INTERVAL);
        }

        public Integer getLogNotificationIntervalAsInteger() {
            return getAsInteger(FessConfig.LOG_NOTIFICATION_INTERVAL);
        }

        public String getThemeDirectoryPath() {
            return get(FessConfig.THEME_DIRECTORY_PATH);
        }

        public String getThemeUploadMaxSize() {
            return get(FessConfig.THEME_UPLOAD_MAX_SIZE);
        }

        public Integer getThemeUploadMaxSizeAsInteger() {
            return getAsInteger(FessConfig.THEME_UPLOAD_MAX_SIZE);
        }

        public String getThemeUploadMaxExtractedSize() {
            return get(FessConfig.THEME_UPLOAD_MAX_EXTRACTED_SIZE);
        }

        public Integer getThemeUploadMaxExtractedSizeAsInteger() {
            return getAsInteger(FessConfig.THEME_UPLOAD_MAX_EXTRACTED_SIZE);
        }

        public String getThemeUploadMaxEntries() {
            return get(FessConfig.THEME_UPLOAD_MAX_ENTRIES);
        }

        public Integer getThemeUploadMaxEntriesAsInteger() {
            return getAsInteger(FessConfig.THEME_UPLOAD_MAX_ENTRIES);
        }

        public String getThemeUploadMaxCompressionRatio() {
            return get(FessConfig.THEME_UPLOAD_MAX_COMPRESSION_RATIO);
        }

        public Integer getThemeUploadMaxCompressionRatioAsInteger() {
            return getAsInteger(FessConfig.THEME_UPLOAD_MAX_COMPRESSION_RATIO);
        }

        public String getThemeUploadZipRatioMax() {
            return get(FessConfig.THEME_UPLOAD_ZIP_RATIO_MAX);
        }

        public Integer getThemeUploadZipRatioMaxAsInteger() {
            return getAsInteger(FessConfig.THEME_UPLOAD_ZIP_RATIO_MAX);
        }

        public String getThemeUploadZipRatioCheckThresholdBytes() {
            return get(FessConfig.THEME_UPLOAD_ZIP_RATIO_CHECK_THRESHOLD_BYTES);
        }

        public Integer getThemeUploadZipRatioCheckThresholdBytesAsInteger() {
            return getAsInteger(FessConfig.THEME_UPLOAD_ZIP_RATIO_CHECK_THRESHOLD_BYTES);
        }

        public String getThemeUploadAtticRetentionDays() {
            return get(FessConfig.THEME_UPLOAD_ATTIC_RETENTION_DAYS);
        }

        public String getThemeRepositories() {
            return get(FessConfig.THEME_REPOSITORIES);
        }

        public String getThemeIndexFrameAncestors() {
            return get(FessConfig.THEME_INDEX_FRAME_ANCESTORS);
        }

        public Integer getThemeUploadAtticRetentionDaysAsInteger() {
            return getAsInteger(FessConfig.THEME_UPLOAD_ATTIC_RETENTION_DAYS);
        }

        public String getThemeApiCsrfServerOrigins() {
            return get(FessConfig.THEME_API_CSRF_SERVER_ORIGINS);
        }

        public Integer getThemeApiCsrfServerOriginsAsInteger() {
            return getAsInteger(FessConfig.THEME_API_CSRF_SERVER_ORIGINS);
        }

        public String getThemeApiLoginRateLimitPerIpPerMinute() {
            return get(FessConfig.THEME_API_LOGIN_RATE_LIMIT_PER_IP_PER_MINUTE);
        }

        public Integer getThemeApiLoginRateLimitPerIpPerMinuteAsInteger() {
            return getAsInteger(FessConfig.THEME_API_LOGIN_RATE_LIMIT_PER_IP_PER_MINUTE);
        }

        public String getThemeApiLoginRateLimitPerUserPerMinute() {
            return get(FessConfig.THEME_API_LOGIN_RATE_LIMIT_PER_USER_PER_MINUTE);
        }

        public Integer getThemeApiLoginRateLimitPerUserPerMinuteAsInteger() {
            return getAsInteger(FessConfig.THEME_API_LOGIN_RATE_LIMIT_PER_USER_PER_MINUTE);
        }

        public String getThemeApiLoginLockoutSeconds() {
            return get(FessConfig.THEME_API_LOGIN_LOCKOUT_SECONDS);
        }

        public Integer getThemeApiLoginLockoutSecondsAsInteger() {
            return getAsInteger(FessConfig.THEME_API_LOGIN_LOCKOUT_SECONDS);
        }

        public String getThemeApiLoginRateLimitMaxEntries() {
            return get(FessConfig.THEME_API_LOGIN_RATE_LIMIT_MAX_ENTRIES);
        }

        public Integer getThemeApiLoginRateLimitMaxEntriesAsInteger() {
            return getAsInteger(FessConfig.THEME_API_LOGIN_RATE_LIMIT_MAX_ENTRIES);
        }

        public String getThemeApiLoginRateLimitSweepIntervalSeconds() {
            return get(FessConfig.THEME_API_LOGIN_RATE_LIMIT_SWEEP_INTERVAL_SECONDS);
        }

        public Integer getThemeApiLoginRateLimitSweepIntervalSecondsAsInteger() {
            return getAsInteger(FessConfig.THEME_API_LOGIN_RATE_LIMIT_SWEEP_INTERVAL_SECONDS);
        }

        public String getThemeApiLoginRateLimitIdleWindowSeconds() {
            return get(FessConfig.THEME_API_LOGIN_RATE_LIMIT_IDLE_WINDOW_SECONDS);
        }

        public Integer getThemeApiLoginRateLimitIdleWindowSecondsAsInteger() {
            return getAsInteger(FessConfig.THEME_API_LOGIN_RATE_LIMIT_IDLE_WINDOW_SECONDS);
        }

        public String getApiChatStreamKeepaliveIntervalMs() {
            return get(FessConfig.API_CHAT_STREAM_KEEPALIVE_INTERVAL_MS);
        }

        public Integer getApiChatStreamKeepaliveIntervalMsAsInteger() {
            return getAsInteger(FessConfig.API_CHAT_STREAM_KEEPALIVE_INTERVAL_MS);
        }

        public String getPasskeyEnabled() {
            return get(FessConfig.PASSKEY_ENABLED);
        }

        public boolean isPasskeyEnabled() {
            return is(FessConfig.PASSKEY_ENABLED);
        }

        public String getPasskeyRpId() {
            return get(FessConfig.PASSKEY_RP_ID);
        }

        public Integer getPasskeyRpIdAsInteger() {
            return getAsInteger(FessConfig.PASSKEY_RP_ID);
        }

        public String getPasskeyRpName() {
            return get(FessConfig.PASSKEY_RP_NAME);
        }

        public String getPasskeyOrigins() {
            return get(FessConfig.PASSKEY_ORIGINS);
        }

        public Integer getPasskeyOriginsAsInteger() {
            return getAsInteger(FessConfig.PASSKEY_ORIGINS);
        }

        @Override
        protected java.util.Map<String, String> prepareGeneratedDefaultMap() {
            java.util.Map<String, String> defaultMap = super.prepareGeneratedDefaultMap();
            defaultMap.put(FessConfig.DOMAIN_TITLE, "Fess");
            defaultMap.put(FessConfig.search_engine_TYPE, "default");
            defaultMap.put(FessConfig.search_engine_HTTP_URL, "http://localhost:9200");
            defaultMap.put(FessConfig.search_engine_HTTP_SSL_certificate_authorities, "");
            defaultMap.put(FessConfig.search_engine_USERNAME, "");
            defaultMap.put(FessConfig.search_engine_PASSWORD, "");
            defaultMap.put(FessConfig.search_engine_heartbeat_interval, "10000");
            defaultMap.put(FessConfig.search_engine_http_connection_timeout, "10000");
            defaultMap.put(FessConfig.search_engine_http_socket_timeout, "300000");
            defaultMap.put(FessConfig.APP_CIPHER_ALGORITHM, "aes");
            defaultMap.put(FessConfig.APP_CIPHER_KEY, "___change__me___");
            defaultMap.put(FessConfig.APP_DIGEST_ALGORITHM, "sha256");
            defaultMap.put(FessConfig.APP_PASSWORD_ALGORITHM, "bcrypt");
            defaultMap.put(FessConfig.APP_PASSWORD_BCRYPT_COST, "10");
            defaultMap.put(FessConfig.APP_PASSWORD_UPGRADE_ENABLED, "true");
            defaultMap.put(FessConfig.APP_ENCRYPT_PROPERTY_PATTERN, "(?i).*password|.*passphrase|.*key|.*token|.*secret");
            defaultMap.put(FessConfig.APP_LOG_SENSITIVE_PROPERTY_PATTERN,
                    ".*password.*|.*secret.*|.*key.*|.*token.*|.*credential.*|.*auth.*|.*private.*");
            defaultMap.put(FessConfig.APP_EXTENSION_NAMES, "");
            defaultMap.put(FessConfig.APP_AUDIT_LOG_FORMAT, "");
            defaultMap.put(FessConfig.SCRIPT_AUDIT_LOG_ENABLED, "true");
            defaultMap.put(FessConfig.SCRIPT_AUDIT_LOG_MAX_LENGTH, "100");
            defaultMap.put(FessConfig.JVM_CRAWLER_OPTIONS,
                    "-Djava.awt.headless=true\n-Dfile.encoding=UTF-8\n-Djna.nosys=true\n-Djdk.io.permissionsUseCanonicalPath=true\n-Dhttp.maxConnections=20\n-Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager\n-server\n-Xms128m\n-Xmx512m\n-XX:MaxMetaspaceSize=128m\n-XX:CompressedClassSpaceSize=32m\n-XX:-UseGCOverheadLimit\n-XX:+UseTLAB\n-XX:+DisableExplicitGC\n-XX:-HeapDumpOnOutOfMemoryError\n-XX:-OmitStackTraceInFastThrow\n-XX:+UnlockExperimentalVMOptions\n-XX:+UseG1GC\n-XX:InitiatingHeapOccupancyPercent=45\n-XX:G1HeapRegionSize=1m\n-XX:MaxGCPauseMillis=60000\n-XX:G1NewSizePercent=5\n-XX:G1MaxNewSizePercent=5\n-Djcifs.client.responseTimeout=30000\n-Djcifs.client.soTimeout=35000\n-Djcifs.client.connTimeout=60000\n-Djcifs.client.sessionTimeout=60000\n-Dio.netty.noUnsafe=true\n-Dio.netty.noKeySetOptimization=true\n-Dio.netty.recycler.maxCapacityPerThread=0\n-Dlog4j.shutdownHookEnabled=false\n-Dlog4j2.formatMsgNoLookups=true\n-Dlog4j2.disable.jmx=true\n-Dlog4j.skipJansi=true\n-Dsun.java2d.cmm=sun.java2d.cmm.kcms.KcmsServiceProvider\n-Dorg.apache.pdfbox.rendering.UsePureJavaCMYKConversion=true\n");
            defaultMap.put(FessConfig.JVM_SUGGEST_OPTIONS,
                    "-Djava.awt.headless=true\n-Dfile.encoding=UTF-8\n-Djna.nosys=true\n-Djdk.io.permissionsUseCanonicalPath=true\n-Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager\n-server\n-Xms128m\n-Xmx256m\n-XX:MaxMetaspaceSize=128m\n-XX:CompressedClassSpaceSize=32m\n-XX:-UseGCOverheadLimit\n-XX:+UseTLAB\n-XX:+DisableExplicitGC\n-XX:-HeapDumpOnOutOfMemoryError\n-XX:+UnlockExperimentalVMOptions\n-XX:+UseG1GC\n-XX:InitiatingHeapOccupancyPercent=45\n-XX:G1HeapRegionSize=1m\n-XX:MaxGCPauseMillis=60000\n-XX:G1NewSizePercent=5\n-XX:G1MaxNewSizePercent=30\n-Dio.netty.noUnsafe=true\n-Dio.netty.noKeySetOptimization=true\n-Dio.netty.recycler.maxCapacityPerThread=0\n-Dlog4j.shutdownHookEnabled=false\n-Dlog4j2.disable.jmx=true\n-Dlog4j2.formatMsgNoLookups=true\n-Dlog4j.skipJansi=true\n");
            defaultMap.put(FessConfig.JVM_CHUNK_OPTIONS,
                    "-Djava.awt.headless=true\n-Dfile.encoding=UTF-8\n-Djna.nosys=true\n-Djdk.io.permissionsUseCanonicalPath=true\n-Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager\n-server\n-Xms128m\n-Xmx1g\n-XX:MaxMetaspaceSize=128m\n-XX:CompressedClassSpaceSize=32m\n-XX:-UseGCOverheadLimit\n-XX:+UseTLAB\n-XX:+DisableExplicitGC\n-XX:-HeapDumpOnOutOfMemoryError\n-XX:+UnlockExperimentalVMOptions\n-XX:+UseG1GC\n-XX:InitiatingHeapOccupancyPercent=45\n-XX:G1HeapRegionSize=1m\n-XX:MaxGCPauseMillis=60000\n-XX:G1NewSizePercent=5\n-XX:G1MaxNewSizePercent=30\n-Dio.netty.noUnsafe=true\n-Dio.netty.noKeySetOptimization=true\n-Dio.netty.recycler.maxCapacityPerThread=0\n-Dlog4j.shutdownHookEnabled=false\n-Dlog4j2.disable.jmx=true\n-Dlog4j2.formatMsgNoLookups=true\n-Dlog4j.skipJansi=true\n");
            defaultMap.put(FessConfig.JVM_THUMBNAIL_OPTIONS,
                    "-Djava.awt.headless=true\n-Dfile.encoding=UTF-8\n-Djna.nosys=true\n-Djdk.io.permissionsUseCanonicalPath=true\n-Djava.util.logging.manager=org.apache.logging.log4j.jul.LogManager\n-server\n-Xms128m\n-Xmx256m\n-XX:MaxMetaspaceSize=128m\n-XX:CompressedClassSpaceSize=32m\n-XX:-UseGCOverheadLimit\n-XX:+UseTLAB\n-XX:+DisableExplicitGC\n-XX:-HeapDumpOnOutOfMemoryError\n-XX:-OmitStackTraceInFastThrow\n-XX:+UnlockExperimentalVMOptions\n-XX:+UseG1GC\n-XX:InitiatingHeapOccupancyPercent=45\n-XX:G1HeapRegionSize=4m\n-XX:MaxGCPauseMillis=60000\n-XX:G1NewSizePercent=5\n-XX:G1MaxNewSizePercent=50\n-Djcifs.client.responseTimeout=30000\n-Djcifs.client.soTimeout=35000\n-Djcifs.client.connTimeout=60000\n-Djcifs.client.sessionTimeout=60000\n-Dio.netty.noUnsafe=true\n-Dio.netty.noKeySetOptimization=true\n-Dio.netty.recycler.maxCapacityPerThread=0\n-Dlog4j.shutdownHookEnabled=false\n-Dlog4j2.disable.jmx=true\n-Dlog4j2.formatMsgNoLookups=true\n-Dlog4j.skipJansi=true\n-Dsun.java2d.cmm=sun.java2d.cmm.kcms.KcmsServiceProvider\n-Dorg.apache.pdfbox.rendering.UsePureJavaCMYKConversion=true\n");
            defaultMap.put(FessConfig.JOB_SYSTEM_JOB_IDS, "default_crawler");
            defaultMap.put(FessConfig.JOB_TEMPLATE_TITLE_WEB, "Web Crawler - {0}");
            defaultMap.put(FessConfig.JOB_TEMPLATE_TITLE_FILE, "File Crawler - {0}");
            defaultMap.put(FessConfig.JOB_TEMPLATE_TITLE_DATA, "Data Crawler - {0}");
            defaultMap.put(FessConfig.JOB_TEMPLATE_SCRIPT,
                    "return container.getComponent(\"crawlJob\").logLevel(\"info\").webConfigIds([{0}]).fileConfigIds([{1}]).dataConfigIds([{2}]).jobExecutor(executor).execute();");
            defaultMap.put(FessConfig.JOB_MAX_CRAWLER_PROCESSES, "0");
            defaultMap.put(FessConfig.JOB_DEFAULT_SCRIPT, "javascript");
            defaultMap.put(FessConfig.JOB_SYSTEM_PROPERTY_FILTER_PATTERN, "");
            defaultMap.put(FessConfig.JOB_STOP_PROCESSES_ON_SHUTDOWN, "true");
            defaultMap.put(FessConfig.PROCESSORS, "0");
            defaultMap.put(FessConfig.JAVA_COMMAND_PATH, "java");
            defaultMap.put(FessConfig.PYTHON_COMMAND_PATH, "python");
            defaultMap.put(FessConfig.PATH_ENCODING, "UTF-8");
            defaultMap.put(FessConfig.USE_OWN_TMP_DIR, "true");
            defaultMap.put(FessConfig.MAX_LOG_OUTPUT_LENGTH, "4000");
            defaultMap.put(FessConfig.ADAPTIVE_LOAD_CONTROL, "50");
            defaultMap.put(FessConfig.WEB_LOAD_CONTROL, "100");
            defaultMap.put(FessConfig.API_LOAD_CONTROL, "100");
            defaultMap.put(FessConfig.LOAD_CONTROL_MONITOR_INTERVAL, "1");
            defaultMap.put(FessConfig.SUPPORTED_LANGUAGES,
                    "ar,bg,bn,ca,ckb_IQ,cs,da,de,el,en_IE,en,es,et,eu,fa,fi,fr,gl,gu,he,hi,hr,hu,hy,id,it,ja,ko,lt,lv,mk,ml,nl,no,pa,pl,pt_BR,pt,ro,ru,si,sq,sv,ta,te,th,tl,tr,uk,ur,vi,zh_CN,zh_TW,zh");
            defaultMap.put(FessConfig.API_ACCESS_TOKEN_LENGTH, "60");
            defaultMap.put(FessConfig.API_ACCESS_TOKEN_REQUEST_PARAMETER, "");
            defaultMap.put(FessConfig.API_ADMIN_ACCESS_PERMISSIONS, "Radmin-api");
            defaultMap.put(FessConfig.API_SEARCH_ACCEPT_REFERERS, "");
            defaultMap.put(FessConfig.API_SEARCH_SCROLL, "false");
            defaultMap.put(FessConfig.API_SEARCH_EXPORT, "false");
            defaultMap.put(FessConfig.API_SEARCH_EXPORT_MAX_SIZE, "1000");
            defaultMap.put(FessConfig.API_SEARCH_EXPORT_FIELDS, "title,url_link,last_modified,content_length,filetype");
            defaultMap.put(FessConfig.API_SEARCH_EXPORT_RATE_LIMIT_PER_MINUTE, "10");
            defaultMap.put(FessConfig.API_SEARCH_SIMILAR, "false");
            defaultMap.put(FessConfig.API_SEARCH_SIMILAR_RATE_LIMIT_PER_MINUTE, "30");
            defaultMap.put(FessConfig.API_JSON_RESPONSE_HEADERS, "Referrer-Policy:strict-origin-when-cross-origin");
            defaultMap.put(FessConfig.API_JSON_RESPONSE_EXCEPTION_INCLUDED, "false");
            defaultMap.put(FessConfig.API_GSA_RESPONSE_HEADERS, "Referrer-Policy:strict-origin-when-cross-origin");
            defaultMap.put(FessConfig.API_GSA_RESPONSE_EXCEPTION_INCLUDED, "false");
            defaultMap.put(FessConfig.API_DASHBOARD_RESPONSE_HEADERS, "Referrer-Policy:strict-origin-when-cross-origin");
            defaultMap.put(FessConfig.API_CORS_ALLOW_ORIGIN, "*");
            defaultMap.put(FessConfig.API_CORS_ALLOW_METHODS, "GET, POST, OPTIONS, DELETE, PUT");
            defaultMap.put(FessConfig.API_CORS_MAX_AGE, "3600");
            defaultMap.put(FessConfig.API_CORS_ALLOW_HEADERS,
                    "Origin, Content-Type, Accept, Authorization, X-Requested-With, X-Fess-CSRF-Token");
            defaultMap.put(FessConfig.API_CORS_ALLOW_CREDENTIALS, "true");
            defaultMap.put(FessConfig.API_JSONP_ENABLED, "false");
            defaultMap.put(FessConfig.API_PING_search_engine_FIELDS, "status,timed_out");
            defaultMap.put(FessConfig.RATE_LIMIT_ENABLED, "false");
            defaultMap.put(FessConfig.RATE_LIMIT_REQUESTS_PER_WINDOW, "100");
            defaultMap.put(FessConfig.RATE_LIMIT_WINDOW_MS, "60000");
            defaultMap.put(FessConfig.RATE_LIMIT_BLOCK_DURATION_MS, "300000");
            defaultMap.put(FessConfig.RATE_LIMIT_RETRY_AFTER_SECONDS, "60");
            defaultMap.put(FessConfig.RATE_LIMIT_WHITELIST_IPS, "127.0.0.1,::1");
            defaultMap.put(FessConfig.RATE_LIMIT_BLOCKED_IPS, "");
            defaultMap.put(FessConfig.RATE_LIMIT_TRUSTED_PROXIES, "127.0.0.1,::1");
            defaultMap.put(FessConfig.RATE_LIMIT_CLEANUP_INTERVAL, "1000");
            defaultMap.put(FessConfig.RATE_LIMIT_IPV6_PREFIX_LENGTH, "64");
            defaultMap.put(FessConfig.BOT_CHALLENGE_ENABLED, "false");
            defaultMap.put(FessConfig.BOT_CHALLENGE_SECRET, "");
            defaultMap.put(FessConfig.BOT_CHALLENGE_TTL_SECONDS, "1800");
            defaultMap.put(FessConfig.BOT_CHALLENGE_POW_DIFFICULTY_BITS, "16");
            defaultMap.put(FessConfig.BOT_CHALLENGE_PATHS,
                    "/search,/chat,/api/v2/search,/api/v2/chat,/api/v2/documents,/api/v2/related-content,/api/v2/related-queries,/api/v1,/json,/suggest");
            defaultMap.put(FessConfig.BOT_CHALLENGE_EXEMPT_IPS, "");
            defaultMap.put(FessConfig.BOT_CHALLENGE_EXEMPT_USER_AGENTS, "Googlebot,bingbot");
            defaultMap.put(FessConfig.VIRTUAL_HOST_HEADERS, "");
            defaultMap.put(FessConfig.HTTP_PROXY_HOST, "");
            defaultMap.put(FessConfig.HTTP_PROXY_PORT, "8080");
            defaultMap.put(FessConfig.HTTP_PROXY_USERNAME, "");
            defaultMap.put(FessConfig.HTTP_PROXY_PASSWORD, "");
            defaultMap.put(FessConfig.HTTP_FILEUPLOAD_MAX_SIZE, "262144000");
            defaultMap.put(FessConfig.HTTP_FILEUPLOAD_THRESHOLD_SIZE, "262144");
            defaultMap.put(FessConfig.HTTP_FILEUPLOAD_MAX_FILE_COUNT, "10");
            defaultMap.put(FessConfig.CRAWLER_HTTP_thread_pool_SIZE, "0");
            defaultMap.put(FessConfig.CRAWLER_DATA_SERIALIZER, "kryo");
            defaultMap.put(FessConfig.CRAWLER_DATA_MAX_BYTES, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_MAX_CONTENT_LENGTH_MIMETYPES, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_MAX_SITE_LENGTH, "100");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_SITE_ENCODING, "UTF-8");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_UNKNOWN_HOSTNAME, "unknown");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_USE_SITE_ENCODING_ON_ENGLISH, "false");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_APPEND_DATA, "true");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_APPEND_FILENAME, "false");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_MAX_ALPHANUM_TERM_SIZE, "20");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_MAX_SYMBOL_TERM_SIZE, "10");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_DUPLICATE_TERM_REMOVED, "false");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_SPACE_CHARS,
                    "u0009u000Au000Bu000Cu000Du001Cu001Du001Eu001Fu0020u00A0u1680u180Eu2000u2001u2002u2003u2004u2005u2006u2007u2008u2009u200Au200Bu200Cu202Fu205Fu3000uFEFFuFFFDu00B6");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FULLSTOP_CHARS, "u002eu06d4u2e3cu3002");
            defaultMap.put(FessConfig.CRAWLER_CRAWLING_DATA_ENCODING, "UTF-8");
            defaultMap.put(FessConfig.CRAWLER_WEB_PROTOCOLS, "http,https");
            defaultMap.put(FessConfig.CRAWLER_FILE_PROTOCOLS, "file,smb,smb1,ftp");
            defaultMap.put(FessConfig.CRAWLER_DATA_ENV_PARAM_KEY_PATTERN, "^FESS_ENV_.*");
            defaultMap.put(FessConfig.CRAWLER_IGNORE_ROBOTS_TXT, "false");
            defaultMap.put(FessConfig.CRAWLER_IGNORE_ROBOTS_TAGS, "false");
            defaultMap.put(FessConfig.CRAWLER_IGNORE_CONTENT_EXCEPTION, "true");
            defaultMap.put(FessConfig.CRAWLER_IGNORE_MAX_CONTENT_LENGTH_EXCEPTION, "true");
            defaultMap.put(FessConfig.CRAWLER_IGNORE_ZIP_BOMB_EXCEPTION, "true");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_COMPRESSION_RATIO, "2");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_UNCOMPRESSION_SIZE, "10000000");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_TIKA_MAX_TEXT_BYTES, "");
            defaultMap.put(FessConfig.CRAWLER_FAILURE_URL_STATUS_CODES, "404,403,410,401,5xx");
            defaultMap.put(FessConfig.CRAWLER_SYSTEM_MONITOR_INTERVAL, "60");
            defaultMap.put(FessConfig.CRAWLER_PROGRESS_INTERVAL, "10");
            defaultMap.put(FessConfig.CRAWLER_HOTTHREAD_ignore_idle_threads, "true");
            defaultMap.put(FessConfig.CRAWLER_HOTTHREAD_INTERVAL, "500ms");
            defaultMap.put(FessConfig.CRAWLER_HOTTHREAD_SNAPSHOTS, "10");
            defaultMap.put(FessConfig.CRAWLER_HOTTHREAD_THREADS, "3");
            defaultMap.put(FessConfig.CRAWLER_HOTTHREAD_TIMEOUT, "30s");
            defaultMap.put(FessConfig.CRAWLER_HOTTHREAD_TYPE, "cpu");
            defaultMap.put(FessConfig.CRAWLER_METADATA_CONTENT_EXCLUDES,
                    "resourceName,X-Parsed-By,Content-Encoding.*,Content-Type.*,X-TIKA.*,tk:.*,X-FESS.*");
            defaultMap.put(FessConfig.CRAWLER_METADATA_CONTENT_IMAGE_INCLUDES,
                    "dc:title,dc:description,dc:creator,dc:subject,dc:rights,w:Comments,Exif IFD0:Image Description,Exif IFD0:Artist,Exif IFD0:Copyright,Exif IFD0:Windows XP .*,Exif SubIFD:User Comment,Object Name,Headline,Caption/Abstract,By-line,By-line Title,Credit,Source,Copyright Notice,Sub-location,City,Province/State,Country/Primary Location Name,Special Instructions,tEXt tEXtEntry,iTXt iTXtEntry,zTXt zTXtEntry");
            defaultMap.put(FessConfig.CRAWLER_METADATA_NAME_MAPPING,
                    "title=title:string\nTitle=title:string\ndc:title=title:string\nfrontmatter.title=title:string\n");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_CONTENT_XPATH, "//BODY");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_LANG_XPATH, "//HTML/@lang");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_DIGEST_XPATH, "//META[@name='description']/@content");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_CANONICAL_XPATH, "//LINK[@rel='canonical'][1]/@href");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_PRUNED_TAGS,
                    "noscript,script,style,template,header,footer,aside,nav,a[rel=nofollow]");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_MAX_DIGEST_LENGTH, "120");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_LANG, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_INDEX_PATTERNS, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_EXCLUDE_INDEX_PATTERNS,
                    "(?i).*(css|js|jpeg|jpg|gif|png|bmp|wmv|xml|ico|exe)");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_INCLUDE_SEARCH_PATTERNS, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_HTML_DEFAULT_EXCLUDE_SEARCH_PATTERNS, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_NAME_ENCODING, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_NO_TITLE_LABEL, "No title.");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_IGNORE_EMPTY_CONTENT, "false");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_MAX_TITLE_LENGTH, "100");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_MAX_DIGEST_LENGTH, "200");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_APPEND_META_CONTENT, "true");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_APPEND_BODY_CONTENT, "true");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_LANG, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_INDEX_PATTERNS, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_INDEX_PATTERNS, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_INCLUDE_SEARCH_PATTERNS, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_DEFAULT_EXCLUDE_SEARCH_PATTERNS, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_OWNER_ENABLED, "true");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_FILE_LAST_MODIFIER_ENABLED, "true");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_CACHE_ENABLED, "true");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_CACHE_MAX_SIZE, "2621440");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_CACHE_SUPPORTED_MIMETYPES, "text/html");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_CACHE_HTML_MIMETYPES, "text/html");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_MIMETYPE_EXTENSION_OVERRIDES, "");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_OCR_ENABLED, "false");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_OCR_LANGUAGE, "eng");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_OCR_TIMEOUT, "120");
            defaultMap.put(FessConfig.CRAWLER_DOCUMENT_OCR_PDF_MAX_SIZE, "0");
            defaultMap.put(FessConfig.INDEXER_THREAD_DUMP_ENABLED, "true");
            defaultMap.put(FessConfig.INDEXER_UNPROCESSED_DOCUMENT_SIZE, "1000");
            defaultMap.put(FessConfig.INDEXER_CLICK_COUNT_ENABLED, "true");
            defaultMap.put(FessConfig.INDEXER_FAVORITE_COUNT_ENABLED, "true");
            defaultMap.put(FessConfig.INDEXER_WEBFS_COMMIT_MARGIN_TIME, "5000");
            defaultMap.put(FessConfig.INDEXER_WEBFS_MAX_EMPTY_LIST_COUNT, "3600");
            defaultMap.put(FessConfig.INDEXER_WEBFS_UPDATE_INTERVAL, "10000");
            defaultMap.put(FessConfig.INDEXER_WEBFS_MAX_DOCUMENT_CACHE_SIZE, "10");
            defaultMap.put(FessConfig.INDEXER_WEBFS_MAX_DOCUMENT_REQUEST_SIZE, "1048576");
            defaultMap.put(FessConfig.INDEXER_DATA_MAX_DOCUMENT_CACHE_SIZE, "10000");
            defaultMap.put(FessConfig.INDEXER_DATA_MAX_DOCUMENT_REQUEST_SIZE, "1048576");
            defaultMap.put(FessConfig.INDEXER_DATA_MAX_DELETE_CACHE_SIZE, "100");
            defaultMap.put(FessConfig.INDEXER_DATA_MAX_REDIRECT_COUNT, "10");
            defaultMap.put(FessConfig.INDEXER_LANGUAGE_FIELDS, "content,important_content,title");
            defaultMap.put(FessConfig.INDEXER_LANGUAGE_DETECT_LENGTH, "1000");
            defaultMap.put(FessConfig.INDEXER_MAX_RESULT_WINDOW_SIZE, "10000");
            defaultMap.put(FessConfig.INDEXER_MAX_SEARCH_DOC_SIZE, "50000");
            defaultMap.put(FessConfig.INDEX_CODEC, "default");
            defaultMap.put(FessConfig.INDEX_number_of_shards, "5");
            defaultMap.put(FessConfig.INDEX_auto_expand_replicas, "0-1");
            defaultMap.put(FessConfig.INDEX_ID_DIGEST_ALGORITHM, "SHA-512");
            defaultMap.put(FessConfig.INDEX_USER_initial_password, "admin");
            defaultMap.put(FessConfig.INDEX_FIELD_favorite_count, "favorite_count");
            defaultMap.put(FessConfig.INDEX_FIELD_click_count, "click_count");
            defaultMap.put(FessConfig.INDEX_FIELD_config_id, "config_id");
            defaultMap.put(FessConfig.INDEX_FIELD_EXPIRES, "expires");
            defaultMap.put(FessConfig.INDEX_FIELD_URL, "url");
            defaultMap.put(FessConfig.INDEX_FIELD_doc_id, "doc_id");
            defaultMap.put(FessConfig.INDEX_FIELD_ID, "_id");
            defaultMap.put(FessConfig.INDEX_FIELD_VERSION, "_version");
            defaultMap.put(FessConfig.INDEX_FIELD_seq_no, "_seq_no");
            defaultMap.put(FessConfig.INDEX_FIELD_primary_term, "_primary_term");
            defaultMap.put(FessConfig.INDEX_FIELD_LANG, "lang");
            defaultMap.put(FessConfig.INDEX_FIELD_has_cache, "has_cache");
            defaultMap.put(FessConfig.INDEX_FIELD_last_modified, "last_modified");
            defaultMap.put(FessConfig.INDEX_FIELD_ETAG, "etag");
            defaultMap.put(FessConfig.INDEX_FIELD_OWNER, "owner");
            defaultMap.put(FessConfig.INDEX_FIELD_last_modifier, "last_modifier");
            defaultMap.put(FessConfig.INDEX_FIELD_ANCHOR, "anchor");
            defaultMap.put(FessConfig.INDEX_FIELD_SEGMENT, "segment");
            defaultMap.put(FessConfig.INDEX_FIELD_ROLE, "role");
            defaultMap.put(FessConfig.INDEX_FIELD_BOOST, "boost");
            defaultMap.put(FessConfig.INDEX_FIELD_CREATED, "created");
            defaultMap.put(FessConfig.INDEX_FIELD_TIMESTAMP, "timestamp");
            defaultMap.put(FessConfig.INDEX_FIELD_LABEL, "label");
            defaultMap.put(FessConfig.INDEX_FIELD_TAG, "tag");
            defaultMap.put(FessConfig.INDEX_FIELD_MIMETYPE, "mimetype");
            defaultMap.put(FessConfig.INDEX_FIELD_parent_id, "parent_id");
            defaultMap.put(FessConfig.INDEX_FIELD_important_content, "important_content");
            defaultMap.put(FessConfig.INDEX_FIELD_CONTENT, "content");
            defaultMap.put(FessConfig.INDEX_FIELD_content_minhash_bits, "content_minhash_bits");
            defaultMap.put(FessConfig.INDEX_FIELD_CACHE, "cache");
            defaultMap.put(FessConfig.INDEX_FIELD_DIGEST, "digest");
            defaultMap.put(FessConfig.INDEX_FIELD_TITLE, "title");
            defaultMap.put(FessConfig.INDEX_FIELD_HOST, "host");
            defaultMap.put(FessConfig.INDEX_FIELD_SITE, "site");
            defaultMap.put(FessConfig.INDEX_FIELD_content_length, "content_length");
            defaultMap.put(FessConfig.INDEX_FIELD_FILETYPE, "filetype");
            defaultMap.put(FessConfig.INDEX_FIELD_FILENAME, "filename");
            defaultMap.put(FessConfig.INDEX_FIELD_THUMBNAIL, "thumbnail");
            defaultMap.put(FessConfig.INDEX_FIELD_virtual_host, "virtual_host");
            defaultMap.put(FessConfig.RESPONSE_FIELD_content_title, "content_title");
            defaultMap.put(FessConfig.RESPONSE_FIELD_content_description, "content_description");
            defaultMap.put(FessConfig.RESPONSE_FIELD_url_link, "url_link");
            defaultMap.put(FessConfig.RESPONSE_FIELD_site_path, "site_path");
            defaultMap.put(FessConfig.RESPONSE_MAX_TITLE_LENGTH, "50");
            defaultMap.put(FessConfig.RESPONSE_MAX_SITE_PATH_LENGTH, "100");
            defaultMap.put(FessConfig.RESPONSE_HIGHLIGHT_content_title_ENABLED, "true");
            defaultMap.put(FessConfig.RESPONSE_INLINE_MIMETYPES, "application/pdf,text/plain");
            defaultMap.put(FessConfig.RESPONSE_HEADERS,
                    "text/html=X-XSS-Protection: 1; mode=block\ntext/html=X-Frame-Options: SAMEORIGIN\n");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_SEARCH_INDEX, "fess.search");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_UPDATE_INDEX, "fess.update");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_SUGGEST_INDEX, "fess");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_CRAWLER_INDEX, "fess_crawler");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_shards, "10");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_CRAWLER_DATA_number_of_shards, "10");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_CRAWLER_FILTER_number_of_shards, "10");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_CRAWLER_QUEUE_number_of_replicas, "1");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_CRAWLER_DATA_number_of_replicas, "1");
            defaultMap.put(FessConfig.INDEX_DOCUMENT_CRAWLER_FILTER_number_of_replicas, "1");
            defaultMap.put(FessConfig.INDEX_CONFIG_INDEX, "fess_config");
            defaultMap.put(FessConfig.INDEX_USER_INDEX, "fess_user");
            defaultMap.put(FessConfig.INDEX_LOG_INDEX, "fess_log");
            defaultMap.put(FessConfig.INDEX_DICTIONARY_PREFIX, "");
            defaultMap.put(FessConfig.INDEX_ADMIN_ARRAY_FIELDS, "lang,role,label,anchor,virtual_host");
            defaultMap.put(FessConfig.INDEX_ADMIN_DATE_FIELDS, "expires,created,timestamp,last_modified");
            defaultMap.put(FessConfig.INDEX_ADMIN_INTEGER_FIELDS, "");
            defaultMap.put(FessConfig.INDEX_ADMIN_LONG_FIELDS, "content_length,favorite_count,click_count");
            defaultMap.put(FessConfig.INDEX_ADMIN_FLOAT_FIELDS, "boost");
            defaultMap.put(FessConfig.INDEX_ADMIN_DOUBLE_FIELDS, "");
            defaultMap.put(FessConfig.INDEX_ADMIN_REQUIRED_FIELDS, "url,title,role,boost");
            defaultMap.put(FessConfig.INDEX_SEARCH_TIMEOUT, "3m");
            defaultMap.put(FessConfig.INDEX_SCROLL_SEARCH_TIMEOUT, "3m");
            defaultMap.put(FessConfig.INDEX_INDEX_TIMEOUT, "3m");
            defaultMap.put(FessConfig.INDEX_BULK_TIMEOUT, "3m");
            defaultMap.put(FessConfig.INDEX_DELETE_TIMEOUT, "3m");
            defaultMap.put(FessConfig.INDEX_HEALTH_TIMEOUT, "10m");
            defaultMap.put(FessConfig.INDEX_INDICES_TIMEOUT, "1m");
            defaultMap.put(FessConfig.INDEX_FILETYPE,
                    "text/html=html\napplication/msword=word\napplication/vnd.openxmlformats-officedocument.wordprocessingml.document=word\napplication/vnd.ms-excel=excel\napplication/vnd.ms-excel.sheet.2=excel\napplication/vnd.ms-excel.sheet.3=excel\napplication/vnd.ms-excel.sheet.4=excel\napplication/vnd.ms-excel.workspace.3=excel\napplication/vnd.ms-excel.workspace.4=excel\napplication/vnd.openxmlformats-officedocument.spreadsheetml.sheet=excel\napplication/vnd.ms-powerpoint=powerpoint\napplication/vnd.openxmlformats-officedocument.presentationml.presentation=powerpoint\napplication/vnd.oasis.opendocument.text=odt\napplication/vnd.oasis.opendocument.spreadsheet=ods\napplication/vnd.oasis.opendocument.presentation=odp\napplication/pdf=pdf\napplication/x-fictionbook+xml=fb2\napplication/e-pub+zip=epub\napplication/x-ibooks+zip=ibooks\ntext/plain=txt\napplication/rtf=rtf\napplication/vnd.ms-htmlhelp=chm\napplication/zip=zip\napplication/x-7z-comressed=7z\napplication/x-bzip=bz\napplication/x-bzip2=bz2\napplication/x-tar=tar\napplication/x-rar-compressed=rar\nvideo/3gp=3gp\nvideo/3g2=3g2\nvideo/x-msvideo=avi\nvideo/x-flv=flv\nvideo/mpeg=mpeg\nvideo/mp4=mp4\nvideo/ogv=ogv\nvideo/quicktime=qt\nvideo/x-m4v=m4v\naudio/x-aif=aif\naudio/midi=midi\naudio/mpga=mpga\naudio/mp4=mp4a\naudio/ogg=oga\naudio/x-wav=wav\nimage/webp=webp\nimage/bmp=bmp\nimage/x-icon=ico\nimage/x-icon=ico\nimage/png=png\nimage/svg+xml=svg\nimage/tiff=tiff\nimage/jpeg=jpg\n");
            defaultMap.put(FessConfig.INDEX_REINDEX_SIZE, "100");
            defaultMap.put(FessConfig.INDEX_REINDEX_BODY,
                    "{\"source\":{\"index\":\"__SOURCE_INDEX__\",\"size\":__SIZE__},\"dest\":{\"index\":\"__DEST_INDEX__\"},\"script\":{\"source\":\"__SCRIPT_SOURCE__\"}}");
            defaultMap.put(FessConfig.INDEX_REINDEX_requests_per_second, "adaptive");
            defaultMap.put(FessConfig.INDEX_REINDEX_REFRESH, "false");
            defaultMap.put(FessConfig.INDEX_REINDEX_TIMEOUT, "1m");
            defaultMap.put(FessConfig.INDEX_REINDEX_SCROLL, "5m");
            defaultMap.put(FessConfig.INDEX_REINDEX_max_docs, "");
            defaultMap.put(FessConfig.QUERY_MAX_LENGTH, "1000");
            defaultMap.put(FessConfig.QUERY_TIMEOUT, "10000");
            defaultMap.put(FessConfig.QUERY_TIMEOUT_LOGGING, "true");
            defaultMap.put(FessConfig.QUERY_TRACK_TOTAL_HITS, "10000");
            defaultMap.put(FessConfig.QUERY_GEO_FIELDS, "location");
            defaultMap.put(FessConfig.QUERY_BROWSER_LANG_PARAMETER_NAME, "browser_lang");
            defaultMap.put(FessConfig.QUERY_REPLACE_TERM_WITH_PREFIX_QUERY, "true");
            defaultMap.put(FessConfig.QUERY_ORSEARCH_MIN_HIT_COUNT, "-1");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TERMINAL_CHARS,
                    "u0021u002Cu002Eu003Fu0589u061Fu06D4u0700u0701u0702u0964u104Au104Bu1362u1367u1368u166Eu1803u1809u203Cu203Du2047u2048u2049u3002uFE52uFE57uFF01uFF0EuFF1FuFF61");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_FRAGMENT_SIZE, "60");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_NUMBER_OF_FRAGMENTS, "2");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TYPE, "fvh");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TAG_PRE, "<strong>");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TAG_POST, "</strong>");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_CHARS, "u0009u000Au0013u0020");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_MAX_SCAN, "20");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_SCANNER, "chars");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_ENCODER, "default");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_FORCE_SOURCE, "false");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_FRAGMENTER, "span");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_FRAGMENT_OFFSET, "-1");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_NO_MATCH_SIZE, "0");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_ORDER, "score");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_PHRASE_LIMIT, "256");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_CONTENT_DESCRIPTION_FIELDS, "hl_content,digest");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_BOUNDARY_POSITION_DETECT, "true");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_TYPE, "query");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_SIZE, "3");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_PREFIX_LENGTH, "5");
            defaultMap.put(FessConfig.QUERY_HIGHLIGHT_TEXT_FRAGMENT_SUFFIX_LENGTH, "5");
            defaultMap.put(FessConfig.QUERY_MAX_SEARCH_RESULT_OFFSET, "100000");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_DEFAULT_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_RESPONSE_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_API_RESPONSE_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_SCROLL_RESPONSE_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_CACHE_RESPONSE_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_HIGHLIGHTED_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_SEARCH_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_FACET_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_SORT_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_ANALYZED_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_ADDITIONAL_NOT_ANALYZED_FIELDS, "");
            defaultMap.put(FessConfig.QUERY_GSA_RESPONSE_FIELDS, "UE,U,T,RK,S,LANG");
            defaultMap.put(FessConfig.QUERY_GSA_DEFAULT_LANG, "en");
            defaultMap.put(FessConfig.QUERY_GSA_DEFAULT_SORT, "");
            defaultMap.put(FessConfig.QUERY_GSA_META_PREFIX, "MT_");
            defaultMap.put(FessConfig.QUERY_GSA_INDEX_FIELD_CHARSET, "charset");
            defaultMap.put(FessConfig.QUERY_GSA_INDEX_FIELD_content_type_, "content_type");
            defaultMap.put(FessConfig.QUERY_COLLAPSE_MAX_CONCURRENT_GROUP_RESULTS, "4");
            defaultMap.put(FessConfig.QUERY_COLLAPSE_INNER_HITS_NAME, "collapsed_docs");
            defaultMap.put(FessConfig.QUERY_COLLAPSE_INNER_HITS_SIZE, "0");
            defaultMap.put(FessConfig.QUERY_COLLAPSE_INNER_HITS_SORTS, "");
            defaultMap.put(FessConfig.QUERY_DEFAULT_LANGUAGES, "");
            defaultMap.put(FessConfig.QUERY_JSON_DEFAULT_PREFERENCE, "_query");
            defaultMap.put(FessConfig.QUERY_GSA_DEFAULT_PREFERENCE, "_query");
            defaultMap.put(FessConfig.QUERY_LANGUAGE_MAPPING,
                    "ar=ar\nbg=bg\nbn=bn\nca=ca\nckb-iq=ckb-iq\nckb_IQ=ckb-iq\ncs=cs\nda=da\nde=de\nel=el\nen=en\nen-ie=en-ie\nen_IE=en-ie\nes=es\net=et\neu=eu\nfa=fa\nfi=fi\nfr=fr\ngl=gl\ngu=gu\nhe=he\nhi=hi\nhr=hr\nhu=hu\nhy=hy\nid=id\nit=it\nja=ja\nko=ko\nlt=lt\nlv=lv\nmk=mk\nml=ml\nnl=nl\nno=no\npa=pa\npl=pl\npt=pt\npt-br=pt-br\npt_BR=pt-br\nro=ro\nru=ru\nsi=si\nsq=sq\nsv=sv\nta=ta\nte=te\nth=th\ntl=tl\ntr=tr\nuk=uk\nur=ur\nvi=vi\nzh-cn=zh-cn\nzh_CN=zh-cn\nzh-sg=zh-cn\nzh-tw=zh-tw\nzh_TW=zh-tw\nzh-hk=zh-tw\nzh-mo=zh-tw\nzh=zh\n");
            defaultMap.put(FessConfig.QUERY_BOOST_TITLE, "0.5");
            defaultMap.put(FessConfig.QUERY_BOOST_TITLE_LANG, "1.0");
            defaultMap.put(FessConfig.QUERY_BOOST_CONTENT, "0.05");
            defaultMap.put(FessConfig.QUERY_BOOST_CONTENT_LANG, "0.1");
            defaultMap.put(FessConfig.QUERY_BOOST_important_content, "-1.0");
            defaultMap.put(FessConfig.QUERY_BOOST_important_content_LANG, "-1.0");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_MIN_LENGTH, "4");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_CJK_ENABLED, "false");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_TITLE, "0.01");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_TITLE_FUZZINESS, "AUTO");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_TITLE_EXPANSIONS, "10");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_TITLE_prefix_length, "0");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_TITLE_TRANSPOSITIONS, "true");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_CONTENT, "0.005");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_CONTENT_FUZZINESS, "AUTO");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_CONTENT_EXPANSIONS, "10");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_CONTENT_prefix_length, "0");
            defaultMap.put(FessConfig.QUERY_BOOST_FUZZY_CONTENT_TRANSPOSITIONS, "true");
            defaultMap.put(FessConfig.QUERY_DEFAULT_query_type, "bool");
            defaultMap.put(FessConfig.QUERY_DISMAX_tie_breaker, "0.1");
            defaultMap.put(FessConfig.QUERY_BOOL_minimum_should_match, "");
            defaultMap.put(FessConfig.QUERY_PREFIX_EXPANSIONS, "50");
            defaultMap.put(FessConfig.QUERY_PREFIX_SLOP, "0");
            defaultMap.put(FessConfig.QUERY_FUZZY_prefix_length, "0");
            defaultMap.put(FessConfig.QUERY_FUZZY_EXPANSIONS, "50");
            defaultMap.put(FessConfig.QUERY_FUZZY_TRANSPOSITIONS, "true");
            defaultMap.put(FessConfig.QUERY_FACET_FIELDS, "label");
            defaultMap.put(FessConfig.QUERY_FACET_FIELDS_SIZE, "100");
            defaultMap.put(FessConfig.QUERY_FACET_FIELDS_SIZE_MAX, "1000");
            defaultMap.put(FessConfig.QUERY_FACET_FIELDS_min_doc_count, "1");
            defaultMap.put(FessConfig.QUERY_FACET_FIELDS_min_doc_count_MAX, "2147483647");
            defaultMap.put(FessConfig.QUERY_FACET_FIELDS_SORT, "count.desc");
            defaultMap.put(FessConfig.QUERY_FACET_FIELDS_MISSING, "");
            defaultMap.put(FessConfig.QUERY_FACET_QUERIES,
                    "labels.facet_timestamp_title:labels.facet_timestamp_1day=timestamp:[now/d-1d TO *]\tlabels.facet_timestamp_1week=timestamp:[now/d-7d TO *]\tlabels.facet_timestamp_1month=timestamp:[now/d-1M TO *]\tlabels.facet_timestamp_1year=timestamp:[now/d-1y TO *]\nlabels.facet_contentLength_title:labels.facet_contentLength_10k=content_length:[0 TO 9999]\tlabels.facet_contentLength_10kto100k=content_length:[10000 TO 99999]\tlabels.facet_contentLength_100kto500k=content_length:[100000 TO 499999]\tlabels.facet_contentLength_500kto1m=content_length:[500000 TO 999999]\tlabels.facet_contentLength_1m=content_length:[1000000 TO *]\nlabels.facet_filetype_title:labels.facet_filetype_html=filetype:html\tlabels.facet_filetype_word=filetype:word\tlabels.facet_filetype_excel=filetype:excel\tlabels.facet_filetype_powerpoint=filetype:powerpoint\tlabels.facet_filetype_odt=filetype:odt\tlabels.facet_filetype_ods=filetype:ods\tlabels.facet_filetype_odp=filetype:odp\tlabels.facet_filetype_pdf=filetype:pdf\tlabels.facet_filetype_txt=filetype:txt\tlabels.facet_filetype_others=filetype:others\n");
            defaultMap.put(FessConfig.RANK_FUSION_MODE, "keyword");
            defaultMap.put(FessConfig.RANK_FUSION_window_size, "200");
            defaultMap.put(FessConfig.RANK_FUSION_rank_constant, "20");
            defaultMap.put(FessConfig.RANK_FUSION_THREADS, "-1");
            defaultMap.put(FessConfig.RANK_FUSION_TIMEOUT, "10000");
            defaultMap.put(FessConfig.RANK_FUSION_score_field, "rf_score");
            defaultMap.put(FessConfig.SMB_ROLE_FROM_FILE, "true");
            defaultMap.put(FessConfig.SMB_AVAILABLE_SID_TYPES, "1,2,4:2,5:1");
            defaultMap.put(FessConfig.FILE_ROLE_FROM_FILE, "true");
            defaultMap.put(FessConfig.FTP_ROLE_FROM_FILE, "true");
            defaultMap.put(FessConfig.INDEX_BACKUP_TARGETS,
                    "fess_basic_config.bulk,fess_config.bulk,fess_user.bulk,system.properties,fess.json,doc.json");
            defaultMap.put(FessConfig.INDEX_BACKUP_LOG_TARGETS,
                    "chat_log.ndjson,click_log.ndjson,favorite_log.ndjson,search_log.ndjson,user_info.ndjson");
            defaultMap.put(FessConfig.INDEX_BACKUP_LOG_LOAD_TIMEOUT, "60000");
            defaultMap.put(FessConfig.LOGGING_APP_PACKAGES, "org.codelibs,org.dbflute,org.lastaflute");
            defaultMap.put(FessConfig.LOGGING_SEARCH_DOCS_ENABLED, "true");
            defaultMap.put(FessConfig.LOGGING_SEARCH_DOCS_FIELDS,
                    "filetype,created,click_count,title,doc_id,url,score,site,filename,host,digest,boost,mimetype,favorite_count,_id,lang,last_modified,content_length,timestamp");
            defaultMap.put(FessConfig.LOGGING_SEARCH_USE_LOGFILE, "true");
            defaultMap.put(FessConfig.LOGGING_SEARCH_MAX_QUEUE_SIZE, "10000");
            defaultMap.put(FessConfig.LOGGING_CLICK_MAX_QUEUE_SIZE, "10000");
            defaultMap.put(FessConfig.LOGGING_CHAT_MAX_QUEUE_SIZE, "10000");
            defaultMap.put(FessConfig.SEARCH_HISTORY_ENABLED, "true");
            defaultMap.put(FessConfig.SEARCH_HISTORY_SIZE, "10");
            defaultMap.put(FessConfig.USER_TAG_ENABLED, "false");
            defaultMap.put(FessConfig.USER_TAG_NAME_MAX_LENGTH, "50");
            defaultMap.put(FessConfig.USER_TAG_MAX_TAGS, "1000");
            defaultMap.put(FessConfig.USER_TAG_MAX_PATHS, "10000");
            defaultMap.put(FessConfig.USER_TAG_QUEUE_MAX_SIZE, "10000");
            defaultMap.put(FessConfig.USER_TAG_PROCESS_BATCH_SIZE, "100");
            defaultMap.put(FessConfig.USER_TAG_VISIBLE_MAX_SIZE, "1000");
            defaultMap.put(FessConfig.FORM_ADMIN_MAX_INPUT_SIZE, "10000");
            defaultMap.put(FessConfig.FORM_ADMIN_LABEL_IN_CONFIG_ENABLED, "false");
            defaultMap.put(FessConfig.FORM_ADMIN_DEFAULT_TEMPLATE_NAME, "__TEMPLATE__");
            defaultMap.put(FessConfig.OSDD_LINK_ENABLED, "auto");
            defaultMap.put(FessConfig.CLIPBOARD_COPY_ICON_ENABLED, "true");
            defaultMap.put(FessConfig.SEARCH_RESULT_LINK_SCHEMES, "http,https,ftp,ftps,file,smb,smb1,storage,s3,gcs");
            defaultMap.put(FessConfig.AUTHENTICATION_ADMIN_USERS, "admin");
            defaultMap.put(FessConfig.AUTHENTICATION_LOCAL_USERNAME_POLICY, "preserved");
            defaultMap.put(FessConfig.AUTHENTICATION_ADMIN_ROLES, "admin");
            defaultMap.put(FessConfig.ROLE_SEARCH_DEFAULT_PERMISSIONS, "");
            defaultMap.put(FessConfig.ROLE_SEARCH_DEFAULT_DISPLAY_PERMISSIONS, "{role}guest");
            defaultMap.put(FessConfig.ROLE_SEARCH_GUEST_PERMISSIONS, "{role}guest");
            defaultMap.put(FessConfig.ROLE_SEARCH_USER_PREFIX, "1");
            defaultMap.put(FessConfig.ROLE_SEARCH_GROUP_PREFIX, "2");
            defaultMap.put(FessConfig.ROLE_SEARCH_ROLE_PREFIX, "R");
            defaultMap.put(FessConfig.ROLE_SEARCH_DENIED_PREFIX, "D");
            defaultMap.put(FessConfig.COOKIE_DEFAULT_PATH, "/");
            defaultMap.put(FessConfig.COOKIE_DEFAULT_EXPIRE, "3600");
            defaultMap.put(FessConfig.SESSION_TRACKING_MODES, "cookie");
            defaultMap.put(FessConfig.SESSION_COOKIE_SECURE, "");
            defaultMap.put(FessConfig.SESSION_COOKIE_NAME, "");
            defaultMap.put(FessConfig.SESSION_TIMEOUT, "");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_KEYS, "q,num,sort");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_required_keys, "q");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_LENGTH, "1000");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_DECOMPRESSED_LENGTH, "65536");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_MAX_RESTORED_LENGTH, "4096");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_NAME, "fsrp");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_http_only, "true");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_SECURE, "");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_max_age, "60");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_DOMAIN, "");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_PATH, "/");
            defaultMap.put(FessConfig.COOKIE_SEARCH_PARAMETER_same_site, "Lax");
            defaultMap.put(FessConfig.PAGING_PAGE_SIZE, "25");
            defaultMap.put(FessConfig.PAGING_PAGE_RANGE_SIZE, "5");
            defaultMap.put(FessConfig.PAGING_PAGE_RANGE_FILL_LIMIT, "true");
            defaultMap.put(FessConfig.PAGE_DOCBOOST_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_KEYMATCH_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_LABELTYPE_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_TAGTYPE_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_ROLETYPE_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_USER_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_ROLE_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_GROUP_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_CRAWLING_INFO_PARAM_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_CRAWLING_INFO_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_DATA_CONFIG_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_WEB_CONFIG_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_FILE_CONFIG_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_DUPLICATE_HOST_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_FAILURE_URL_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_FAVORITE_LOG_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_FILE_AUTH_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_WEB_AUTH_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_PATH_MAPPING_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_REQUEST_HEADER_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_SCHEDULED_JOB_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_DICTIONARY_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_RELATEDCONTENT_MAX_FETCH_SIZE, "5000");
            defaultMap.put(FessConfig.PAGE_RELATEDQUERY_MAX_FETCH_SIZE, "5000");
            defaultMap.put(FessConfig.PAGE_THUMBNAIL_QUEUE_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_THUMBNAIL_PURGE_MAX_FETCH_SIZE, "100");
            defaultMap.put(FessConfig.PAGE_SCORE_BOOSTER_MAX_FETCH_SIZE, "1000");
            defaultMap.put(FessConfig.PAGE_SEARCHLOG_MAX_FETCH_SIZE, "10000");
            defaultMap.put(FessConfig.PAGE_SEARCHLIST_TRACK_TOTAL_HITS, "true");
            defaultMap.put(FessConfig.PAGE_SEARCHLIST_CONTENT_MAX_LENGTH, "100000");
            defaultMap.put(FessConfig.PAGING_SEARCH_PAGE_START, "0");
            defaultMap.put(FessConfig.PAGING_SEARCH_PAGE_SIZE, "10");
            defaultMap.put(FessConfig.PAGING_SEARCH_PAGE_MAX_SIZE, "100");
            defaultMap.put(FessConfig.API_PARAM_MAX_LENGTH, "1000");
            defaultMap.put(FessConfig.API_PARAM_MAX_ARRAY_SIZE, "100");
            defaultMap.put(FessConfig.API_CLICK_MAX_TIMESTAMP, "9999999999999");
            defaultMap.put(FessConfig.API_SUGGEST_MAX_TERMS, "20");
            defaultMap.put(FessConfig.API_SUGGEST_MAX_LANGUAGES, "5");
            defaultMap.put(FessConfig.SEARCHLOG_AGG_SHARD_SIZE, "-1");
            defaultMap.put(FessConfig.SEARCHLOG_REQUEST_HEADERS, "");
            defaultMap.put(FessConfig.SEARCHLOG_PROCESS_batch_size, "100");
            defaultMap.put(FessConfig.related_query_GENERATE_DAYS, "30");
            defaultMap.put(FessConfig.related_query_GENERATE_TERM_SIZE, "100");
            defaultMap.put(FessConfig.related_query_GENERATE_QUERY_SIZE, "5");
            defaultMap.put(FessConfig.related_query_GENERATE_MIN_SESSIONS, "3");
            defaultMap.put(FessConfig.related_query_GENERATE_SESSION_INTERVAL, "10");
            defaultMap.put(FessConfig.related_query_GENERATE_SEED_LOG_SIZE, "1000");
            defaultMap.put(FessConfig.related_query_GENERATE_SEED_SESSION_SIZE, "200");
            defaultMap.put(FessConfig.related_query_GENERATE_LOG_FETCH_SIZE, "2000");
            defaultMap.put(FessConfig.related_query_GENERATE_QUERY_MIN_LENGTH, "2");
            defaultMap.put(FessConfig.related_query_GENERATE_QUERY_MAX_LENGTH, "50");
            defaultMap.put(FessConfig.DOCREPORT_DUPLICATE_GROUP_SIZE, "100");
            defaultMap.put(FessConfig.DOCREPORT_DUPLICATE_DOCS_SIZE, "10");
            defaultMap.put(FessConfig.DOCREPORT_DUPLICATE_EXPORT_PAGE_SIZE, "10000");
            defaultMap.put(FessConfig.DOCREPORT_DORMANT_DAYS, "365");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_MIN_WIDTH, "100");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_MIN_HEIGHT, "100");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_MAX_ASPECT_RATIO, "3.0");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_MAX_PIXELS, "100000000");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_THUMBNAIL_WIDTH, "100");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_THUMBNAIL_HEIGHT, "100");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_FORMAT, "png");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_XPATH, "//IMG");
            defaultMap.put(FessConfig.THUMBNAIL_HTML_IMAGE_EXCLUDE_EXTENSIONS, "svg,html,css,js");
            defaultMap.put(FessConfig.THUMBNAIL_GENERATOR_INTERVAL, "0");
            defaultMap.put(FessConfig.THUMBNAIL_GENERATOR_TARGETS, "all");
            defaultMap.put(FessConfig.THUMBNAIL_CRAWLER_ENABLED, "true");
            defaultMap.put(FessConfig.THUMBNAIL_FETCH_OTHER_HOST_ENABLED, "false");
            defaultMap.put(FessConfig.THUMBNAIL_SYSTEM_MONITOR_INTERVAL, "60");
            defaultMap.put(FessConfig.USER_CODE_REQUEST_PARAMETER, "userCode");
            defaultMap.put(FessConfig.USER_CODE_MIN_LENGTH, "20");
            defaultMap.put(FessConfig.USER_CODE_MAX_LENGTH, "100");
            defaultMap.put(FessConfig.USER_CODE_PATTERN, "[a-zA-Z0-9_]+");
            defaultMap.put(FessConfig.MAIL_FROM_NAME, "Administrator");
            defaultMap.put(FessConfig.MAIL_FROM_ADDRESS, "root@localhost");
            defaultMap.put(FessConfig.MAIL_HOSTNAME, "");
            defaultMap.put(FessConfig.SCHEDULER_TARGET_NAME, "");
            defaultMap.put(FessConfig.SCHEDULER_JOB_CLASS, "org.codelibs.fess.app.job.ScriptExecutorJob");
            defaultMap.put(FessConfig.SCHEDULER_CONCURRENT_EXEC_MODE, "QUIT");
            defaultMap.put(FessConfig.SCHEDULER_MONITOR_INTERVAL, "30");
            defaultMap.put(FessConfig.COORDINATOR_POLL_INTERVAL, "60");
            defaultMap.put(FessConfig.COORDINATOR_HEARTBEAT_TTL, "180000");
            defaultMap.put(FessConfig.COORDINATOR_OPERATION_TTL, "7200000");
            defaultMap.put(FessConfig.COORDINATOR_OPERATION_RETRY, "3");
            defaultMap.put(FessConfig.COORDINATOR_EVENT_TTL, "600000");
            defaultMap.put(FessConfig.ONLINE_HELP_BASE_LINK, "https://fess.codelibs.org/{lang}/{version}/admin/");
            defaultMap.put(FessConfig.ONLINE_HELP_INSTALLATION, "https://fess.codelibs.org/{lang}/{version}/install/install.html");
            defaultMap.put(FessConfig.ONLINE_HELP_EOL, "https://fess.codelibs.org/{lang}/eol.html");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_FAILUREURL, "failureurl");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_ELEVATEWORD, "elevateword");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_REQHEADER, "reqheader");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DICT_SYNONYM, "synonym");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DICT, "dict");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DICT_KUROMOJI, "kuromoji");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DICT_PROTWORDS, "protwords");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DICT_STOPWORDS, "stopwords");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DICT_STEMMEROVERRIDE, "stemmeroverride");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DICT_MAPPING, "mapping");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_WEBCONFIG, "webconfig");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_SEARCHLIST, "searchlist");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_LOG, "log");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_GENERAL, "general");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_ROLE, "role");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_JOBLOG, "joblog");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_KEYMATCH, "keymatch");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_RELATEDQUERY, "relatedquery");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_RELATEDCONTENT, "relatedcontent");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_WIZARD, "wizard");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_BADWORD, "badword");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_PATHMAP, "pathmap");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_BOOSTDOC, "boostdoc");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DATACONFIG, "dataconfig");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_SYSTEMINFO, "systeminfo");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_USER, "user");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_GROUP, "group");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DASHBOARD, "dashboard");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_WEBAUTH, "webauth");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_FILECONFIG, "fileconfig");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_FILEAUTH, "fileauth");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_LABELTYPE, "labeltype");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_TAGTYPE, "tagtype");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DUPLICATEHOST, "duplicatehost");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_SCHEDULER, "scheduler");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_CRAWLINGINFO, "crawlinginfo");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_BACKUP, "backup");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_UPGRADE, "upgrade");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_SEREQ, "esreq");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_ACCESSTOKEN, "accesstoken");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_SUGGEST, "suggest");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_SEARCHLOG, "searchlog");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_MAINTENANCE, "maintenance");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_PLUGIN, "plugin");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_STORAGE, "storage");
            defaultMap.put(FessConfig.ONLINE_HELP_NAME_DOCREPORT, "docreport");
            defaultMap.put(FessConfig.ONLINE_HELP_SUPPORTED_LANGS, "de,es,fr,ja,ko,zh-cn");
            defaultMap.put(FessConfig.FORUM_LINK, "https://discuss.codelibs.org/c/Fess{lang}/");
            defaultMap.put(FessConfig.FORUM_SUPPORTED_LANGS, "en,ja");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_SEED, "0");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_TAGS, "");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_FIELDS, "");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_EXCLUDES, "");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_SIZE, "10");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_WINDOW_SIZE, "30");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_QUERY_FREQ, "10");
            defaultMap.put(FessConfig.SUGGEST_MIN_HIT_COUNT, "1");
            defaultMap.put(FessConfig.SUGGEST_FIELD_CONTENTS, "_default");
            defaultMap.put(FessConfig.SUGGEST_FIELD_TAGS, "label");
            defaultMap.put(FessConfig.SUGGEST_FIELD_ROLES, "role");
            defaultMap.put(FessConfig.SUGGEST_FIELD_INDEX_CONTENTS, "content,title");
            defaultMap.put(FessConfig.SUGGEST_UPDATE_REQUEST_INTERVAL, "0");
            defaultMap.put(FessConfig.SUGGEST_UPDATE_DOC_PER_REQUEST, "2");
            defaultMap.put(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_NUM_PERCENTAGE, "50%");
            defaultMap.put(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_NUM, "10000");
            defaultMap.put(FessConfig.SUGGEST_UPDATE_CONTENTS_LIMIT_DOC_SIZE, "50000");
            defaultMap.put(FessConfig.SUGGEST_SOURCE_READER_SCROLL_SIZE, "1");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_CACHE_SIZE, "1000");
            defaultMap.put(FessConfig.SUGGEST_POPULAR_WORD_CACHE_EXPIRE, "60");
            defaultMap.put(FessConfig.SUGGEST_SEARCH_LOG_PERMISSIONS, "{user}guest,{role}guest");
            defaultMap.put(FessConfig.SUGGEST_SYSTEM_MONITOR_INTERVAL, "60");
            defaultMap.put(FessConfig.LDAP_ADMIN_ENABLED, "false");
            defaultMap.put(FessConfig.LDAP_ADMIN_USER_FILTER, "uid=%s");
            defaultMap.put(FessConfig.LDAP_ADMIN_USER_BASE_DN, "ou=People,dc=fess,dc=codelibs,dc=org");
            defaultMap.put(FessConfig.LDAP_ADMIN_USER_OBJECT_CLASSES, "organizationalPerson,top,person,inetOrgPerson");
            defaultMap.put(FessConfig.LDAP_ADMIN_ROLE_FILTER, "cn=%s");
            defaultMap.put(FessConfig.LDAP_ADMIN_ROLE_BASE_DN, "ou=Role,dc=fess,dc=codelibs,dc=org");
            defaultMap.put(FessConfig.LDAP_ADMIN_ROLE_OBJECT_CLASSES, "groupOfNames");
            defaultMap.put(FessConfig.LDAP_ADMIN_GROUP_FILTER, "cn=%s");
            defaultMap.put(FessConfig.LDAP_ADMIN_GROUP_BASE_DN, "ou=Group,dc=fess,dc=codelibs,dc=org");
            defaultMap.put(FessConfig.LDAP_ADMIN_GROUP_OBJECT_CLASSES, "groupOfNames");
            defaultMap.put(FessConfig.LDAP_ADMIN_SYNC_PASSWORD, "true");
            defaultMap.put(FessConfig.LDAP_AUTH_VALIDATION, "true");
            defaultMap.put(FessConfig.LDAP_CONNECT_TIMEOUT, "10000");
            defaultMap.put(FessConfig.LDAP_READ_TIMEOUT, "30000");
            defaultMap.put(FessConfig.LDAP_SEARCH_TIME_LIMIT, "60000");
            defaultMap.put(FessConfig.LDAP_MAX_USERNAME_LENGTH, "-1");
            defaultMap.put(FessConfig.LDAP_IGNORE_NETBIOS_NAME, "true");
            defaultMap.put(FessConfig.LDAP_GROUP_NAME_WITH_UNDERSCORES, "false");
            defaultMap.put(FessConfig.LDAP_LOWERCASE_PERMISSION_NAME, "false");
            defaultMap.put(FessConfig.LDAP_ALLOW_EMPTY_PERMISSION, "true");
            defaultMap.put(FessConfig.LDAP_SAMACCOUNTNAME_GROUP, "false");
            defaultMap.put(FessConfig.LDAP_ROLE_SEARCH_USER_ENABLED, "true");
            defaultMap.put(FessConfig.LDAP_ROLE_SEARCH_GROUP_ENABLED, "true");
            defaultMap.put(FessConfig.LDAP_ROLE_SEARCH_ROLE_ENABLED, "true");
            defaultMap.put(FessConfig.LDAP_ATTR_SURNAME, "sn");
            defaultMap.put(FessConfig.LDAP_ATTR_GIVEN_NAME, "givenName");
            defaultMap.put(FessConfig.LDAP_ATTR_EMPLOYEE_NUMBER, "employeeNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_MAIL, "mail");
            defaultMap.put(FessConfig.LDAP_ATTR_TELEPHONE_NUMBER, "telephoneNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_HOME_PHONE, "homePhone");
            defaultMap.put(FessConfig.LDAP_ATTR_HOME_POSTAL_ADDRESS, "homePostalAddress");
            defaultMap.put(FessConfig.LDAP_ATTR_LABELED_U_R_I, "labeledURI");
            defaultMap.put(FessConfig.LDAP_ATTR_ROOM_NUMBER, "roomNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_DESCRIPTION, "description");
            defaultMap.put(FessConfig.LDAP_ATTR_TITLE, "title");
            defaultMap.put(FessConfig.LDAP_ATTR_PAGER, "pager");
            defaultMap.put(FessConfig.LDAP_ATTR_STREET, "street");
            defaultMap.put(FessConfig.LDAP_ATTR_POSTAL_CODE, "postalCode");
            defaultMap.put(FessConfig.LDAP_ATTR_PHYSICAL_DELIVERY_OFFICE_NAME, "physicalDeliveryOfficeName");
            defaultMap.put(FessConfig.LDAP_ATTR_DESTINATION_INDICATOR, "destinationIndicator");
            defaultMap.put(FessConfig.LDAP_ATTR_INTERNATIONALI_S_D_N_NUMBER, "internationaliSDNNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_STATE, "st");
            defaultMap.put(FessConfig.LDAP_ATTR_EMPLOYEE_TYPE, "employeeType");
            defaultMap.put(FessConfig.LDAP_ATTR_FACSIMILE_TELEPHONE_NUMBER, "facsimileTelephoneNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_POST_OFFICE_BOX, "postOfficeBox");
            defaultMap.put(FessConfig.LDAP_ATTR_INITIALS, "initials");
            defaultMap.put(FessConfig.LDAP_ATTR_CAR_LICENSE, "carLicense");
            defaultMap.put(FessConfig.LDAP_ATTR_MOBILE, "mobile");
            defaultMap.put(FessConfig.LDAP_ATTR_POSTAL_ADDRESS, "postalAddress");
            defaultMap.put(FessConfig.LDAP_ATTR_CITY, "l");
            defaultMap.put(FessConfig.LDAP_ATTR_TELETEX_TERMINAL_IDENTIFIER, "teletexTerminalIdentifier");
            defaultMap.put(FessConfig.LDAP_ATTR_X121_ADDRESS, "x121Address");
            defaultMap.put(FessConfig.LDAP_ATTR_BUSINESS_CATEGORY, "businessCategory");
            defaultMap.put(FessConfig.LDAP_ATTR_REGISTERED_ADDRESS, "registeredAddress");
            defaultMap.put(FessConfig.LDAP_ATTR_DISPLAY_NAME, "displayName");
            defaultMap.put(FessConfig.LDAP_ATTR_PREFERRED_LANGUAGE, "preferredLanguage");
            defaultMap.put(FessConfig.LDAP_ATTR_DEPARTMENT_NUMBER, "departmentNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_UID_NUMBER, "uidNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_GID_NUMBER, "gidNumber");
            defaultMap.put(FessConfig.LDAP_ATTR_HOME_DIRECTORY, "homeDirectory");
            defaultMap.put(FessConfig.PLUGIN_REPOSITORIES,
                    "https://maven.codelibs.org/release/org/codelibs/fess/,https://repo.maven.apache.org/maven2/org/codelibs/fess/,https://fess.codelibs.org/plugin/artifacts.yaml");
            defaultMap.put(FessConfig.PLUGIN_VERSION_FILTER, "");
            defaultMap.put(FessConfig.STORAGE_MAX_ITEMS_IN_PAGE, "1000");
            defaultMap.put(FessConfig.PASSWORD_INVALID_ADMIN_PASSWORDS, "admin");
            defaultMap.put(FessConfig.PASSWORD_MIN_LENGTH, "8");
            defaultMap.put(FessConfig.PASSWORD_MAX_LENGTH, "100");
            defaultMap.put(FessConfig.PASSWORD_REQUIRE_UPPERCASE, "false");
            defaultMap.put(FessConfig.PASSWORD_REQUIRE_LOWERCASE, "false");
            defaultMap.put(FessConfig.PASSWORD_REQUIRE_DIGIT, "false");
            defaultMap.put(FessConfig.PASSWORD_REQUIRE_SPECIAL_CHAR, "false");
            defaultMap.put(FessConfig.PASSWORD_CHANGED_CHECK_INTERVAL, "60");
            defaultMap.put(FessConfig.RAG_CHAT_ENABLED, "false");
            defaultMap.put(FessConfig.RAG_CHAT_LOG_ENABLED, "true");
            defaultMap.put(FessConfig.RAG_CHAT_CONTEXT_MAX_DOCUMENTS, "5");
            defaultMap.put(FessConfig.RAG_CHAT_QUERY_REGENERATION_MAX_COUNT, "2");
            defaultMap.put(FessConfig.RAG_CHAT_SESSION_TIMEOUT_MINUTES, "30");
            defaultMap.put(FessConfig.RAG_CHAT_SESSION_MAX_SIZE, "10000");
            defaultMap.put(FessConfig.RAG_CHAT_HISTORY_MAX_MESSAGES, "30");
            defaultMap.put(FessConfig.RAG_CHAT_CONTENT_FIELDS, "title,url,content,doc_id,content_title,content_description");
            defaultMap.put(FessConfig.RAG_CHAT_HIGHLIGHT_FRAGMENT_SIZE, "500");
            defaultMap.put(FessConfig.RAG_CHAT_HIGHLIGHT_NUMBER_OF_FRAGMENTS, "3");
            defaultMap.put(FessConfig.RAG_CHAT_CONTENT_FULLTEXT_MAX_LENGTH, "3000");
            defaultMap.put(FessConfig.RAG_CHAT_ANSWER_HIGHLIGHT_FRAGMENT_SIZE, "1000");
            defaultMap.put(FessConfig.RAG_CHAT_ANSWER_HIGHLIGHT_NUMBER_OF_FRAGMENTS, "5");
            defaultMap.put(FessConfig.RAG_CHAT_HISTORY_ASSISTANT_CONTENT, "smart_summary");
            defaultMap.put(FessConfig.RAG_CHAT_HISTORY_TITLES_MAX_COUNT, "5");
            defaultMap.put(FessConfig.RAG_CHAT_DOCUMENT_MAX_PARTS, "10");
            defaultMap.put(FessConfig.RAG_CHAT_RESPONSE_LANGUAGE, "browser");
            defaultMap.put(FessConfig.RAG_SUMMARY_ENABLED, "false");
            defaultMap.put(FessConfig.RAG_SUMMARY_LOG_ENABLED, "true");
            defaultMap.put(FessConfig.RAG_SUMMARY_CONTEXT_MAX_DOCUMENTS, "5");
            defaultMap.put(FessConfig.RAG_SUMMARY_CONTEXT_MAX_CHARS, "1500");
            defaultMap.put(FessConfig.RAG_SUMMARY_CIRCUIT_BREAKER_SECONDS, "60");
            defaultMap.put(FessConfig.RAG_SUMMARY_RATE_LIMIT_NOTICE_ENABLED, "true");
            defaultMap.put(FessConfig.RAG_SUMMARY_CACHE_MAX_ENTRIES, "1000");
            defaultMap.put(FessConfig.RAG_SUMMARY_CACHE_TTL_SECONDS, "3600");
            defaultMap.put(FessConfig.RAG_SUMMARY_MAX_TOKENS, "2048");
            defaultMap.put(FessConfig.API_SUMMARY_RATE_LIMIT_PER_USER_PER_MINUTE, "30");
            defaultMap.put(FessConfig.API_SUMMARY_STREAM_KEEPALIVE_INTERVAL_MS, "15000");
            defaultMap.put(FessConfig.INDEX_EXPORT_PATH, "/var/lib/fess/export");
            defaultMap.put(FessConfig.INDEX_EXPORT_EXCLUDE_FIELDS, "cache,tag");
            defaultMap.put(FessConfig.INDEX_EXPORT_SCROLL_SIZE, "100");
            defaultMap.put(FessConfig.INDEX_EXPORT_FORMAT, "html");
            defaultMap.put(FessConfig.LOG_NOTIFICATION_FLUSH_INTERVAL, "30");
            defaultMap.put(FessConfig.LOG_NOTIFICATION_MAX_DETAILS_LENGTH, "3000");
            defaultMap.put(FessConfig.LOG_NOTIFICATION_MAX_DISPLAY_EVENTS, "50");
            defaultMap.put(FessConfig.LOG_NOTIFICATION_MAX_MESSAGE_LENGTH, "200");
            defaultMap.put(FessConfig.LOG_NOTIFICATION_SEARCH_SIZE, "1000");
            defaultMap.put(FessConfig.LOG_NOTIFICATION_BUFFER_SIZE, "1000");
            defaultMap.put(FessConfig.LOG_NOTIFICATION_INTERVAL, "300");
            defaultMap.put(FessConfig.THEME_DIRECTORY_PATH, "themes");
            defaultMap.put(FessConfig.THEME_UPLOAD_MAX_SIZE, "52428800");
            defaultMap.put(FessConfig.THEME_UPLOAD_MAX_EXTRACTED_SIZE, "209715200");
            defaultMap.put(FessConfig.THEME_UPLOAD_MAX_ENTRIES, "1000");
            defaultMap.put(FessConfig.THEME_UPLOAD_MAX_COMPRESSION_RATIO, "100");
            defaultMap.put(FessConfig.THEME_UPLOAD_ZIP_RATIO_MAX, "50");
            defaultMap.put(FessConfig.THEME_UPLOAD_ZIP_RATIO_CHECK_THRESHOLD_BYTES, "65536");
            defaultMap.put(FessConfig.THEME_UPLOAD_ATTIC_RETENTION_DAYS, "7");
            defaultMap.put(FessConfig.THEME_REPOSITORIES, "https://maven.codelibs.org/release/org/codelibs/fess/themes/");
            defaultMap.put(FessConfig.THEME_INDEX_FRAME_ANCESTORS, "'none'");
            defaultMap.put(FessConfig.THEME_API_CSRF_SERVER_ORIGINS, "");
            defaultMap.put(FessConfig.THEME_API_LOGIN_RATE_LIMIT_PER_IP_PER_MINUTE, "10");
            defaultMap.put(FessConfig.THEME_API_LOGIN_RATE_LIMIT_PER_USER_PER_MINUTE, "5");
            defaultMap.put(FessConfig.THEME_API_LOGIN_LOCKOUT_SECONDS, "900");
            defaultMap.put(FessConfig.THEME_API_LOGIN_RATE_LIMIT_MAX_ENTRIES, "100000");
            defaultMap.put(FessConfig.THEME_API_LOGIN_RATE_LIMIT_SWEEP_INTERVAL_SECONDS, "300");
            defaultMap.put(FessConfig.THEME_API_LOGIN_RATE_LIMIT_IDLE_WINDOW_SECONDS, "300");
            defaultMap.put(FessConfig.API_CHAT_STREAM_KEEPALIVE_INTERVAL_MS, "15000");
            defaultMap.put(FessConfig.PASSKEY_ENABLED, "false");
            defaultMap.put(FessConfig.PASSKEY_RP_ID, "");
            defaultMap.put(FessConfig.PASSKEY_RP_NAME, "Fess");
            defaultMap.put(FessConfig.PASSKEY_ORIGINS, "");
            defaultMap.put(FessConfig.lasta_di_SMART_DEPLOY_MODE, "warm");
            defaultMap.put(FessConfig.DEVELOPMENT_HERE, "true");
            defaultMap.put(FessConfig.ENVIRONMENT_TITLE, "Local Development");
            defaultMap.put(FessConfig.FRAMEWORK_DEBUG, "false");
            defaultMap.put(FessConfig.TIME_ADJUST_TIME_MILLIS, "0");
            defaultMap.put(FessConfig.MAIL_SEND_MOCK, "true");
            defaultMap.put(FessConfig.MAIL_SMTP_SERVER_MAIN_HOST_AND_PORT, "localhost:25");
            defaultMap.put(FessConfig.MAIL_SUBJECT_TEST_PREFIX, "[Test]");
            defaultMap.put(FessConfig.MAIL_RETURN_PATH, "root@localhost");
            return defaultMap;
        }
    }
}

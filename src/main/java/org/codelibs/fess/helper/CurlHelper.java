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
package org.codelibs.fess.helper;

import static org.codelibs.core.stream.StreamUtil.split;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codelibs.core.lang.StringUtil;
import org.codelibs.curl.Curl.Method;
import org.codelibs.curl.CurlRequest;
import org.codelibs.fesen.client.curl.FesenRequest;
import org.codelibs.fesen.client.node.NodeManager;
import org.codelibs.fess.mylasta.direction.FessConfig;
import org.codelibs.fess.util.ComponentUtil;
import org.codelibs.fess.util.ResourceUtil;

import jakarta.annotation.PostConstruct;

/**
 * Helper class for managing HTTP requests using cURL-like operations.
 */
public class CurlHelper {

    /**
     * Default constructor.
     */
    public CurlHelper() {
        // Empty constructor
    }

    private static final Logger logger = LogManager.getLogger(CurlHelper.class);

    private SSLSocketFactory sslSocketFactory;

    private NodeManager nodeManager;

    /**
     * Initializes the CurlHelper with SSL configuration and node manager.
     */
    @PostConstruct
    public void init() {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String authorities = fessConfig.getFesenHttpSslCertificateAuthorities();
        if (StringUtil.isNotBlank(authorities)) {
            if (logger.isDebugEnabled()) {
                logger.debug("Loading certificate_authorities: path={}", authorities);
            }
            try {
                final TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                trustManagerFactory.init(loadCertificates(authorities));

                final SSLContext sslContext = SSLContext.getInstance("TLS");
                sslContext.init(null, trustManagerFactory.getTrustManagers(), null);
                sslSocketFactory = sslContext.getSocketFactory();
            } catch (final Exception e) {
                logger.warn("Failed to load certificate_authorities: path={}", authorities, e);
            }
        }

        final String[] hosts = split(ResourceUtil.getFesenHttpUrl(), ",")
                .get(stream -> stream.map(String::trim).filter(StringUtil::isNotEmpty).toArray(n -> new String[n]));
        nodeManager = new NodeManager(hosts, node -> request(new CurlRequest(Method.GET, node.getUrl("/"))));
        nodeManager.setHeartbeatInterval(fessConfig.getFesenHeartbeatInterval());
    }

    /**
     * Loads the certificates of a file. If it also has other data, such as a private key, the certificates before it are loaded.
     *
     * @param path the path of a file with one or more certificates
     * @return the key store with the certificates
     * @throws IOException if the file cannot be read
     * @throws GeneralSecurityException if the file has no valid certificate
     */
    protected KeyStore loadCertificates(final String path) throws IOException, GeneralSecurityException {
        final KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());
        keyStore.load(null, null);
        int index = 0;
        for (final Certificate certificate : readCertificates(path)) {
            keyStore.setCertificateEntry("ca" + index++, certificate);
        }
        if (keyStore.size() == 0) {
            throw new CertificateException("No certificate in " + path);
        }
        return keyStore;
    }

    private Collection<? extends Certificate> readCertificates(final String path) throws IOException, GeneralSecurityException {
        final CertificateFactory factory = CertificateFactory.getInstance("X.509");
        final byte[] content;
        try (final InputStream in = new FileInputStream(path)) {
            content = in.readAllBytes();
        }
        try {
            return factory.generateCertificates(new ByteArrayInputStream(content));
        } catch (final CertificateException e) {
            // the file has something else, such as a private key: use the certificates before it
            final List<Certificate> certificates = new ArrayList<>();
            final InputStream in = new ByteArrayInputStream(content);
            try {
                while (true) {
                    certificates.add(factory.generateCertificate(in));
                }
            } catch (final CertificateException ignored) {
                if (certificates.isEmpty()) {
                    throw e;
                }
            }
            logger.warn("The certificate_authorities file has data other than certificates: path={}, usedCertificates={}", path,
                    certificates.size());
            return certificates;
        }
    }

    /**
     * Creates a GET request for the specified path.
     * @param path the request path
     * @return the configured CurlRequest
     */
    public CurlRequest get(final String path) {
        return request(Method.GET, path).header("Content-Type", "application/json");
    }

    /**
     * Creates a POST request for the specified path.
     * @param path the request path
     * @return the configured CurlRequest
     */
    public CurlRequest post(final String path) {
        return request(Method.POST, path).header("Content-Type", "application/json");
    }

    /**
     * Creates a PUT request for the specified path.
     * @param path the request path
     * @return the configured CurlRequest
     */
    public CurlRequest put(final String path) {
        return request(Method.PUT, path).header("Content-Type", "application/json");
    }

    /**
     * Creates a DELETE request for the specified path.
     * @param path the request path
     * @return the configured CurlRequest
     */
    public CurlRequest delete(final String path) {
        return request(Method.DELETE, path).header("Content-Type", "application/json");
    }

    /**
     * Creates a request with the specified HTTP method and path.
     * @param method the HTTP method
     * @param path the request path
     * @return the configured CurlRequest
     */
    public CurlRequest request(final Method method, final String path) {
        return request(new FesenRequest(new CurlRequest(method, null), nodeManager, path));
    }

    /**
     * Configures the request with authentication and SSL settings.
     * @param request the request to configure
     * @return the configured request
     */
    protected CurlRequest request(final CurlRequest request) {
        final FessConfig fessConfig = ComponentUtil.getFessConfig();
        final String username = fessConfig.getFesenUsername();
        final String password = fessConfig.getFesenPassword();
        if (StringUtil.isNotBlank(username) && StringUtil.isNotBlank(password)) {
            final String value = username + ":" + password;
            final String basicAuth = "Basic " + java.util.Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
            request.header("Authorization", basicAuth);
        }
        if (sslSocketFactory != null) {
            request.sslSocketFactory(sslSocketFactory);
        }
        // no read timeout, because a request such as a reindex is answered when it is done
        request.timeout(fessConfig.getFesenHttpConnectionTimeout(), 0);
        return request;
    }
}

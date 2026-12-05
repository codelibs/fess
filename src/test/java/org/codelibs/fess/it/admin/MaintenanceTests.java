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
package org.codelibs.fess.it.admin;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;

import java.util.Map;

import org.codelibs.fess.it.ITBase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.restassured.RestAssured;

/**
 * Integration Tests for /api/admin/maintenance. Only calls that change nothing are made: the
 * operations rebuild or delete indices of the server under test.
 */
@Tag("it")
public class MaintenanceTests extends ITBase {

    private static final String API_PATH = "/api/admin/maintenance";

    @BeforeAll
    static void initAll() {
        RestAssured.baseURI = getFessUrl();
        settingTestToken();
    }

    @AfterAll
    static void tearDownAll() {
        deleteTestToken();
    }

    @Test
    void getStatus() {
        given().header("Authorization", getTestToken())
                .when()
                .get(API_PATH)
                .then()
                .statusCode(200)
                .body("response.status", equalTo(0))
                .body("response.operations.name", contains("reindex", "reload_doc_index", "clear_crawler_index", "reindex_config"));
    }

    @Test
    void getStatusWithoutToken() {
        given().when().get(API_PATH).then().statusCode(401);
    }

    @Test
    void rebuildWithoutTarget() {
        checkMethodBase(Map.of()).put(API_PATH + "/rebuild").then().statusCode(400).body("response.status", equalTo(1));
    }
}

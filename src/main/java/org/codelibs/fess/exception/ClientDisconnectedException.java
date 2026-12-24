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
package org.codelibs.fess.exception;

/**
 * Thrown from a streaming callback when the client has closed the connection, to stop the generation
 * of an answer nobody will read. It is a control-flow signal, not a failure: the layers it passes
 * through let it propagate without reporting an error.
 */
public class ClientDisconnectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a new exception without a stack trace.
     */
    public ClientDisconnectedException() {
        super("client disconnected", null, true, false);
    }
}

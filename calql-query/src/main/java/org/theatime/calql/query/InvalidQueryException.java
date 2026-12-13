/*
 * Copyright 2026 Dai MIKURUBE
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.theatime.calql.query;

/**
 * Thrown when a query cannot be executed because of its content, such as when it has no value to start streaming from
 * in its order.
 *
 * <p>It is thrown when the query is given to the engine, not later when the values are read from the stream.
 * See {@link org.theatime.calql.query.date.DateQueryEngine}.
 */
public class InvalidQueryException extends RuntimeException {
    /**
     * Constructs a new exception with {@code message}.
     *
     * @param message  the detail message
     */
    public InvalidQueryException(final String message) {
        super(message);
    }

    /**
     * Constructs a new exception with {@code message} and {@code cause}.
     *
     * @param message  the detail message
     * @param cause  the cause, such as {@link java.time.DateTimeException}
     */
    public InvalidQueryException(final String message, final Throwable cause) {
        super(message, cause);
    }

    private static final long serialVersionUID = 1L;
}

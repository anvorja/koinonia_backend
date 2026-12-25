package com.koinonia.api;

import jakarta.servlet.http.HttpServletRequest;

/** What was asked for, in one line of the log: nobody can add false lines with a strange address. */
final class RequestLine {

    private RequestLine() {
    }

    static String of(HttpServletRequest request) {
        return (request.getMethod() + " " + request.getRequestURI()).replace('\n', '_').replace('\r', '_');
    }
}

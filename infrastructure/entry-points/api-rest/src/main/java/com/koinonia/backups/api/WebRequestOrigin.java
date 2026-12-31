package com.koinonia.backups.api;

import com.koinonia.backups.model.Origin;
import com.koinonia.backups.model.gateways.RequestOrigin;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/** The server only believes the address that its own proxy gives. */
@Component
class WebRequestOrigin implements RequestOrigin {
    private final HttpServletRequest request;

    /** @param request of whoever is asking at each moment */
    WebRequestOrigin(HttpServletRequest request) {
        this.request = request;
    }

    @Override
    public Origin current() {
        return new Origin(request.getRemoteAddr(), request.getHeader(HttpHeaders.USER_AGENT));
    }
}

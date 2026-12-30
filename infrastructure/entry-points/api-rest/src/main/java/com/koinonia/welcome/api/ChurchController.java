package com.koinonia.welcome.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Where the church is, when it meets, how to write to it and what it believes. The web and the application read it. */
@RestController
@RequestMapping("/api/v1")
class ChurchController {
    private static final Resource CHURCH = new ClassPathResource("church/iglesia.json");

    private final String group;

    ChurchController(@Value("${koinonia.church.group-link:}") String group) {
        this.group = group;
    }

    @GetMapping(path = "/welcome/church", produces = MediaType.APPLICATION_JSON_VALUE)
    Resource church() {
        return CHURCH;
    }

    /** Only with an account: who enters that group sees the numbers of the others. */
    @GetMapping("/me/church-group")
    GroupResponse group() {
        return new GroupResponse(group.isBlank() ? null : group);
    }

    /** @param link {@code null} when this server has none */
    record GroupResponse(String link) {
    }
}

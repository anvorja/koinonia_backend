package com.koinonia.welcome.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Where the pages of the hymnal are. The licence is of the church, so the folder has a name that nobody can guess and
 * only an account gets it. The pages do not travel with this code, that is public.
 */
@RestController
@RequestMapping("/api/v1/me/hymnal")
class HymnalController {
    private final String folder;

    HymnalController(@Value("${koinonia.church.hymnal-folder:}") String folder) {
        this.folder = folder;
    }

    @GetMapping
    HymnalResponse hymnal() {
        return new HymnalResponse(folder.isBlank() ? null : folder);
    }

    /** @param folder path in the web, without a slash at its end; {@code null} when this server has no hymnal */
    record HymnalResponse(String folder) {
    }
}

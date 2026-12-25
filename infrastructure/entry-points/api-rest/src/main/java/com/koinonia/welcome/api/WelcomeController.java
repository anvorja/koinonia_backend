package com.koinonia.welcome.api;

import com.koinonia.welcome.model.WelcomeContent;
import com.koinonia.welcome.usecase.ListWelcomeContentUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/welcome")
class WelcomeController {
    private final ListWelcomeContentUseCase listWelcomeContent;

    WelcomeController(ListWelcomeContentUseCase listWelcomeContent) {
        this.listWelcomeContent = listWelcomeContent;
    }

    @GetMapping("/contents")
    List<ContentResponse> contents() {
        return listWelcomeContent.list().stream().map(ContentResponse::of).toList();
    }

    record ContentResponse(String slug, String title, String summary, String body) {
        static ContentResponse of(WelcomeContent content) {
            return new ContentResponse(content.slug(), content.title(), content.summary(), content.body());
        }
    }
}

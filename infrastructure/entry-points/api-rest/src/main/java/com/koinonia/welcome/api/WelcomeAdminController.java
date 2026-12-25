package com.koinonia.welcome.api;

import com.koinonia.access.Identity;
import com.koinonia.welcome.model.WelcomeDraft;
import com.koinonia.welcome.model.WelcomePage;
import com.koinonia.welcome.model.WelcomeText;
import com.koinonia.welcome.usecase.ManageWelcomeUseCase;
import com.koinonia.welcome.usecase.ManageWelcomeUseCase.Prepared;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The first steps as who writes and approves them sees them. */
@RestController
@RequestMapping("/api/v1/admin/welcome")
class WelcomeAdminController {
    private final ManageWelcomeUseCase manageWelcome;

    WelcomeAdminController(ManageWelcomeUseCase manageWelcome) {
        this.manageWelcome = manageWelcome;
    }

    @GetMapping
    List<PageResponse> list(Principal principal) {
        return manageWelcome.list(principal.getName()).stream().map(PageResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedResponse create(Principal principal, @RequestBody TextBody body) {
        return new CreatedResponse(manageWelcome.create(principal.getName(), body.text()));
    }

    @PutMapping("/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sort(Principal principal, @Valid @RequestBody OrderBody body) {
        manageWelcome.sort(principal.getName(), body.slugs());
    }

    @PutMapping("/{slug}/draft")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void write(Principal principal, @PathVariable String slug, @RequestBody TextBody body) {
        manageWelcome.write(principal.getName(), slug, body.text(), body.version());
    }

    @DeleteMapping("/{slug}/draft")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void discard(Principal principal, @PathVariable String slug, @RequestParam int version) {
        manageWelcome.discard(principal.getName(), slug, version);
    }

    @PostMapping("/{slug}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(Principal principal, @PathVariable String slug, @RequestBody VersionBody body) {
        manageWelcome.approve(principal.getName(), slug, body.version());
    }

    @DeleteMapping("/{slug}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hide(Principal principal, @PathVariable String slug) {
        manageWelcome.hide(principal.getName(), slug);
    }

    /** @param version of the draft that was being edited; 0 when there was none */
    record TextBody(String title, String summary, String body, int version) {
        WelcomeText text() {
            return new WelcomeText(title, summary, body);
        }
    }

    record VersionBody(int version) {
    }

    record OrderBody(@NotNull(message = "Indica el orden.") List<String> slugs) {
    }

    record CreatedResponse(String slug) {
    }

    record PageResponse(String slug, WelcomeText approved, Instant approvedAt, boolean visible,
                        DraftResponse draft) {
        static PageResponse of(Prepared prepared) {
            final WelcomePage page = prepared.page();
            return new PageResponse(page.slug(), page.approved(), page.approvedAt(), page.visible(),
                    DraftResponse.of(page.draft(), prepared.writer()));
        }
    }

    record DraftResponse(String title, String summary, String body, int version, String writtenBy,
                         Instant writtenAt) {
        static DraftResponse of(WelcomeDraft draft, Identity writer) {
            return draft == null ? null : new DraftResponse(draft.text().title(), draft.text().summary(),
                    draft.text().body(), draft.version(), writer == null ? null : writer.displayName(),
                    draft.writtenAt());
        }
    }
}

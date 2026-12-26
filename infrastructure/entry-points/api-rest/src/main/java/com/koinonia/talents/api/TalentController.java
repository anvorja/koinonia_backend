package com.koinonia.talents.api;

import com.koinonia.talents.model.ReviewStatus;
import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentCategory;
import com.koinonia.talents.model.TalentKind;
import com.koinonia.talents.model.TalentSearch;
import com.koinonia.talents.model.Terms;
import com.koinonia.talents.usecase.FindTalentsUseCase;
import com.koinonia.talents.usecase.ManageTalentsUseCase;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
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

/** What each person can do, written by them and looked for by the community. */
@RestController
@RequestMapping("/api/v1")
class TalentController {
    private final ManageTalentsUseCase manageTalents;
    private final FindTalentsUseCase findTalents;

    TalentController(ManageTalentsUseCase manageTalents, FindTalentsUseCase findTalents) {
        this.manageTalents = manageTalents;
        this.findTalents = findTalents;
    }

    @GetMapping("/me/talents")
    OwnResponse own(Principal principal) {
        final ManageTalentsUseCase.Own own = manageTalents.list(principal.getName());
        return new OwnResponse(own.shown(), own.talents().stream().map(OwnTalentResponse::of).toList());
    }

    @PostMapping("/me/talents")
    @ResponseStatus(HttpStatus.CREATED)
    OwnResponse add(Principal principal, @RequestBody TalentBody body) {
        manageTalents.add(principal.getName(), body.draft());
        return own(principal);
    }

    @PutMapping("/me/talents/{id}")
    OwnResponse edit(Principal principal, @PathVariable UUID id, @RequestBody TalentBody body) {
        manageTalents.edit(principal.getName(), id, body.draft(), body.version());
        return own(principal);
    }

    @DeleteMapping("/me/talents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable UUID id) {
        manageTalents.delete(principal.getName(), id);
    }

    @PostMapping("/me/talents/{id}/review")
    OwnResponse askReview(Principal principal, @PathVariable UUID id) {
        manageTalents.askReview(principal.getName(), id);
        return own(principal);
    }

    @GetMapping("/community/talents")
    PageResponse search(Principal principal, @RequestParam(required = false) TalentCategory category,
                        @RequestParam(required = false) TalentKind kind, @RequestParam(required = false) Terms terms,
                        @RequestParam(required = false) String text,
                        @RequestParam(required = false) String neighborhood,
                        @RequestParam(required = false) UUID after) {
        final FindTalentsUseCase.Page page = findTalents.search(principal.getName(),
                new TalentSearch(category, kind, terms, text, neighborhood), after);
        return new PageResponse(page.found().stream().map(FoundResponse::of).toList(), page.next());
    }

    @GetMapping("/community/people/{accountId}/talents")
    List<TalentResponse> ofPerson(Principal principal, @PathVariable UUID accountId) {
        return findTalents.ofPerson(principal.getName(), accountId).stream().map(TalentResponse::of).toList();
    }

    /** @param version the one that the person was looking at; not needed to add */
    record TalentBody(TalentKind kind, TalentCategory category, String title, String description, Terms terms,
                      int version) {
        Talent.Draft draft() {
            return new Talent.Draft(kind, category, title, description, terms);
        }
    }

    record OwnResponse(boolean shown, List<OwnTalentResponse> talents) {
    }

    record OwnTalentResponse(UUID id, TalentKind kind, TalentCategory category, String title, String description,
                             Terms terms, ReviewStatus review, String answer, int version) {
        static OwnTalentResponse of(Talent talent) {
            return new OwnTalentResponse(talent.id(), talent.kind(), talent.category(), talent.title(),
                    talent.description(), talent.terms(), talent.review(), talent.answer(), talent.version());
        }
    }

    /** Only says whether the church confirmed it, never that it is waiting or was not confirmed. */
    record TalentResponse(UUID id, TalentKind kind, TalentCategory category, String title, String description,
                          Terms terms, boolean verified) {
        static TalentResponse of(Talent talent) {
            return new TalentResponse(talent.id(), talent.kind(), talent.category(), talent.title(),
                    talent.description(), talent.terms(), talent.review() == ReviewStatus.VERIFIED);
        }
    }

    record FoundResponse(TalentResponse talent, UUID accountId, String displayName, String neighborhood) {
        static FoundResponse of(FindTalentsUseCase.Found found) {
            return new FoundResponse(TalentResponse.of(found.talent()), found.owner().id(),
                    found.owner().displayName(), found.owner().neighborhood());
        }
    }

    record PageResponse(List<FoundResponse> found, UUID next) {
    }
}

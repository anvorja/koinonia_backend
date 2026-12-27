package com.koinonia.prayer.api;

import com.koinonia.prayer.model.Audience;
import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.model.PrayerStatus;
import com.koinonia.prayer.usecase.PrayTogetherUseCase;
import com.koinonia.prayer.usecase.WritePrayersUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.Comparator;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What each person asks, and what the community prays for. */
@RestController
@RequestMapping("/api/v1")
class PrayerController {
    private final WritePrayersUseCase writePrayers;
    private final PrayTogetherUseCase prayTogether;

    PrayerController(WritePrayersUseCase writePrayers, PrayTogetherUseCase prayTogether) {
        this.writePrayers = writePrayers;
        this.prayTogether = prayTogether;
    }

    @GetMapping("/community/prayers")
    BoardResponse board(Principal principal) {
        final PrayTogetherUseCase.Board board = prayTogether.view(principal.getName());
        return new BoardResponse(board.prayers().stream().map(ShownResponse::of).toList(), board.reminded());
    }

    @PutMapping("/community/prayers/{id}/saved")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(Principal principal, @PathVariable UUID id) {
        prayTogether.save(principal.getName(), id);
    }

    @DeleteMapping("/community/prayers/{id}/saved")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(Principal principal, @PathVariable UUID id) {
        prayTogether.remove(principal.getName(), id);
    }

    @PostMapping("/community/prayers/{id}/flag")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void flag(Principal principal, @PathVariable UUID id) {
        prayTogether.flag(principal.getName(), id);
    }

    @PutMapping("/me/prayer-reminder")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remind(Principal principal, @RequestBody ReminderBody body) {
        prayTogether.remind(principal.getName(), body.wanted());
    }

    @GetMapping("/me/prayers")
    List<OwnResponse> own(Principal principal) {
        return writePrayers.own(principal.getName()).stream().map(OwnResponse::of).toList();
    }

    /** Where the caller may share one. */
    @GetMapping("/me/prayer-groups")
    List<GroupResponse> groups(Principal principal) {
        return writePrayers.groups(principal.getName()).entrySet().stream()
                .map(each -> new GroupResponse(each.getKey(), each.getValue()))
                .sorted(Comparator.comparing(GroupResponse::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @PostMapping("/me/prayers")
    @ResponseStatus(HttpStatus.CREATED)
    OwnResponse write(Principal principal, @RequestBody PrayerBody body) {
        return OwnResponse.of(writePrayers.write(principal.getName(), body.draft()));
    }

    @PutMapping("/me/prayers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal principal, @PathVariable UUID id, @RequestBody PrayerBody body) {
        writePrayers.edit(principal.getName(), id, body.draft(), body.version());
    }

    @PostMapping("/me/prayers/{id}/renewal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void renew(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        writePrayers.renew(principal.getName(), id, body.version());
    }

    @PostMapping("/me/prayers/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void end(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        writePrayers.end(principal.getName(), id, body.version());
    }

    @DeleteMapping("/me/prayers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable UUID id) {
        writePrayers.delete(principal.getName(), id);
    }

    record GroupResponse(UUID id, String name) {
    }

    record ReminderBody(boolean wanted) {
    }

    record VersionBody(int version) {
    }

    record PrayerBody(Audience audience, UUID groupId, boolean anonymous, String text, String thanks, int version) {
        Prayer.Draft draft() {
            return new Prayer.Draft(audience, groupId, anonymous, text, thanks);
        }
    }

    record BoardResponse(List<ShownResponse> prayers, boolean reminded) {
    }

    /**
     * @param author {@code null} when the author did not want to be named
     * @param group  who else reads it; {@code null} when it is the whole community
     */
    record ShownResponse(UUID id, String text, String thanks, String author, String group, Instant until,
                         boolean own, boolean saved) {
        static ShownResponse of(PrayTogetherUseCase.Shown shown) {
            final Prayer prayer = shown.prayer();
            return new ShownResponse(prayer.id(), prayer.text(), prayer.thanks(), shown.author(), shown.group(),
                    prayer.until(), shown.own(), shown.saved());
        }
    }

    record OwnResponse(UUID id, Audience audience, UUID groupId, boolean anonymous, String text,
                       String thanks, PrayerStatus status, String note, Instant until, Instant createdAt, int version) {
        static OwnResponse of(Prayer prayer) {
            return new OwnResponse(prayer.id(), prayer.audience(), prayer.groupId(), prayer.anonymous(),
                    prayer.text(), prayer.thanks(), prayer.status(), prayer.note(), prayer.until(), prayer.createdAt(),
                    prayer.version());
        }
    }
}

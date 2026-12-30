package com.koinonia.welcome.api;

import com.koinonia.welcome.model.ChurchPage;
import com.koinonia.welcome.model.ChurchTopic;
import com.koinonia.welcome.model.OfficeClosure;
import com.koinonia.welcome.model.OfficeHour;
import com.koinonia.welcome.model.OfficeWeek;
import com.koinonia.welcome.usecase.ManageChurchUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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

/** What the office keeps up to date about the church, as who changes it sees it. */
@RestController
@RequestMapping("/api/v1/admin/church")
class ChurchAdminController {
    private final ManageChurchUseCase manageChurch;

    ChurchAdminController(ManageChurchUseCase manageChurch) {
        this.manageChurch = manageChurch;
    }

    @GetMapping
    EditedResponse read(Principal principal) {
        return EditedResponse.of(manageChurch.read(principal.getName()));
    }

    @PutMapping("/texts/{topic}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void write(Principal principal, @PathVariable ChurchTopic topic, @RequestBody TextBody body) {
        manageChurch.write(principal.getName(), topic, body.text(), body.version());
    }

    @PutMapping("/office-hours")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setWeek(Principal principal, @Valid @RequestBody WeekBody body) {
        manageChurch.setWeek(principal.getName(), new OfficeWeek(body.hours().stream().map(HourBody::hour).toList()));
    }

    @PostMapping("/closures")
    @ResponseStatus(HttpStatus.CREATED)
    CreatedResponse addClosure(Principal principal, @RequestBody ClosureBody body) {
        return new CreatedResponse(manageChurch.addClosure(principal.getName(), body.closure(null)));
    }

    @PutMapping("/closures/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeClosure(Principal principal, @PathVariable UUID id, @RequestBody ClosureBody body) {
        manageChurch.changeClosure(principal.getName(), body.closure(id));
    }

    @DeleteMapping("/closures/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeClosure(Principal principal, @PathVariable UUID id) {
        manageChurch.removeClosure(principal.getName(), id);
    }

    /** @param version of the text that was being edited */
    record TextBody(String text, int version) {
    }

    record WeekBody(@NotNull(message = "Indica las horas.") @Size(max = 21, message = "Son demasiadas horas.")
                    List<@NotNull(message = "Indica las horas.") HourBody> hours) {
    }

    /** @param day from {@code MONDAY} to {@code SUNDAY} */
    record HourBody(DayOfWeek day, LocalTime opens, LocalTime closes) {
        OfficeHour hour() {
            return new OfficeHour(day, opens, closes);
        }

        static HourBody of(OfficeHour hour) {
            return new HourBody(hour.day(), hour.opens(), hour.closes());
        }
    }

    record ClosureBody(LocalDate from, LocalDate to, String reason) {
        OfficeClosure closure(UUID id) {
            return new OfficeClosure(id, from, to, reason);
        }
    }

    record CreatedResponse(UUID id) {
    }

    record EditedResponse(List<TextResponse> texts, List<HourBody> hours, List<ClosureResponse> closures) {
        static EditedResponse of(ChurchPage page) {
            return new EditedResponse(page.texts().stream().map(each -> new TextResponse(each.topic(),
                    each.topic().title(), each.body(), each.version(), each.changedAt())).toList(),
                    page.week().hours().stream().map(HourBody::of).toList(),
                    page.closures().stream().map(each -> new ClosureResponse(each.id(), each.from(), each.to(),
                            each.reason(), each.text())).toList());
        }
    }

    record TextResponse(ChurchTopic topic, String title, String text, int version, Instant changedAt) {
    }

    record ClosureResponse(UUID id, LocalDate from, LocalDate to, String reason, String text) {
    }
}

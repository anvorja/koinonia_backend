package com.koinonia.welcome.api;

import com.koinonia.welcome.model.OfficeWeek;
import com.koinonia.welcome.usecase.ReadChurchUseCase;
import com.koinonia.welcome.usecase.ReadChurchUseCase.Today;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Where the church is, when it meets, how to write to it and what it believes. The web and the application read it. */
@RestController
@RequestMapping("/api/v1")
class ChurchController {
    private final Map<String, Object> fixed;
    private final ReadChurchUseCase readChurch;
    private final String group;

    ChurchController(ReadChurchUseCase readChurch, JsonMapper json,
                     @Value("${koinonia.church.group-link:}") String group) throws IOException {
        this.readChurch = readChurch;
        this.group = group;
        try (InputStream file = new ClassPathResource("church/iglesia.json").getInputStream()) {
            this.fixed = json.readValue(file, new TypeReference<>() { });
        }
    }

    /** What never changes, and what the office keeps up to date. */
    @GetMapping("/welcome/church")
    Map<String, Object> church() {
        final Today today = readChurch.read();
        final Map<String, Object> church = new LinkedHashMap<>(fixed);
        church.put("about", today.page().texts().stream().filter(each -> !each.body().isEmpty())
                .map(each -> new AboutResponse(each.topic().title(), each.body())).toList());
        church.put("office", OfficeResponse.of(today));
        return church;
    }

    /** Only with an account: who enters that group sees the numbers of the others. */
    @GetMapping("/me/church-group")
    GroupResponse group() {
        return new GroupResponse(group.isBlank() ? null : group);
    }

    /** @param link {@code null} when this server has none */
    record GroupResponse(String link) {
    }

    record AboutResponse(String title, String text) {
    }

    /**
     * @param hours  empty while the office has not said it
     * @param closed today it does not attend, although its week says so
     */
    record OfficeResponse(List<OfficeWeek.Line> hours, List<ClosureResponse> closures, boolean closed) {
        static OfficeResponse of(Today today) {
            return new OfficeResponse(today.page().week().lines(), today.page().closures().stream()
                    .map(each -> new ClosureResponse(each.text(), each.reason(), each.isNear(today.date())))
                    .toList(), today.closed());
        }
    }

    /** @param near today or in the next days, to say it before people come */
    record ClosureResponse(String text, String reason, boolean near) {
    }
}

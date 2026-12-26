package com.koinonia.access.api;

import com.koinonia.access.model.ManualChapter;
import com.koinonia.access.usecase.ReadManualUseCase;
import com.koinonia.access.usecase.ResolveAccountUseCase;
import com.koinonia.access.usecase.ResolveRolesUseCase;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The user manual, with only the chapters for the roles of the caller. */
@RestController
@RequestMapping("/api/v1/me/manual")
class ManualController {
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final ReadManualUseCase readManual;

    ManualController(ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                     ReadManualUseCase readManual) {
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.readManual = readManual;
    }

    @GetMapping
    List<ChapterResponse> read(Principal principal) {
        return readManual.read(resolveRoles.ofCaller(resolveAccount.resolve(principal.getName()))).stream()
                .map(ChapterResponse::of).toList();
    }

    record ChapterResponse(String title, List<ManualChapter.Topic> topics) {
        static ChapterResponse of(ManualChapter chapter) {
            return new ChapterResponse(chapter.title(), chapter.topics());
        }
    }
}

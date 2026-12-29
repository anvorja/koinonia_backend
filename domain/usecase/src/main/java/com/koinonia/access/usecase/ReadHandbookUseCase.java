package com.koinonia.access.usecase;

import com.koinonia.access.Handbook;
import com.koinonia.access.model.ManualChapter;
import java.util.List;
import java.util.stream.Collectors;

public class ReadHandbookUseCase implements Handbook {
    private final ReadManualUseCase manual;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;

    public ReadHandbookUseCase(ReadManualUseCase manual, ResolveAccountUseCase resolveAccount,
                               ResolveRolesUseCase resolveRoles) {
        this.manual = manual;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
    }

    @Override
    public List<Chapter> read(String subject) {
        return manual.read(resolveRoles.ofCaller(resolveAccount.resolve(subject))).stream()
                .map(ReadHandbookUseCase::chapter).toList();
    }

    private static Chapter chapter(ManualChapter chapter) {
        return new Chapter(chapter.title(), chapter.topics().stream()
                .map(topic -> topic.title() + "\n" + topic.text()).collect(Collectors.joining("\n\n")));
    }
}

package com.koinonia.learning.usecase;

import com.koinonia.family.Ward;
import java.util.List;
import java.util.UUID;

/** What the reader may do here. */
public class StartLearningUseCase {
    private final KeepLearningUseCase keep;

    public StartLearningUseCase(KeepLearningUseCase keep) {
        this.keep = keep;
    }

    public Start start(String subject) {
        final UUID caller = keep.community(subject);
        return new Start(keep.need(caller).orElse(null), keep.isOfficer(subject), keep.mayTeachMinors(caller),
                keep.wards(caller));
    }

    /**
     * @param need  what to do before taking part; {@code null} when nothing
     * @param wards minors whom this person may sign up
     */
    public record Start(KeepLearningUseCase.Need need, boolean office, boolean mayTeachMinors, List<Ward> wards) {
    }
}

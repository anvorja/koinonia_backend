package com.koinonia.events.usecase;

import com.koinonia.events.model.gateways.SignUpRepository;
import com.koinonia.privacy.PersonalDataHolder;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

public class EraseSignUpsUseCase implements PersonalDataHolder {
    static final Duration KEPT = Duration.ofDays(30);

    private final SignUpRepository signUps;
    private final Clock clock;

    public EraseSignUpsUseCase(SignUpRepository signUps, Clock clock) {
        this.signUps = signUps;
        this.clock = clock;
    }

    @Override
    public void erase(UUID accountId) {
        signUps.removeAll(accountId);
    }

    /** Who signed up and who came, a while after the event ended. */
    public int deleteOld() {
        return signUps.removeEndedBefore(clock.instant().minus(KEPT));
    }
}

package com.koinonia.planner.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Supervision;
import com.koinonia.planner.model.PlannerException;
import com.koinonia.planner.model.PlannerSettings;
import com.koinonia.planner.model.gateways.PlannerSettingsRepository;
import java.time.Clock;

/** Only who runs the platform changes how it is planned. */
public class AdjustPlannerUseCase {
    private final Supervision supervision;
    private final People people;
    private final PlannerSettingsRepository settings;
    private final Clock clock;

    public AdjustPlannerUseCase(Supervision supervision, People people, PlannerSettingsRepository settings,
                                Clock clock) {
        this.supervision = supervision;
        this.people = people;
        this.settings = settings;
        this.clock = clock;
    }

    public PlannerSettings read(String subject) {
        supervision.check(subject);
        return settings.find();
    }

    public void adjust(String subject, PlannerSettings given) {
        supervision.check(subject);
        if (!settings.update(settings.find().adjust(given), people.caller(subject).id(), clock.instant())) {
            throw PlannerException.changed();
        }
    }
}

package com.koinonia.groups.usecase;

import com.koinonia.groups.NearSeekers;
import com.koinonia.groups.model.Group;

/** When a group begins, those who wait for one nearby hear about it. They decide whether they ask to join. */
public class TellSeekersUseCase {
    private final NearSeekers near;
    private final PlanHomesUseCase homes;

    public TellSeekersUseCase(NearSeekers near, PlanHomesUseCase homes) {
        this.near = near;
        this.homes = homes;
    }

    void tell(Group group) {
        if (group.hostId() != null) {
            homes.tell(near.of(group.hostId(), homes.isStepFreeHome(group)), group.id());
        }
    }
}

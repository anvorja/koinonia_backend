package com.koinonia.notices.usecase;

import com.koinonia.access.People;
import com.koinonia.notices.model.gateways.DeviceRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.UUID;

/** Each person decides on which phones they receive notices. */
public class ManageDevicesUseCase {
    static final int MAX_PER_PERSON = 10;

    private final People people;
    private final DeviceRepository devices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageDevicesUseCase(People people, DeviceRepository devices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.devices = devices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public void register(String subject, String token) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            devices.register(token, caller, clock.instant(), MAX_PER_PERSON);
            return caller;
        });
    }

    public void forget(String subject, String token) {
        devices.forget(token, people.caller(subject).id());
    }
}

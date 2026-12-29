package com.koinonia.notices.usecase;

import com.koinonia.access.AccountDataHolder;
import com.koinonia.notices.model.gateways.DeviceRepository;
import com.koinonia.notices.model.gateways.NoticeRepository;
import com.koinonia.notices.model.gateways.SilencedTopicRepository;
import java.util.UUID;

public class EraseNoticesUseCase implements AccountDataHolder {
    private final NoticeRepository notices;
    private final DeviceRepository devices;
    private final SilencedTopicRepository silenced;

    public EraseNoticesUseCase(NoticeRepository notices, DeviceRepository devices,
                               SilencedTopicRepository silenced) {
        this.notices = notices;
        this.devices = devices;
        this.silenced = silenced;
    }

    @Override
    public void eraseAccount(UUID accountId) {
        notices.deleteAll(accountId);
        devices.forgetAll(accountId);
        silenced.deleteAll(accountId);
    }
}

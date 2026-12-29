package com.koinonia.sharing.model.gateways;

import com.koinonia.sharing.model.SharingEvent;

public interface SharingLog {
    void add(SharingEvent event);
}

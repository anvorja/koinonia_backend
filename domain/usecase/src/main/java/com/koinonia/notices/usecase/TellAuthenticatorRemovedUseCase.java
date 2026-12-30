package com.koinonia.notices.usecase;

import com.koinonia.access.AuthenticatorWatcher;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import java.util.List;
import java.util.UUID;

/** If the person did not ask for it, they must know at once. */
public class TellAuthenticatorRemovedUseCase implements AuthenticatorWatcher {
    private final Notices notices;

    public TellAuthenticatorRemovedUseCase(Notices notices) {
        this.notices = notices;
    }

    @Override
    public void authenticatorRemoved(UUID accountId) {
        notices.send(NoticeKind.AUTHENTICATOR_REMOVED, List.of(accountId));
    }
}

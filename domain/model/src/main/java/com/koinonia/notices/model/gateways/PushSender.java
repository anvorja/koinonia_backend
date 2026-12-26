package com.koinonia.notices.model.gateways;

import com.koinonia.notices.model.Notice;

/** Takes a notice to a phone, also while the application is closed. */
public interface PushSender {
    /** False when this server has no key to send. The list inside the application works all the same. */
    boolean isEnabled();

    Outcome send(String deviceToken, Notice notice);

    enum Outcome {
        SENT,
        /** That phone no longer has the application, so nothing else should be sent to it. */
        GONE,
        /** Only this one was refused. */
        REFUSED,
        /** The service does not answer, so the others would fail too. */
        UNAVAILABLE
    }
}

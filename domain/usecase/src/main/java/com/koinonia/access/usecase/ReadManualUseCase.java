package com.koinonia.access.usecase;

import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Manual;
import com.koinonia.access.model.ManualChapter;
import java.util.List;

/** Each person reads what they can do, and nothing about what they cannot. */
public class ReadManualUseCase {
    private final Manual manual = Manual.load();

    /** Counts the roles that still wait for a second factor, because the manual says how to set it up. */
    public List<ManualChapter> read(AccountRoles caller) {
        return manual.chaptersFor(caller.held());
    }
}

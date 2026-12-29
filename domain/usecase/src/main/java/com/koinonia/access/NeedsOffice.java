package com.koinonia.access;

import java.util.List;

/**
 * Public API of the access module: the pastors and the secretary, who attend what people give, need and lend. The super
 * administrator is not here unless they are also one of them.
 */
public interface NeedsOffice {
    /** The caller, only if they attend. Fails otherwise. */
    Identity officer(String subject);

    /** The caller, only if they are a pastor. Fails otherwise. */
    Identity pastor(String subject);

    boolean isOfficer(String subject);

    boolean isPastor(String subject);

    /** Everyone who attends today. */
    List<Identity> officers();

    List<Identity> pastors();
}

package com.koinonia.welcome.model.gateways;

import com.koinonia.welcome.model.WelcomeContent;
import java.util.List;

public interface WelcomeContentRepository {
    /** Approved contents in reading order. Drafts are never returned. */
    List<WelcomeContent> findApproved();
}

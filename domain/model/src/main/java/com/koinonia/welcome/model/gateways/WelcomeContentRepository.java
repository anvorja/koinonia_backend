package com.koinonia.welcome.model.gateways;

import com.koinonia.welcome.model.WelcomeContent;
import com.koinonia.welcome.model.WelcomeDraft;
import com.koinonia.welcome.model.WelcomePage;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WelcomeContentRepository {
    /** Approved contents in reading order. Drafts are never returned. */
    List<WelcomeContent> findApproved();

    /** Everything, in reading order; what was never approved goes at the end. */
    List<WelcomePage> findPages();

    /** Changes run one at a time until the unit of work ends. */
    void lockChanges();

    Optional<WelcomeDraft> findDraft(String slug);

    /** False when someone changed it before. Version 1 is a new draft. */
    boolean saveDraft(WelcomeDraft draft);

    boolean deleteDraft(String slug, int version);

    /** Makes the text public, at the end if it is new, and keeps who approved it. */
    void publish(WelcomeDraft draft, UUID approvedBy, Instant when);

    /** False when it was not public. */
    boolean hide(String slug, UUID hiddenBy, Instant when);

    void sort(List<String> slugs);
}

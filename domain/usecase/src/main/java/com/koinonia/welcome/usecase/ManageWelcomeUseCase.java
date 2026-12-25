package com.koinonia.welcome.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Publishers;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.welcome.model.WelcomeDraft;
import com.koinonia.welcome.model.WelcomeException;
import com.koinonia.welcome.model.WelcomePage;
import com.koinonia.welcome.model.WelcomeText;
import com.koinonia.welcome.model.gateways.WelcomeContentRepository;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Some people write the first steps and others approve them. */
public class ManageWelcomeUseCase {
    static final int MAX_PAGES = 30;

    private final Publishers publishers;
    private final People people;
    private final WelcomeContentRepository contents;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageWelcomeUseCase(Publishers publishers, People people, WelcomeContentRepository contents,
                                UnitOfWork unitOfWork, Clock clock) {
        this.publishers = publishers;
        this.people = people;
        this.contents = contents;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Prepared> list(String subject) {
        publishers.welcomeWriter(subject);
        final List<WelcomePage> pages = contents.findPages();
        final Map<UUID, Identity> writers = people.findAll(pages.stream().map(WelcomePage::draft)
                        .filter(Objects::nonNull).map(WelcomeDraft::writtenBy).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Identity::id, Function.identity()));
        return pages.stream().map(page -> new Prepared(page,
                page.draft() == null ? null : writers.get(page.draft().writtenBy()))).toList();
    }

    public String create(String subject, WelcomeText text) {
        final Identity writer = publishers.welcomeWriter(subject);
        final WelcomeText valid = text.validate();
        return unitOfWork.run(() -> {
            contents.lockChanges();
            final Set<String> taken = contents.findPages().stream().map(WelcomePage::slug)
                    .collect(Collectors.toSet());
            if (taken.size() >= MAX_PAGES) {
                throw WelcomeException.tooMany(MAX_PAGES);
            }
            final String slug = free(valid.slug(), taken);
            contents.saveDraft(new WelcomeDraft(slug, valid, writer.id(), clock.instant(), 1));
            return slug;
        });
    }

    /** @param version the one of the draft that the writer was looking at; 0 when there was none */
    public void write(String subject, String slug, WelcomeText text, int version) {
        final Identity writer = publishers.welcomeWriter(subject);
        final WelcomeText valid = text.validate();
        unitOfWork.run(() -> {
            contents.lockChanges();
            page(slug);
            if (contents.findDraft(slug).map(WelcomeDraft::version).orElse(0) != version || !contents.saveDraft(
                    new WelcomeDraft(slug, valid, writer.id(), clock.instant(), version + 1))) {
                throw WelcomeException.changed();
            }
            return slug;
        });
    }

    public void discard(String subject, String slug, int version) {
        publishers.welcomeWriter(subject);
        if (!contents.deleteDraft(slug, version)) {
            throw WelcomeException.changed();
        }
    }

    /** @param version the one that the approver read */
    public void approve(String subject, String slug, int version) {
        final Identity approver = publishers.welcomeApprover(subject);
        unitOfWork.run(() -> {
            contents.lockChanges();
            final WelcomeDraft draft = contents.findDraft(slug).orElseThrow(WelcomeException::notFound);
            if (draft.version() != version || !contents.deleteDraft(slug, version)) {
                throw WelcomeException.changed();
            }
            contents.publish(draft, approver.id(), clock.instant());
            return slug;
        });
    }

    /** Takes it out of public. The text comes back as a draft, to correct it and approve it again. */
    public void hide(String subject, String slug) {
        final Identity approver = publishers.welcomeApprover(subject);
        unitOfWork.run(() -> {
            contents.lockChanges();
            final WelcomePage page = page(slug);
            if (!contents.hide(slug, approver.id(), clock.instant())) {
                throw WelcomeException.changed();
            }
            if (page.draft() == null) {
                contents.saveDraft(new WelcomeDraft(slug, page.approved(), approver.id(), clock.instant(), 1));
            }
            return slug;
        });
    }

    /** @param slugs every public text, in the order in which it is read */
    public void sort(String subject, List<String> slugs) {
        publishers.welcomeApprover(subject);
        unitOfWork.run(() -> {
            contents.lockChanges();
            final Set<String> visible = contents.findPages().stream().filter(WelcomePage::visible)
                    .map(WelcomePage::slug).collect(Collectors.toSet());
            if (slugs.size() != visible.size() || !new HashSet<>(slugs).equals(visible)) {
                throw WelcomeException.changed();
            }
            contents.sort(slugs);
            return slugs;
        });
    }

    private WelcomePage page(String slug) {
        return contents.findPages().stream().filter(page -> page.slug().equals(slug)).findFirst()
                .orElseThrow(WelcomeException::notFound);
    }

    private static String free(String wanted, Set<String> taken) {
        String slug = wanted;
        for (int number = 2; taken.contains(slug); number++) {
            slug = wanted + "-" + number;
        }
        return slug;
    }

    /** @param writer of the draft, or {@code null} */
    public record Prepared(WelcomePage page, Identity writer) {
    }
}

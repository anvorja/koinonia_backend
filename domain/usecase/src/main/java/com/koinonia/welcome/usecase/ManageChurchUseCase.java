package com.koinonia.welcome.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Publishers;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.welcome.model.ChurchPage;
import com.koinonia.welcome.model.ChurchText;
import com.koinonia.welcome.model.ChurchTopic;
import com.koinonia.welcome.model.OfficeClosure;
import com.koinonia.welcome.model.OfficeWeek;
import com.koinonia.welcome.model.WelcomeException;
import com.koinonia.welcome.model.gateways.ChurchPageRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Collectors;

/** The office keeps what the church says about itself up to date. It is public as soon as it is saved. */
public class ManageChurchUseCase {
    static final int MOST_CLOSURES = 20;

    private final Publishers publishers;
    private final ChurchPageRepository church;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageChurchUseCase(Publishers publishers, ChurchPageRepository church, UnitOfWork unitOfWork,
                               Clock clock) {
        this.publishers = publishers;
        this.church = church;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public ChurchPage read(String subject) {
        publishers.churchEditor(subject);
        return church.find(today());
    }

    /** @param version the one of the text that the editor was looking at */
    public void write(String subject, ChurchTopic topic, String body, int version) {
        final Identity editor = publishers.churchEditor(subject);
        unitOfWork.run(() -> {
            final ChurchText before = church.find(today()).texts().stream().filter(each -> each.topic() == topic)
                    .findFirst().orElseThrow(WelcomeException::notFound);
            final ChurchText after = before.changed(body, clock.instant());
            if (before.version() != version || !church.save(after, editor.id())) {
                throw WelcomeException.changed();
            }
            keepHistory(topic.name(), after.body(), editor);
            return topic;
        });
    }

    public void setWeek(String subject, OfficeWeek week) {
        final Identity editor = publishers.churchEditor(subject);
        final OfficeWeek valid = week.validate();
        unitOfWork.run(() -> {
            church.save(valid);
            keepHistory("OFFICE_HOURS", valid.lines().stream().map(each -> each.days() + ": " + each.time())
                    .collect(Collectors.joining("\n")), editor);
            return valid;
        });
    }

    public UUID addClosure(String subject, OfficeClosure closure) {
        final Identity editor = publishers.churchEditor(subject);
        final OfficeClosure valid = new OfficeClosure(UUID.randomUUID(), closure.from(), closure.to(),
                closure.reason()).validate(today());
        return unitOfWork.run(() -> {
            if (church.find(today()).closures().size() >= MOST_CLOSURES) {
                throw WelcomeException.tooManyClosures(MOST_CLOSURES);
            }
            church.save(valid);
            keepHistory("CLOSURE", valid.text() + " " + valid.reason(), editor);
            return valid.id();
        });
    }

    public void changeClosure(String subject, OfficeClosure closure) {
        final Identity editor = publishers.churchEditor(subject);
        final OfficeClosure valid = closure.validate(today());
        unitOfWork.run(() -> {
            find(valid.id());
            church.save(valid);
            keepHistory("CLOSURE", valid.text() + " " + valid.reason(), editor);
            return valid;
        });
    }

    public void removeClosure(String subject, UUID id) {
        final Identity editor = publishers.churchEditor(subject);
        unitOfWork.run(() -> {
            final OfficeClosure removed = find(id);
            church.deleteClosure(id);
            keepHistory("CLOSURE_REMOVED", removed.text(), editor);
            return id;
        });
    }

    private OfficeClosure find(UUID id) {
        return church.find(today()).closures().stream().filter(each -> each.id().equals(id)).findFirst()
                .orElseThrow(WelcomeException::closureNotFound);
    }

    private void keepHistory(String what, String detail, Identity editor) {
        church.keepHistory(what, detail.strip(), editor.id(), clock.instant());
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ReadChurchUseCase.CALI));
    }
}

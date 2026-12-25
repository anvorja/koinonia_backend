package com.koinonia.events.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Publishers;
import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventDetails;
import com.koinonia.events.model.EventException;
import com.koinonia.events.model.gateways.ChurchEventRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/** The office prepares, publishes and cancels what is in the agenda. */
public class ManageEventsUseCase {
    static final int SHOWN = 200;
    static final int MAX_WEEKS = 12;

    private final Publishers publishers;
    private final ChurchEventRepository events;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageEventsUseCase(Publishers publishers, ChurchEventRepository events, UnitOfWork unitOfWork,
                               Clock clock) {
        this.publishers = publishers;
        this.events = events;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<ChurchEvent> list(String subject) {
        publishers.agendaEditor(subject);
        return events.findManaged(clock.instant(), SHOWN);
    }

    /**
     * @param weeks how many weeks in a row it happens. Each one is a separate event, to change or cancel it alone.
     */
    public List<ChurchEvent> create(String subject, EventDetails details, int weeks, boolean publish) {
        final Identity editor = publishers.agendaEditor(subject);
        if (weeks < 1 || weeks > MAX_WEEKS) {
            throw EventException.invalid("Elige entre 1 y " + MAX_WEEKS + " semanas.");
        }
        final EventDetails valid = details.validate();
        return unitOfWork.run(() -> IntStream.range(0, weeks).mapToObj(valid::weeksLater).map(each -> {
            final ChurchEvent draft = save(ChurchEvent.draft(each), editor);
            return publish ? save(draft.publish(clock.instant()), editor) : draft;
        }).toList());
    }

    public void edit(String subject, UUID id, EventDetails details, int version) {
        change(publishers.agendaEditor(subject), id, version, event -> event.edit(details, clock.instant()));
    }

    public void publish(String subject, UUID id, int version) {
        change(publishers.agendaEditor(subject), id, version, event -> event.publish(clock.instant()));
    }

    public void cancel(String subject, UUID id, int version) {
        change(publishers.agendaEditor(subject), id, version, ChurchEvent::cancel);
    }

    public void delete(String subject, UUID id, int version) {
        publishers.agendaEditor(subject);
        find(id).requireDraft();
        if (!events.deleteDraft(id, version)) {
            throw EventException.changed();
        }
    }

    private void change(Identity editor, UUID id, int version, UnaryOperator<ChurchEvent> change) {
        unitOfWork.run(() -> {
            final ChurchEvent current = find(id);
            if (current.version() != version) {
                throw EventException.changed();
            }
            return save(change.apply(current), editor);
        });
    }

    private ChurchEvent find(UUID id) {
        return events.findById(id).orElseThrow(EventException::notFound);
    }

    private ChurchEvent save(ChurchEvent event, Identity editor) {
        if (!events.save(event, editor.id(), clock.instant())) {
            throw EventException.changed();
        }
        return event;
    }
}

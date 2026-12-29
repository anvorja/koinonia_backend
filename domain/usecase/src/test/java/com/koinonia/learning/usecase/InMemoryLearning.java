package com.koinonia.learning.usecase;

import com.koinonia.learning.model.LearningEvent;
import com.koinonia.learning.model.Mentor;
import com.koinonia.learning.model.Mentoring;
import com.koinonia.learning.model.Review;
import com.koinonia.learning.model.Seat;
import com.koinonia.learning.model.Workshop;
import com.koinonia.learning.model.gateways.LearningLog;
import com.koinonia.learning.model.gateways.MentorRepository;
import com.koinonia.learning.model.gateways.WorkshopRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class InMemoryLearning implements WorkshopRepository, LearningLog {
    final Map<UUID, Workshop> workshops = new LinkedHashMap<>();
    final List<Seat> seats = new ArrayList<>();
    final Map<UUID, Mentor> mentors = new LinkedHashMap<>();
    final Map<UUID, Mentoring> mentorings = new LinkedHashMap<>();
    final List<LearningEvent> events = new ArrayList<>();
    final List<Instant> forgotten = new ArrayList<>();
    boolean late;

    @Override
    public void add(LearningEvent event) {
        events.add(event);
    }

    @Override
    public void add(Workshop workshop) {
        workshops.put(workshop.id(), workshop);
    }

    @Override
    public boolean update(Workshop workshop) {
        if (late || workshops.get(workshop.id()).version() != workshop.version() - 1) {
            return false;
        }
        add(workshop);
        return true;
    }

    @Override
    public Optional<Workshop> find(UUID id) {
        return Optional.ofNullable(workshops.get(id));
    }

    @Override
    public Optional<Workshop> findForChange(UUID id) {
        return find(id);
    }

    @Override
    public List<Workshop> findCurrent(Instant now) {
        return workshops.values().stream().filter(each -> !each.hasEnded(now)
                && (each.status() == Review.WAITING || each.status() == Review.PUBLISHED)).toList();
    }

    @Override
    public List<Workshop> findByHost(UUID hostId) {
        return workshops.values().stream().filter(each -> each.hostId().equals(hostId)).toList();
    }

    @Override
    public List<Seat> findSeats(UUID workshopId) {
        return seats.stream().filter(each -> each.workshopId().equals(workshopId)).toList();
    }

    @Override
    public List<UUID> findWorkshopsOf(UUID accountId) {
        return seats.stream().filter(each -> each.accountId().equals(accountId)).map(Seat::workshopId).distinct()
                .toList();
    }

    @Override
    public void add(Seat seat) {
        seats.add(seat);
    }

    @Override
    public void removeSeat(UUID id) {
        seats.removeIf(each -> each.id().equals(id));
    }

    private boolean save(Mentor mentor) {
        final Mentor before = mentors.get(mentor.accountId());
        if (late || before != null && before.version() != mentor.version() - 1) {
            return false;
        }
        mentors.put(mentor.accountId(), mentor);
        return true;
    }

    private List<Mentor> findAll() {
        return List.copyOf(mentors.values());
    }

    private void add(Mentoring mentoring) {
        mentorings.put(mentoring.id(), mentoring);
    }

    private boolean update(Mentoring mentoring) {
        if (late || mentorings.get(mentoring.id()).version() != mentoring.version() - 1) {
            return false;
        }
        add(mentoring);
        return true;
    }

    private Optional<Mentoring> findMentoring(UUID id) {
        return Optional.ofNullable(mentorings.get(id));
    }

    private List<Mentoring> findMentoringsOf(UUID accountId) {
        return mentorings.values().stream().filter(each -> each.isOf(accountId)).toList();
    }

    private List<Mentoring> findOpenMentorings() {
        return mentorings.values().stream().filter(Mentoring::isOpen).toList();
    }

    private void deleteMentoringsOf(UUID accountId) {
        mentorings.values().removeIf(each -> each.isOf(accountId));
    }

    /** Ids are never repeated, so the two tables can share it. */
    @Override
    public void delete(UUID id) {
        workshops.remove(id);
        seats.removeIf(each -> each.workshopId().equals(id));
        mentors.remove(id);
    }

    @Override
    public int forgetBefore(Instant limit) {
        forgotten.add(limit);
        return 1;
    }

    MentorRepository people() {
        final InMemoryLearning all = this;
        return new MentorRepository() {
            @Override
            public boolean save(Mentor mentor) {
                return all.save(mentor);
            }

            @Override
            public Optional<Mentor> find(UUID accountId) {
                return Optional.ofNullable(mentors.get(accountId));
            }

            @Override
            public Optional<Mentor> findForChange(UUID accountId) {
                return find(accountId);
            }

            @Override
            public List<Mentor> findAll() {
                return all.findAll();
            }

            @Override
            public void delete(UUID accountId) {
                all.delete(accountId);
            }

            @Override
            public void add(Mentoring mentoring) {
                all.add(mentoring);
            }

            @Override
            public boolean update(Mentoring mentoring) {
                return all.update(mentoring);
            }

            @Override
            public Optional<Mentoring> findMentoring(UUID id) {
                return all.findMentoring(id);
            }

            @Override
            public List<Mentoring> findMentoringsOf(UUID accountId) {
                return all.findMentoringsOf(accountId);
            }

            @Override
            public List<Mentoring> findOpenMentorings() {
                return all.findOpenMentorings();
            }

            @Override
            public void deleteMentoringsOf(UUID accountId) {
                all.deleteMentoringsOf(accountId);
            }

            @Override
            public int forgetBefore(Instant limit) {
                return all.forgetBefore(limit);
            }
        };
    }
}

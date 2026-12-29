package com.koinonia.sharing.usecase;

import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.gateways.GiftRepository;
import com.koinonia.volunteers.MedicineCheckers;
import java.util.List;
import java.util.UUID;

/** For someone of the health field, cleared by a pastor. They read neither who gave a medicine nor who needs it. */
public class CheckMedicinesUseCase {
    private final KeepSharingUseCase keep;
    private final MedicineCheckers checkers;
    private final GiveUseCase give;
    private final AttendSharingUseCase attend;
    private final GiftRepository gifts;
    private final UnitOfWork unitOfWork;

    public CheckMedicinesUseCase(KeepSharingUseCase keep, MedicineCheckers checkers, GiveUseCase give,
                                 AttendSharingUseCase attend, GiftRepository gifts, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.checkers = checkers;
        this.give = give;
        this.attend = attend;
        this.gifts = gifts;
        this.unitOfWork = unitOfWork;
    }

    public Desk desk(String subject) {
        final UUID caller = keep.caller(subject);
        final boolean cleared = checkers.mayCheck(caller, keep.today());
        return new Desk(cleared, cleared ? gifts.findOpen().stream()
                .filter(each -> each.needsCheck() && !each.giverId().equals(caller)).toList() : List.of());
    }

    public void approve(String subject, UUID id, boolean prescription) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Gift checked = waiting(caller, id).check(caller, prescription, keep.today(), keep.now());
            KeepSharingUseCase.require(gifts.update(checked));
            keep.log(id, Kind.MEDICINE_CHECKED, caller);
            attend.tellIfReady(checked);
            return checked;
        });
    }

    /** It must not reach anyone. */
    public void refuse(String subject, UUID id, String reason) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Gift gift = waiting(caller, id);
            KeepSharingUseCase.require(gifts.update(gift.reject(reason, keep.now())));
            give.releaseReceiver(gift, null);
            keep.log(id, Kind.MEDICINE_REFUSED, caller);
            keep.tell(NoticeKind.SHARING_CHANGED, gift.giverId());
            return gift;
        });
    }

    private Gift waiting(UUID caller, UUID id) {
        if (!checkers.mayCheckUntilCommit(caller, keep.today())) {
            throw SharingException.notFound();
        }
        return gifts.findForChange(id).filter(each -> each.needsCheck() && !each.giverId().equals(caller))
                .orElseThrow(SharingException::notFound);
    }

    /** @param cleared the reader checks medicines */
    public record Desk(boolean cleared, List<Gift> waiting) {
    }
}

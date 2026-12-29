package com.koinonia.sharing.usecase;

import com.koinonia.access.NeedsOffice;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Kit;
import com.koinonia.sharing.model.SharingEvent.Kind;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.model.gateways.KitRepository;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** For how many families there is enough, and what is missing for the others. */
public class ManageKitsUseCase {
    static final int MAX_KITS = 20;

    private final KeepSharingUseCase keep;
    private final KeepStoreUseCase store;
    private final NeedsOffice office;
    private final KitRepository kits;
    private final SupplyRepository supplies;
    private final UnitOfWork unitOfWork;

    public ManageKitsUseCase(KeepSharingUseCase keep, KeepStoreUseCase store, NeedsOffice office, KitRepository kits,
                             SupplyRepository supplies, UnitOfWork unitOfWork) {
        this.keep = keep;
        this.store = store;
        this.office = office;
        this.kits = kits;
        this.supplies = supplies;
        this.unitOfWork = unitOfWork;
    }

    /** Nothing for who only checks medicines. */
    public List<Counted> kits(String subject) {
        return store.worker(subject).sees(false) ? kits.findAll().stream()
                .map(each -> new Counted(each, each.stock(supplies.findLots(), keep.today()))).toList() : List.of();
    }

    public void create(String subject, Draft draft) {
        office.officer(subject);
        unitOfWork.run(() -> {
            if (kits.findAll().size() >= MAX_KITS) {
                throw SharingException.tooMany(MAX_KITS);
            }
            final Kit kit = Kit.create(draft.name(), draft.families(), draft.parts());
            kits.add(kit);
            return kit;
        });
    }

    public void change(String subject, UUID id, Draft draft, int version) {
        office.officer(subject);
        unitOfWork.run(() -> {
            final Kit kit = find(id);
            KeepSharingUseCase.require(kit.version() == version);
            KeepSharingUseCase.require(kits.update(kit.change(draft.name(), draft.families(), draft.parts())));
            return kit;
        });
    }

    public void delete(String subject, UUID id) {
        office.officer(subject);
        kits.delete(id);
    }

    /** A proposal: nothing leaves until someone records the delivery. */
    public List<Kit.Taken> pick(String subject, UUID id, int families) {
        if (!store.worker(subject).sees(false)) {
            throw SharingException.notAllowed();
        }
        return find(id).pick(supplies.findLots(), families, keep.today());
    }

    /** Anyone reads the names of what is missing, never how much. What was already urgent stays so. */
    public void ask(String subject, UUID id) {
        final UUID caller = office.officer(subject).id();
        unitOfWork.run(() -> {
            final Map<Category, List<String>> missing = find(id).stock(supplies.findLots(), keep.today()).parts()
                    .stream().filter(each -> each.missing() > 0).map(each -> each.part().supply())
                    .collect(Collectors.groupingBy(each -> each.category(),
                            Collectors.mapping(each -> each.name(), Collectors.toList())));
            if (missing.isEmpty()) {
                throw SharingException.notReady("No falta nada para estas familias.");
            }
            final Map<Category, Wanted.Level> before = supplies.findWanted().stream()
                    .collect(Collectors.toMap(Wanted::category, Wanted::level));
            missing.forEach((category, names) -> supplies.saveWanted(Wanted.missing(category,
                    before.get(category) == Wanted.Level.URGENT, names, keep.now())));
            keep.log(caller, Kind.SUPPLIES_WANTED, caller);
            return missing;
        });
    }

    private Kit find(UUID id) {
        return kits.find(id).orElseThrow(SharingException::notFound);
    }

    public record Draft(String name, int families, List<Kit.Part> parts) {
    }

    public record Counted(Kit kit, Kit.Stock stock) {
    }
}

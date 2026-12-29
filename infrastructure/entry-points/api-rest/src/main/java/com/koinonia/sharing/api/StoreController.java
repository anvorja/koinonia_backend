package com.koinonia.sharing.api;

import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Measure;
import com.koinonia.sharing.model.Movement;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.model.SupplyOffer;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.usecase.BringSuppliesUseCase;
import com.koinonia.sharing.usecase.DeliverSuppliesUseCase;
import com.koinonia.sharing.usecase.KeepStoreUseCase;
import com.koinonia.sharing.usecase.ManageStoreUseCase;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The inventory of what people give: what is needed, what arrives, what there is and what leaves. */
@RestController
@RequestMapping("/api/v1")
class StoreController {
    private final BringSuppliesUseCase bring;
    private final KeepStoreUseCase store;
    private final ManageStoreUseCase manage;
    private final DeliverSuppliesUseCase deliver;

    StoreController(BringSuppliesUseCase bring, KeepStoreUseCase store, ManageStoreUseCase manage,
                    DeliverSuppliesUseCase deliver) {
        this.bring = bring;
        this.store = store;
        this.manage = manage;
        this.deliver = deliver;
    }

    /** Public. */
    @GetMapping("/supplies/wanted")
    ResponseEntity<List<WantedResponse>> wanted() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1))).body(bring.wanted()
                .stream().map(each -> new WantedResponse(each.category(), each.level(), each.note(),
                        each.changedAt())).toList());
    }

    @PutMapping("/admin/wanted")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void want(Principal principal, @RequestBody WantedBody body) {
        manage.want(principal.getName(), body.category(), body.level(), body.note());
    }

    @GetMapping("/me/supplies")
    ResponseEntity<List<OwnOffer>> own(Principal principal) {
        return secret(bring.own(principal.getName()).stream().map(OwnOffer::of).toList());
    }

    @PostMapping("/me/supplies")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void offer(Principal principal, @RequestBody OfferBody body) {
        bring.offer(principal.getName(), Supply.of(body.category(), body.name(), body.size(), body.measure()),
                body.quantity(), body.fit());
    }

    @DeleteMapping("/me/supplies/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal, @PathVariable UUID id) {
        bring.withdraw(principal.getName(), id);
    }

    /** What the caller may do here. The apps use it to show or hide the inventory. */
    @GetMapping("/me/store")
    ResponseEntity<AccessResponse> access(Principal principal) {
        final KeepStoreUseCase.Team team = store.team(principal.getName());
        return secret(new AccessResponse(team.works(), team.officer(), team.keeper(), team.health(),
                deliver.waiting(principal.getName())));
    }

    @GetMapping("/store")
    ResponseEntity<DeskResponse> desk(Principal principal) {
        final ManageStoreUseCase.Desk desk = manage.desk(principal.getName());
        return secret(new DeskResponse(desk.offers().stream().map(ExpectedOffer::of).toList(),
                desk.lots().stream().map(LotResponse::of).toList()));
    }

    @PostMapping("/store/lots")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void receive(Principal principal, @RequestBody ArrivalBody body) {
        manage.receive(principal.getName(), body.arrival());
    }

    @PostMapping("/store/offers/{id}/arrival")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void receive(Principal principal, @PathVariable UUID id, @RequestBody ArrivalBody body) {
        manage.receive(principal.getName(), id, body.arrival());
    }

    @PostMapping("/store/offers/{id}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(Principal principal, @PathVariable UUID id, @RequestBody ReasonBody body) {
        manage.decline(principal.getName(), id, body.reason());
    }

    @PostMapping("/store/lots/{id}/count")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void count(Principal principal, @PathVariable UUID id, @RequestBody ChangeBody body) {
        manage.count(principal.getName(), id, body.quantity(), body.reason(), body.version());
    }

    @PostMapping("/store/lots/{id}/discard")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void discard(Principal principal, @PathVariable UUID id, @RequestBody ChangeBody body) {
        manage.discard(principal.getName(), id, body.quantity(), body.reason(), body.version());
    }

    @PostMapping("/store/lots/{id}/check")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void check(Principal principal, @PathVariable UUID id, @RequestBody CheckBody body) {
        if (body.good()) {
            manage.approve(principal.getName(), id, body.prescription());
        } else {
            manage.refuse(principal.getName(), id, body.reason());
        }
    }

    @GetMapping("/store/lots/{id}/movements")
    ResponseEntity<List<MovementResponse>> movements(Principal principal, @PathVariable UUID id) {
        return secret(manage.movements(principal.getName(), id).stream()
                .map(each -> new MovementResponse(each.movement().kind(), each.movement().change(),
                        each.movement().reason(), each.who(), each.movement().when())).toList());
    }

    @PostMapping("/store/deliveries/institution")
    CreatedResponse toInstitution(Principal principal, @RequestBody InstitutionBody body) {
        return new CreatedResponse(deliver.toInstitution(principal.getName(), body.institution(), body.recipient(),
                body.role(), body.lines()));
    }

    @PostMapping("/store/deliveries/internal")
    CreatedResponse within(Principal principal, @RequestBody InternalBody body) {
        return new CreatedResponse(deliver.within(principal.getName(), body.purpose(), body.lines()));
    }

    @GetMapping("/store/deliveries")
    ResponseEntity<List<DeliveryResponse>> deliveries(Principal principal) {
        return secret(deliver.deliveries(principal.getName()).stream().map(DeliveryResponse::of).toList());
    }

    @GetMapping("/store/deliveries/{id}")
    ResponseEntity<DeliveryResponse> delivery(Principal principal, @PathVariable UUID id) {
        return secret(DeliveryResponse.of(deliver.delivery(principal.getName(), id)));
    }

    @PostMapping("/admin/needs/{id}/supplies")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void prepare(Principal principal, @PathVariable UUID id, @RequestBody PreparationBody body) {
        deliver.prepare(principal.getName(), id, body.lines(), body.version());
    }

    @GetMapping("/store/handovers")
    ResponseEntity<List<HandoverResponse>> handovers(Principal principal) {
        return secret(deliver.handovers(principal.getName()).stream().map(HandoverResponse::of).toList());
    }

    @PostMapping("/store/handovers/{needId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void hand(Principal principal, @PathVariable UUID needId, @RequestBody HandoverBody body) {
        deliver.hand(principal.getName(), needId, body.prescriptionSeen(), body.version());
    }

    private static <T> ResponseEntity<T> secret(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    record WantedBody(Category category, Wanted.Level level, String note) {
    }

    /** @param fit of a medicine: closed, in its box, without special control and out of the fridge */
    record OfferBody(Category category, String name, String size, Measure measure, int quantity, boolean fit) {
    }

    /** @param fit of a medicine: closed, in its box, without special control and out of the fridge */
    record ArrivalBody(Category category, String name, String size, Measure measure, int quantity,
                       LocalDate expiresOn, boolean prescription, boolean fit) {
        ManageStoreUseCase.Arrival arrival() {
            return new ManageStoreUseCase.Arrival(Supply.of(category, name, size, measure), quantity, expiresOn,
                    prescription, fit);
        }
    }

    record ReasonBody(String reason) {
    }

    /** @param quantity what is on the shelf, or how much is thrown away */
    record ChangeBody(int quantity, String reason, int version) {
    }

    /** @param prescription it is handed only to who shows one */
    record CheckBody(boolean good, boolean prescription, String reason) {
    }

    record InstitutionBody(String institution, String recipient, String role, List<KeepStoreUseCase.Wish> lines) {
        @Override
        public String toString() {
            return "InstitutionBody[hidden]";
        }
    }

    record InternalBody(String purpose, List<KeepStoreUseCase.Wish> lines) {
    }

    record PreparationBody(List<KeepStoreUseCase.Wish> lines, int version) {
    }

    /** @param prescriptionSeen the person showed a valid one */
    record HandoverBody(boolean prescriptionSeen, int version) {
    }

    record CreatedResponse(UUID id) {
    }

    /** @param note {@code null} without one */
    record WantedResponse(Category category, Wanted.Level level, String note, Instant changedAt) {
    }

    record OwnOffer(UUID id, Category category, String name, String size, Measure measure, int quantity,
                    SupplyOffer.Status status, String reason, Instant createdAt) {
        static OwnOffer of(SupplyOffer offer) {
            final Supply supply = offer.supply();
            return new OwnOffer(offer.id(), supply.category(), supply.name(), supply.size(), supply.measure(),
                    offer.quantity(), offer.status(), offer.reason(), offer.createdAt());
        }
    }

    /**
     * @param works   the inventory is for the caller
     * @param officer sees everything, and says what is needed
     * @param keeper  sees everything but medicines
     * @param health  checks the medicines and hands them over
     * @param waiting how much waits for the caller
     */
    record AccessResponse(boolean works, boolean officer, boolean keeper, boolean health, int waiting) {
    }

    record DeskResponse(List<ExpectedOffer> offers, List<LotResponse> lots) {
    }

    /** @param giver {@code null} without a name */
    record ExpectedOffer(UUID id, String giver, boolean mine, Category category, String name, String size,
                         Measure measure, int quantity, Instant createdAt) {
        static ExpectedOffer of(ManageStoreUseCase.Expected given) {
            final Supply supply = given.offer().supply();
            return new ExpectedOffer(given.offer().id(), given.giver(), given.mine(), supply.category(),
                    supply.name(), supply.size(), supply.measure(), given.offer().quantity(),
                    given.offer().createdAt());
        }

        @Override
        public String toString() {
            return "ExpectedOffer[hidden]";
        }
    }

    /** @param needsCheck someone of the health field has to look at it before it leaves */
    record LotResponse(UUID id, Category category, String name, String size, Measure measure, int quantity,
                       LocalDate expiresOn, boolean expired, boolean soon, boolean prescription, boolean needsCheck,
                       int version) {
        static LotResponse of(ManageStoreUseCase.Shelved given) {
            final Supply supply = given.lot().supply();
            return new LotResponse(given.lot().id(), supply.category(), supply.name(), supply.size(),
                    supply.measure(), given.lot().quantity(), given.lot().expiresOn(), given.expired(), given.soon(),
                    given.lot().prescription(), given.lot().needsCheck(), given.lot().version());
        }
    }

    /** @param who {@code null} when it was the application, or without a name */
    record MovementResponse(Movement.Kind kind, int change, String reason, String who, Instant when) {
    }

    record LineResponse(Category category, String name, String size, Measure measure, int quantity,
                        LocalDate expiresOn, boolean prescription) {
        static LineResponse of(Delivery.Line line) {
            return new LineResponse(line.supply().category(), line.supply().name(), line.supply().size(),
                    line.supply().measure(), line.quantity(), line.expiresOn(), line.prescription());
        }
    }

    /**
     * @param number    0 unless it is for an institution
     * @param recipient who signs; {@code null} unless it is for an institution
     * @param who       gave it in the name of the church; {@code null} without a name
     */
    record DeliveryResponse(UUID id, long number, Delivery.Kind kind, String destination, String recipient,
                            String role, String who, Instant createdAt, List<LineResponse> lines) {
        static DeliveryResponse of(DeliverSuppliesUseCase.Signed given) {
            final Delivery delivery = given.delivery();
            return new DeliveryResponse(delivery.id(), delivery.number(), delivery.kind(), delivery.destination(),
                    delivery.recipient(), delivery.role(), given.who(), delivery.createdAt(),
                    delivery.lines().stream().map(LineResponse::of).toList());
        }

        @Override
        public String toString() {
            return "DeliveryResponse[hidden]";
        }
    }

    /**
     * @param person       {@code null} without a name
     * @param mine         someone else has to attend it
     * @param able         the caller may hand it over
     * @param prescription they have to show one
     */
    record HandoverResponse(UUID needId, String person, boolean mine, boolean able, boolean prescription,
                            List<LineResponse> lines, int version) {
        static HandoverResponse of(DeliverSuppliesUseCase.Handover given) {
            return new HandoverResponse(given.needId(), given.person(), given.mine(), given.able(),
                    given.delivery().needsPrescription(),
                    given.delivery().lines().stream().map(LineResponse::of).toList(), given.version());
        }

        @Override
        public String toString() {
            return "HandoverResponse[hidden]";
        }
    }
}

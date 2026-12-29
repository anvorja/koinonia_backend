package com.koinonia.sharing.api;

import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Kit;
import com.koinonia.sharing.model.Measure;
import com.koinonia.sharing.model.SharingException;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.usecase.ManageKitsUseCase;
import java.security.Principal;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What each family receives, for how many there is enough and what is missing. */
@RestController
@RequestMapping("/api/v1")
class KitController {
    private final ManageKitsUseCase kits;

    KitController(ManageKitsUseCase kits) {
        this.kits = kits;
    }

    @GetMapping("/store/kits")
    ResponseEntity<List<KitResponse>> kits(Principal principal) {
        return secret(kits.kits(principal.getName()).stream().map(KitResponse::of).toList());
    }

    /** What to take from the inventory. Nothing leaves yet. */
    @GetMapping("/store/kits/{id}/pick")
    ResponseEntity<List<Kit.Taken>> pick(Principal principal, @PathVariable UUID id, @RequestParam int families) {
        return secret(kits.pick(principal.getName(), id, families));
    }

    @PostMapping("/admin/kits")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void create(Principal principal, @RequestBody KitBody body) {
        kits.create(principal.getName(), body.draft());
    }

    @PutMapping("/admin/kits/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(Principal principal, @PathVariable UUID id, @RequestBody KitBody body) {
        kits.change(principal.getName(), id, body.draft(), body.version());
    }

    @DeleteMapping("/admin/kits/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal principal, @PathVariable UUID id) {
        kits.delete(principal.getName(), id);
    }

    /** What is missing goes to the public list. */
    @PostMapping("/admin/kits/{id}/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal, @PathVariable UUID id) {
        kits.ask(principal.getName(), id);
    }

    private static <T> ResponseEntity<T> secret(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    /** @param version of the one that changes; 0 for a new one */
    record KitBody(String name, int families, List<PartBody> lines, int version) {
        ManageKitsUseCase.Draft draft() {
            if (lines == null) {
                throw SharingException.invalid("Agrega lo que lleva.");
            }
            return new ManageKitsUseCase.Draft(name, families, lines.stream().map(PartBody::part).toList());
        }
    }

    record PartBody(Category category, String name, String size, Measure measure, int quantity) {
        Kit.Part part() {
            return Kit.Part.of(Supply.of(category, name, size, measure), quantity);
        }
    }

    /** @param complete how many families can receive everything today */
    record KitResponse(UUID id, String name, int families, int complete, List<PartResponse> lines, int version) {
        static KitResponse of(ManageKitsUseCase.Counted given) {
            final Kit kit = given.kit();
            return new KitResponse(kit.id(), kit.name(), kit.families(), given.stock().complete(),
                    given.stock().parts().stream().map(PartResponse::of).toList(), kit.version());
        }
    }

    /** @param missing to reach every family */
    record PartResponse(Category category, String name, String size, Measure measure, int quantity, int have,
                        int missing) {
        static PartResponse of(Kit.Have given) {
            final Supply supply = given.part().supply();
            return new PartResponse(supply.category(), supply.name(), supply.size(), supply.measure(),
                    given.part().quantity(), given.quantity(), given.missing());
        }
    }
}

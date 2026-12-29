package com.koinonia.newcomers.api;

import com.koinonia.newcomers.model.Channel;
import com.koinonia.newcomers.model.Interest;
import com.koinonia.newcomers.model.Request;
import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.usecase.AskForCompanyUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For who is new in the church and wants company. */
@RestController
@RequestMapping("/api/v1/me/company")
class CompanyController {
    private final AskForCompanyUseCase askForCompany;

    CompanyController(AskForCompanyUseCase askForCompany) {
        this.askForCompany = askForCompany;
    }

    @GetMapping
    ResponseEntity<OwnResponse> own(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new OwnResponse(askForCompany.own(principal.getName()).map(CompanyResponse::of).orElse(null)));
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal, @RequestBody AskBody body) {
        askForCompany.ask(principal.getName(),
                Request.of(body.channel(), body.phone(), body.interests(), body.message()), body.adult());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal) {
        askForCompany.withdraw(principal.getName());
    }

    /** @param adult what the person says about themselves */
    record AskBody(Channel channel, String phone, Set<Interest> interests, String message, boolean adult) {
        @Override
        public String toString() {
            return "AskBody[hidden]";
        }
    }

    /** @param company {@code null} when they have not asked for it */
    record OwnResponse(CompanyResponse company) {
    }

    /** @param waiting nobody accompanies them yet */
    record CompanyResponse(Channel channel, String phone, List<Interest> interests, String message, boolean waiting,
                           String companion, String nextStep, Instant createdAt) {
        static CompanyResponse of(AskForCompanyUseCase.Own own) {
            final Welcome welcome = own.welcome();
            final Request request = welcome.request();
            return new CompanyResponse(request.channel(), request.phone(),
                    request.interests().stream().sorted().toList(), request.message(), welcome.isWaiting(),
                    own.companion(), welcome.nextStep(), welcome.createdAt());
        }
    }
}

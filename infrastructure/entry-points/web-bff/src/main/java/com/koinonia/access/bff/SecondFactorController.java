package com.koinonia.access.bff;

import com.koinonia.access.usecase.SetUpSecondFactorUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Here and not in the API because it needs the access token of the web session, which never leaves the server. */
@RestController
@RequestMapping("/bff/second-factor")
class SecondFactorController {
    private static final String CLIENT = "koinonia";
    private final SetUpSecondFactorUseCase setUp;

    SecondFactorController(SetUpSecondFactorUseCase setUp) {
        this.setUp = setUp;
    }

    @GetMapping
    StateResponse state(@RegisteredOAuth2AuthorizedClient(CLIENT) OAuth2AuthorizedClient client) {
        return new StateResponse(setUp.isPending(tokenOf(client)));
    }

    @PostMapping
    ResponseEntity<KeyResponse> begin(@RegisteredOAuth2AuthorizedClient(CLIENT) OAuth2AuthorizedClient client) {
        final var key = setUp.begin(tokenOf(client));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new KeyResponse(key.secret(), key.uri()));
    }

    @PutMapping
    ResponseEntity<Void> confirm(@RegisteredOAuth2AuthorizedClient(CLIENT) OAuth2AuthorizedClient client,
                                 @RequestBody CodeBody body) {
        setUp.confirm(tokenOf(client), body.code());
        return ResponseEntity.noContent().build();
    }

    private static String tokenOf(OAuth2AuthorizedClient client) {
        return client.getAccessToken().getTokenValue();
    }

    record StateResponse(boolean pending) {
    }

    record KeyResponse(String secret, String uri) {
    }

    record CodeBody(String code) {
    }
}

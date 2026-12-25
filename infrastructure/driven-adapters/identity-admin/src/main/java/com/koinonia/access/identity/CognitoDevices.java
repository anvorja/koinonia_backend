package com.koinonia.access.identity;

import com.koinonia.access.model.gateways.SecondFactorDevices;
import java.util.Optional;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ChallengeNameType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CodeMismatchException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.EnableSoftwareTokenMfaException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.VerifySoftwareTokenResponseType;

/** The sign in pages of Cognito do not offer to set up an app when the second factor is optional in the pool. */
class CognitoDevices implements SecondFactorDevices {
    private final CognitoIdentityProviderClient cognito;

    CognitoDevices(CognitoIdentityProviderClient cognito) {
        this.cognito = cognito;
    }

    @Override
    public Optional<String> findPending(String accessToken) {
        return CognitoCredentials.asking(() -> {
            final var person = cognito.getUser(request -> request.accessToken(accessToken));
            return person.userMFASettingList().contains(ChallengeNameType.SOFTWARE_TOKEN_MFA.toString())
                    ? Optional.empty()
                    : Optional.of(person.userAttributes().stream().filter(item -> "email".equals(item.name()))
                            .map(AttributeType::value).findFirst().orElse(person.username()));
        });
    }

    @Override
    public String begin(String accessToken) {
        return CognitoCredentials.asking(() ->
                cognito.associateSoftwareToken(request -> request.accessToken(accessToken)).secretCode());
    }

    @Override
    public boolean confirm(String accessToken, String code) {
        return CognitoCredentials.asking(() -> {
            try {
                if (cognito.verifySoftwareToken(request -> request.accessToken(accessToken).userCode(code)).status()
                        != VerifySoftwareTokenResponseType.SUCCESS) {
                    return false;
                }
            } catch (CodeMismatchException | EnableSoftwareTokenMfaException wrong) {
                return false;
            }
            cognito.setUserMFAPreference(request -> request.accessToken(accessToken)
                    .softwareTokenMfaSettings(app -> app.enabled(true).preferredMfa(true)));
            return true;
        });
    }
}

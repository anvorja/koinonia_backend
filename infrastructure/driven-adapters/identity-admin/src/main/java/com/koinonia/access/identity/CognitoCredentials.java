package com.koinonia.access.identity;

import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.gateways.CredentialProvider;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ChallengeNameType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.MessageActionType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserStatusType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UsernameExistsException;

/**
 * Cognito also asks for a new password after a temporary one. The pool must sign people in with their email: then the
 * username that it gives is the subject of their tokens.
 */
class CognitoCredentials implements CredentialProvider {
    private static final Logger log = LoggerFactory.getLogger(CognitoCredentials.class);

    private final CognitoIdentityProviderClient cognito;
    private final String pool;

    CognitoCredentials(CognitoIdentityProviderClient cognito, String pool) {
        this.cognito = cognito;
        this.pool = pool;
    }

    @Override
    public Optional<String> create(String email, String name, String temporaryPassword) {
        return asking(() -> {
            try {
                return Optional.of(cognito.adminCreateUser(request -> request.userPoolId(pool).username(email)
                        .temporaryPassword(temporaryPassword)
                        // Nothing is sent: the church gives the password to the person.
                        .messageAction(MessageActionType.SUPPRESS)
                        .userAttributes(attribute("email", email), attribute("email_verified", "true"),
                                attribute("name", name))).user().username());
            } catch (UsernameExistsException taken) {
                return Optional.empty();
            }
        });
    }

    @Override
    public Optional<String> findUnused(String email) {
        return asking(() -> {
            try {
                final var user = cognito.adminGetUser(request -> request.userPoolId(pool).username(email));
                return user.userStatus() == UserStatusType.FORCE_CHANGE_PASSWORD
                        ? Optional.of(user.username()) : Optional.empty();
            } catch (UserNotFoundException nobody) {
                return Optional.empty();
            }
        });
    }

    @Override
    public boolean isUnused(String subject) {
        return asking(() -> mustChange(subject));
    }

    @Override
    public boolean renew(String subject, String temporaryPassword) {
        return asking(() -> {
            if (!mustChange(subject)) {
                return false;
            }
            cognito.adminSetUserPassword(request -> request.userPoolId(pool).username(subject)
                    .password(temporaryPassword).permanent(false));
            return true;
        });
    }

    /** Cognito has no way to remove a password, so it gets one that nobody knows. */
    @Override
    public void expire(String subject) {
        renew(subject, UnknownPassword.next());
    }

    @Override
    public List<String> findUnconfirmed(Instant before) {
        return asking(() -> cognito.listUsersPaginator(request -> request.userPoolId(pool)
                        .filter("cognito:user_status = \"" + UserStatusType.UNCONFIRMED + "\""))
                .users().stream().filter(user -> user.userCreateDate().isBefore(before))
                .map(UserType::username).toList());
    }

    @Override
    public void delete(String subject) {
        asking(() -> {
            try {
                return cognito.adminDeleteUser(request -> request.userPoolId(pool).username(subject));
            } catch (UserNotFoundException gone) {
                return null;
            }
        });
    }

    @Override
    public boolean removeAuthenticator(String subject) {
        return asking(() -> {
            if (!cognito.adminGetUser(request -> request.userPoolId(pool).username(subject)).userMFASettingList()
                    .contains(ChallengeNameType.SOFTWARE_TOKEN_MFA.toString())) {
                return false;
            }
            cognito.adminSetUserMFAPreference(request -> request.userPoolId(pool).username(subject)
                    .softwareTokenMfaSettings(app -> app.enabled(false).preferredMfa(false)));
            cognito.adminUserGlobalSignOut(request -> request.userPoolId(pool).username(subject));
            return true;
        });
    }

    private boolean mustChange(String subject) {
        return cognito.adminGetUser(request -> request.userPoolId(pool).username(subject)).userStatus()
                == UserStatusType.FORCE_CHANGE_PASSWORD;
    }

    private static AttributeType attribute(String name, String value) {
        return AttributeType.builder().name(name).value(value).build();
    }

    /** The log says what failed, never the request: it could have a password. */
    static <T> T asking(Supplier<T> call) {
        try {
            return call.get();
        } catch (SdkException error) {
            log.error("Cognito refused or did not answer: {}", error instanceof AwsServiceException refused
                    && refused.awsErrorDetails() != null ? refused.awsErrorDetails().errorCode() : error.getClass());
            throw AccessException.unavailable();
        }
    }
}

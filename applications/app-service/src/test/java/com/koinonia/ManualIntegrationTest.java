package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class ManualIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-9000-0000000000%s";
    private static final String MEMBER = ID.formatted("01");
    private static final String SECRETARY = ID.formatted("11");

    @Test
    void eachPersonReadsOnlyTheirPart() throws Exception {
        assertThat(read(MEMBER)).hasStatusOk().bodyText().contains("Familia y hogar")
                .doesNotContain("Rol: ", "Verificar personas", "Atender denuncias");
        assertThat(read(SECRETARY)).hasStatusOk().bodyText()
                .contains("Rol: secretaría", "Verificar personas", "Familia y hogar")
                .doesNotContain("Atender denuncias", "Suspender cuentas", "Amazon Cognito", "readers");
        assertThat(mvc.get().uri("/api/v1/me/manual")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private MvcTestResult read(String person) {
        return mvc.get().uri("/api/v1/me/manual").with(bearer(person)).exchange();
    }
}

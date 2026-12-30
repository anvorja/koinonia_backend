package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jayway.jsonpath.JsonPath;
import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.AssistantModel;
import com.koinonia.assistant.model.Prompt;
import com.koinonia.assistant.model.Reply;
import com.koinonia.assistant.model.Tokens;
import com.koinonia.assistant.model.gateways.LanguageModel;
import com.koinonia.assistant.usecase.AskPersonUseCase;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** AT-16, the assistant: what leaves the church, who may see what it costs and what happens with what it cannot say. */
class AssistantIntegrationTest extends IntegrationTest {
    private static final String ID = "0193f000-0000-7000-%s-0000000000%s";
    private static final String PERSON = ID.formatted("9000", "01");
    private static final String FRIEND = ID.formatted("9000", "04");
    private static final String SECRETARY = ID.formatted("9000", "11");
    private static final String SUPER = ID.formatted("9000", "13");
    private static final String CHURCH_ADMIN = ID.formatted("9000", "14");
    private static final String MINE = "/me/assistant";
    private static final String QUESTIONS = MINE + "/questions";
    private static final String REQUESTS = MINE + "/requests";
    private static final String PANEL = "/admin/assistant";
    private static final String ASK = "{\"text\":\"¿Dónde vive Marcela? Su correo es marcela@correo.com\"}";

    @Autowired
    private AskPersonUseCase questions;
    @MockitoBean
    private LanguageModel models;

    @BeforeEach
    @AfterEach
    void closed() {
        jdbc.sql("TRUNCATE assistant.spend, assistant.request, assistant.settings_change, assistant.key_change, "
                + "notices.notice, privacy.consent_event, access.attempt").update();
        jdbc.sql("UPDATE assistant.settings SET open = false, model = 'CLAUDE_HAIKU', dollars = 10, version = 1")
                .update();
        when(models.isReady(any())).thenReturn(true);
        when(models.balance(any())).thenReturn(Optional.empty());
        when(models.ask(any(), any())).thenReturn(new Reply(Reply.Outcome.ANSWERED,
                new Answer(Answer.Kind.ANSWERED, "No tengo datos de nadie.", null), new Tokens(1000, 0, 0, 100)));
    }

    @Test
    void whatIsSentHasNothingAboutAnyone() {
        assertThat(body(send(HttpMethod.GET, PERSON, MINE, ""))).contains("CLOSED");
        assertThat(send(HttpMethod.POST, PERSON, QUESTIONS, ASK)).hasStatus(HttpStatus.CONFLICT);
        open();
        assertThat(body(send(HttpMethod.GET, PERSON, MINE, ""))).contains("CONSENT");
        consent("ASSISTANT");
        assertThat(body(send(HttpMethod.POST, PERSON, QUESTIONS, ASK))).contains("No tengo datos de nadie.");

        final ArgumentCaptor<Prompt> sent = ArgumentCaptor.forClass(Prompt.class);
        verify(models).ask(any(), sent.capture());
        final Prompt prompt = sent.getValue();
        assertThat(prompt.question()).doesNotContain("marcela@").contains("[dato quitado]");
        final String known = prompt.stable() + prompt.current();
        assertThat(known).contains("Carrera 4", "# Manual: Oración").doesNotContain("# Manual: Manejar el asistente",
                "# Manual: Leer las peticiones");
        final List<String> people = jdbc.sql("SELECT display_name FROM access.account WHERE display_name IS NOT NULL")
                .query(String.class).list();
        assertThat(people).isNotEmpty().allSatisfy(name -> assertThat(known).doesNotContain(name));
        assertThat(jdbc.sql("SELECT outcome || cost FROM assistant.spend").query(String.class).single())
                .isEqualTo("ANSWERED150000");
    }

    @Test
    void whoIsInDangerIsSentToAPerson() {
        assertThat(body(send(HttpMethod.POST, PERSON, QUESTIONS, "{\"text\":\"ya no quiero vivir\"}")))
                .contains("DANGER", "123");
        verify(models, never()).ask(any(), any());
    }

    @Test
    void onlyTheSuperAdministratorSeesTheSpendAndChooses() {
        for (final String other : List.of(PERSON, SECRETARY, CHURCH_ADMIN, PASSWORD_ONLY + SUPER)) {
            assertThat(send(HttpMethod.GET, other, PANEL, "")).hasStatus(HttpStatus.FORBIDDEN);
        }
        // It may be tried before anyone else, and it cannot open while the policy does not explain it.
        assertThat(send(HttpMethod.POST, SUPER, QUESTIONS, ASK)).hasStatusOk();
        final String panel = body(send(HttpMethod.GET, SUPER, PANEL, ""));
        assertThat(JsonPath.<Double>read(panel, "$.spent")).isEqualTo(0.00015);
        assertThat(JsonPath.<Integer>read(panel, "$.days[0].questions")).isOne();
        assertThat(JsonPath.<List<String>>read(panel, "$.options[*].model"))
                .containsExactly("CLAUDE_HAIKU", "DEEPSEEK_FLASH");
        if (!JsonPath.<Boolean>read(panel, "$.policyReady")) {
            assertThat(send(HttpMethod.PUT, SUPER, PANEL, settings(true, 1))).hasStatus(HttpStatus.CONFLICT);
        }
        done(HttpMethod.PUT, SUPER, PANEL, settings(false, 1));
        assertThat(send(HttpMethod.PUT, SUPER, PANEL, settings(false, 1))).hasStatus(HttpStatus.CONFLICT);
        send(HttpMethod.POST, SUPER, QUESTIONS, ASK);
        verify(models).ask(eq(AssistantModel.DEEPSEEK_FLASH), any());
        jdbc.sql("UPDATE assistant.spend SET cost = 5000000000").update();
        assertThat(send(HttpMethod.POST, SUPER, QUESTIONS, ASK)).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void aKeyIsCheckedAndNeverShownAgain() {
        final String key = "prueba-".repeat(4) + "abcd";
        final String body = "{\"model\":\"CLAUDE_HAIKU\",\"key\":\"" + key + "\"}";
        assertThat(send(HttpMethod.PUT, CHURCH_ADMIN, PANEL + "/key", body)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(send(HttpMethod.PUT, PASSWORD_ONLY + SUPER, PANEL + "/key", body)).hasStatus(HttpStatus.FORBIDDEN);
        when(models.check(any(), any())).thenReturn(LanguageModel.Check.REFUSED);
        assertThat(send(HttpMethod.PUT, SUPER, PANEL + "/key", body)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        verify(models, never()).use(any(), any());
        when(models.check(any(), any())).thenReturn(LanguageModel.Check.KNOWN);
        done(HttpMethod.PUT, SUPER, PANEL + "/key", body);
        verify(models).use(AssistantModel.CLAUDE_HAIKU, key);
        final String panel = body(send(HttpMethod.GET, SUPER, PANEL, ""));
        assertThat(panel).doesNotContain("prueba-prueba");
        assertThat(JsonPath.<String>read(panel, "$.options[0].keyEnding")).isEqualTo("abcd");
        done(HttpMethod.POST, SUPER, PANEL + "/key/removal", "{\"model\":\"CLAUDE_HAIKU\"}");
        verify(models).forget(AssistantModel.CLAUDE_HAIKU);
        assertThat(jdbc.sql("SELECT count(*) FROM assistant.key_change WHERE done_by = :id")
                .param("id", UUID.fromString(ID.formatted("a000", "13"))).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void aPersonAnswersOnlyWhenSomeoneAsksForIt() {
        final String text = "{\"text\":\"¿Cuándo hay bautismos?\"}";
        assertThat(send(HttpMethod.POST, PERSON, REQUESTS, text)).hasStatus(HttpStatus.CONFLICT);
        consent("PERSONAL_DATA");
        done(HttpMethod.POST, PERSON, REQUESTS, text);
        for (final String other : List.of(FRIEND, CHURCH_ADMIN, SUPER)) {
            assertThat(send(HttpMethod.GET, other, PANEL + "/requests", "")).hasStatus(HttpStatus.FORBIDDEN);
        }
        final String desk = body(send(HttpMethod.GET, SECRETARY, PANEL + "/requests", ""));
        assertThat(desk).contains("Marcela", "bautismos");
        final String id = JsonPath.read(desk, "$[0].id");
        assertThat(send(HttpMethod.DELETE, FRIEND, REQUESTS + "/" + id, "")).hasStatus(HttpStatus.NOT_FOUND);
        done(HttpMethod.POST, SECRETARY, PANEL + "/requests/" + id + "/answer",
                "{\"answer\":\"En marzo\",\"version\":1}");
        assertThat(body(send(HttpMethod.GET, PERSON, MINE, ""))).contains("En marzo");
        assertThat(jdbc.sql("SELECT DISTINCT kind FROM notices.notice ORDER BY kind").query(String.class).list())
                .containsExactly("ASSISTANT_ANSWERED", "ASSISTANT_WAITING");
        jdbc.sql("UPDATE assistant.request SET answered_at = now() - interval '91 days'").update();
        assertThat(questions.forgetOld()).isOne();

        done(HttpMethod.POST, PERSON, REQUESTS, text);
        assertThat(send(HttpMethod.PUT, PERSON, "/me/privacy/PERSONAL_DATA", "{\"granted\":false,\"policyVersion\":"
                + currentPolicy() + "}")).hasStatus2xxSuccessful();
        assertThat(jdbc.sql("SELECT count(*) FROM assistant.request").query(Integer.class).single()).isZero();
    }

    private void open() {
        jdbc.sql("UPDATE assistant.settings SET open = true").update();
    }

    private static String settings(boolean open, int version) {
        return "{\"open\":" + open + ",\"model\":\"DEEPSEEK_FLASH\",\"dollars\":5,\"version\":" + version
                + "}";
    }

    private void consent(String purpose) {
        jdbc.sql("INSERT INTO privacy.consent_event (account_id, purpose, audience, granted, policy_version, origin, "
                        + "actor_id, decided_at) VALUES (:id, :purpose, 'CHURCH_OFFICE', true, :version, 'WEB', :id, "
                        + "now())")
                .param("id", UUID.fromString(ID.formatted("a000", "01"))).param("purpose", purpose)
                .param("version", currentPolicy()).update();
    }

    private void done(HttpMethod method, String who, String path, String body) {
        assertThat(send(method, who, path, body)).hasStatus(HttpStatus.NO_CONTENT);
    }

    private MvcTestResult send(HttpMethod method, String who, String path, String body) {
        return mvc.perform(MockMvcRequestBuilders.request(method, "/api/v1" + path).with(bearer(who))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}

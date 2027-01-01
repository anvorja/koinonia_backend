package com.koinonia;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

/**
 * The same bad text in every field of every operation, also the ones that are added later. It has to be refused or
 * kept as text: an internal error tells an attacker where to insist.
 */
class MaliciousDataIntegrationTest extends IntegrationTest {
    private static final List<String> TEXTS = List.of("x' OR '1'='1' --", "a\0b", "%_\\", "x".repeat(60_000));
    private static final int DEEPEST = 4;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping routes;
    private final JsonMapper json = JsonMapper.shared();
    private final JdbcClient own = JdbcClient.create(new DriverManagerDataSource(address(),
            DATABASE.getUsername(), DATABASE.getPassword()));

    /** What a pastor can do is done: it needs a database that nobody else reads. */
    @DynamicPropertySource
    static void anotherDatabase(DynamicPropertyRegistry properties) {
        final JdbcClient server = JdbcClient.create(new DriverManagerDataSource(DATABASE.getJdbcUrl(),
                DATABASE.getUsername(), DATABASE.getPassword()));
        server.sql("DROP DATABASE IF EXISTS malicious").update();
        server.sql("CREATE DATABASE malicious").update();
        properties.add("spring.datasource.url", MaliciousDataIntegrationTest::address);
    }

    private static String address() {
        return DATABASE.getJdbcUrl().replace("/" + DATABASE.getDatabaseName(), "/malicious");
    }

    @Test
    void nothingBreaks() {
        final Map<String, Integer> broken = new TreeMap<>();
        // A pastor reaches almost everything, and is part of the community.
        final String pastor = JUST_NOW + "0193f000-0000-7000-9000-000000000010";
        routes.getHandlerMethods().forEach((route, method) -> route.getMethodsCondition().getMethods().forEach(verb ->
                route.getPatternValues().stream()
                        .filter(path -> path.startsWith("/api/") && !path.endsWith("closure")
                                && !path.endsWith("import-jobs"))
                        .forEach(path -> TEXTS.forEach(text -> {
                            own.sql("DELETE FROM access.attempt").update();
                            final int status = send(HttpMethod.valueOf(verb.name()), path, method, text, pastor);
                            if (status >= 500) {
                                broken.put(verb + " " + path + " with a text of " + text.length(), status);
                            }
                        }))));
        assertThat(broken).isEmpty();
    }

    private int send(HttpMethod verb, String path, HandlerMethod method, String text, String token) {
        String address = path;
        for (final Parameter each : method.getMethod().getParameters()) {
            if (each.isAnnotationPresent(PathVariable.class)) {
                address = address.replaceFirst("\\{[^}]+}", each.getType() == String.class ? "zz"
                        : String.valueOf(value(each.getType(), text, 0)));
            }
        }
        var request = MockMvcRequestBuilders.request(verb, address).contentType(MediaType.APPLICATION_JSON);
        for (final Parameter each : method.getMethod().getParameters()) {
            final RequestParam asked = each.getAnnotation(RequestParam.class);
            if (asked != null) {
                request = request.queryParam(asked.value().isEmpty() ? each.getName() : asked.value(), text);
            }
            if (each.isAnnotationPresent(RequestBody.class)) {
                request = request.content(json.writeValueAsString(value(each.getParameterizedType(), text, 0)));
            }
        }
        return mvc.perform(request.with(bearer(token))).getResponse().getStatus();
    }

    private static Object value(Type type, String text, int depth) {
        if (depth > DEEPEST) {
            return null;
        }
        if (type instanceof ParameterizedType many) {
            final Type[] kinds = many.getActualTypeArguments();
            final Object one = value(kinds[kinds.length - 1], text, depth + 1);
            return many.getRawType() == Map.class ? Map.of(text, "x") : Arrays.asList(one, null);
        }
        final Class<?> kind = (Class<?>) type;
        if (kind.isRecord()) {
            final Map<String, Object> fields = new LinkedHashMap<>();
            for (final RecordComponent each : kind.getRecordComponents()) {
                fields.put(each.getName(), value(each.getGenericType(), text, depth + 1));
            }
            return fields;
        }
        if (kind.isEnum()) {
            return ((Enum<?>) kind.getEnumConstants()[0]).name();
        }
        return switch (kind.getSimpleName()) {
            case "int", "Integer", "long", "Long", "double", "Double" -> text.length() % 2 == 0 ? -1 : 2_147_483_647;
            case "boolean", "Boolean" -> true;
            case "UUID" -> "0193f000-0000-7000-a000-000000000011";
            case "LocalDate" -> LocalDate.of(2027, 1, 10).toString();
            case "LocalDateTime" -> LocalDateTime.of(9999, 12, 31, 23, 59).toString();
            case "LocalTime" -> LocalTime.NOON.toString();
            case "Instant" -> Instant.EPOCH.toString();
            default -> text;
        };
    }
}

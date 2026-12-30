-- Adds "Asistente" and who else looks at "Cerca de Ti", both approved by the lawyer of the church on 2026-12-29. The rest is
-- the text in force, without changes. More people see those on the map, so they accept COMMUNITY_NEARBY again. The assistant
-- has its own purpose, that nobody has accepted before.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT version + 1, title, replace(replace(body,
    E' No aparecen menores de edad.\n\nOración\n',
    ' No aparecen menores de edad. Quien administra la aplicación también ve a las personas que aparecen aquí, para cuidar la comunidad.'
    || E'\n\nOración\n'),
    E'\n\nAvisos\n', E'\n\nAsistente\n'
    || 'Si activas «Preguntar al asistente», lo que escribes se envía a la empresa que responde: Anthropic, en Estados Unidos, o DeepSeek, en China. La página del asistente dice cuál es. No le enviamos tu nombre, tu ficha ni otros datos guardados, y quitamos los correos, los números largos y las direcciones que reconocemos. No escribas datos privados tuyos ni de otras personas. Cada empresa trata lo que recibe según sus propias reglas, y DeepSeek puede usarlo para mejorar sus modelos. Koinonía no guarda tus preguntas ni las respuestas. Si pides que te responda una persona, los pastores y la secretaría ven tu pregunta con tu nombre, y la borramos 90 días después de responder.'
    || E'\n\nAvisos\n'), '{COMMUNITY_NEARBY}', now()
FROM privacy.policy ORDER BY version DESC LIMIT 1;

DO $$
DECLARE
    text_now text := (SELECT body FROM privacy.policy ORDER BY version DESC LIMIT 1);
BEGIN
    IF (SELECT count(*) FROM regexp_matches(text_now, E'\nAsistente\n', 'g')) <> 1
        OR (SELECT count(*) FROM regexp_matches(text_now, 'también ve a las personas que aparecen aquí', 'g')) <> 1 THEN
        RAISE EXCEPTION 'The policy did not get its new parts';
    END IF;
END;
$$;

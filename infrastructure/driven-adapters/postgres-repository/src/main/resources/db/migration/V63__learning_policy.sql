-- Adds "Talleres y mentorías", approved by the lawyer of the church on 2026-12-29. The rest is the text in force, without
-- changes. It is another use of their data, so they accept PERSONAL_DATA again.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT version + 1, title, replace(body, E'\n\nAvisos\n', E'\n\nTalleres y mentorías\n'
    || 'Si te inscribes en un taller o pides una mentoría, guardamos tu inscripción, el tema y las fechas. Lo ven quien dirige el taller o te acompaña y la oficina de la iglesia. A los menores los inscribe su acudiente, que recibe todos los mensajes. Seis meses después de terminar borramos estos datos y dejamos solo cantidades, sin nombres.'
    || E'\n\nAvisos\n'), '{PERSONAL_DATA}', now()
FROM privacy.policy ORDER BY version DESC LIMIT 1;

DO $$
BEGIN
    IF (SELECT count(*) FROM regexp_matches((SELECT body FROM privacy.policy ORDER BY version DESC LIMIT 1),
                                            E'\nTalleres y mentorías\n', 'g')) <> 1 THEN
        RAISE EXCEPTION 'The policy did not get its new part';
    END IF;
END;
$$;

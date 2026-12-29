-- Adds "Emergencias", approved by the lawyer of the church on 2026-12-29. The rest is the text in force, without
-- changes. It is another use of their data, so they accept PERSONAL_DATA again.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT version + 1, title, replace(body, E'\n\nAvisos\n', E'\n\nEmergencias\n'
    || 'Si la iglesia activa una emergencia, puedes decir si estás bien o si necesitas ayuda. Es voluntario. Guardamos tu nombre, tu respuesta, la ayuda que pides u ofreces, cuántas personas están contigo y el lugar donde estás, si lo escribes. Pedir ayuda puede revelar algo de tu salud, que es un dato sensible: nadie te obliga a contarlo. Lo ven solo los pastores y las personas que ellos autorizan para esa emergencia. Quien va a ayudarte ve tu nombre, lo que necesitas y el lugar, desde que acepta ir hasta que termina. La comunidad nunca ve quién pidió ayuda. Borramos estos datos 30 días después de cerrar la emergencia, y de las copias de seguridad en unos 7 días más. Koinonía no reemplaza al 123 ni a las autoridades.'
    || E'\n\nAvisos\n'), '{PERSONAL_DATA}', now()
FROM privacy.policy ORDER BY version DESC LIMIT 1;

DO $$
BEGIN
    IF (SELECT count(*) FROM regexp_matches((SELECT body FROM privacy.policy ORDER BY version DESC LIMIT 1),
                                            E'\nEmergencias\n', 'g')) <> 1 THEN
        RAISE EXCEPTION 'The policy did not get its new part';
    END IF;
END;
$$;

-- Adds "Ofrecer tu casa para reuniones", approved by the lawyer of the church on 2026-12-30. The rest is the text in force,
-- without changes. It is another use of their data, so they accept PERSONAL_DATA again.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT version + 1, title, replace(body, E'\n\nAvisos\n', E'\n\nOfrecer tu casa para reuniones\n'
    || 'Si quieres, puedes ofrecer tu casa para reuniones de la iglesia. Guardamos cuántas personas caben, los días y horas, cada cuánto puedes, si recibes niños y cómo es el acceso. Ofrecer tu casa puede mostrar tu fe, que es un dato sensible: nadie te obliga a hacerlo. Si vives con otros adultos, cuenta primero con su permiso. Los pastores y quien administra la aplicación ven tu oferta con tu nombre y tu barrio. Usamos el lugar de tu casa que marcaste en el mapa para sugerir reuniones cercanas, pero una persona de la iglesia decide y siempre te preguntamos antes. Tu dirección solo la ven quienes van a la reunión, después de que aceptas la fecha. Si buscas un grupo, puedes decirnos que necesitas un lugar cerca o sin escaleras; no te preguntamos el motivo, y solo lo usamos para encontrarte un lugar. Puedes pausar o retirar tu oferta cuando quieras. Al retirarla la borramos, y de las copias de seguridad en unos 7 días más. Si retiras el permiso «Guardar mis datos», también la borramos.'
    || E'\n\nAvisos\n'), '{PERSONAL_DATA}', now()
FROM privacy.policy ORDER BY version DESC LIMIT 1;

DO $$
BEGIN
    IF (SELECT count(*) FROM regexp_matches((SELECT body FROM privacy.policy ORDER BY version DESC LIMIT 1),
                                            E'\nOfrecer tu casa para reuniones\n', 'g')) <> 1 THEN
        RAISE EXCEPTION 'The policy did not get its new part';
    END IF;
END;
$$;

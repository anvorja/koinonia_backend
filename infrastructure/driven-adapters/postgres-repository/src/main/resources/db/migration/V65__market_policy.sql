-- Adds "Emprendimientos y empleos", approved by the lawyer of the church on 2026-12-29. The rest is the text in force, without
-- changes. It is another use of their data, so they accept PERSONAL_DATA again.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT version + 1, title, replace(body, E'\n\nAvisos\n', E'\n\nEmprendimientos y empleos\n'
    || 'Si publicas un emprendimiento o un empleo, la comunidad verificada ve tu nombre y lo que escribiste. Si te postulas a un empleo, guardamos tu mensaje y los datos que elijas compartir, y solo los ve quien lo publicó. La oficina de la iglesia revisa los anuncios, pero no ve tu postulación, salvo que haya una denuncia. Borramos las postulaciones 30 días después de cerrar el empleo. La iglesia no participa en los pagos ni en los contratos.'
    || E'\n\nAvisos\n'), '{PERSONAL_DATA}', now()
FROM privacy.policy ORDER BY version DESC LIMIT 1;

DO $$
BEGIN
    IF (SELECT count(*) FROM regexp_matches((SELECT body FROM privacy.policy ORDER BY version DESC LIMIT 1),
                                            E'\nEmprendimientos y empleos\n', 'g')) <> 1 THEN
        RAISE EXCEPTION 'The policy did not get its new part';
    END IF;
END;
$$;

-- Synthetic data for local development only. Nobody has given any consent: everything starts hidden.
-- ${flyway:timestamp}

INSERT INTO privacy.policy (version, title, body, published_at) VALUES (1, 'Política de datos',
'Quién cuida tus datos
La iglesia es responsable de los datos que guardas aquí. Puedes hacer preguntas y reclamos en la secretaría o desde la aplicación.

Qué guardamos
Lo que tú escribes: teléfono, barrio, fecha de nacimiento y una presentación. Aparte, la iglesia lleva sus datos oficiales, como la membresía y el bautismo.

Para qué los usamos
Cada uso se pide por separado y todos empiezan apagados. Puedes usar la aplicación sin autorizar ninguno. Los datos sobre tu fe son sensibles y nadie te puede exigir que los muestres.

Quién los ve
Tu teléfono y tu fecha de nacimiento solo los ven tú y las personas autorizadas de la iglesia. La comunidad ve únicamente lo que decidas mostrar.

Tus derechos
Puedes ver tus datos, corregirlos, pedir que se borren y retirar cualquier autorización cuando quieras. Al retirar el permiso para guardar tus datos, borramos lo que escribiste.

Menores de edad
Sus datos los registra la iglesia con quien los representa, y no se muestran a la comunidad.', now())
ON CONFLICT (version) DO UPDATE SET title = EXCLUDED.title, body = EXCLUDED.body;

INSERT INTO people.official_record (id, account_id, legal_name, birth_date, membership, attending_since,
                                    member_since, baptism, baptized_on, version, updated_at) VALUES
    ('0193f000-0000-7000-d000-000000000001', '0193f000-0000-7000-a000-000000000001', 'Marcela Prueba Ejemplo',
     '1990-05-14', 'MEMBER', '2017-02-05', '2019-08-18', 'CONFIRMED', '2018-11-25', 1, now()),
    ('0193f000-0000-7000-d000-000000000004', '0193f000-0000-7000-a000-000000000004', 'Andrés Prueba Ejemplo',
     '1996-09-30', 'RECOGNIZED', '2024-03-10', NULL, 'UNVERIFIED', NULL, 1, now())
ON CONFLICT DO NOTHING;

INSERT INTO people.official_record_change (record_id, version, legal_name, birth_date, membership, attending_since,
                                           member_since, baptism, baptized_on, note, changed_by, changed_at)
SELECT id, version, legal_name, birth_date, membership, attending_since, member_since, baptism, baptized_on,
       'Dato de prueba', '0193f000-0000-7000-a000-000000000011', updated_at
FROM people.official_record WHERE id IN ('0193f000-0000-7000-d000-000000000001',
                                               '0193f000-0000-7000-d000-000000000004') AND version = 1
ON CONFLICT DO NOTHING;

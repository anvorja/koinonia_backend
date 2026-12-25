-- Synthetic data for local development only. Nobody has given any consent: everything starts hidden.
-- ${flyway:timestamp}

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

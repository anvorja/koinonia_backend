-- Synthetic data for local development only (folder enabled by the "local" profile).
-- ${flyway:timestamp} makes Flyway run it on every start, so the dates are always upcoming.

WITH week AS (
    SELECT date_trunc('week', now() AT TIME ZONE 'America/Bogota') AS monday
), sample (id, title, description, day, hour, hours, place, audience, status) AS (
    VALUES
        ('0193f000-0000-7000-8000-000000000001'::uuid, 'Culto de celebración',
         'Nos reunimos toda la comunidad. Hay espacio para niños.', 6, 9, 2, 'Sede principal', 'PUBLIC', 'PUBLISHED'),
        ('0193f000-0000-7000-8000-000000000002'::uuid, 'Noche de oración',
         'Un tiempo tranquilo para orar juntos.', 4, 19, 1, 'Sede principal, salón 2', 'COMMUNITY', 'PUBLISHED'),
        ('0193f000-0000-7000-8000-000000000003'::uuid, 'Café de bienvenida',
         'Para quienes nos visitan por primera vez. Puedes venir con tu familia.', 6, 11, 1, 'Sede principal, patio',
         'PUBLIC', 'PUBLISHED'),
        ('0193f000-0000-7000-8000-000000000004'::uuid, 'Estudio bíblico',
         'Continuamos el libro de Hechos.', 2, 19, 2, 'Sede principal, salón 1', 'PUBLIC', 'PUBLISHED'),
        ('0193f000-0000-7000-8000-000000000005'::uuid, 'Retiro (borrador)',
         'No debe aparecer en la agenda.', 5, 8, 8, 'Por definir', 'PUBLIC', 'DRAFT')
), dated AS (
    SELECT s.*, (w.monday + make_interval(days => s.day, hours => s.hour)) AT TIME ZONE 'America/Bogota' AS starts
    FROM sample s CROSS JOIN week w
), upcoming AS (
    SELECT d.*, CASE WHEN starts < now() THEN starts + interval '7 days' ELSE starts END AS next_start FROM dated d
)
INSERT INTO events.church_event (id, title, description, starts_at, ends_at, place, audience, status)
SELECT id, title, description, next_start, next_start + make_interval(hours => hours), place, audience, status
FROM upcoming
ON CONFLICT (id) DO UPDATE SET title = excluded.title, description = excluded.description,
    starts_at = excluded.starts_at, ends_at = excluded.ends_at, place = excluded.place,
    audience = excluded.audience, status = excluded.status, updated_at = now()
-- What someone changed from the application stays.
WHERE events.church_event.version = 1;

INSERT INTO welcome.content (slug, title, summary, body, reading_order, status) VALUES
    ('tu-primera-visita', 'Tu primera visita', 'Qué esperar cuando llegues.',
     'Texto de ejemplo. El culto dura cerca de dos horas y puedes sentarte donde prefieras. Si llegas con niños, pregunta por el salón infantil en la entrada.',
     1, 'APPROVED'),
    ('horarios', 'Cuándo nos reunimos', 'Horarios de cada semana.',
     'Texto de ejemplo. Domingos a las 9:00 a. m. y miércoles a las 7:00 p. m. En la agenda encuentras las fechas y los cambios.',
     2, 'APPROVED'),
    ('en-que-creemos', 'En qué creemos', 'Los fundamentos de nuestra fe.',
     'Texto de ejemplo. El liderazgo de la iglesia debe escribir y aprobar este contenido.', 3, 'APPROVED'),
    ('borrador', 'Borrador', 'No debe mostrarse.', 'No debe mostrarse.', 4, 'DRAFT')
ON CONFLICT (slug) DO NOTHING;

-- Sample accounts, one per actor of the PRD; each subject is the fixed id of a user in the local Keycloak realm.
-- The visitor is missing on purpose: that account is created on the first sign-in.
-- The technical administrator is not verified: that role gives no access to community content.
INSERT INTO access.account (id, identity_subject, display_name, status, verification)
VALUES
    ('0193f000-0000-7000-a000-000000000001', '0193f000-0000-7000-9000-000000000001', 'Marcela', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000003', '0193f000-0000-7000-9000-000000000003', 'Daniela', 'ACTIVE', 'PENDING'),
    ('0193f000-0000-7000-a000-000000000004', '0193f000-0000-7000-9000-000000000004', 'Andrés', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000005', '0193f000-0000-7000-9000-000000000005', 'Paola', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000006', '0193f000-0000-7000-9000-000000000006', 'Hernán', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000007', '0193f000-0000-7000-9000-000000000007', 'Lucía', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000008', '0193f000-0000-7000-9000-000000000008', 'Camilo', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000009', '0193f000-0000-7000-9000-000000000009', 'Gloria', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000010', '0193f000-0000-7000-9000-000000000010', 'Esteban', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000011', '0193f000-0000-7000-9000-000000000011', 'Ximena', 'ACTIVE', 'VERIFIED'),
    ('0193f000-0000-7000-a000-000000000012', '0193f000-0000-7000-9000-000000000012', 'Tomás', 'ACTIVE', 'NOT_STARTED'),
    ('0193f000-0000-7000-a000-000000000013', '0193f000-0000-7000-9000-000000000013', 'Nicolás', 'ACTIVE', 'NOT_STARTED'),
    ('0193f000-0000-7000-a000-000000000014', '0193f000-0000-7000-9000-000000000014', 'Rebeca', 'ACTIVE', 'VERIFIED')
ON CONFLICT (identity_subject) DO NOTHING;

INSERT INTO access.scope (id, kind, name, created_at) VALUES
    ('0193f000-0000-7000-c000-000000000001', 'GROUP', 'Grupo Norte', now()),
    ('0193f000-0000-7000-c000-000000000002', 'SECTOR', 'Sector Sur', now()),
    ('0193f000-0000-7000-c000-000000000003', 'MINISTRY', 'Alabanza', now()),
    ('0193f000-0000-7000-c000-000000000004', 'GROUP', 'Grupo Centro', now())
ON CONFLICT (id) DO UPDATE SET name = excluded.name WHERE access.scope.name LIKE 'Sin nombre %';

-- Roles of the sample accounts.
INSERT INTO access.role_assignment (id, account_id, role, scope_id, granted_at)
SELECT sample.id::uuid, account.id, sample.role, sample.scope_id::uuid, now()
FROM (VALUES
    ('0193f000-0000-7000-b000-000000000005', 5, 'GROUP_LEADER', '0193f000-0000-7000-c000-000000000001'),
    ('0193f000-0000-7000-b000-000000000006', 6, 'TERRITORIAL_COORDINATOR', '0193f000-0000-7000-c000-000000000002'),
    ('0193f000-0000-7000-b000-000000000007', 7, 'MINISTRY_LEADER', '0193f000-0000-7000-c000-000000000003'),
    ('0193f000-0000-7000-b000-000000000008', 8, 'WELCOME_TEAM', NULL),
    ('0193f000-0000-7000-b000-000000000009', 9, 'CARE_TEAM', NULL),
    ('0193f000-0000-7000-b000-000000000010', 10, 'PASTOR', NULL),
    ('0193f000-0000-7000-b000-000000000011', 11, 'SECRETARY', NULL),
    ('0193f000-0000-7000-b000-000000000012', 12, 'TECHNICAL_ADMIN', NULL),
    ('0193f000-0000-7000-b000-000000000014', 14, 'CHURCH_ADMIN', NULL)
) AS sample (id, number, role, scope_id)
JOIN access.account account
    ON account.identity_subject = '0193f000-0000-7000-9000-' || lpad(sample.number::text, 12, '0')
ON CONFLICT DO NOTHING;

-- Who answers for the data, where it is kept, for how long, the reports, the downloads and the rights of people. Approved by
-- the lawyer of the church on 2026-12-31. The rest is the text in force, without changes. It explains uses that it did
-- not tell before, so people accept PERSONAL_DATA again. The church will correct its NIT with a new version.
DO $$
DECLARE
    now_in_force text := (SELECT body FROM privacy.policy ORDER BY version DESC LIMIT 1);
    next         text := now_in_force;
    part         text[];
BEGIN
    -- Title, what it says now and what it will say. Each one has to be there exactly once.
    FOREACH part SLICE 1 IN ARRAY ARRAY[
        ARRAY[$t$Quién cuida tus datos
La iglesia es responsable de los datos que guarda aquí. Puedes hacer preguntas y reclamos en la secretaría o desde la aplicación.$t$,
              $t$Quién cuida tus datos
La responsable de tus datos es la Primera Iglesia Bautista de Cali, NIT 456783, con domicilio en la Carrera 4 # 16-71, barrio San Nicolás, Cali, Colombia. Para preguntas y reclamos sobre tus datos, escribe a comunicacionespib@gmail.com, usa «Tus datos» en la aplicación o acércate a la secretaría.

Dónde se guardan
Tus datos se guardan cifrados en servidores de Amazon Web Services, en Estados Unidos. Amazon los guarda por encargo de la iglesia y no puede usarlos para otra cosa. Allí también está tu cuenta de ingreso. La iglesia no ve tu contraseña.$t$],
        ARRAY[$t$Seguridad
Guardamos durante 90 días la dirección IP y la fecha de los registros y de los ingresos, para proteger las cuentas.$t$,
              $t$Seguridad
Guardamos durante 90 días la dirección IP y la fecha de los registros y de los ingresos, para proteger las cuentas. Guardamos durante 30 días la dirección de quien hace demasiados intentos. Si pierdes el celular con tu app de autenticación, un administrador puede quitarla después de comprobar en persona quién eres; te avisamos y queda registrado.$t$],
        ARRAY[$t$Tus derechos
Puedes ver tus datos, pedir que los corrijamos o los borremos y retirar cualquier autorización cuando quieras. Al retirar el permiso para guardar tus datos, borramos lo que escribiste.$t$,
              $t$Tus derechos
Puedes conocer tus datos, corregirlos, actualizarlos y pedir que los borremos. También puedes pedir la prueba de que los autorizaste, preguntar para qué los usamos y retirar cualquier autorización. Es gratis. Al retirar el permiso para guardar tus datos, borramos lo que escribiste; lo que la iglesia deba conservar te lo explicamos en «Cuánto tiempo los guardamos».
Respondemos una consulta en máximo 10 días hábiles. Si necesitamos más tiempo, te decimos por qué y respondemos en máximo 5 días hábiles más. Respondemos un reclamo en máximo 15 días hábiles, y si necesitamos más tiempo, en máximo 8 días hábiles más.
Si no quedas conforme con la respuesta, puedes presentar una queja ante la Superintendencia de Industria y Comercio.

Cuánto tiempo los guardamos
Lo que escribes lo guardamos hasta que lo borres o retires el permiso, salvo los plazos que explicamos en cada parte. Además:
Tu ficha de la iglesia la guardamos mientras seas parte de ella. Cinco años después de retirarte, borramos tu correo, tu dirección, tu barrio, tu ocupación, tu sede y tu fecha de nacimiento. Conservamos tu nombre y las fechas de tu membresía y de tu bautismo, como parte de la historia de la iglesia.
Las solicitudes sobre tus datos y su respuesta, 2 años.
Los contactos por talentos, 1 año después de terminar.
Las invitaciones, 90 días después de usarse o vencerse.
La constancia de quién visitó a quién, 2 años.
La constancia de quién cambió un rol, aprobó algo o consultó una ficha, 5 años.
La prueba de lo que autorizaste, mientras exista tu cuenta y 5 años más.
Cuando se cumple un plazo, una persona autorizada de la iglesia lo revisa y confirma el borrado. Desaparece de las copias de seguridad en unos 7 días más.$t$],
        ARRAY[$t$

Avisos
$t$,
              $t$

Denuncias y bloqueos
Si haces una denuncia, guardamos tu nombre, qué contaste, de quién se trata y qué decidió la iglesia. Puede incluir datos sensibles: cuenta solo lo necesario. La leen los pastores, el equipo de protección y quien administra la aplicación, nunca la persona señalada. Puedes pedir que no la lean los pastores o que no la lea el equipo de protección. No le decimos a esa persona que la denunciaste, pero el equipo que la atiende sí lo sabe. Registramos quién la lee.
Guardamos una denuncia 2 años después de cerrarla. Si se trata de violencia o de un menor en riesgo, la guardamos 10 años. Si una autoridad la pide, la entregamos y la conservamos mientras dure el proceso. Si retiras el permiso «Guardar mis datos», la denuncia se conserva durante ese tiempo.
Si bloqueas a alguien, guardamos a quién bloqueaste hasta que lo desbloquees o se borre tu cuenta. No le avisamos.

Avisos
$t$],
        ARRAY[$t$Quién los ve
Solo tú y las personas autorizadas de la iglesia. La comunidad ve únicamente lo que decidas mostrar.$t$,
              $t$Quién los ve
Solo tú y las personas autorizadas de la iglesia. La comunidad ve únicamente lo que decidas mostrar.

Cuando la oficina descarga datos
La secretaría, los pastores y quien administra la aplicación pueden descargar fichas en un archivo de Excel para una tarea de la iglesia. Deben escribir para qué, y guardamos quién lo hizo, cuándo y qué personas incluyó. Quien lo descarga responde por ese archivo, no puede compartirlo por fuera de la iglesia y debe borrarlo al terminar.$t$]
    ] LOOP
        IF length(next) - length(replace(next, part[1], '')) <> length(part[1]) THEN
            RAISE EXCEPTION 'The policy in force is not the one that was reviewed: %', left(part[1], 40);
        END IF;
        next := replace(next, part[1], part[2]);
    END LOOP;
    next := next || E'\n\n' || $t$Desde cuándo rige
Esta política rige desde el día en que se publica. Si cambia algo importante, te avisamos y te pedimos permiso de nuevo cuando haga falta.$t$;
    INSERT INTO privacy.policy (version, title, body, renews, published_at)
    SELECT version + 1, title, next, '{PERSONAL_DATA}', now() FROM privacy.policy ORDER BY version DESC LIMIT 1;
END;
$$;

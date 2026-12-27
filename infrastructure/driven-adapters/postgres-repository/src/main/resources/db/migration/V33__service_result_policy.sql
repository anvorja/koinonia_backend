-- Adds whether a service was done to "Talentos y contacto", approved by the lawyer of the church on 2026-12-26.
-- The rest is the text of V30 without changes. It is another use of their data, so they accept PERSONAL_DATA again.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT coalesce(max(version), 0) + 1, 'Política de datos',
'Quién cuida tus datos
La iglesia es responsable de los datos que guarda aquí. Puedes hacer preguntas y reclamos en la secretaría o desde la aplicación.

Qué escribes tú
Teléfono, barrio, dirección, el lugar de tu casa en el mapa, fecha de nacimiento y una presentación. Todo es opcional.

Qué lleva la iglesia
Tu nombre, tus fechas y tu relación con la iglesia, tu bautismo, tu correo, tu barrio, tu ocupación y tu sede. El correo sirve para que ingreses a la aplicación y para que la oficina te ubique. El barrio, la ocupación y la sede sirven para organizar la atención pastoral.

Si pides que verifiquemos tu cuenta
Envías tu nombre, tu fecha de nacimiento, tu relación con la iglesia, desde cuándo asistes, si te bautizaste, tu teléfono y quién te conoce. Borramos la solicitud cuando la aceptamos o cuando la retiras. Lo que la oficina confirme queda en los datos que lleva la iglesia.

Talentos y contacto
Si quieres, puedes escribir tus profesiones, oficios, talentos e intereses. Solo los ven las personas verificadas de la comunidad, y solo mientras tengas activo «Mostrar mis talentos». Si pides que la iglesia compruebe una profesión u oficio, revisamos tu documento sin guardar copia y dejamos constancia del resultado.
Cuando alguien te pide contacto, guardamos su mensaje, tu respuesta y el estado de la solicitud. Tu teléfono solo lo ve esa persona si tú decides compartirlo, y deja de verlo en Koinonía cuando terminas el contacto. Si retiras el permiso «Guardar mis datos», borramos tus talentos y tus contactos; se conserva la constancia de las revisiones hechas por la iglesia.
Si quieres, puedes anotar si se hizo lo que acordaron. Solo lo ven ustedes dos: no es una calificación, no aparece en tu perfil y puedes quitarlo cuando quieras. Se borra junto con tus contactos.

Familia y hogar
Si quieres, puedes indicar quiénes son tus familiares y con quién vives. El parentesco aparece cuando la otra persona lo confirma, y cada una ve solo el nombre de la otra. Del hogar guardamos un nombre y quiénes viven en él, nunca la dirección. Puedes quitar un parentesco o salir del hogar cuando quieras. Si retiras el permiso «Guardar mis datos», borramos tus parentescos, tu lugar en el hogar y las representaciones de menores.

Tu dirección y las visitas
Si quieres, puedes escribir tu dirección. También podemos tener la que entregaste a la iglesia para visitarte. La ven los pastores, la secretaría, quien administra la aplicación y el líder asignado a tu visita, solo mientras esté abierta. Registramos cada consulta. No anotamos tu diagnóstico.

Cerca de Ti
Si activas «Aparecer en Cerca de Ti», las personas verificadas ven tu nombre, tu barrio y un punto aproximado en el mapa. Ese punto no es tu casa: está desplazado a propósito, con un margen de unos 40 metros, a veces más y a veces menos. La medida cambia de una casa a otra y no la publicamos. Nunca mostramos tu dirección a la comunidad ni usamos el GPS para seguirte. Puedes desactivarlo cuando quieras. No aparecen menores de edad.

Oración
Si quieres, puedes escribir peticiones de oración. Pueden contar algo sobre tu fe, tu salud o tu familia, que son datos sensibles: nadie te obliga a escribirlas. Tú eliges quién lee cada una: solo tú, los pastores o la comunidad verificada. Las que son para la comunidad las lee antes un pastor o quien administra la aplicación. Si pides no mostrar tu nombre, no se lo mostramos a nadie, tampoco a los pastores, pero el sistema guarda que la petición es tuya para que puedas cambiarla o borrarla. No cuentes datos de otra persona sin su permiso. Tu lista para orar es privada. Cuando borras una petición, desaparece de la aplicación en ese momento y de las copias de seguridad en unos 7 días. Las terminadas se borran a los 90 días. Conservamos la constancia de las revisiones, sin el texto. Si retiras el permiso «Guardar mis datos», borramos tus peticiones y tu lista.

Avisos
Te avisamos dentro de la aplicación cuando algo espera tu respuesta. Guardamos esos avisos durante 90 días. Si permites los avisos en tu celular, usamos un servicio de Google para entregarlos. Google recibe un identificador de tu dispositivo y el texto del aviso, que nunca dice de quién se trata ni da detalles. Puedes desactivarlos cuando quieras en los ajustes de tu celular. Al cerrar sesión, borramos ese identificador.

Para qué los usamos
Cada uso que depende de tu permiso se pide por separado y empieza apagado. Puedes usar la aplicación sin autorizar ninguno. Los datos sobre tu fe son sensibles y nadie te puede exigir que los muestres.

Quién los ve
Solo tú y las personas autorizadas de la iglesia. La comunidad ve únicamente lo que decidas mostrar.

Seguridad
Guardamos durante 90 días la dirección IP y la fecha de los registros y de los ingresos, para proteger las cuentas.

Tus derechos
Puedes ver tus datos, pedir que los corrijamos o los borremos y retirar cualquier autorización cuando quieras. Al retirar el permiso para guardar tus datos, borramos lo que escribiste.

Menores de edad
Sus datos los entrega y autoriza el adulto que los representa. La iglesia revisa el documento que lo demuestra, sin guardar copia, y deja constancia. Ese adulto ve el nombre, la fecha de nacimiento, desde cuándo asiste y el bautismo del menor, hasta el día en que cumple 18 años. No se muestran a la comunidad. Si el adulto agrega al menor a su hogar, quienes viven allí ven solo su primer nombre.', '{PERSONAL_DATA}', now()
FROM privacy.policy;

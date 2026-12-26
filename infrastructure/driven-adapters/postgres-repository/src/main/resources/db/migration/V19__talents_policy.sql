-- Adds "Talentos y contacto", approved by the lawyer. The rest is the text of V14 without changes.
-- "Guardar mis datos" now also keeps talents and contacts, so it is accepted again.
INSERT INTO privacy.policy (version, title, body, renews, published_at)
SELECT coalesce(max(version), 0) + 1, 'Política de datos',
'Quién cuida tus datos
La iglesia es responsable de los datos que guarda aquí. Puedes hacer preguntas y reclamos en la secretaría o desde la aplicación.

Qué escribes tú
Teléfono, barrio, fecha de nacimiento y una presentación. Todo es opcional.

Qué lleva la iglesia
Tu nombre, tus fechas y tu relación con la iglesia, tu bautismo, tu correo, tu barrio, tu ocupación y tu sede. El correo sirve para que ingreses a la aplicación y para que la oficina te ubique. El barrio, la ocupación y la sede sirven para organizar la atención pastoral.

Si pides que verifiquemos tu cuenta
Envías tu nombre, tu fecha de nacimiento, tu relación con la iglesia, desde cuándo asistes, si te bautizaste, tu teléfono y quién te conoce. Borramos la solicitud cuando la aceptamos o cuando la retiras. Lo que la oficina confirme queda en los datos que lleva la iglesia.

Talentos y contacto
Si quieres, puedes escribir tus profesiones, oficios, talentos e intereses. Solo los ven las personas verificadas de la comunidad, y solo mientras tengas activo «Mostrar mis talentos». Si pides que la iglesia compruebe una profesión u oficio, revisamos tu documento sin guardar copia y dejamos constancia del resultado.
Cuando alguien te pide contacto, guardamos su mensaje, tu respuesta y el estado de la solicitud. Tu teléfono solo lo ve esa persona si tú decides compartirlo, y deja de verlo en Koinonía cuando terminas el contacto. Si retiras el permiso «Guardar mis datos», borramos tus talentos y tus contactos; se conserva la constancia de las revisiones hechas por la iglesia.

Para qué los usamos
Cada uso que depende de tu permiso se pide por separado y empieza apagado. Puedes usar la aplicación sin autorizar ninguno. Los datos sobre tu fe son sensibles y nadie te puede exigir que los muestres.

Quién los ve
Solo tú y las personas autorizadas de la iglesia. La comunidad ve únicamente lo que decidas mostrar.

Seguridad
Guardamos durante 90 días la dirección IP y la fecha de los registros y de los ingresos, para proteger las cuentas.

Tus derechos
Puedes ver tus datos, pedir que los corrijamos o los borremos y retirar cualquier autorización cuando quieras. Al retirar el permiso para guardar tus datos, borramos lo que escribiste.

Menores de edad
Sus datos los registra la iglesia con quien los representa, y no se muestran a la comunidad.', '{PERSONAL_DATA,COMMUNITY_TALENTS}', now()
FROM privacy.policy;

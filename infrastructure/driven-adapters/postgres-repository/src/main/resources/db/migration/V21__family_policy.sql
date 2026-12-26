-- Text about family, homes and minors, approved by the lawyer of the church on 2026-12-26.
-- It changes how the data people write is used, so they accept PERSONAL_DATA again.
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

Familia y hogar
Si quieres, puedes indicar quiénes son tus familiares y con quién vives. El parentesco aparece cuando la otra persona lo confirma, y cada una ve solo el nombre de la otra. Del hogar guardamos un nombre y quiénes viven en él, nunca la dirección. Puedes quitar un parentesco o salir del hogar cuando quieras. Si retiras el permiso «Guardar mis datos», borramos tus parentescos, tu lugar en el hogar y las representaciones de menores.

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

-- Adds "Acompañamiento en casa", approved by the lawyer of the church on 2026-12-29. The rest is the text of V50
-- without changes. It is another use of their data, so they accept PERSONAL_DATA again.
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
Guardamos desde cuándo cuenta un parentesco y desde cuándo estás en un hogar. Si un parentesco termina, tú y la otra persona pueden ver cuál era y sus fechas. Si sales de un hogar, solo tú ves su nombre y las fechas en que estuviste, sin decir quién más vivía allí. Puedes borrar ese historial cuando quieras; un parentesco terminado se borra para los dos. Lo borramos después de un año, y de las copias de seguridad en unos 7 días más. Las solicitudes de parentesco que no se aceptan se borran a los 30 días. Si retiras el permiso «Guardar mis datos», también borramos este historial.

Tu dirección y las visitas
Si quieres, puedes escribir tu dirección. También podemos tener la que entregaste a la iglesia para visitarte. La ven los pastores, la secretaría, quien administra la aplicación y el líder asignado a tu visita, solo mientras esté abierta. Registramos cada consulta. No anotamos tu diagnóstico.

Cerca de Ti
Si activas «Aparecer en Cerca de Ti», las personas verificadas ven tu nombre, tu barrio y un punto aproximado en el mapa. Ese punto no es tu casa: está desplazado a propósito, con un margen de unos 40 metros, a veces más y a veces menos. La medida cambia de una casa a otra y no la publicamos. Nunca mostramos tu dirección a la comunidad ni usamos el GPS para seguirte. Puedes desactivarlo cuando quieras. No aparecen menores de edad.

Oración
Si quieres, puedes escribir peticiones de oración. Pueden contar algo sobre tu fe, tu salud o tu familia, que son datos sensibles: nadie te obliga a escribirlas. Tú eliges quién lee cada una: solo tú, los pastores, tu grupo en hogares o la comunidad verificada. Las que son para la comunidad las lee antes un pastor o quien administra la aplicación. Las que son para tu grupo las ven su líder, quien presta la casa y sus participantes, durante 7 días y sin revisión previa. Si alguien pide revisarla, la lee un pastor. Si sales del grupo, dejan de verla. Si pides no mostrar tu nombre, no se lo mostramos a nadie, tampoco a los pastores, pero el sistema guarda que la petición es tuya para que puedas cambiarla o borrarla. No cuentes datos de otra persona sin su permiso. Tu lista para orar es privada. Cuando borras una petición, desaparece de la aplicación en ese momento y de las copias de seguridad en unos 7 días. Las terminadas se borran a los 90 días. Conservamos la constancia de las revisiones, sin el texto. Si retiras el permiso «Guardar mis datos», borramos tus peticiones y tu lista.

Grupos en hogares
Si propones un grupo, prestas tu casa o pides ingreso, guardamos esos datos. Pertenecer a un grupo puede mostrar tu fe, que es un dato sensible: nadie te obliga a participar. La comunidad verificada ve el nombre del grupo, de qué se trata, el barrio, el día, la hora, los cupos y el nombre de quien lo lidera. La dirección la escribe solo quien presta su casa. La ven esa persona, el líder, quienes ya entraron y, mientras revisa la propuesta, un pastor o quien administra la aplicación. Ellos también ven el nombre de quien presta la casa. Al pedir ingreso, el líder ve tu nombre, tu código y tu mensaje; el mensaje se borra cuando responde. Los demás participantes no ven la lista en la aplicación. Si quieres, puedes decir si vas a una reunión. Solo el líder ve tu respuesta, con tu nombre. La borramos al día siguiente de la reunión, y de las copias de seguridad en unos 7 días. No registramos quién asistió. Un pastor o quien administra la aplicación puede suspender un grupo o cambiar a su líder. El motivo de la suspensión lo leen ellos y el líder. Mientras el grupo está suspendido, la aplicación muestra la dirección solo a quien presta la casa. El nuevo líder ve los datos que veía el anterior, y el anterior deja de verlos. Si dejas de prestar tu casa, tu dirección se borra en ese momento, y de las copias de seguridad en unos 7 días. Si no te aceptan, guardamos esa respuesta 30 días. Las propuestas no aprobadas se borran a los 90 días y los grupos cerrados, al día siguiente. Conservamos la constancia de las decisiones, sin la dirección. Si retiras el permiso «Guardar mis datos», borramos tu participación, tu dirección y tus propuestas sin aprobar.

Inscripción a encuentros
Si te inscribes en un encuentro, guardamos tu nombre, tu código y la fecha en que te inscribiste. La oficina puede anotar si viniste. Participar en un encuentro de la iglesia puede mostrar tu fe, que es un dato sensible: nadie te obliga a inscribirte. La lista la ven solo los pastores, la secretaría y quien administra la aplicación, para organizar los cupos y recibirte. La comunidad ve cuántos cupos quedan, nunca quién se inscribió. Puedes retirarte cuando quieras. Borramos la lista 30 días después del encuentro, y de las copias de seguridad en unos 7 días. Si retiras el permiso «Guardar mis datos», borramos tus inscripciones.

Voluntariado
Si te ofreces para servir en un ministerio, guardamos tu nombre, tu código, tu mensaje y la respuesta. Servir en la iglesia puede mostrar tu fe, que es un dato sensible: nadie te obliga a ofrecerte. Lo ven solo quien lidera ese ministerio, los pastores y quien administra la aplicación. La comunidad ve cuántos cupos quedan y quién lidera, nunca quién se ofreció. Para las tareas con niños o adolescentes, con personas vulnerables o con dinero, un pastor debe autorizarte antes. Guardamos para qué tarea te autorizó, qué revisó, quién lo hizo y hasta qué día. Tú puedes leerlo; también lo ven los pastores y quien administra la aplicación. Quien lidera sabe solo si estás autorizado. No guardamos documentos, datos de salud ni antecedentes. Puedes dejar de servir cuando quieras. Si no te aceptan, borramos esa respuesta a los 30 días. Lo de un servicio que terminó se borra a los 90 días, y una autorización, 30 días después de vencer; de las copias de seguridad, en unos 7 días más. Conservamos la constancia de las decisiones, sin los textos. Si retiras el permiso «Guardar mis datos», borramos tus ofrecimientos y tus autorizaciones.

Grupos de WhatsApp
Quien lidera un grupo en hogares o un servicio puede poner el enlace de un grupo de WhatsApp que creó. Lo ven solo quien lo organiza y las personas aceptadas. Entrar es opcional. Si entras, quienes estén allí ven tu número de teléfono, y WhatsApp trata esos datos con sus propias reglas. Koinonía no lee ni guarda lo que se escribe allí, ni puede sacarte de ese grupo.

Personas nuevas
Si pides que te acompañemos, guardamos tu nombre, cómo prefieres que te contactemos, tu teléfono si lo das, lo que te interesa y tu mensaje. Acercarte a la iglesia puede mostrar tu fe, que es un dato sensible: nadie te obliga a pedirlo. Tu teléfono y tu mensaje los ve solo quien te acompaña. Los pastores, la secretaría, el equipo de bienvenida y quien administra la aplicación ven tu nombre, cómo prefieres que te contacten, lo que te interesa y quién te acompaña. Si te escriben por WhatsApp, WhatsApp trata esos datos con sus propias reglas. Si nos visitas y no usas la aplicación, el equipo puede anotar estos datos solo si eres mayor de edad y le das permiso; para verlos, corregirlos o borrarlos, habla con el equipo o con la secretaría. Puedes retirarte cuando quieras. Borramos todo cuando te retiras, cuando termina el acompañamiento o después de 180 días sin cambios; de las copias de seguridad, en unos 7 días más. Conservamos la constancia de lo que se hizo, sin tu nombre, tu teléfono ni los textos. Si retiras el permiso «Guardar mis datos», borramos tu solicitud.

Transporte
Si ofreces tu carro o pides un cupo para ir a un encuentro, guardamos tu nombre, el encuentro, el sector, la hora, los cupos y la respuesta. Ir a un encuentro de la iglesia puede mostrar tu fe, que es un dato sensible: nadie te obliga a usar el transporte. Para conducir, un pastor debe autorizarte antes. Guardamos qué revisó, quién lo hizo y hasta qué día; no guardamos copias de tus documentos. La comunidad verificada ve quién conduce, el encuentro, el sector, la hora, los cupos y la nota, nunca quién viaja. El punto de encuentro, cómo es el carro, el teléfono de quien conduce y el grupo de WhatsApp los ven solo las personas confirmadas. Tu mensaje lo ve solo quien conduce, y tu teléfono también, si lo das y te confirma. No guardamos tu ubicación. Si tocas «Cómo llegar», se abre Google Maps con el punto de encuentro, y Google trata esos datos con sus propias reglas. Al terminar el viaje, o 6 horas después de la salida, borramos el punto de encuentro, el carro, los teléfonos, los mensajes y el enlace. A los 30 días borramos el resto, y de las copias de seguridad en unos 7 días. Queda un registro de quién hizo qué, sin textos. Lo que compartas por WhatsApp no podemos borrarlo. La iglesia no presta un servicio de transporte: cada persona decide si viaja.

Cobertura por barrios
Si pulsas «Quiero un grupo cerca de mi casa», guardamos ese interés y la fecha. Querer un grupo puede mostrar tu fe, que es un dato sensible: nadie te obliga a pedirlo. Para saber en qué barrios faltan grupos, contamos a las personas interesadas por barrio. Usamos el lugar de tu casa que marcaste en el mapa o, si no lo marcaste, el barrio que escribiste. Los pastores, quien administra la aplicación y los coordinadores de cada sector ven solo cantidades por barrio, nunca tu nombre, tu dirección ni el lugar de tu casa. Si en un barrio hay menos de 5 personas, no mostramos el número. El sistema no decide abrir grupos: lo decide la iglesia. Puedes retirar tu interés cuando quieras. Lo borramos cuando entras a un grupo o después de un año, y de las copias de seguridad en unos 7 días más. Si retiras el permiso «Guardar mis datos», también lo borramos.

Acompañamiento en casa
Si pides que te acompañemos en casa, guardamos tu nombre, qué tipo de ayuda necesitas, las fechas de las visitas, quién va y si aceptaste. Necesitar ayuda puede revelar algo de tu salud o de tu fe, que son datos sensibles: nadie te obliga a pedirla, y te pedimos no escribir diagnósticos. Si no usas la aplicación, la iglesia puede anotarlo solo con tu permiso. Tu caso lo ven los pastores, el equipo de protección y la persona responsable. Quienes te visitan ven tu nombre, la ayuda que pediste y la fecha; tu dirección, solo después de que aceptes la visita y hasta que termine. Registramos cada consulta de tu dirección. Si ocurre un incidente, lo ven solo los pastores y el equipo de protección, nunca quien esté señalado en él. Puedes rechazar una visita o retirarte cuando quieras. Borramos el caso 90 días después de cerrarlo y los incidentes a los 2 años; de las copias de seguridad, en unos 7 días más. Conservamos la constancia de lo que se hizo, sin tu nombre ni los textos. Si retiras el permiso «Guardar mis datos», cerramos tu caso y lo borramos, salvo los incidentes. Si estás en peligro, llama al 123.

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

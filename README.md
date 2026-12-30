# Koinonía: backend

API de Koinonía, la plataforma de comunidad de la iglesia. La usan la web (`koinonia_web`) y la app móvil (`koinonia_mobile`).

Es un monolito modular con Java 21, Spring Boot 4 y el scaffold de Clean Architecture de Bancolombia.

## Ejecutar en local

Necesitas Java 21 y Docker.

```bash
./scripts/run-local.sh
```

La primera vez crea `.env` con claves aleatorias. Después levanta PostgreSQL y Keycloak, aplica las migraciones, carga datos de ejemplo e inicia el backend.

| Servicio | Dirección |
|---|---|
| API | http://localhost:8080/api/v1 |
| Keycloak | http://localhost:8180 |
| Correos de prueba (Mailpit) | http://localhost:8025 |
| PostgreSQL | `localhost:5433`, base `koinonia` |

## Usuarios de prueba

Hay un usuario por cada rol. Existen solo en el entorno local y sus datos son ficticios.

| Correo | Rol | Verificación | Ve contenido de la comunidad |
|---|---|---|---|
| `visitante@ejemplo.test` | Visitante | Sin iniciar | No |
| `nuevo@ejemplo.test` | Nuevo congregante | Pendiente | No |
| `congregante@ejemplo.test` | Congregante verificado | Verificado | Sí |
| `miembro@ejemplo.test` | Miembro formal | Verificado | Sí |
| `lider@ejemplo.test` | Anfitrión o líder de grupo | Verificado | Sí |
| `coordinador@ejemplo.test` | Coordinador territorial | Verificado | Sí |
| `ministerio@ejemplo.test` | Líder de ministerio | Verificado | Sí |
| `bienvenida@ejemplo.test` | Equipo de bienvenida | Verificado | Sí |
| `proteccion@ejemplo.test` | Equipo de protección | Verificado | Sí |
| `pastor@ejemplo.test` | Pastor | Verificado | Sí |
| `secretaria@ejemplo.test` | Secretaría | Verificado | Sí |
| `administracion@ejemplo.test` | Administrador de la iglesia | Verificado | Sí |
| `admin@ejemplo.test` | Administrador técnico | Sin iniciar | No |
| `superadmin@ejemplo.test` | Superadministrador | Sin iniciar | Sí |

Visitante, nuevo congregante, congregante y miembro no son roles, sino la relación de la persona con la iglesia. Los demás sí tienen su rol asignado.

### Quién asigna roles

| Rol | Puede dar y quitar |
|---|---|
| Superadministrador | Todos |
| Pastor | Todos, menos administrador de la iglesia y administrador técnico |
| Administrador de la iglesia | Los mismos que el pastor. Lo nombra solo el superadministrador, y no ve fichas, denuncias ni oración |
| Secretaría | Bienvenida, líder de ministerio, coordinador territorial y líder de grupo |
| Administrador técnico | Solo administrador técnico |

El superadministrador es la casa de software. Se define en el servidor, con el identificador (`sub`) de su cuenta en el proveedor de identidad:

```bash
SUPER_ADMIN_SUBJECTS=identificador-1,identificador-2
```

No se guarda en la base, así que nadie puede darlo, quitarlo ni cambiarle roles desde la aplicación. En un entorno nuevo, es quien nombra al primer pastor. El cambio aplica al reiniciar el backend.

Nadie cambia sus propios roles.

### Grupos, ministerios y sectores

Líder de grupo, líder de ministerio y coordinador territorial se dan para un grupo, ministerio o sector concreto, y no valen en ningún otro. Una persona puede liderar varios.

- Los crean, renombran y cierran quienes pueden dar esos roles: superadministrador, pastor y secretaría.
- Cerrar uno le quita el rol a sus responsables. No se borra, porque hace falta para el historial.
- Un líder ve solo el suyo. Cualquier otro identificador responde 404, exista o no.
- Todavía no hay jerarquía: coordinar un sector no da permisos sobre los grupos que estén en él, solo cifras por barrio.

Los módulos que vengan (voluntariado, territorio) deben usar el mismo identificador y preguntar con `AccountRoles.leads(id)`.

### Publicar la agenda y Primeros Pasos

| Quién | Agenda | Primeros Pasos |
|---|---|---|
| Super administración y pastores | Escriben, publican y cancelan | Escriben, aprueban, ocultan y ordenan |
| Secretaría | Escribe, publica y cancela | Escribe borradores |
| Equipo de bienvenida | | Escribe borradores |

- Las horas de un encuentro son las de la iglesia (Colombia) y se guardan sin zona.
- Repetir un encuentro crea hasta 12, uno por semana. Cada uno se cambia o se cancela aparte.
- Un encuentro publicado no se borra, se cancela. `GET /api/v1/events` no trae los cancelados; con `?cancelled=true` los incluye con `cancelled: true`.
- Mientras un texto espera aprobación, el público sigue leyendo el anterior. Se aprueba la versión que se leyó: si alguien la cambió, la API responde 409.
- `events.event_change` y `welcome.content_change` guardan quién hizo cada cambio.

### Datos de las personas y consentimiento

Hay dos clases de datos y nunca se mezclan:

| Datos | Quién los cambia | Ejemplos |
|---|---|---|
| Personales | Solo la propia persona | Teléfono, barrio, fecha de nacimiento, presentación |
| Oficiales | Superadministrador, pastor y secretaría, con motivo y nunca los propios | Nombre completo, membresía, bautismo |

Cada uso de los datos es un permiso aparte (`Purpose`) y todos empiezan apagados.

- Sin «Guardar mis datos» no se guarda nada. Al retirarlo se borra lo que la persona escribió y se apagan los demás permisos.
- Cada decisión queda en `privacy.consent_event` con la versión de la política, la fecha y el origen. La base impide cambiar o borrar esas filas.
- La comunidad solo recibe `CommunityProfile`. Para aparecer hacen falta cuenta verificada, permiso vigente y mayoría de edad conocida; si falta algo, la respuesta es 404. El teléfono y las fechas completas nunca salen ahí.
- Cada consulta de una ficha por parte de la iglesia queda en `people.record_access`.

Un módulo que necesite un permiso pregunta a `Consents` en cada uso, sin guardar la respuesta. Si guarda datos personales, debe implementar `PersonalDataHolder` para borrarlos.

**Política de datos.** El texto aprobado se publica con una migración (`V14`, `V19`, `V21`) y no se modifica después: cada cambio es otra versión, con texto aprobado por el abogado. Una versión nueva indica en `renews` los permisos que cambia, y esos se vuelven a pedir.

### Cómo se verifica a una persona

Quien ve lo que es solo de la comunidad es la persona verificada. El superadministrador, el pastor y la secretaría verifican de cuatro formas:

- **Invitación:** crean un enlace o código para alguien que ya conocen. Sirve una vez y vence a los 7 días. La base guarda solo su huella (SHA-256), así que no se puede volver a ver.
- **A mano:** en «Personas y roles», después de confirmar el código de la cuenta. Ahí mismo se retira la verificación si una invitación llegó a quien no era.
- **Desde la cola de verificaciones:** quien se registró por su cuenta envía sus datos y la oficina los confirma. Sirve igual para alguien nuevo y para un miembro antiguo que faltaba registrar.
- **Con acceso dado por la oficina:** quien ya tiene ficha recibe su cuenta verificada y una clave temporal. Está explicado en [Importar personas y darles acceso](#importar-personas-y-darles-acceso).

Una cuenta con la verificación retirada no la recupera con una invitación: alguien autorizado tiene que verificarla. Cada cambio queda en `access.verification_change`.

### Cola de verificaciones

1. La persona se registra, autoriza guardar sus datos y declara su nombre, fecha de nacimiento, relación con la iglesia, desde cuándo asiste y si se bautizó. Queda como **declarado, sin verificar** en `people.declaration`, aparte de las fichas.
2. La oficina ve la cola en «Verificaciones», del más antiguo al más nuevo, junto con las fichas que podrían ser de la misma persona.
3. Decide, siempre con un soporte escrito:
   - **Unir** a una ficha que ya existe. La ficha no cambia.
   - **Registrar** a alguien nuevo, con lo que la oficina confirmó, no con lo declarado.
   - **No aceptar**, con un motivo que la persona lee. Puede corregir y enviar de nuevo.

Al aceptar se verifica la cuenta y se borra lo declarado: el soporte queda en el historial de la ficha. También se borra si la persona retira su autorización. Nadie atiende su propia solicitud, y los menores de edad se registran en la oficina con quien los representa.

### Importar personas y darles acceso

La secretaría, el pastor y el superadministrador cargan un archivo de Excel (`.xlsx`, máximo 500 filas y 1 MB) en «Fichas». Es para la incorporación inicial; después las fichas se crean y cambian en la aplicación.

1. **Subir:** el archivo se compara con las fichas actuales. Todavía no cambia nada.
2. **Revisar:** cada fila queda como nueva, sin cambios, con cambios, posible duplicado o con errores. Las que cambian una ficha o parecen repetir a alguien solo se aplican si se marcan.
3. **Confirmar:** se crean o actualizan las fichas. Al terminar, y si nadie decide en 24 horas, se borra lo que traía el archivo.
4. **Dar acceso:** se crea la cuenta de cada adulto con correo y se muestra **una sola vez** su clave temporal. La secretaría la entrega en persona. Koinonía no la guarda ni la envía.

| Columna | Obligatoria | Valores |
|---|---|---|
| `id_origen` | Sí | Código fijo de la persona. Con el mismo código se actualiza, nunca se duplica |
| `nombres`, `apellidos` | Sí | Texto |
| `estado_membresia` | Sí | Miembro, Asistente, Nuevo congregante o Inactivo |
| `fecha_nacimiento`, `inicio_congregacion`, `inicio_membresia` | No | Fecha de Excel, AAAA-MM-DD o DD/MM/AAAA |
| `bautismo_confirmado` | No | Sí, No o Sin verificar |
| `correo`, `sector`, `ocupacion`, `sede` | No | Texto |

Se lee la hoja `Personas` o, si no existe, la primera. Una celda vacía no borra nada. Las demás columnas se ignoran y se avisa cuáles: claves, roles, permisos, consentimientos y visibilidad nunca entran por archivo.

La edad, el grupo etario, el próximo cumpleaños y los años en la iglesia se calculan en cada consulta (`Figures`), no se guardan.

Al ingresar con la clave temporal, Keycloak obliga a elegir otra antes de entregar la sesión, en la web y en el celular. La temporal deja de servir a los 7 días si nadie la usó. Si la persona la pierde o se le vence, se le da otra. Cuando ya eligió la suya, nadie puede cambiársela desde Koinonía. Después la aplicación le muestra sus datos: ella misma cambia su barrio y su ocupación, y pide corregir los demás.

El backend crea las cuentas con el cliente `koinonia-accounts`, que solo administra usuarios.

### Usar Cognito en lugar de Keycloak

La infraestructura está en `koinonia_infra`, con Terraform. `scripts/levantar-todo.sh` crea el grupo de usuarios y escribe aquí `.env.cognito` y `.env.aws`, que no se versionan. Después:

```bash
./scripts/run-local.sh --cognito
```

- La base de datos es la misma, pero las personas son otras: quien ingresa con Cognito tiene otra cuenta en Koinonía. Los usuarios `@ejemplo.test` solo existen en Keycloak.
- El backend no usa claves fijas de AWS: asume el rol del servidor, que solo puede administrar usuarios de ese grupo. Necesita una sesión activa (`aws login --profile koinonia`).
- En otro entorno, el servidor recibe el mismo rol y las variables de `.env.cognito`, menos `AWS_CONFIG_FILE`.

### Segundo factor

Superadministrador, pastor, secretaría, equipo de protección y administrador técnico necesitan un segundo factor: sin él pueden ingresar, pero esos roles no funcionan. Quien no lo tiene lo configura la primera vez, con una app como Google Authenticator.

Los usuarios de prueba con esos roles ya lo traen configurado. Para obtener el código:

```bash
./scripts/sample-otp.sh          # código actual
./scripts/sample-otp.sh --setup  # clave para agregarlos a tu app de autenticación
```

Keycloak acepta cada código una sola vez por persona. Si alguien pierde su teléfono, un administrador de Keycloak borra su credencial OTP y la persona la configura de nuevo.

Con Cognito se exige lo mismo: el token debe decir `acr: urn:cognito:loa:4`, que es clave más app de autenticación. Las páginas de Cognito no ofrecen configurar la app cuando el segundo factor es opcional, así que lo hace la web en `/segundo-factor` (`/bff/second-factor`). Desde el celular se usa, pero se configura en la web. No se debe pedir el nivel con `acr_values` a quien no tiene la app: Cognito responde un error sin explicación.

### Registros masivos

Registrarse en la web o en el celular usa la misma página de Keycloak, así que la protección es una sola:

1. **Reto automático:** antes del formulario, el navegador hace un cálculo corto. La persona no resuelve nada y no participa ninguna empresa externa. Frena programas sencillos y encarece cada intento, pero no detiene a quien programe el cálculo. De eso se encargan los pasos siguientes.
2. **Topes:** por IP y para todos juntos (ver [Límite de intentos](#límite-de-intentos)).
3. **Correo confirmado:** sin abrir el enlace, que dura una hora, no hay sesión ni cuenta en Koinonía. La clave se elige después de confirmar.
4. **Limpieza:** cada hora se borran de Keycloak los registros sin confirmar de más de 2 días. Nunca los que ya tienen cuenta en Koinonía. Está en `CleanAccessUseCase`, que también vence las claves temporales.
5. **Rastro:** Keycloak guarda 90 días la IP, la fecha y el tipo de cada registro, confirmación e ingreso (consola, «Events»).

En local ningún correo sale: todos quedan en Mailpit. Producción necesita un servidor de correo real en `smtpServer` y una alarma cuando el registro del proxy diga `limiting requests` con `zone "everyone"`.

Con Cognito, el proxy no participa: los pasos 1 y 2 los da AWS WAF, y la confirmación del correo se activa en el grupo de usuarios.

### Sesiones de la web

Están en PostgreSQL (`access.web_session`), así que nadie pierde su ingreso cuando se instala una versión nueva. Vencen a los 30 minutos sin uso y Spring Session borra las vencidas. La tabla guarda los tokens del proveedor: quien pueda leer la base puede usar una sesión abierta. Si una versión nueva no entiende una sesión anterior, la persona solo tiene que ingresar otra vez.

### Permisos en la base

La API trabaja con `koinonia_api`, que no puede cambiar tablas, borrar cuentas ni fichas, ni alterar el historial. Lo que puede hacer está en `afterMigrate__api_permissions.sql`. **Una tabla nueva queda sin acceso hasta que se agrega ahí**, y una prueba avisa si falta.

### Suspender cuentas

El superadministrador y el pastor suspenden y reactivan cuentas en «Personas y roles». El efecto es inmediato, aunque la persona tenga la sesión abierta. El motivo es obligatorio y solo lo ven ellos. Cada cambio queda en `access.status_change`.

### Denuncias y bloqueos

Quien tenga una cuenta puede denunciar, aunque la iglesia todavía no la haya verificado.

1. **Quién las ve:** pastores, equipo de protección y superadministradores, con segundo factor. Secretaría y el administrador técnico no.
2. **Conflicto de interés:** nadie ve una denuncia sobre su propia cuenta ni la que envió. Quien denuncia puede pedir que no la vean los pastores o el equipo de protección. Mientras no se indique la cuenta denunciada, el sistema solo conoce el nombre escrito: ahí protege esa elección de quien denuncia.
3. **Atenderla:** alguien se hace cargo, deja notas, indica la cuenta con su código y la termina con una respuesta. Solo decide quien la tiene a cargo, y otra persona del equipo puede tomarla. Una denuncia terminada se puede abrir de nuevo.
4. **Medidas:** ocultar el perfil de la comunidad (cualquiera del equipo) o suspender la cuenta (pastores y superadministradores, ver [Suspender cuentas](#suspender-cuentas)).
5. **Qué lee quien denuncia:** el estado y la respuesta. Nunca las medidas ni quién la atendió. A la persona denunciada no se le avisa.
6. **Rastro:** `safety.report_event` guarda cada paso y `safety.report_access` cada lectura. La API no puede cambiarlos ni borrarlos.

**Bloquear** aleja a las dos personas: ninguna ve el perfil de la otra, y la respuesta es la misma que para un perfil que no existe. Todo módulo que muestre o conecte personas debe preguntar antes a `Safeguards`.

Las denuncias urgentes (violencia o un menor en riesgo) salen primero en la lista y dejan un aviso, sin detalles, a quienes pueden leerlas.

### Qué avisos llegan al celular

1. **Cada persona elige por temas** (RF-EVT-03): `GET /api/v1/me/notice-choices` y `PUT /api/v1/me/notice-choices/{tema}`. Vale para todos sus celulares. Quien no ha elegido recibe todos.
2. **Apagar un tema solo evita el envío al celular:** el aviso queda en la campana.
3. **Algunos no se pueden apagar por tema:** `NoticeKind.topic()` está vacío para la cuenta, las denuncias urgentes, las visitas asignadas y los cambios en un encuentro o un viaje. La persona sí puede desactivar todos los avisos en un celular.
4. **Se guarda solo lo apagado,** en `notices.silenced_topic`. Un tipo de aviso nuevo debe decir a qué tema pertenece: sin eso no compila.

### Talentos y contacto

1. **Qué escribe cada persona:** hasta 12 profesiones, oficios, talentos o intereses, con su área y si los ofrece pagados, voluntarios, de las dos formas o de ninguna. Necesita el permiso «Guardar mis datos».
2. **Quién los ve:** la comunidad verificada, solo si la persona activa «Mostrar mis talentos». Ese permiso depende de «Mostrar mi perfil», así que no aparecen menores ni perfiles ocultados. La búsqueda pregunta por cada persona en ese momento, y por barrio solo encuentra a quien muestra su barrio.
3. **Comprobar una profesión u oficio:** la persona lo pide y muestra su documento en la oficina. Secretaría, pastores y superadministradores responden con segundo factor, nunca sobre lo suyo. Si cambia el texto, deja de estar comprobado. A la comunidad solo se le dice si está comprobado, nunca que está en espera o que no se pudo. El documento no se guarda; `talents.talent_review` conserva quién lo vio y qué era.
4. **Pedir contacto:** quien escribe debe mostrar su perfil. La otra persona acepta o rechaza. Cada una decide si comparte su teléfono, que se ve solo después de aceptar y mientras no lo retire. No se copia: se lee de «Tus datos» cada vez.
5. **Insistir:** solo puede haber una solicitud en espera entre dos personas. Después de un «no» hay que esperar 30 días, y si uno termina un contacto, los dos esperan ese tiempo.
6. **Bloqueos:** al bloquear, dejan de verse los talentos y los contactos entre las dos personas.
7. **Borrado:** al retirar «Guardar mis datos» se borran los talentos y las solicitudes. Queda la constancia de las comprobaciones.

### Familia y hogar

Son tres cosas distintas, y ninguna lleva a la otra: el parentesco, la convivencia y la representación de un menor.

1. **Quién participa:** adultos verificados que activaron «Guardar mis datos». `GET /me/family` dice en `needs` qué falta. Un menor nunca lo hace por su cuenta.
2. **Parentesco:** una persona escribe el código de la otra y qué es de ella. Solo cuenta cuando la otra lo confirma, y cualquiera de las dos lo termina. Cada una ve el nombre de la otra y nada más: ni teléfono, ni barrio, ni ficha. Después de un «no» hay que esperar 30 días.
3. **Hogar:** un nombre y quiénes viven ahí. No tiene dirección. Cada adulto entra al aceptar la invitación y sale cuando quiere; nadie saca a otro adulto ni manda en el hogar. Cuando sale el último adulto, se borra.
4. **Menores:** un adulto declara a quién representa y autoriza el uso de sus datos con la política vigente. La oficina ve el documento (registro civil, sentencia) y confirma, une la ficha que ya existía o crea una. Nadie confirma su propio caso. Ser padre, madre, padrastro o cónyuge no basta sin ese paso.
5. **Qué ve quien representa:** nombre, fecha de nacimiento, desde cuándo asiste y bautismo, leídos de la ficha. Desde el día en que cumple 18 no ve nada. En el hogar, los demás ven solo el primer nombre del menor.
6. **Terminar:** lo hace el adulto o la oficina, por ejemplo si cambia la custodia. La ficha de la iglesia se conserva; para borrarla se pide en «Tus datos».
7. **Código que no se encuentra:** la respuesta es la misma si no existe, si la persona bloqueó, si no está verificada o si es menor. Hay un tope diario de búsquedas.
8. **Corregir:** si el parentesco quedó mal, una persona propone el correcto y vale cuando la otra lo confirma; mientras tanto sigue el anterior. Quien lo pidió puede retirarlo. Cada corrección cuenta para el tope diario. El nombre del hogar lo cambia cualquiera de sus adultos.
9. **Historial:** un parentesco guarda desde cuándo cuenta y hasta cuándo contó. Al salir de un hogar queda su nombre y las fechas (`family.home_stay`), sin decir quién más vivía ahí, y solo lo lee quien salió. Cada persona puede borrar lo suyo; un parentesco terminado se borra para las dos. `FamilyTask` borra todo al año, y las solicitudes no aceptadas a los 30 días.
10. **Borrado:** al retirar «Guardar mis datos» se borran parentescos, hogar, historial y representaciones. `family.minor_event` conserva quién autorizó, confirmó o terminó, sin datos del menor.

### Grupos en hogares

Un miembro verificado y mayor de edad propone un grupo, y un pastor o el superadministrador lo aprueba. La secretaría no aprueba, y nadie aprueba el suyo. Al aprobarlo se crea en `access.scope` con el mismo identificador, y quien lo propuso recibe el rol de líder de ese grupo: el nombre y los líderes salen de ahí.

| Quién | Qué ve |
|---|---|
| Comunidad verificada | Nombre, tema, barrio, día, hora, cupos y líder |
| Quien ya entró | Además, la dirección y quién recibe el grupo |
| Líder | Además, quién entró y quién lo pidió |
| Quien aprueba | La propuesta completa, con los grupos del mismo barrio |

- **La casa:** solo quien vive ahí escribe la dirección, y la retira cuando quiera. La base rechaza una dirección sin esa confirmación.
- **Los cupos:** aceptar bloquea la fila del grupo, así que el último cupo se da una sola vez.
- **Los bloqueos:** quien bloqueó al líder o al anfitrión no ve el grupo, y si ya estaba dentro deja de ver la dirección.
- **El borrado:** retirar «Guardar mis datos» borra la dirección, las solicitudes y las propuestas. Un grupo cerrado se borra en la limpieza diaria. Quedan las decisiones, sin direcciones, en `groups.group_event`.

### Cobertura por barrios

Una persona sin grupo pulsa «Quiero un grupo cerca de mi casa». `GET /admin/territorial-summary` dice cuántas esperan en cada barrio y dónde falta un grupo. Nunca dice quiénes.

1. **El mapa:** el oficial de la Alcaldía, en `domain/model/src/main/resources/territory`, con su fuente y licencia. El servidor lo lee al arrancar y ubica cada punto sin consultar a nadie. No usa PostGIS, porque la base de AWS no lo tiene; si el mapa creciera mucho, convendría `ST_Covers` con un índice GiST.
2. **El barrio de una persona:** el de la casa que marcó o, si no la marcó, el que escribió. No se guarda: se calcula en cada consulta. Si el nombre no está en el mapa o sirve para dos, se cuenta como «sin barrio conocido».
3. **Falta un grupo:** esperan `TERRITORY_INTERESTED_NEEDED` personas o más (15) y no caben en los cupos del barrio ni de los vecinos. Los cupos de un barrio cuentan para todos sus vecinos, así que es una señal para revisar, no un cálculo exacto.
4. **Grupos pequeños:** de 1 a 4 personas no se da el número (`null`), ni el total cuando con una resta se sabría.
5. **Quién ve qué:** superadministrador y pastor, toda la ciudad. Un coordinador, solo los barrios de sus sectores. Los elige un pastor, y cada cambio queda en `territory.sector_change`.
6. **El borrado:** el interés se borra al entrar a un grupo, al retirar «Guardar mis datos» o al año.

### Cifras del servicio

`GET /admin/service-summary` reúne cuántos grupos, servicios y viajes reciben personas, sus cupos libres y cuántas personas nuevas hay. Lo leen superadministrador, pastor y secretaría.

1. **Cada módulo cuenta lo suyo:** `overview` no lee tablas; pide las cifras a `GroupDemand`, `ServiceFigures`, `TripFigures` y `NewcomerFigures`.
2. **Al momento:** no se guarda nada; `at` dice cuándo se contó.
3. **Grupos pequeños:** de 1 a 4 personas no se da el número (`null`). Los cupos libres sí, porque la comunidad ya los ve, y cuántas personas nuevas esperan, porque quien lo lee ya ve quiénes son.

### Voluntariado

Quien lidera un ministerio publica ahí lo que se necesita; un pastor o el superadministrador, en cualquiera. El ministerio y el tipo de tarea no se cambian después: hay que cerrar ese servicio y publicar otro.

| Quién | Qué ve |
|---|---|
| Comunidad verificada | Tareas, requisitos, cuándo, dónde, cupos y quién lidera |
| Quien se ofreció | Además, su propio estado |
| Líder del ministerio | Además, quién se ofreció, su mensaje y si está autorizado para esa tarea |
| Pastor | Además, las autorizaciones y qué se revisó en cada una |

- **Tareas delicadas** (menores, personas vulnerables, dinero): aceptar a alguien exige una autorización vigente de ese tipo (`volunteers.clearance`). Ser miembro o estar bautizado no la da, y nadie se autoriza a sí mismo. Quitarla lo saca de esas tareas en ese momento.
- **Los cupos:** aceptar bloquea la fila del servicio, así que el último cupo se da una sola vez.
- **El borrado:** retirar «Guardar mis datos» borra ofrecimientos y autorizaciones. Los servicios terminados se borran a los 90 días. Quedan las decisiones, sin textos, en `volunteers.volunteer_event`.
- **El grupo de WhatsApp** (también en los grupos en hogares): quien lidera pega la invitación. Solo se acepta `https://chat.whatsapp.com/…`, y la ven solo las personas aceptadas. La aplicación no sabe quién entró ni puede sacar a nadie de allí.

### Personas nuevas

Quien es nuevo pide compañía sin necesitar la cuenta verificada; basta «Guardar mis datos» y ser mayor de edad. A quien visita sin tener la aplicación lo registra el equipo, si esa persona lo permite. El equipo son quienes tienen los roles de bienvenida, secretaría o pastor.

| Quién | Qué ve |
|---|---|
| La persona | Lo que pidió, quién la acompaña y el próximo paso |
| Equipo | Nombre, intereses y medio de contacto de quienes esperan |
| Quien acompaña | Además, el teléfono, el mensaje y el próximo paso |
| Pastor | Además, quién acompaña a cada persona, y puede cambiarlo. No ve teléfonos ni mensajes ajenos |

- **Los intereses** los elige y los cambia la persona. No son etapas que cumplir y nadie anota avances.
- **Los recordatorios:** a los 2 días si nadie la contacta y a los 14 si ya hablaron. Quien deja el equipo deja de acompañar en la siguiente revisión.
- **El borrado:** al terminar, al retirarse o al quitar «Guardar mis datos» se borra todo. Lo que nadie toca en 180 días, también. Queda quién hizo qué, sin nombres ni textos, en `newcomers.welcome_event`.

### Transporte

Quien conduce ofrece su carro para ir a un encuentro de la agenda, y otras personas piden cupo. Es para mayores de edad verificados con «Guardar mis datos». Para conducir, además, un pastor debe autorizar a la persona en «Tareas delicadas» (`DRIVING`), con vigencia hasta el día del viaje.

| Quién | Qué ve |
|---|---|
| Comunidad verificada | Quién conduce, encuentro, sector, hora, cupos y nota |
| Persona confirmada | Además, el punto de encuentro, cómo es el carro y, si quien conduce los puso, su teléfono y el grupo de WhatsApp |
| Quien conduce | Quién pidió cupo y su mensaje. El teléfono, solo si la persona lo dio y ya la confirmó |

- **Los cupos:** se confirma de a una persona, así que el último cupo se da una sola vez (AT-08). Nadie pide dos veces en el mismo viaje.
- **WhatsApp es opcional** (AT-09): el punto de encuentro, la hora y los avisos bastan para viajar.
- **Sin rastreo:** no se guarda el GPS ni se calculan rutas. «Cómo llegar» abre otra aplicación con el punto de encuentro, y solo si la persona la toca.
- **Lo que pasa alrededor:** cada 10 minutos se cancelan los viajes cuyo encuentro se canceló o cuyo conductor ya no puede conducir, y se avisa si cambió la hora del encuentro.
- **El borrado:** al terminar el viaje, o 6 horas después de la salida, se borran la nota, el punto de encuentro, el carro, los teléfonos, los mensajes y el enlace. A los 30 días, todo lo demás. Quedan las decisiones, sin textos, en `trips.trip_event`.

### Cerca de Ti

1. **Marcar la casa:** la persona la señala en el mapa. No se usa el GPS ni un servicio que convierta direcciones, así que nadie de fuera sabe dónde vive. Marcarla no muestra nada: aparecer es otro permiso, `COMMUNITY_NEARBY`, que depende de «Mostrar mi perfil». No aparecen menores ni perfiles ocultados.
2. **El punto que ven los demás:** está desplazado alrededor de 40 metros, con distancia y dirección al azar. Se calcula una vez y queda guardado. Si cambiara en cada búsqueda, el promedio de muchas daría la casa.
3. **Mismo edificio o unidad:** quienes marcan su casa a menos de 15 metros comparten el punto. Con uno distinto para cada persona, el promedio daría el edificio.
4. **Distancias:** siempre van de la casa de quien busca al punto desplazado de la otra persona. La casa exacta de otra persona nunca entra en una búsqueda. Solo se dice el tramo: misma cuadra, 500 m, 1, 2 o 5 km.
5. **Reciprocidad:** para ver hay que aparecer, y se busca solo desde la propia casa.
6. **Contra quien quiera ubicar a alguien:** hay pocos cambios de casa al mes, y la API no le dice a nadie cuál es su propio punto. Con ese dato se podrían marcar casas falsas hasta coincidir con el punto de otra persona.

### Dirección y visitas

1. **Dirección:** la escribe la persona en «Tus datos» o la oficina en la ficha (columna `direccion` en el Excel). La comunidad nunca la recibe.
2. **Pedir una visita:** la pide la persona, o la oficina desde una ficha. No se escribe el motivo: no hay dónde anotar un diagnóstico.
3. **Quién va:** la oficina elige a alguien con un rol de pastor, secretaría, protección o líder. Esa persona lee la dirección solo mientras la visita está asignada y conserva su rol. El teléfono sale solo si la persona permite que la iglesia la contacte.
4. **Rastro:** cada lectura queda en `visits.visit_event`, que la API no puede cambiar ni borrar. No guarda la dirección.
5. **Borrado:** al retirar «Guardar mis datos» se borran la dirección que escribió y la casa marcada, y se cancela la visita. La dirección de la ficha oficial se pide borrar en «Tus datos».

### Acompañamiento en casa

Para quien necesita compañía o ayuda en su casa (RF-SAF-05 y 06, AT-11). Módulo `care`; las reglas las aprobó la iglesia el 2026-12-29.

| Quién | Qué ve |
|---|---|
| La persona | Su caso, quién es responsable y quiénes van antes de aceptar |
| Quien va | El nombre, la ayuda y la fecha cuando la persona aceptó; la dirección, desde entonces y hasta el día siguiente a la visita |
| Pastores y equipo de protección | Los casos y los incidentes, sin direcciones |
| Secretaría | Nada: solo puede anotar un caso desde una ficha |
| Superadministrador | Nada, a menos que también sea pastor o del equipo de protección |

1. **Quién puede ir:** alguien de la comunidad con autorización vigente para personas vulnerables, sin bloqueo con la persona y sin un incidente por revisar. Se comprueba al proponer, al aceptar y al leer la dirección, para todo el grupo.
2. **La primera visita es de dos personas o más.** Si una no puede ir, la visita se cancela y se propone otra, porque la persona aceptó a ese grupo.
3. **Aceptar:** lo hace la persona en su cuenta. Si no usa la aplicación, lo marca quien es responsable, que no puede ser una de las que van.
4. **Después de cada visita** hay que hablar con la persona antes de proponer otra (`talk_pending`).
5. **Incidentes:** los leen los pastores y el equipo de protección, menos quien esté señalado y la persona visitada. A quien esté señalado se le cancela la visita y deja de ser responsable, sin decirle por qué.
6. **Sin diagnósticos:** la ayuda se elige de una lista; no hay texto libre en el caso.
7. **Rastro y borrado:** `care.care_event` guarda cada paso y cada lectura de dirección o teléfono, sin nombres ni textos. El caso se borra 90 días después de cerrarlo y los incidentes a los 2 años.

### Donaciones y préstamos

Primera entrega de Red Ágape. Módulo `sharing`; las reglas, las condiciones de las medicinas y el texto de la política los aprobaron la iglesia y su abogado el 2026-12-29.

| Quién | Qué ve |
|---|---|
| Comunidad verificada | Las donaciones publicadas sin quién dona, nunca las medicinas; lo que se presta, con el dueño y los días ocupados |
| Quien pide | Lo que pidió y la respuesta; nunca quién donó |
| Quien dona | Lo suyo y si ya se entregó; nunca a quién |
| Pastores y secretaría | Todas las donaciones y peticiones (`Role.attendsNeeds`) |
| Pastores | También los préstamos con problemas |
| Quien revisa medicinas | Las que llegaron sin revisar, sin quién la donó ni quién la pidió |
| Superadministrador | Nada, a menos que también sea pastor o secretaría |

1. **Participar:** comunidad, mayor de edad y con «Guardar mis datos». Nadie atiende lo suyo desde la oficina.
2. **Medicinas:** no se entregan si están vencidas, si no llegaron, si nadie autorizado (`Risk.MEDICINES`) las revisó o si exigen fórmula y la oficina no marcó que la vio. La base de datos también rechaza una entrega sin revisión.
3. **Una donación, una persona:** se bloquea primero la donación y luego la petición; además hay un índice único.
4. **Días de un préstamo:** se bloquea la cosa y se comparan los días, así que dos solicitudes no quedan aceptadas a la vez. Lo que no volvió a tiempo sigue ocupando los días.
5. **Entrega y devolución:** cuentan cuando las dos personas las confirman. Un pastor puede cerrar el préstamo si lo acordaron.
6. **Rastro y borrado:** `sharing.sharing_event` guarda cada paso y cada lectura de una petición, sin nombres ni textos. Todo se borra 90 días después de terminar, y a los 180 días lo que nadie atendió. Al retirar «Guardar mis datos» se borra enseguida, salvo un préstamo sin devolver, que se borra al cerrarse.

### Inventario de donaciones

Segunda entrega de Red Ágape, en el módulo `sharing`. Las ocho reglas y el texto de la política los aprobaron la iglesia y su abogado el 2026-12-29.

| Quién | Qué ve |
|---|---|
| Cualquiera, sin cuenta | `GET /supplies/wanted`: qué se necesita por categoría y una nota, nunca cantidades |
| Comunidad verificada | Lo que dijo que trae (`/me/supplies`) |
| Pastores y secretaría | Todo el inventario, y deciden qué recibe cada persona |
| Autorizados para bodega (`Risk.STORE`) | Todo menos las medicinas; de quien recoge, solo el nombre y lo que recibe |
| Autorizados del área de la salud (`Risk.MEDICINES`) | Solo las medicinas: las revisan y las entregan |

1. **Las existencias suben al contar**, no cuando alguien avisa que trae algo. Cada cambio deja un movimiento en `sharing.movement`, que solo se puede insertar.
2. **Nada sale sin existencias:** se bloquean los lotes en orden y la base rechaza una cantidad negativa. Lo vencido y las medicinas sin revisar no salen.
3. **A una persona:** la oficina separa los insumos y se descuentan; si se libera la petición vuelven al inventario. El nombre de quien recibe nunca está en la entrega, solo en su petición.
4. **A una institución:** la entrega lleva número, quién recibe y su cargo, y se conserva 5 años.
5. **Tarea nocturna:** avisa una sola vez de lo que vence en 30 días y devuelve al inventario lo que nadie recogió en 180.
6. **Al retirar «Guardar mis datos»** se borra lo que la persona dijo que traía; lo recibido queda en el inventario sin su nombre.

### Emergencias

Tercera entrega de Red Ágape, en el módulo `emergency` (EMR-01, EMR-02, RN-11 y AT-19). Las ocho reglas y el texto de la política los aprobaron la iglesia y su abogado el 2026-12-29. No reemplaza al 123 ni a las autoridades: lo que dice una entidad oficial se guarda y se muestra aparte, con su nombre.

| Quién | Qué puede |
|---|---|
| Comunidad verificada | Leer los mensajes, decir si está bien o necesita ayuda, y ofrecer ayuda (`/community/emergencies`, `/me/emergencies`) |
| Pastores, con segundo factor | Activar, informar, ver quién pidió ayuda, enviar personas, cerrar y decidir quién más dirige (`/emergencies`) |
| Autorizados para dirigir (`Risk.EMERGENCY`) | Activar. De otra emergencia ven las solicitudes solo si un pastor los agrega |
| Autorizados para ir (`Risk.RESCUE`) | Su salida (`/me/emergency-tasks`) |
| Superadministrador | Nada de esto por serlo: son datos privados |

1. **Nadie va solo:** entre 2 y 6 personas. El nombre y el lugar se ven cuando todas aceptan, mientras todas sigan autorizadas y hasta que terminan. Cada lectura del lugar queda registrada.
2. **Un cambio a la vez:** todo lo que cambia dentro de una emergencia bloquea primero su fila, y un índice único impide dos salidas abiertas para la misma persona.
3. **Los avisos** llegan aunque la persona haya silenciado los demás, y nunca dicen quién pidió ayuda.
4. **Al cerrar** quedan las cantidades. A los 30 días `EmergencyTask` borra respuestas, ofrecimientos, salidas y equipo. Al retirar «Guardar mis datos» se borra enseguida.

### Talleres y mentorías

Cuarta entrega de Red Ágape, en el módulo `learning` (COL-02, COL-04 y AT-18). Las ocho reglas y el texto de la política los aprobaron la iglesia y su abogado el 2026-12-29. Todo es gratis.

| Quién | Qué puede |
|---|---|
| Comunidad verificada y adulta | Proponer un taller, inscribirse, ofrecerse como mentor y pedir una mentoría (`/community/learning`, `/me/workshops`, `/me/mentor`, `/me/mentorings`) |
| Quien enseña | Ver a los inscritos de su taller y cancelarlo |
| Pastores y secretaría | Publicar, rechazar o retirar, y detener una mentoría (`/admin/learning`). Nadie decide sobre lo suyo |

1. **Los menores** no tienen cuenta: los inscribe el adulto que la oficina confirmó en `family` (`family.Wards`). En una mentoría el mentor solo conoce a ese adulto, así que nunca hay un canal entre el mentor y el menor. Quien enseña necesita `Risk.MINORS` vigente (`volunteers.Teachers`); si vence, la mentoría queda en pausa y el teléfono deja de verse.
2. **Los cupos** salen del orden de llegada. Inscribirse y retirarse bloquean la fila del taller, así que el último cupo se da una vez y la lista de espera avanza sola.
3. **Lo publicado no se edita:** se cancela y se propone otra vez, y se avisa a los inscritos.
4. **El teléfono** se comparte solo si cada persona lo marca, y solo mientras la mentoría está activa.
5. **A los seis meses** `LearningTask` borra talleres, inscripciones, mentorías y su rastro, y suma las cantidades en `learning.total`. Al retirar «Guardar mis datos» se borra enseguida.

### Emprendimientos y empleos

Quinta entrega de Red Ágape, en el módulo `market` (COL-01, COL-03 y AT-18). Las ocho reglas y el texto de la política los aprobaron la iglesia y su abogado el 2026-12-29. La iglesia no cobra ni participa en los pagos.

| Quién | Qué puede |
|---|---|
| Comunidad verificada | Ver los anuncios publicados (`/community/market`) |
| Comunidad verificada y adulta | Publicar, confirmar o cerrar un anuncio (`/me/ads`) y postularse (`/community/jobs/{id}/applications`) |
| Quien publica un empleo | Leer y responder sus postulaciones, y nadie más |
| Pastores y secretaría | Publicar, rechazar o retirar (`/admin/market`). Nadie decide sobre lo suyo |

1. **La oficina no lee las postulaciones:** solo ve cuántas hay. Si hay una denuncia, la persona cuenta en ella lo que pasó.
2. **El teléfono** no se copia en la postulación: se lee del perfil mientras la persona lo comparte. Al responder «No seguir» deja de verse.
3. **Un empleo publicado no se edita**, porque ya hay quien se postuló a lo que decía. Un emprendimiento sí, y vuelve a revisión.
4. **Los plazos** los lleva `MarketTask`: un empleo dura 30 días y un emprendimiento se confirma cada 6 meses, con un aviso 14 días antes. Las postulaciones se borran 30 días después de cerrar el empleo; los anuncios sin publicar o sin confirmar, a los 6 meses.
5. **Al retirar «Guardar mis datos»** se borran los anuncios y las postulaciones de la persona, sin dejar rastro de a qué se postuló.

### Manual de usuario

Está en `domain/model/src/main/resources/manual/manual.txt` y sale en `GET /api/v1/me/manual`, así que la web y la app muestran el mismo texto. Cada capítulo dice para qué roles es (`# Título | ROL, ROL`, o `EVERYONE`) y el servidor entrega solo los de quien pregunta. El superadministrador recibe todos.

**Si cambia una pantalla o un permiso, cambia su capítulo en el mismo PR.** `ManualTest` falla si un rol gana o pierde una tarea y el manual no lo dice.

### Reglas de las claves

Quien se registra necesita una clave de al menos 12 caracteres y distinta de su correo. Está en `passwordPolicy`, en el realm. En Cognito está en `koinonia_infra`; ahí la clave no se compara con el correo.

### Límite de intentos

| Acción | Tope por cuenta | Dónde se ajusta |
|---|---|---|
| Ingresar, clave y segundo factor | 5 fallos: espera 1 minuto, y más si continúa, hasta 15 | Realm de Keycloak |
| Usar un código de invitación | 10 en 15 minutos | `LIMIT_INVITATION_USE` |
| Crear invitaciones | 60 por hora | `LIMIT_INVITATION_CREATION` |
| Buscar personas | 120 en 10 minutos | `LIMIT_PEOPLE_SEARCH` |
| Enviar denuncias | 10 al día | `LIMIT_SAFETY_REPORT` |
| Buscar talentos | 120 en 10 minutos | `LIMIT_TALENT_SEARCH` |
| Pedir contacto o una mentoría, o postularse a un empleo | 10 al día | `LIMIT_CONTACT_REQUEST` |
| Buscar a alguien por su código para la familia o el hogar | 20 en 24 horas | `LIMIT_FAMILY_REQUEST` |
| Buscar en Cerca de Ti | 120 en 10 minutos | `LIMIT_NEARBY_SEARCH` |
| Marcar la casa en el mapa | 5 en 30 días | `LIMIT_HOME_CHANGE` |
| Exportar fichas a Excel | 10 al día | `LIMIT_RECORD_EXPORT` |
| Escribir, cambiar o avisar sobre peticiones de oración | 30 al día | `LIMIT_PRAYER_REQUEST` |
| Proponer o cambiar un grupo, buscar quién lo recibe o pedir ingreso | 20 al día | `LIMIT_GROUP_REQUEST` |
| Enviar o corregir la solicitud de verificación | 20 al día | `LIMIT_VERIFICATION_REQUEST` |
| Inscribirse en encuentros y talleres | 40 al día | `LIMIT_EVENT_SIGN_UP` |
| Ofrecerse para servir, proponer un taller, ofrecerse como mentor o publicar un anuncio | 20 al día | `LIMIT_SERVICE_OFFER` |
| Pedir compañía o cambiar lo que se pidió | 20 al día | `LIMIT_COMPANY_REQUEST` |
| Ofrecer el carro o pedir cupo en un viaje | 20 al día | `LIMIT_TRIP_REQUEST` |
| Donar, pedir o prestar algo | 20 al día | `LIMIT_SHARING_REQUEST` |

| Acción | Tope por IP | Dónde se ajusta |
|---|---|---|
| Crear cuentas | 40 seguidas, y luego 10 por minuto | `deployment/identity-proxy/nginx.conf` |
| Crear cuentas, entre todas las IP | 300 seguidas, y luego 30 por minuto | `deployment/identity-proxy/nginx.conf` |
| Ver páginas públicas o empezar a ingresar, sin sesión | 600 por minuto en cada servidor | `LIMIT_ANONYMOUS_PER_MINUTE` |

Al pasar un tope por cuenta, la API responde 429 con `Retry-After`, dice cuánto esperar y deja un aviso `Limit exceeded` en el registro del servidor. Los topes por IP son altos porque en la iglesia muchas personas comparten la misma conexión, y no cuentan a quien ya ingresó. Una IP que envía muchos tokens inválidos recibe 401 y deja un aviso `Many invalid tokens` en el registro.

El backend toma la IP de `X-Forwarded-For` solo si la petición llega desde un proxy de la red privada. En un despliegue, Keycloak no debe quedar accesible sin pasar por `identity-proxy`. Con Cognito ese proxy no se usa: el registro se limita con AWS WAF.

Keycloak también hace esperar 1 minuto si dos fallos llegan con menos de un segundo de diferencia. No dice que la cuenta está en espera: responde lo mismo que con una clave equivocada, para no confirmar qué cuentas existen.

### Claves

Están en `.env`, que no se versiona:

| Variable | Para qué sirve |
|---|---|
| `SAMPLE_USERS_PASSWORD` | Todos los usuarios de prueba, menos los dos administradores |
| `SAMPLE_ADMIN_PASSWORD` | `admin@ejemplo.test` y `superadmin@ejemplo.test` |
| `SAMPLE_OTP_SECRET` | Segundo factor de los usuarios con roles privilegiados |
| `KEYCLOAK_ADMIN_USERNAME` y `KEYCLOAK_ADMIN_PASSWORD` | Consola de Keycloak (no es un usuario de Koinonía) |
| `ACCOUNTS_CLIENT_SECRET` | Cliente con el que el backend crea cuentas en Keycloak |
| `DB_USERNAME` y `DB_PASSWORD` | Dueño de las tablas. Solo se usa al arrancar, para las migraciones |
| `DB_API_PASSWORD` | Usuario `koinonia_api`, con el que trabaja la API. Se crea solo |

Para verlas:

```bash
grep -E 'SAMPLE_|KEYCLOAK_ADMIN_|DB_' .env
```

En otro equipo, `.env` se crea con claves distintas. Para usar las del equipo, escríbelas en ese archivo antes del primer inicio. Si contienen `#`, ponlas entre comillas simples.

Keycloak guarda las cuentas en el volumen `identity` y lee el realm y las claves de ejemplo solo la primera vez. Si cambias una de esas claves o el archivo del realm, vuelve a crearlo. Esto **borra las cuentas creadas** y deja sus fichas unidas a cuentas que ya no existen:

```bash
docker compose rm -sf identity
docker volume rm koinonia_identity
./scripts/run-local.sh
```

No cambies `DB_PASSWORD` con la base ya creada: PostgreSQL conserva la clave con la que se creó.

## Asistente

Cómo se protege, qué garantiza y qué no: [docs/asistente.md](docs/asistente.md).

## Pruebas

```bash
./gradlew build
```

Compila, ejecuta las pruebas y comprueba los límites entre capas y módulos. Docker debe estar activo, porque las pruebas de integración usan PostgreSQL real.

## Estructura

Las capas del scaffold son proyectos de Gradle. Dentro de cada una, el código se separa por módulo de negocio (`com.koinonia.<módulo>`).

| Carpeta | Contenido |
|---|---|
| `domain/model` | Entidades, reglas y puertos |
| `domain/usecase` | Casos de uso y API pública de cada módulo |
| `infrastructure/driven-adapters` | PostgreSQL y migraciones de Flyway, lectura de Excel y cuentas de Keycloak |
| `infrastructure/entry-points` | API REST y sesión de la web (BFF) |
| `infrastructure/helpers` | Seguridad compartida |
| `applications/app-service` | Arranque y configuración |
| `deployment/local` | Realm de Keycloak para desarrollo |

Un módulo solo usa de otro lo que está en su paquete raíz. Cada módulo tiene su propio esquema en PostgreSQL.

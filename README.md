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
| `admin@ejemplo.test` | Administrador técnico | Sin iniciar | No |
| `superadmin@ejemplo.test` | Superadministrador | Sin iniciar | Sí |

Visitante, nuevo congregante, congregante y miembro no son roles, sino la relación de la persona con la iglesia. Los demás sí tienen su rol asignado.

### Quién asigna roles

| Rol | Puede dar y quitar |
|---|---|
| Superadministrador | Todos |
| Pastor | Todos, menos administrador técnico |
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
- Todavía no hay jerarquía: coordinar un sector no da permisos sobre los grupos que estén en él.

Los módulos que vengan (grupos, voluntariado, territorio) deben usar el mismo identificador y preguntar con `AccountRoles.leads(id)`.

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

**Política de datos.** En local se carga un borrador de prueba. En los demás entornos no hay ninguna, así que nadie puede autorizar nada hasta que la iglesia publique el texto aprobado en `privacy.policy`. Una versión nueva indica en `renews` los permisos que cambia, y esos se vuelven a pedir.

### Cómo se verifica a una persona

Quien ve lo que es solo de la comunidad es la persona verificada. El superadministrador, el pastor y la secretaría verifican de dos formas:

- **Invitación:** crean un enlace o código para alguien que ya conocen. Sirve una vez y vence a los 7 días. La base guarda solo su huella (SHA-256), así que no se puede volver a ver.
- **A mano:** en «Personas y roles», después de confirmar el código de la cuenta. Ahí mismo se retira la verificación si una invitación llegó a quien no era.

Una cuenta con la verificación retirada no la recupera con una invitación: alguien autorizado tiene que verificarla. Cada cambio queda en `access.verification_change`.

### Segundo factor

Superadministrador, pastor, secretaría, equipo de protección y administrador técnico necesitan un segundo factor: sin él pueden ingresar, pero esos roles no funcionan. Quien no lo tiene lo configura la primera vez, con una app como Google Authenticator.

Los usuarios de prueba con esos roles ya lo traen configurado. Para obtener el código:

```bash
./scripts/sample-otp.sh          # código actual
./scripts/sample-otp.sh --setup  # clave para agregarlos a tu app de autenticación
```

Keycloak acepta cada código una sola vez por persona. Si alguien pierde su teléfono, un administrador de Keycloak borra su credencial OTP y la persona la configura de nuevo.

Cognito no informa el segundo factor en sus tokens, así que con `IDENTITY_PROVIDER=COGNITO` esos roles quedan cerrados. Hay que resolverlo antes de cambiar de proveedor.

### Suspender cuentas

El superadministrador y el pastor suspenden y reactivan cuentas en «Personas y roles». El efecto es inmediato, aunque la persona tenga la sesión abierta. El motivo es obligatorio y solo lo ven ellos. Cada cambio queda en `access.status_change`.

### Reglas de las claves

Quien se registra necesita una clave de al menos 12 caracteres y distinta de su correo. Está en `passwordPolicy`, en el realm. Cognito necesita la misma regla en su grupo de usuarios.

### Límite de intentos

| Acción | Tope por cuenta | Dónde se ajusta |
|---|---|---|
| Ingresar, clave y segundo factor | 5 fallos: espera 1 minuto, y más si continúa, hasta 15 | Realm de Keycloak |
| Usar un código de invitación | 10 en 15 minutos | `LIMIT_INVITATION_USE` |
| Crear invitaciones | 60 por hora | `LIMIT_INVITATION_CREATION` |
| Buscar personas | 120 en 10 minutos | `LIMIT_PEOPLE_SEARCH` |

| Acción | Tope por IP | Dónde se ajusta |
|---|---|---|
| Crear cuentas | 40 seguidas, y luego 10 por minuto | `deployment/identity-proxy/nginx.conf` |
| Ver páginas públicas o empezar a ingresar, sin sesión | 600 por minuto en cada servidor | `LIMIT_ANONYMOUS_PER_MINUTE` |

Al pasar un tope por cuenta, la API responde 429 con `Retry-After`, dice cuánto esperar y deja un aviso `Limit exceeded` en el registro del servidor. Los topes por IP son altos porque en la iglesia muchas personas comparten la misma conexión, y no cuentan a quien ya ingresó.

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
| `DB_USERNAME` y `DB_PASSWORD` | PostgreSQL |

Para verlas:

```bash
grep -E 'SAMPLE_|KEYCLOAK_ADMIN_|DB_' .env
```

En otro equipo, `.env` se crea con claves distintas. Para usar las del equipo, escríbelas en ese archivo antes del primer inicio. Si contienen `#`, ponlas entre comillas simples.

Keycloak lee los usuarios y sus claves solo cuando se crea su contenedor. Si cambias una clave en `.env`, ejecuta otra vez `./scripts/run-local.sh`, que lo vuelve a crear. Eso borra las cuentas que se hayan registrado a mano. Si cambias el archivo del realm, créalo de nuevo con:

```bash
docker compose up -d --force-recreate identity
```

No cambies `DB_PASSWORD` con la base ya creada: PostgreSQL conserva la clave con la que se creó.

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
| `infrastructure/driven-adapters` | PostgreSQL y migraciones de Flyway |
| `infrastructure/entry-points` | API REST y sesión de la web (BFF) |
| `infrastructure/helpers` | Seguridad compartida |
| `applications/app-service` | Arranque y configuración |
| `deployment/local` | Realm de Keycloak para desarrollo |

Un módulo solo usa de otro lo que está en su paquete raíz. Cada módulo tiene su propio esquema en PostgreSQL.

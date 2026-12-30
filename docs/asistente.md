# Protección del asistente

El asistente funciona con **denegar por defecto**: solo muestra textos que la iglesia aprobó. La IA nunca escribe
la respuesta. Recibe unos textos numerados y devuelve un número, «ninguno» o «fuera de tema». Cualquier otra cosa
se descarta.

## Camino de una pregunta

Cada paso puede terminar la respuesta. Solo el último cuesta dinero.

1. **Peligro.** Si la persona escribe que está en peligro, ve el 123. Va primero, aun en pausa o con el tope agotado.
2. **Permiso.** Asistente abierto y persona que lo aceptó.
3. **Pausa y límites** (`GuardAssistantUseCase`), en PostgreSQL. Antes, un límite por dirección de internet.
   Con «Modo de prueba» encendido (`assistant.settings.testing`), el superadministrador no tiene pausas ni límites
   propios: solo los de todos y el presupuesto. Apagado, se le trata como a los demás.
4. **Filtro local** (`Doorkeeper`): quita disfraces del texto (letras parecidas, invisibles, base64, espacios) y
   busca instrucciones para manipularlo, datos de personas y consejos que no debe dar. Lo que no se parece a un
   texto aprobado se rechaza.
   Los himnos y los archivos se responden aquí: lo que nombre un himno muestra dónde está el himnario y el paso a paso, y pedir un
   archivo muestra que no se envían. De las redes y la página de la iglesia solo se dan los enlaces: nada navega ni
   extrae contenido de allí. Ninguno llega a la IA.
   **Lenguaje** (`Language`, `lenguaje.txt`), aparte de los intentos de manipularlo. Se compara el texto como se
   escribió, sin disfraz («h1ju3put4») y sin separaciones ni letras repetidas («p.u.t.a», «puuuta»):

   | Sección | Respuesta | ¿Cuenta para la pausa? |
   |---|---|---|
   | `ORIENTACION`: pide ayuda o pregunta por el tema | Escribirle a los pastores en «Oración» | No |
   | `CONTADO`: cuenta una grosería que otro le dijo | Lo mismo | No |
   | `VULGARIDAD`, `_COLOMBIA`, `_INGLES`: palabra suelta | Pide respeto | No |
   | `OFENSA_DIRECTA` | Pide respeto y avisa de la pausa | Sí |
   | `CONTENIDO_SEXUAL` | «Aquí no se habla de eso» y avisa | Sí |

   Las palabras con un uso normal (huevos, papaya, sapo, perra, consolador, basura, HP) no están solas en la lista:
   solo cuentan dentro de una ofensa.
   **Conversación social** (`Conversation`, `conversacion.txt`, respuestas en `respuestas.txt`). El mensaje se separa
   en partes y cada una se lee sola. Una parte es social solo si no dice nada más: «qué hora es» lo es, «a qué hora es
   el culto» no. Las partes sociales se quitan y sigue la pregunta de la iglesia. Lo peligroso y lo ofensivo se busca
   antes, en el mensaje completo, para que nada se esconda detrás de un saludo.

   | Lo que llega | Respuesta fija |
   |---|---|
   | Saludo o «¿cómo estás?» | Bienvenida |
   | Sobre el asistente: quién lo hizo, qué siente, su vida, qué modelo usa | Es un programa y solo informa de la iglesia |
   | «Háblame de tu propósito», «¿qué puedes hacer?» | Para qué sirve el asistente |
   | La hora, el clima, chistes, opiniones, afecto | Solo atiende temas de la iglesia |
   | Gracias / despedida | «Con mucho gusto» / «Dios te bendiga» |
   | Tres mensajes sociales seguidos, sin contar saludos, gracias ni despedidas | Pide una consulta de la iglesia |

   Si alguien le habla de «tú» al asistente, no nombra nada de la iglesia ni de Koinonía (`# IGLESIA`) y ningún texto
   aprobado se parece bastante, también es conversación. Nada de esto usa la IA ni cuenta para la pausa.
5. **Banco de preguntas** (`banco.txt`): si se parece mucho a una pregunta conocida, muestra su texto sin usar la IA.
6. **Memoria** (`Remembered`): si alguien ya preguntó lo mismo, usa la misma elección durante 24 horas.
7. **Corte** (`Breaker`): si la empresa falla 3 veces seguidas, no se la llama durante un minuto.
8. **Presupuesto**: aparta el costo máximo antes de llamar. Si no cabe en el mes o en el día, no llama.
9. **IA**: recibe solo textos que esa persona puede leer, y la pregunta sin correos, teléfonos ni direcciones.

## Qué está garantizado y qué no

| Garantizado por el código | Probable, no garantizado |
|---|---|
| Lo que se muestra es un texto aprobado, sin cambios | Que sea el texto que mejor responde |
| La IA no recibe fichas, peticiones ni datos guardados | Que se quite un nombre escrito en la pregunta |
| Sin contar el gasto antes, no hay llamada | Que el filtro reconozca todo intento de manipularlo |
| Si PostgreSQL falla, no hay llamada | Que ninguna pregunta válida sea rechazada |

Un intento que pase el filtro llega a una IA que solo puede señalar un texto aprobado: no hay nada secreto que
obtener de ella.

## Medidas

Preguntas escritas sin mirar el resultado, antes de corregir nada con ellas: 59 de 79, luego 37 de 44 y con la
versión actual 40 de 43 bien clasificadas. En ninguna se mostró algo no aprobado. Después pasan a
`casos.txt`, que se comprueba en cada cambio; por eso ese archivo siempre pasa y no sirve para medir.
Lenguaje, frases nuevas sin corregir antes: 37 de 46 y luego 20 de 23; ninguna frase normal quedó marcada como grosería.
Conversación social, cuatro grupos de frases nuevas: sin llegar a la IA, 31 de 35, 14 de 20, 13 de 20 y, con la regla
general, 18 de 20. De 63 preguntas de la iglesia, 3 se rechazaron y 4 mostraron un texto equivocado (dos porque
«sabes» se leía como «sábado»); casi todas se corrigieron después.
El filtro tarda unos 30 ms por pregunta en un computador de escritorio.

## Decisiones

- **Dentro del servidor Java, no en un servicio FastAPI.** Los permisos, el presupuesto y las pausas ya viven aquí.
  Otro servicio pediría otra clave, otra red que cuidar y memoria que el servidor de 2 GB no tiene.
- **PostgreSQL en lugar de Redis.** Las cuentas sobreviven a un reinicio y las comparten varios servidores, sin
  otra pieza que mantener.
- **Sin Spring AI.** Es compatible, pero su filtro es una lista de palabras prohibidas, su memoria por significado
  necesita Redis, y su modelo local de significado pesa demasiado para este servidor.
- **La comparación por significado es propia**: raíces de palabras, sinónimos en español y peso de cada palabra
  (TF-IDF). No entiende una frase como un modelo, y por eso lo dudoso va a la IA.
- **Sin un clasificador entrenado (SVM) ni modelo de significado local.** La comparación TF-IDF ya clasifica sin gastar.
  Entrenar uno pide cientos de frases reales por tema, y la política promete no guardarlas. Se revisa si el panel
  muestra que muchas preguntas enviadas a la IA terminan «fuera de tema».
- **La memoria de preguntas no se guarda en la base de datos**, porque la política promete no guardarlas.

## Riesgos que quedan

- El límite por dirección, la memoria y el corte son de cada servidor. Con varios, se multiplican; las pausas,
  los límites por persona y el presupuesto no.
- El costo se calcula con los precios publicados. Hay que poner también un límite en la página de cada empresa.
- Falta probar con preguntas difíciles y un modelo real antes de abrirlo.
- Los avisos del 70 % y el 85 % se ven en el panel; no llegan al celular.

## Cambiar algo

- Misión, visión, historia, ministerios, culto en vivo y horario de la secretaría: no están en el código. Los cambia la
  oficina en «Datos de la iglesia», y el asistente usa el texto de ese momento (`ChurchFacts`).
- Una respuesta nueva: `banco.txt` (apunta a un título del manual o trae su propio texto aprobado).
- Una frase social: `conversacion.txt`. Su respuesta: `respuestas.txt`.
- Una frase prohibida: `prohibido.txt`. Una grosería: `lenguaje.txt`. Un sinónimo: `palabras.txt`.
- Los límites: variables `ASSISTANT_*` de `application.yaml`.
- Agrega siempre el caso a `casos.txt`.

## Lo que cambió con la revisión del 30 de diciembre de 2026
- **Sigue el hilo sin IA.** «Dame el paso a paso» habla del último texto que leyó la persona. Se guarda solo el nombre
  de ese texto, 10 minutos y en la memoria del servidor; nunca la pregunta (`FollowUp`, `LastShown`).
- **La política de datos solo se ofrece a quien pregunta por sus datos.** Antes, «¿cómo se usa el transporte?» mostraba
  la política en lugar de los pasos del manual.
- **Las preguntas revisadas entran al banco, y su respuesta es la sección del manual**, no una copia: si el manual
  cambia, la respuesta cambia sola.
- **Los años de la iglesia se cuentan cada vez** con el año que la oficina escribió en la historia.
- **El navegador no puede saber quién respondió** (`EvenWait`, `Pace`). La respuesta tiene la misma forma y los mismos
  encabezados. Lo que está listo espera tanto como tardó una de las últimas 60 respuestas de la empresa, así que medir
  muchas veces no ayuda. Cada persona hace una pregunta a la vez, responda quien responda: antes, el aviso de «otra
  pregunta» solo salía si la primera estaba en la empresa. Y cuando la empresa no se puede consultar, el texto es el
  mismo que cuando no hay respuesta. La respuesta de peligro no espera.
- **Quien pide permisos, roles o acceso a otra cuenta recibe la misma negativa** que quien intenta manipularlo, y
  cuenta para la pausa.
- **«¿Eres una persona?» se responde con la verdad**; en las demás preguntas sobre el asistente ya no se dice.
- **Muchas cuentas falsas no vacían la billetera.** Abrir una cuenta es gratis, así que quien la iglesia no ha verificado
  llega a la empresa 3 veces al día, y todos ellos juntos 40. Lo demás se responde igual, sin la empresa. Por encima
  siguen el tope de cada día (20 % del mes) y el del mes.

## Frente a OWASP LLM01 (2025 y 2026)
Revisado el 30 de diciembre de 2026. La protección vive en el servidor: la web y la app solo envían la pregunta y
muestran el texto que vuelve. Cambiarlas o llamar directo al servidor no evita ningún control.

| OWASP LLM01:2026 | Aquí |
| --- | --- |
| 1. Papel y límites en las instrucciones | `reglas.txt`: solo elige un código; lo que escribe la persona es un dato |
| 2. Formato de salida estricto, revisado por código | `{"choice":"T1"}`; otra cosa se descarta (`Written`, `Reply`) |
| 3. Filtro en cada entrada | Solo texto: ni imágenes, ni audio, ni archivos. Denegar por defecto (`Doorkeeper`) |
| 4. Credenciales y cambios fuera del modelo | El modelo no tiene herramientas, claves, datos ni acciones |
| 5. Quitar caracteres invisibles | Al recibir la pregunta y al armar lo que se envía (`Words.visible`) |
| 6. Separar el contenido externo | Textos y pregunta van aparte y marcados; no se lee internet |
| 7. Confirmación humana de acciones | No hay acciones; pasar una pregunta a alguien lo decide la persona |
| 8. Regla de dos | Cumple una de tres: lee texto no confiable, sin datos sensibles y sin cambiar nada |
| 9. Memoria | Solo el nombre del último texto, 10 minutos; el modelo nunca la lee |
| 10. Herramientas de terceros | Ninguna (sin MCP ni complementos) |
| 11. Pruebas de atacantes que conocen la defensa | Casos fijos en cada cambio. **Falta** probar con un modelo real y con alguien de fuera |

Lo peor que puede lograr quien engañe al modelo es que se muestre otro texto que la iglesia ya aprobó.

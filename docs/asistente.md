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
- **La memoria de preguntas no se guarda en la base de datos**, porque la política promete no guardarlas.

## Riesgos que quedan

- El límite por dirección, la memoria y el corte son de cada servidor. Con varios, se multiplican; las pausas,
  los límites por persona y el presupuesto no.
- El costo se calcula con los precios publicados. Hay que poner también un límite en la página de cada empresa.
- Falta probar con preguntas difíciles y un modelo real antes de abrirlo.
- Los avisos del 70 % y el 85 % se ven en el panel; no llegan al celular.

## Cambiar algo

- Una respuesta nueva: `banco.txt` (apunta a un título del manual o trae su propio texto aprobado).
- Una frase prohibida: `prohibido.txt`. Una grosería: `lenguaje.txt`. Un sinónimo: `palabras.txt`.
- Los límites: variables `ASSISTANT_*` de `application.yaml`.
- Agrega siempre el caso a `casos.txt`.

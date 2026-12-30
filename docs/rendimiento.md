# Rendimiento (RNF-PERF-01)

La especificación pide que, con 50 personas a la vez y 5.000 fichas inventadas, el 95 % de las consultas comunes tarde
700 ms o menos, y el radar 1,5 s o menos.

Cómo se mide: `KOINONIA_LOAD=1 ./gradlew :app-service:test --tests '*LoadTest' -i`. Crea los datos en una base temporal,
abre 50 sesiones que no hacen pausas y falla si se pasa del límite. No corre en cada compilación.

| Consulta (p95, en ms) | 30 de diciembre de 2026, antes | Después |
| --- | --- | --- |
| Radar, 2 km | no terminaba | 449 |
| Radar, 5 km | no terminaba | 363 |
| Buscar talentos | no terminaba | 291 |
| Dónde faltan grupos | no terminaba | 199 |
| Las demás | no terminaba | 80 a 205 |

Se midió en un computador de desarrollo.

**En AWS (30 de diciembre de 2026, servidor de 2 GB):** con 50 personas simuladas en las páginas públicas, 500 consultas
sin fallos. El 95 % tardó 182 ms o menos con pausas normales, y 295 ms o menos con 50 consultas en el mismo instante. Falta
medir allá las páginas que piden cuenta, como el radar y los talentos.

## Qué lo causaba
- Cada revisión de un permiso leía el texto completo de todas las versiones de la política. Ahora se guardan 30 segundos
  en memoria (`POLICIES_KEPT`): una política publicada nunca cambia. **Los permisos de las personas no se guardan**: se
  leen cada vez, así que retirar uno tiene efecto al instante.
- El radar, los talentos, los conteos y el planificador preguntaban por cada persona. Ahora preguntan por todas a la vez
  (`givenBy`, `visibleAmong`, `inCommunity`, `inSome`).

## Distancias por las calles
El planificador mide por las calles de Cali, con una red guardada en el servidor (526 KB, 94.283 esquinas): nadie consulta
rutas afuera. Con 50 personas a la vez la mitad de los planes tarda lo mismo que en línea recta (1,9 s) y el 95 %, 3,3 s.

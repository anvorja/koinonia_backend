# Calles de Cali

`calles-cali.bin.gz`: 94.283 esquinas y 115.086 tramos, para saber cuánto se camina hasta una casa.

- **Fuente:** OpenStreetMap, © colaboradores de OpenStreetMap, por las teselas de Protomaps del 25 de diciembre de 2026.
- **Licencia:** ODbL 1.0 (https://www.openstreetmap.org/copyright). Este archivo es una base derivada y se comparte con
  la misma licencia.
- **Zona:** entre 3,27 y 3,56 de latitud y entre -76,62 y -76,42 de longitud. No trae nombres ni direcciones.
- **Cómo se hace:** `python3 scripts/calles.py <mapa.pmtiles> <salida>`. Une las calles que se tocan a menos de 1,5
  metros y deja solo la red que queda conectada (el 98,5 %). Las vías privadas cuentan el doble, para no cruzar unidades
  cerradas.
- **Lo que no sabe:** cuestas, tráfico, semáforos ni seguridad del camino.

# Mapa de barrios y corregimientos de Cali

`areas.txt` tiene un territorio por línea, con seis campos separados por tabulador: código, nombre, tipo, comuna, vecinos y límite en WGS84 (longitud, latitud). El servidor lo lee al arrancar: la base de datos no necesita PostGIS.

| Capa | Fuente | Licencia |
|---|---|---|
| `pdt_dpa_barrios_sectores` (342) | [Barrios de Santiago de Cali](https://datos.cali.gov.co/dataset/servicio-wms-barrios-de-cali) | CC BY |
| `pdt_dpa_corregimientos` (15) | [Corregimientos de Cali](https://datos.cali.gov.co/dataset/servicio-wms-corregimientos-de-cali) | CC BY-SA |

Autor: Alcaldía de Santiago de Cali, Departamento Administrativo de Planeación, IDESC. División del Acuerdo 0636 de 2026. Descargado el 2026-12-29.

**Cambios:** límites simplificados (tolerancia de 6 metros, los vecinos siguen compartiendo borde), convertidos de EPSG:6249 a WGS84 y con cinco decimales. Vecino es el territorio que está a un metro o menos. Los datos de corregimientos adaptados se comparten con la misma licencia CC BY-SA.

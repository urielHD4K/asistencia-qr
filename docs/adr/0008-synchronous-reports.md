# ADR 0008: Reportes síncronos con OpenPDF y Apache POI

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

El profesor descarga reportes en PDF o XLSX de un grupo. Un grupo tiene a lo sumo unos cientos de alumnos y decenas de sesiones por periodo.

## Decisión

Generar el reporte en la misma petición: `PdfReportWriter` (OpenPDF, licencia LGPL/MPL) y `XlsxReportWriter` (Apache POI, licencia Apache 2.0) escriben en memoria, el archivo se sube a `reports/{teacherId}/{ulid}.{ext}` y se devuelve una URL prefirmada GET de 15 minutos. Una regla de ciclo de vida borra `reports/` después de 1 día.

## Consecuencias

- Sin colas ni sondeo de estado; el tiempo esperado es menor a 2 s.
- Apache POI aumenta el tamaño del paquete y el tiempo de inicialización; SnapStart lo amortigua.
- Si los reportes crecieran mucho, habría que pasar a generación asíncrona.

## Alternativas

- **SQS + Lambda trabajadora:** escalable, pero innecesario a este volumen.
- **iText:** licencia AGPL, incompatible con un uso libre del código.
- **Devolver el archivo en la respuesta:** HTTP API limita la respuesta a 10 MB y el binario en base64 complica la integración.

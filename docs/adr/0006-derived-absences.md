# ADR 0006: Ausencias derivadas al leer

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

Cuando una sesión cierra, cada alumno inscrito sin registro debe quedar AUSENTE. La sesión puede cerrar manualmente o por tiempo, y en el segundo caso no hay ninguna petición que dispare el cierre.

## Decisión

No se escriben registros AUSENTE. Una sesión está CERRADA si tiene `closedAt` o si `now >= startedAt + duración`. Al consultar registros, el dashboard o los reportes, `AttendanceCalculator` asigna AUSENTE a cada inscrito sin registro. Solo se escribe un registro cuando el alumno se registra o cuando el profesor corrige un estado (por ejemplo, a JUSTIFICADO).

## Consecuencias

- Sin EventBridge Scheduler, colas ni Lambdas adicionales; menos escrituras.
- La lógica de cálculo es una función pura, fácil de probar con propiedades.
- Un alumno inscrito después de una sesión aparecería AUSENTE en ella; se evita contando solo sesiones iniciadas después de `enrolledAt`.

## Alternativas

- **EventBridge Scheduler al final de cada sesión:** datos materializados, pero más infraestructura, permisos y puntos de falla.
- **Materializar en la primera lectura:** mezcla lectura con escritura y complica la concurrencia.

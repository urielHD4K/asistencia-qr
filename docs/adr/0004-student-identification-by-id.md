# ADR 0004: Alumno sin cuenta, identificado por matrícula

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

Pedir a 40 alumnos que se registren e inicien sesión antes de la primera clase genera fricción y soporte. El profesor ya conoce la matrícula de cada alumno.

## Decisión

El alumno no tiene cuenta. En la Página_Registro escribe su matrícula; la API la valida contra las inscripciones del grupo de la sesión. La página recuerda la última matrícula en `localStorage` del celular para escaneos siguientes.

## Consecuencias

- Registro en segundos y sin costo por usuario activo en Cognito.
- Un alumno presente podría intentar registrar a un compañero ausente. Se mitiga con el QR rotativo (ADR 0003), el candado de una matrícula por dispositivo y sesión (ADR 0010) y la corrección manual del profesor.
- El endpoint público necesita protección propia: rate limit por dispositivo con un techo por IP (ADR 0011) y throttling de API Gateway.

## Alternativas

- **Alumnos en Cognito:** identidad fuerte, pero mucha fricción y más superficie de datos personales.
- **Enlace mágico por correo:** depende de que el alumno tenga el correo en el celular y agrega envío de correos.

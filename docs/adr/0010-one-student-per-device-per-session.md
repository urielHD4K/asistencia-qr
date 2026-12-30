# ADR 0010: Una matrícula por dispositivo y sesión

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

Con el alumno identificado solo por matrícula (ADR 0004), un alumno presente puede registrar desde su celular su matrícula y después las de compañeros ausentes. El QR rotativo (ADR 0003) no lo impide porque el alumno sí está en el salón.

## Decisión

La Página_Registro genera un UUID v4 con `crypto.randomUUID()` la primera vez que se abre en un navegador y lo guarda en `localStorage` (`aqr.deviceId`). Cada registro lo envía como `deviceId`. La API guarda, en la misma transacción que el registro de asistencia, un ítem `SESSION#{sid} / DEVICE#{sha256(deviceId)}` con condición `attribute_not_exists`. Si el dispositivo ya registró otra matrícula en esa sesión, responde 409 `DEVICE_ALREADY_USED` e incrementa `blockedAttempts` en la sesión, valor que el profesor ve en la pantalla del QR y en la lista de asistencia. El ítem expira por TTL un día después de la sesión. La matrícula no se vincula a un dispositivo de forma permanente.

## Consecuencias

- Registrar a un compañero requiere abrir otra ventana de incógnito u otro navegador por cada uno, dentro de los 30 s de vigencia del QR. Es un disuasivo, no una garantía.
- El profesor detecta intentos en tiempo real gracias al contador.
- Cambiar o formatear el celular no bloquea a nadie y no requiere soporte.
- Se usa `localStorage` y no una cookie porque la API vive en otro dominio (`execute-api`) y los navegadores bloquean cookies de terceros.
- Solo se guarda el hash del identificador y se borra al día siguiente.

## Alternativas

- **Vincular la matrícula a su primer dispositivo:** más estricto, pero bloquea al cambiar de celular o borrar datos y exige una función de restablecimiento para el profesor.
- **Huella digital del navegador (fingerprinting):** más difícil de evadir, pero invasiva para la privacidad e imprecisa entre dispositivos iguales.
- **Cookie HttpOnly sirviendo la API detrás de CloudFront:** misma facilidad de borrado que `localStorage` con más configuración.

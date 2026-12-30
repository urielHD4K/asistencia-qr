# ADR 0011: Límite de intentos por dispositivo con techo por IP

- Estado: Aceptado
- Fecha: 2026-12-30

## Contexto

La primera versión del requisito 6.9 limitaba el registro a 10 intentos por minuto por IP. En una escuela, todos los celulares conectados a la red Wi-Fi salen a internet por la misma IP pública (NAT), así que un grupo de 40 alumnos escaneando a la vez agotaría el cupo en segundos y el resto recibiría 429.

## Decisión

El límite principal es por Id_Dispositivo (ADR 0010): 10 intentos por minuto. Se mantiene un techo por IP de 300 intentos por minuto que frena el abuso masivo desde una sola red sin afectar a un salón real. Ambos valores son configurables (`app.rate-limit.per-device-per-minute` y `app.rate-limit.per-ip-per-minute`). Se guardan solo hashes SHA-256 en `RATE#DEV#{hash}` y `RATE#IP#{hash}`, con el mismo TTL de 2 minutos. El dispositivo se evalúa primero; si ya superó su límite, no consume cupo de la IP. `GET /public/sessions` no tiene límite propio en la API; lo cubre el throttling de API Gateway.

## Consecuencias

- Una clase completa detrás de NAT puede registrarse sin errores (probado con 100 alumnos desde la misma IP).
- Un atacante puede generar un Id_Dispositivo nuevo en cada petición; el techo por IP y el throttling de API Gateway (requisito 13.4) acotan ese caso.

## Alternativas descartadas

- Solo límite por IP más alto: no frena a un dispositivo que prueba matrículas en bucle.
- Solo límite por dispositivo: el `deviceId` lo controla el cliente y no tendría tope.

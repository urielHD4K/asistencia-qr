# ADR 0005: Autorizador JWT de API Gateway con Cognito

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

Los endpoints del profesor requieren autenticación con Cognito. La validación puede hacerse en API Gateway o dentro de la aplicación con Spring Security OAuth2 Resource Server.

## Decisión

Usar el autorizador JWT nativo de HTTP API configurado con el issuer y el client id del User Pool. Las rutas `/api/v1/public/**` no llevan autorizador. La Lambda obtiene el `sub` del profesor de `requestContext.authorizer.jwt.claims`. En el perfil `local`, un filtro toma el `sub` de la cabecera `X-Debug-User`; este filtro no existe fuera de ese perfil.

## Consecuencias

- Las peticiones sin token se rechazan sin invocar la Lambda: menos costo y menos superficie.
- La aplicación no descarga JWKS ni depende de Spring Security, lo que reduce el arranque.
- La autenticación local no es idéntica a la de AWS; se compensa con una prueba de humo después del despliegue.

## Alternativas

- **Spring Security Resource Server:** portable y probable en local, pero cada petición inválida invoca y cobra la Lambda.
- **Autorizador Lambda propio:** innecesario para validar JWT estándar.

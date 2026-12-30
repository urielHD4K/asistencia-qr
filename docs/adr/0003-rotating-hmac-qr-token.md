# ADR 0003: Token QR rotativo firmado con HMAC

- Estado: Aceptado
- Fecha: 2026-12-29

## Contexto

Un QR estático que dura toda la clase se puede fotografiar y reenviar por mensajería, lo que permite registrar asistencia sin estar presente. Se descartó la geolocalización por fricción y privacidad.

## Decisión

El QR contiene la URL `https://{cloudfront}/r?t={token}`, donde `token = base64url(payload) + "." + base64url(HMAC-SHA256(payload))`. El payload incluye versión, `sessionId`, `groupId`, inicio de sesión y expiración a 30 s. El frontend del profesor pide un token nuevo cada 25 s. La clave de 256 bits vive en Parameter Store como SecureString (`/asistenciaqr/{env}/qr-signing-key`). La verificación compara firmas en tiempo constante y no consulta la base de datos.

## Consecuencias

- Una foto reenviada deja de servir en menos de 30 s, lo que obliga a estar en el salón o a coordinar en tiempo real.
- La verificación no tiene estado y no cuesta lecturas.
- No se puede revocar un token individual antes de su expiración; el cierre de la sesión sí invalida todos, porque el registro también verifica el estado de la sesión.
- Rotar la clave invalida los tokens vigentes (impacto máximo de 30 s).
- Por sí solo no evita que un alumno presente registre a otro con su matrícula; ese caso lo cubre el candado por dispositivo (ADR 0010).

## Alternativas

- **Token aleatorio guardado en DynamoDB:** revocable, pero cuesta una lectura por escaneo y una escritura cada 25 s.
- **JWT con firma asimétrica:** innecesario porque firma y verifica el mismo servicio.
- **Geolocalización:** más fricción, permisos del navegador y datos personales adicionales.

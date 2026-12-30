# Requirements Document

## Introduction

AsistenciaQR es un sistema serverless de control de asistencia para clases presenciales. El profesor administra sus grupos y alumnos, inicia una sesión de clase que muestra un código QR rotativo, y los alumnos registran su asistencia escaneando el código desde su celular e ingresando su matrícula. El profesor consulta porcentajes de asistencia en un dashboard y descarga reportes en PDF o Excel.

El sistema es un proyecto de portafolio: debe desplegarse en AWS con costo cercano a $0 USD, seguir buenas prácticas de seguridad y arquitectura por capas, y poder ejecutarse completamente en local. La documentación está en español; el código, los nombres y los commits, en inglés.

Decisiones tomadas en la fase de aclaración:

- El alumno no tiene cuenta; se identifica con su matrícula, validada contra los alumnos del grupo.
- El QR es rotativo: contiene un token firmado que se renueva cada 30 segundos dentro de una sesión de clase de duración configurable.
- No hay geolocalización. Cada navegador (identificado por un Id_Dispositivo en `localStorage`) puede registrar una sola matrícula por sesión; la matrícula no queda vinculada a un dispositivo de forma permanente.
- Existe un único rol de usuario autenticado: Profesor.
- El frontend se construye con React + Vite.
- Hay dos ambientes (`dev` y `prod`) en una sola región (us-east-1), con el dominio por defecto de CloudFront.

## Glossary

- **Sistema**: el conjunto completo de AsistenciaQR (Frontend, API, almacenamiento e infraestructura).
- **API**: el backend Java 21 + Spring Boot 3 ejecutado en AWS Lambda detrás de API Gateway HTTP API.
- **Frontend**: la aplicación web React + Vite alojada en S3 y distribuida por CloudFront.
- **Servicio_Autenticación**: Amazon Cognito User Pool que gestiona el registro e inicio de sesión de profesores.
- **Almacén_Archivos**: bucket privado de S3 para archivos CSV cargados y reportes generados.
- **Infraestructura**: la plantilla AWS SAM y los recursos que despliega.
- **Pipeline_CI**: los workflows de GitHub Actions del repositorio.
- **Profesor**: usuario autenticado mediante el Servicio_Autenticación, dueño de sus grupos.
- **Alumno**: persona inscrita en uno o más grupos, identificada por su matrícula; no tiene cuenta.
- **Matrícula**: identificador alfanumérico único del alumno dentro del Sistema (4 a 20 caracteres, letras y dígitos).
- **Grupo**: conjunto de alumnos asociado a una materia y a un único Profesor.
- **Sesión_Clase**: periodo durante el cual un grupo acepta registros de asistencia; tiene hora de inicio, duración y umbral de retardo.
- **Duración_Sesión**: minutos que una Sesión_Clase acepta registros; configurable de 1 a 30, 5 por defecto.
- **Umbral_Retardo**: minutos desde el inicio de la Sesión_Clase a partir de los cuales un registro se marca como Retardo; debe ser menor que la Duración_Sesión.
- **Token_QR**: valor firmado contenido en el código QR que identifica la Sesión_Clase y tiene una vigencia de 30 segundos.
- **Registro_Asistencia**: estado de un Alumno en una Sesión_Clase: PRESENTE, RETARDO, AUSENTE o JUSTIFICADO.
- **Porcentaje_Asistencia**: (sesiones con estado PRESENTE, RETARDO o JUSTIFICADO) ÷ (sesiones cerradas del grupo iniciadas después de la inscripción del alumno) × 100, redondeado a un decimal.
- **Id_Dispositivo**: UUID v4 aleatorio que el Frontend genera la primera vez que se abre la Página_Registro en un navegador y guarda en `localStorage`; la API solo almacena su hash SHA-256.
- **Intento_Bloqueado**: intento de registro rechazado porque el Id_Dispositivo ya registró otra matrícula en la misma Sesión_Clase.
- **Página_Registro**: vista pública del Frontend que abre el QR, donde el alumno ingresa su matrícula.
- **Error_Estándar**: respuesta de error JSON con los campos `timestamp`, `status`, `error`, `code`, `message`, `path` y, cuando aplica, `fieldErrors`.

## Requirements

### Requirement 1: Registro e inicio de sesión del profesor

**User Story:** Como profesor, quiero registrarme e iniciar sesión, para que solo yo pueda administrar mis grupos y ver su asistencia.

#### Acceptance Criteria

1. WHEN un visitante envía el formulario de registro con nombre, correo y contraseña válidos, THE Servicio_Autenticación SHALL crear la cuenta del Profesor y enviar un código de verificación al correo.
2. THE Servicio_Autenticación SHALL exigir contraseñas de al menos 8 caracteres con mayúscula, minúscula y dígito.
3. WHEN un Profesor ingresa el código de verificación correcto, THE Servicio_Autenticación SHALL activar la cuenta.
4. WHEN un Profesor con cuenta activa inicia sesión con credenciales correctas, THE Frontend SHALL obtener los tokens del Servicio_Autenticación y mostrar la lista de grupos del Profesor.
5. IF un Profesor inicia sesión con credenciales incorrectas, THEN THE Frontend SHALL mostrar un mensaje genérico que no revele si el correo existe.
6. IF una petición a un endpoint protegido de la API no incluye un token válido y vigente del Servicio_Autenticación, THEN THE API SHALL responder 401 con un Error_Estándar.
7. WHEN un Profesor cierra sesión, THE Frontend SHALL eliminar los tokens almacenados y mostrar la pantalla de inicio de sesión.

### Requirement 2: Gestión de grupos

**User Story:** Como profesor, quiero crear, editar, consultar y eliminar grupos, para organizar a mis alumnos por materia.

#### Acceptance Criteria

1. WHEN un Profesor envía un grupo con nombre (3 a 80 caracteres), materia (3 a 80 caracteres) y periodo (formato `AAAA-N`), THE API SHALL crear el Grupo asociado al Profesor y responder 201 con el grupo creado.
2. WHEN un Profesor solicita sus grupos, THE API SHALL devolver únicamente los grupos cuyo dueño es ese Profesor.
3. WHEN un Profesor actualiza el nombre, la materia o el periodo de un Grupo propio con datos válidos, THE API SHALL guardar los cambios y responder 200 con el grupo actualizado.
4. WHEN un Profesor elimina un Grupo propio, THE API SHALL eliminar el Grupo, sus inscripciones, sus sesiones y sus registros de asistencia, y responder 204.
5. IF un Profesor intenta consultar, modificar o eliminar un Grupo de otro Profesor, THEN THE API SHALL responder 404 con un Error_Estándar.
6. IF un Profesor intenta crear un Grupo con el mismo nombre y periodo que otro Grupo propio, THEN THE API SHALL responder 409 con un Error_Estándar.

### Requirement 3: Alta individual de alumnos

**User Story:** Como profesor, quiero dar de alta alumnos uno por uno en un grupo, para corregir o completar la lista.

#### Acceptance Criteria

1. WHEN un Profesor agrega a un Grupo propio un alumno con matrícula válida, nombre (2 a 120 caracteres) y correo con formato válido, THE API SHALL inscribir al Alumno en el Grupo y responder 201.
2. WHEN un Profesor agrega una matrícula que ya existe en el Sistema, THE API SHALL inscribir al Alumno existente en el Grupo sin duplicar sus datos.
3. IF un Profesor agrega a un Grupo una matrícula ya inscrita en ese Grupo, THEN THE API SHALL responder 409 con un Error_Estándar.
4. WHEN un Profesor solicita los alumnos de un Grupo propio, THE API SHALL devolver la lista de alumnos inscritos ordenada por nombre.
5. WHEN un Profesor da de baja a un Alumno de un Grupo propio, THE API SHALL eliminar la inscripción, conservar los registros de asistencia históricos y responder 204.
6. THE Sistema SHALL permitir que un Alumno esté inscrito en varios grupos de distintos profesores.

### Requirement 4: Carga masiva de alumnos por CSV

**User Story:** Como profesor, quiero subir un archivo CSV con mis alumnos, para no capturarlos uno por uno.

#### Acceptance Criteria

1. WHEN un Profesor solicita subir un CSV a un Grupo propio, THE API SHALL devolver una URL prefirmada de S3 para carga, válida por 5 minutos y limitada a archivos de hasta 1 MB.
2. WHEN un Profesor confirma la carga de un CSV con encabezado `matricula,nombre,correo` codificado en UTF-8, THE API SHALL procesar cada fila e inscribir en el Grupo a los alumnos válidos.
3. WHEN la API termina de procesar un CSV, THE API SHALL responder con el número de filas inscritas, el número de filas rechazadas y, por cada fila rechazada, su número de línea y el motivo.
4. IF una fila del CSV tiene una matrícula, nombre o correo inválido, o repite una matrícula ya inscrita en el Grupo o en el mismo archivo, THEN THE API SHALL rechazar esa fila y continuar con las demás.
5. IF el CSV tiene más de 500 filas de datos o un encabezado distinto de `matricula,nombre,correo`, THEN THE API SHALL rechazar el archivo completo sin inscribir alumnos y responder 400 con un Error_Estándar.
6. WHEN la API termina de procesar un CSV, THE API SHALL eliminar el archivo del Almacén_Archivos.

### Requirement 5: Inicio y cierre de la sesión de clase con QR rotativo

**User Story:** Como profesor, quiero iniciar la clase y proyectar un código QR que cambia constantemente, para que solo los alumnos presentes registren su asistencia.

#### Acceptance Criteria

1. WHEN un Profesor inicia una Sesión_Clase en un Grupo propio indicando una Duración_Sesión y un Umbral_Retardo válidos, THE API SHALL crear la Sesión_Clase con estado ABIERTA y responder 201.
2. WHERE el Profesor no indica Duración_Sesión ni Umbral_Retardo, THE API SHALL usar 5 minutos de duración y 3 minutos de umbral.
3. IF un Profesor inicia una Sesión_Clase con Duración_Sesión fuera de 1 a 30 minutos o con Umbral_Retardo mayor o igual que la Duración_Sesión, THEN THE API SHALL responder 400 con un Error_Estándar.
4. IF un Profesor inicia una Sesión_Clase en un Grupo que ya tiene una Sesión_Clase ABIERTA, THEN THE API SHALL responder 409 con un Error_Estándar.
5. WHILE una Sesión_Clase está ABIERTA, THE API SHALL emitir a petición del Profesor un Token_QR firmado con HMAC-SHA256 que incluye el identificador de la sesión y su hora de expiración, con vigencia de 30 segundos.
6. WHILE una Sesión_Clase está ABIERTA, THE Frontend SHALL mostrar el QR con la URL de la Página_Registro y el Token_QR, renovarlo cada 25 segundos y mostrar el tiempo restante de la sesión, el número de asistentes registrados y el número de Intento_Bloqueado.
7. WHEN transcurre la Duración_Sesión desde el inicio, THE Sistema SHALL considerar la Sesión_Clase CERRADA.
8. WHEN un Profesor cierra manualmente una Sesión_Clase ABIERTA, THE API SHALL cambiar su estado a CERRADA.
9. WHEN una Sesión_Clase queda CERRADA, THE Sistema SHALL asignar estado AUSENTE a cada Alumno inscrito sin registro en esa sesión.

### Requirement 6: Registro de asistencia por el alumno

**User Story:** Como alumno, quiero escanear el QR con mi celular e ingresar mi matrícula, para que mi asistencia quede registrada sin crear una cuenta.

#### Acceptance Criteria

1. WHEN un Alumno abre la URL del QR, THE Frontend SHALL mostrar la Página_Registro con el nombre del Grupo y un campo para la matrícula, adaptada a pantallas de 360 px de ancho o más.
2. WHEN un Alumno envía una matrícula inscrita en el Grupo junto con un Token_QR con firma válida y vigente de una Sesión_Clase ABIERTA, THE API SHALL guardar el Registro_Asistencia con estado PRESENTE y la hora del servidor.
3. WHEN un Alumno se registra después del Umbral_Retardo de la Sesión_Clase, THE API SHALL guardar el Registro_Asistencia con estado RETARDO.
4. WHEN la API guarda un Registro_Asistencia, THE Frontend SHALL mostrar al Alumno una confirmación con su nombre, el estado y la hora del registro.
5. IF el Token_QR tiene firma inválida, está vencido o pertenece a una Sesión_Clase CERRADA, THEN THE API SHALL rechazar el registro y responder 410 con un Error_Estándar que indique que el código venció.
6. IF la matrícula no está inscrita en el Grupo de la Sesión_Clase, THEN THE API SHALL rechazar el registro y responder 404 con un Error_Estándar.
7. IF la matrícula ya tiene un Registro_Asistencia en la Sesión_Clase, THEN THE API SHALL conservar el registro original y responder 409 con un Error_Estándar.
8. WHEN dos peticiones concurrentes registran la misma matrícula en la misma Sesión_Clase, THE API SHALL guardar exactamente un Registro_Asistencia mediante una escritura condicional.
9. IF un mismo Id_Dispositivo envía más de 10 intentos de registro por minuto, o una misma dirección IP más de 300, THEN THE API SHALL responder 429 con un Error_Estándar.
10. WHEN un Alumno abre la Página_Registro en un navegador sin Id_Dispositivo, THE Frontend SHALL generar un Id_Dispositivo y guardarlo en `localStorage`.
11. WHEN un Alumno envía su matrícula, THE Frontend SHALL incluir el Id_Dispositivo en la petición de registro.
12. IF una petición de registro no incluye un Id_Dispositivo con formato UUID v4, THEN THE API SHALL responder 400 con un Error_Estándar.
13. IF el Id_Dispositivo ya registró una matrícula distinta en la misma Sesión_Clase, THEN THE API SHALL rechazar el registro, contar un Intento_Bloqueado en la Sesión_Clase y responder 409 con un Error_Estándar de código `DEVICE_ALREADY_USED`.
14. WHEN dos peticiones concurrentes con el mismo Id_Dispositivo y matrículas distintas llegan a la misma Sesión_Clase, THE API SHALL guardar como máximo un Registro_Asistencia mediante una escritura transaccional condicional.
15. THE API SHALL permitir que un mismo Id_Dispositivo registre una matrícula en cada Sesión_Clase distinta.

### Requirement 7: Corrección manual de asistencia

**User Story:** Como profesor, quiero corregir el estado de asistencia de un alumno, para justificar faltas o arreglar errores.

#### Acceptance Criteria

1. WHEN un Profesor solicita los registros de una Sesión_Clase de un Grupo propio, THE API SHALL devolver cada Alumno inscrito con su estado y hora de registro, y el número de Intento_Bloqueado de la sesión.
2. WHEN un Profesor cambia el estado de un Registro_Asistencia de un Grupo propio a PRESENTE, RETARDO, AUSENTE o JUSTIFICADO, THE API SHALL guardar el nuevo estado, la fecha de modificación y una marca de corrección manual.
3. IF un Profesor envía un estado distinto de PRESENTE, RETARDO, AUSENTE o JUSTIFICADO, THEN THE API SHALL responder 400 con un Error_Estándar.
4. WHEN un Profesor solicita el historial de sesiones de un Grupo propio, THE API SHALL devolver las sesiones ordenadas de la más reciente a la más antigua, paginadas de 20 en 20.

### Requirement 8: Dashboard de asistencia

**User Story:** Como profesor, quiero ver porcentajes de asistencia por alumno y por grupo, para detectar a quienes están en riesgo.

#### Acceptance Criteria

1. WHEN un Profesor abre el dashboard de un Grupo propio, THE API SHALL devolver el Porcentaje_Asistencia del Grupo, el número de sesiones cerradas y, por cada Alumno, su Porcentaje_Asistencia y sus totales por estado.
2. THE API SHALL calcular el Porcentaje_Asistencia del Grupo como el promedio de los Porcentaje_Asistencia de sus alumnos inscritos.
3. WHERE el Profesor indica un rango de fechas, THE API SHALL calcular los porcentajes solo con las sesiones cerradas dentro del rango.
4. IF un Grupo no tiene sesiones cerradas, THEN THE API SHALL devolver los porcentajes como nulos.
5. IF la API devuelve porcentajes nulos para un Grupo, THEN THE Frontend SHALL mostrar el mensaje "Sin sesiones registradas".
6. THE Frontend SHALL resaltar a los alumnos con Porcentaje_Asistencia menor a 80%.
7. THE Frontend SHALL mostrar una gráfica de barras con el Porcentaje_Asistencia de cada Alumno.
8. WHEN un Profesor abre la vista general, THE Frontend SHALL mostrar el Porcentaje_Asistencia de cada uno de sus grupos.

### Requirement 9: Reportes en PDF y Excel

**User Story:** Como profesor, quiero descargar un reporte de asistencia, para entregarlo a la institución o archivarlo.

#### Acceptance Criteria

1. WHEN un Profesor solicita un reporte de un Grupo propio en formato PDF o XLSX con un rango de fechas opcional, THE API SHALL generar el archivo, guardarlo en el Almacén_Archivos y devolver una URL prefirmada de descarga válida por 15 minutos.
2. THE API SHALL incluir en cada reporte el nombre del Grupo, la materia, el periodo, el rango de fechas, la fecha de generación, una fila por Alumno con matrícula, nombre, totales por estado y Porcentaje_Asistencia, y el Porcentaje_Asistencia del Grupo.
3. WHERE el formato es XLSX, THE API SHALL incluir además una hoja con el estado de cada Alumno en cada sesión.
4. IF el Profesor solicita un formato distinto de PDF o XLSX o un rango con fecha inicial posterior a la final, THEN THE API SHALL responder 400 con un Error_Estándar.
5. THE Infraestructura SHALL configurar una regla de ciclo de vida que elimine los reportes del Almacén_Archivos un día después de su creación.

### Requirement 10: Validación y formato de errores de la API

**User Story:** Como desarrollador del frontend, quiero errores consistentes, para mostrarlos al usuario de forma uniforme.

#### Acceptance Criteria

1. THE API SHALL validar cada cuerpo de petición, parámetro de ruta y parámetro de consulta con Jakarta Validation antes de ejecutar la lógica de negocio.
2. IF una petición no cumple las validaciones, THEN THE API SHALL responder 400 con un Error_Estándar que incluya en `fieldErrors` cada campo inválido y su motivo.
3. IF ocurre un error no controlado, THEN THE API SHALL responder 500 con un Error_Estándar con un mensaje genérico, sin trazas de pila ni detalles internos.
4. THE API SHALL documentar todos sus endpoints, esquemas y códigos de error en `docs/api/openapi.yaml` con formato OpenAPI 3.

### Requirement 11: Privacidad de datos personales

**User Story:** Como alumno, quiero saber qué datos se guardan y poder solicitar su eliminación, para proteger mi información personal.

#### Acceptance Criteria

1. THE Frontend SHALL mostrar en la Página_Registro y en el registro de profesores un enlace a un aviso de privacidad que describa los datos recabados, su finalidad y cómo solicitar su eliminación.
2. WHEN un Profesor elimina a un Alumno de forma definitiva, THE API SHALL anonimizar el nombre y el correo del Alumno en todos sus registros y responder 204.
3. THE API SHALL omitir de los logs nombres, correos, matrículas completas, tokens e Id_Dispositivo.
4. THE API SHALL almacenar únicamente el hash SHA-256 del Id_Dispositivo y eliminarlo automáticamente 1 día después del fin de la Sesión_Clase.

### Requirement 12: Seguridad (no funcional)

**User Story:** Como dueño del proyecto, quiero que el sistema siga buenas prácticas de seguridad, para que sea confiable y demuestre criterio profesional.

#### Acceptance Criteria

1. THE Infraestructura SHALL otorgar a la función Lambda solo los permisos de IAM sobre la tabla de DynamoDB, los prefijos de S3 y los parámetros que usa, sin comodines de acción ni de recurso.
2. THE Sistema SHALL almacenar la clave de firma de los Token_QR en AWS Systems Manager Parameter Store como SecureString y nunca en el código ni en el repositorio.
3. THE API SHALL aceptar peticiones CORS solo del dominio de CloudFront del ambiente y de `http://localhost:5173` en desarrollo local.
4. THE Infraestructura SHALL bloquear el acceso público a los buckets de S3 y servir el Frontend mediante CloudFront con Origin Access Control.
5. THE Sistema SHALL usar HTTPS en todas las comunicaciones entre el navegador, CloudFront y API Gateway.
6. THE Infraestructura SHALL cifrar en reposo la tabla de DynamoDB y los buckets de S3.
7. THE Pipeline_CI SHALL fallar si detecta secretos en el repositorio o dependencias con vulnerabilidades de severidad alta o crítica.

### Requirement 13: Costo (no funcional)

**User Story:** Como dueño del proyecto, quiero que la demo pública cueste casi $0, para mantenerla en línea sin riesgo económico.

#### Acceptance Criteria

1. THE Infraestructura SHALL crear un AWS Budget mensual de 1 USD que notifique por correo al alcanzar el 80% y el 100% del monto.
2. THE Infraestructura SHALL usar DynamoDB en modo bajo demanda, Lambda con arquitectura arm64 y API Gateway HTTP API.
3. THE Infraestructura SHALL fijar la retención de los grupos de logs de CloudWatch en 7 días.
4. THE Infraestructura SHALL limitar API Gateway a 20 peticiones por segundo con ráfagas de 50.
5. THE Sistema SHALL documentar en el README el costo mensual estimado y los pasos para destruir todos los recursos con un script de `scripts/`.

### Requirement 14: Rendimiento (no funcional)

**User Story:** Como profesor, quiero que el registro sea rápido aunque toda la clase escanee a la vez, para no perder tiempo de clase.

#### Acceptance Criteria

1. THE API SHALL atender 100 registros de asistencia concurrentes en una misma Sesión_Clase sin errores 5xx.
2. WHILE la función Lambda está caliente, THE API SHALL responder el registro de asistencia con latencia p95 menor a 1 segundo.
3. WHEN la función Lambda arranca en frío, THE API SHALL responder en menos de 3 segundos usando SnapStart.
4. THE Frontend SHALL cargar la Página_Registro en menos de 2 segundos en una conexión 4G.

### Requirement 15: Observabilidad (no funcional)

**User Story:** Como dueño del proyecto, quiero logs estructurados, para diagnosticar fallas en producción.

#### Acceptance Criteria

1. THE API SHALL escribir logs en formato JSON en CloudWatch con los campos `timestamp`, `level`, `logger`, `message`, `requestId` y `path`.
2. WHEN la API responde con un error 5xx, THE API SHALL registrar un log de nivel ERROR con el `requestId` y el tipo de excepción.
3. THE Infraestructura SHALL crear una alarma de CloudWatch que notifique por correo cuando la función Lambda tenga más de 5 errores en 5 minutos.

### Requirement 16: Desarrollo local, calidad de código y CI (no funcional)

**User Story:** Como desarrollador, quiero ejecutar y probar todo en local y tener CI automático, para mantener la calidad del proyecto.

#### Acceptance Criteria

1. THE Sistema SHALL poder ejecutarse en local con `docker compose up` usando DynamoDB Local y un emulador de S3, con autenticación simulada mediante un perfil `local`.
2. THE Sistema SHALL organizar el backend en las capas `config`, `controller`, `service`, `repository`, `mapper`, `domain`, `dto`, `exception` y `util`, donde los controllers solo llaman a services y solo repository accede a DynamoDB.
3. THE Pipeline_CI SHALL compilar con Maven, ejecutar las pruebas JUnit 5 y Mockito, y verificar el formato con Spotless y el análisis estático con Checkstyle en cada push y pull request.
4. IF la cobertura de pruebas de los paquetes `service` y `util` es menor a 80%, THEN THE Pipeline_CI SHALL fallar el build.
5. THE Sistema SHALL incluir un ADR en `docs/adr/` por cada decisión importante de arquitectura.
6. THE Sistema SHALL incluir un README en español con descripción, diagrama de arquitectura, tecnologías, capturas o GIF, enlace a la demo, ejecución local, despliegue, costos estimados y aprendizajes.
7. THE Infraestructura SHALL desplegarse con AWS SAM con archivos de parámetros separados para los ambientes `dev` y `prod`.

# Turnero Médico

[![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/17/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![OpenAPI](https://img.shields.io/badge/OpenAPI-3.1-6BA539?logo=openapiinitiative&logoColor=white)](http://localhost:8080/v3/api-docs)

API REST para administrar autenticación, profesionales, pacientes y turnos médicos desde una única fuente de información.

> **Estado:** proyecto en desarrollo activo. Los contratos documentados a continuación corresponden a los endpoints disponibles actualmente.

## Contenido

- [Visión general](#visión-general)
- [API disponible](#api-disponible)
- [Inicio rápido](#inicio-rápido)
- [Documentación interactiva](#documentación-interactiva)
- [Seguridad y permisos](#seguridad-y-permisos)
- [Pruebas](#pruebas)
- [Arquitectura y tecnologías](#arquitectura-y-tecnologías)
- [Estructura del proyecto](#estructura-del-proyecto)
- [Roadmap](#roadmap)

## Visión general

Turnero Médico digitaliza el circuito principal de un consultorio y centraliza la información utilizada por pacientes, profesionales y administradores.

El backend está construido con Spring Boot y expone contratos HTTP/JSON. La persistencia utiliza MySQL en ejecución normal y H2 para las pruebas de integración.

```text
Cliente HTTP
    ↓
Controllers (Spring MVC)
    ↓
Services
    ↓
Repositories (Spring Data JPA)
    ↓
MySQL / H2
```

## API disponible

URL base local: `http://localhost:8080`

| Método | Endpoint | Descripción | Entrada principal | Respuestas |
| --- | --- | --- | --- | --- |
| `POST` | `/api/auth/register` | Registra un paciente con BCrypt. | Datos de PacienteCreateRequest | `201`, `400`, `409` |
| `POST` | `/api/auth/login` | Autentica y emite un JWT para un usuario activo: en el cuerpo y en la cookie HttpOnly `turnera_sesion`. | `email`, `password` | `200`, `400`, `401` |
| `GET` | `/api/auth/me` | Devuelve el usuario de la sesión actual, sin el token, y los segundos que le quedan. | Cookie de sesión o Bearer | `200` con `SesionResponse`, `401` |
| `POST` | `/api/auth/logout` | Borra la cookie de sesión. | Con cookie: header `X-XSRF-TOKEN` | `204`, `403` |
| `GET` | `/api/doctores` | Lista médicos activos y permite combinar filtros. | Query opcional: `especialidadId`, `nombre` | `200`, `400` |
| `POST` | `/api/pacientes` | Registra un paciente con rol `PACIENTE`. | Datos personales, contacto y cobertura | `201`, `400`, `409` |
| `POST` | `/api/admin/especialidades` | Crea una especialidad. Requiere `ADMIN`. | Nombre y descripción | `201`, `400`, `401`, `403`, `409` |
| `POST` | `/api/admin/doctores` | Crea un médico asociado a una especialidad. Requiere `ADMIN`. DNI de 7 u 8 dígitos y teléfono opcional de 6 a 20 dígitos, como en el registro de pacientes. | Datos personales, matrícula y especialidad | `201`, `400`, `401`, `403`, `404`, `409` |
| `PUT` | `/api/admin/doctores/{id}` | Edita un médico (no DNI, email ni contraseña). Requiere `ADMIN`. | Nombre, apellido, teléfono, matrícula, especialidad, foto y descripción | `200`, `400`, `401`, `403`, `404`, `409` |
| `DELETE` | `/api/admin/doctores/{id}` | Baja lógica (`activo = false`): no aparece en la búsqueda ni en la disponibilidad y no puede iniciar sesión. Sus turnos que todavía no empezaron pasan a `CANCELADO_MEDICO`. Requiere `ADMIN`. | Sin cuerpo | `204`, `401`, `403`, `404` |
| `PUT` | `/api/admin/especialidades/{id}` | Edita nombre y descripción. Requiere `ADMIN`. | Nombre y descripción | `200`, `400`, `401`, `403`, `404`, `409` |
| `DELETE` | `/api/admin/especialidades/{id}` | Borra la especialidad; `409` si tiene médicos asignados, aunque estén dados de baja. Requiere `ADMIN`. | Sin cuerpo | `204`, `401`, `403`, `404`, `409` |
| `PUT` | `/api/pacientes/{id}` | Edita los datos del paciente (no DNI, email ni contraseña). El propio paciente o `ADMIN`. | Nombre, apellido, teléfono, fecha de nacimiento y cobertura | `200`, `400`, `401`, `403`, `404`, `409` |
| `DELETE` | `/api/pacientes/{id}` | Baja lógica del paciente: ya no puede iniciar sesión. Sus turnos que todavía no empezaron pasan a `CANCELADO_PACIENTE` y esos horarios quedan libres. El propio paciente o `ADMIN`. | Sin cuerpo | `204`, `401`, `403`, `404` |
| `PUT` | `/api/admin/doctores/{id}/horarios` | Reemplaza la agenda completa del médico. Requiere `ADMIN`. | Lista de franjas | `200`, `400`, `401`, `403`, `404` |
| `GET` | `/api/especialidades` | Consulta el catálogo público. | Sin cuerpo | `200` con `List<EspecialidadResponse>` |
| `GET` | `/api/turnos/disponibles` | Calcula slots desde la agenda y excluye reservas activas. | Query opcional: `doctorId`, `fecha` (`YYYY-MM-DD`) | `200` con `List<TurnoDisponibleResponse>`, `400`, `500` |
| `GET` | `/api/turnos` | Busca turnos con filtros y paginación. PACIENTE ve solo los suyos y MEDICO solo su agenda. | Query opcional: `pacienteId`, `doctorId`, `estado`, `fechaDesde`, `fechaHasta`, `page`, `size`, `sort` | `200` con `Page<TurnoResponse>`, `400`, `401`, `403`, `500` |
| `POST` | `/api/turnos/reservar` | Reserva para el paciente autenticado. | Doctor y horario | `201`, `400`, `401`, `403`, `404`, `409`, `500` |
| `POST` | `/api/turnos/sobreturno` | Crea un sobreturno en una agenda autorizada. | Paciente, doctor, horario y justificación | `201`, `400`, `401`, `403`, `404`, `409`, `500` |
| `PATCH` | `/api/turnos/{turnoId}/estado` | Cambia el estado con autorización e historial. | Estado destino y motivo opcional/obligatorio según transición | `200`, `400`, `401`, `403`, `404`, `409`, `500` |
| `GET` | `/api/carrito` | Lista carritos. PACIENTE recibe solo el suyo (lista vacía si todavía no agregó turnos); ADMIN, todos. | Sin parámetros | `200` con `List<CarritoResponse>`, `401`, `403` |
| `GET` | `/api/carrito/{carritoId}` | Devuelve un carrito con sus turnos. | Id del carrito | `200`, `401`, `403`, `404` |
| `POST` | `/api/carrito/items` | Agrega un turno al carrito del paciente autenticado; el carrito se crea con el primer turno. | Doctor y horario | `201` con `CarritoResponse`, `400`, `401`, `403`, `404`, `409` |
| `DELETE` | `/api/carrito/items/{itemId}` | Quita un turno del carrito. | Id del ítem | `200` con `CarritoResponse`, `401`, `403`, `404` |

### Contratos high level

#### Autenticación

```json
{
  "email": "usuario@turnera.com",
  "password": "ClaveSegura123"
}
```

Una autenticación exitosa conserva los datos del usuario y agrega `token` (JWT), `tokenType: Bearer` y `expiresIn` (segundos). El JWT contiene `sub=email`, `userId`, `roles` con prefijo `ROLE_`, `iat` y `exp`; se firma con HS256.

#### Búsqueda de médicos

Los filtros son opcionales y se pueden combinar:

```http
GET /api/doctores
GET /api/doctores?especialidadId=1
GET /api/doctores?nombre=ana
GET /api/doctores?especialidadId=1&nombre=ana
```

La respuesta contiene datos resumidos del profesional y su especialidad. No expone contraseñas, horarios completos ni relaciones JPA.

#### Especialidades

`GET /api/especialidades` responde `200` con una lista de `EspecialidadResponse` (`id`, `nombre`, `descripcion`). No expone la entidad JPA ni relaciones internas.

#### Registro de pacientes

El alta usa un contrato REST (`PacienteCreateRequest` / `PacienteResponse`) desacoplado de la entidad JPA: la entidad nunca se serializa ni se recibe directamente.

`telefono`, `obraSocial` y `numeroAfiliado` son opcionales; el resto de los campos son obligatorios y se validan con Bean Validation. La contraseña admite entre 8 caracteres y 72 bytes UTF-8, límite de BCrypt. El email se normaliza a minúsculas y se verifica sin distinguir mayúsculas entre las tres tablas de usuarios.

Request (`POST /api/auth/register`; `POST /api/pacientes` se conserva como alias público):

```json
{
  "dni": "30111222",
  "nombre": "Ana",
  "apellido": "Pérez",
  "email": "ana.perez@example.com",
  "password": "ClaveSegura123",
  "telefono": "1122334455",
  "fechaNacimiento": "1995-04-18",
  "obraSocial": "OSDE",
  "numeroAfiliado": "123456789"
}
```

Response `201 Created`:

```json
{
  "id": 1,
  "dni": "30111222",
  "nombre": "Ana",
  "apellido": "Pérez",
  "email": "ana.perez@example.com",
  "telefono": "1122334455",
  "rol": "PACIENTE",
  "activo": true,
  "fechaNacimiento": "1995-04-18",
  "obraSocial": "OSDE",
  "numeroAfiliado": "123456789"
}
```

El servidor asigna el rol `PACIENTE`, activa la cuenta y hashea la contraseña con BCrypt antes de persistir; la contraseña nunca se devuelve.

Códigos de respuesta:

| Código | Motivo |
| --- | --- |
| `201` | Paciente creado y persistido |
| `400` | DNI, nombre, apellido, email, contraseña o fecha de nacimiento inválidos/faltantes |
| `409` | DNI, email, teléfono o número de afiliado ya registrados |

#### Turnos y sobreturnos

La disponibilidad usa el modelo de **slots calculados**: `HorarioAtencion` es la única fuente de verdad y genera intervalos según `duracionTurnoMinutos`. El endpoint de disponibilidad no lee ni crea filas `DISPONIBLE`; excluye turnos activos. La reserva aplica la misma grilla, el lock pesimista del médico y la restricción única `(doctor_id, fechaHoraInicio)`, por lo que dos reservas simultáneas solo confirman una. Las filas `DISPONIBLE` heredadas se ignoran y se limpian al reservar el mismo slot.

Las reservas usan `ReservaTurnoRequest`: doctor y horario; el paciente se obtiene del principal autenticado. Los sobreturnos usan `SobreturnoRequest`: paciente destinatario, horario y justificación obligatoria; el médico trabaja sobre su propia agenda y ADMIN debe indicar el doctor.

Un sobreturno requiere médico y paciente activos, inicio y fin futuros, fin posterior al inicio y una justificación de hasta 2000 caracteres no vacía. Puede ubicarse fuera del horario regular y no se crea para pacientes inactivos. Cada alta asigna `estado=RESERVADO`, `esSobreturned=true` y un registro en el historial con actor, rol, fecha y motivo. Las respuestas son DTOs sin entidades completas ni información clínica.

Ejemplo (`POST /api/turnos/sobreturno`, JWT de `MEDICO` o `ADMIN`):

```json
{
  "doctor": {"id": 1},
  "paciente": {"id": 2},
  "fechaHoraInicio": "2030-01-01T10:00:00",
  "fechaHoraFin": "2030-01-01T10:30:00",
  "justificacionSobreturned": "Control adicional indicado por el profesional"
}
```

Responde `201` con `TurnoResponse`. Además de los ids, `TurnoResponse` trae `doctorNombre`, `especialidad` y `pacienteNombre` (`null` si el turno no tiene paciente), así el front no necesita pedir médicos ni pacientes aparte:

```json
{
  "id": 10,
  "doctor": {"id": 1},
  "paciente": {"id": 2},
  "doctorNombre": "Ana Medica",
  "especialidad": "Cardiología",
  "pacienteNombre": "Carla Paciente",
  "fechaHoraInicio": "2030-01-01T10:00:00",
  "fechaHoraFin": "2030-01-01T10:30:00",
  "estado": "RESERVADO",
  "esSobreturned": true,
  "justificacionSobreturned": "Control adicional indicado por el profesional"
}
```

Devuelve `400` si faltan o son inválidos la justificación o las fechas, `401` si falta un JWT válido, `403` si el rol o la agenda no están autorizados, `404` si el médico o paciente no existen o están inactivos y `409` si el horario entra en conflicto con otro turno. Los ejemplos de autorización están en [Probar el flujo Bearer](#probar-el-flujo-bearer).

#### Carrito de turnos

El carrito junta los turnos que el paciente piensa reservar. Cada paciente tiene como máximo un carrito, que se crea al agregar el primer turno. Un ítem es un turno concreto: médico, inicio y fin, donde el fin se calcula con la `duracionTurnoMinutos` de la agenda.

Al agregar se aplican las mismas reglas que en la reserva: médico activo, horario futuro, inicio de slot dentro de la agenda y sin solapamiento con turnos activos. Estar en el carrito no ocupa el horario: otro paciente puede reservarlo mientras tanto, y la disponibilidad se vuelve a validar al reservar. El mismo turno no puede estar dos veces en el carrito.

Ejemplo (`POST /api/carrito/items`, JWT de `PACIENTE`):

```json
{
  "doctor": {"id": 1},
  "fechaHoraInicio": "2030-01-07T09:00:00"
}
```

Responde `201` con el carrito actualizado (`id`, `paciente` e `items` ordenados por horario). Devuelve `400` si el horario no es futuro o no coincide con la agenda, `404` si el médico no existe o está inactivo y `409` si el horario ya está ocupado o el turno ya está en el carrito. `DELETE /api/carrito/items/{itemId}` responde `200` con el carrito sin ese turno.

### Cambio de estado de un turno

Esta operación cumple el requisito de incluir al menos un endpoint `PUT`, `PATCH` o `DELETE`. Se usa `PATCH` porque modifica únicamente el estado y el motivo de un turno existente. Las operaciones de reserva y sobreturno continúan como `POST` porque crean nuevos recursos.

Endpoint: `PATCH /api/turnos/{turnoId}/estado`. El request usa `CambioEstadoTurnoRequest`:

```json
{
  "estadoDestino": "CONFIRMADO",
  "motivo": "Paciente confirmó la asistencia"
}
```

La matriz permitida es:

| Estado actual | Estados destino permitidos |
| --- | --- |
| `RESERVADO` | `CONFIRMADO`, `CANCELADO_PACIENTE`, `CANCELADO_MEDICO` |
| `CONFIRMADO` | `ATENDIDO`, `AUSENTE`, `CANCELADO_PACIENTE`, `CANCELADO_MEDICO` |
| `DISPONIBLE`, `ATENDIDO`, `AUSENTE`, `CANCELADO_PACIENTE`, `CANCELADO_MEDICO` | Ninguno |

`PACIENTE` solo puede cancelar sus propios turnos como `CANCELADO_PACIENTE`; `MEDICO` puede modificar turnos de su agenda y `ADMIN` cualquier turno. El motivo es obligatorio para `AUSENTE` y cualquier cancelación. Todo cambio responde `200` con `TurnoResponse` y agrega al historial el estado anterior, estado nuevo, fecha, actor, rol y motivo. Devuelve `400` por request inválido, `401` sin JWT, `403` sin permisos, `404` si el turno no existe y `409` si la transición no está en la matriz.


## Reglas temporales para cambios de estado

El sistema valida las transiciones de estado de acuerdo
con la fecha y hora real de cada turno.

### Política temporal

- CONFIRMADO: solo antes del inicio del turno.
- ATENDIDO: desde la finalización del turno.
- AUSENTE: desde la finalización del turno.
- CANCELADO_PACIENTE: solo antes del inicio.
- CANCELADO_MEDICO: solo antes del inicio.

### Límites

- Antes: ahora < inicio.
- Durante: inicio <= ahora < fin.
- Después: ahora >= fin.

Las reglas temporales se aplican además de las
transiciones de estado y los permisos existentes.

### Manejo de errores

- 200: transición realizada correctamente.
- 400: solicitud o motivo inválido.
- 403: usuario sin permisos.
- 404: turno inexistente.
- 409: transición de estado o temporal no permitida.

### Historial

El historial se actualiza únicamente después de que
se hayan superado las validaciones.

### Pruebas

Se utiliza java.time.Clock para controlar el tiempo
en las pruebas unitarias.

Ejecutar:

./mvnw test


## Inicio rápido

### Requisitos

- Docker Desktop con Docker Compose, o
- Java 17 y una instancia MySQL disponible.

### Ejecución con Docker Compose

1. Clonar el repositorio:

   ```bash
   git clone https://github.com/giancarlobk/tpoAPIsTurnera.git
   cd tpoAPIsTurnera
   ```

2. Crear el archivo local de variables:

   ```powershell
   Copy-Item .env.example .env
   ```

   En Linux o macOS:

   ```bash
   cp .env.example .env
   ```

3. Revisar las credenciales de desarrollo y completar `JWT_SECRET` en `.env` según [Seguridad y permisos](#seguridad-y-permisos). Luego levantar los servicios:

   ```bash
   docker compose up --build
   ```

4. Detener los contenedores conservando los datos:

   ```bash
   docker compose down
   ```

Servicios expuestos por defecto:

| Servicio | Puerto | Propósito |
| --- | --- | --- |
| Backend | `8080` | API REST y documentación OpenAPI |
| MySQL | `3306` | Persistencia del entorno local |

> Las credenciales de `.env.example` son únicamente de desarrollo y deben reemplazarse fuera del entorno local.

### Instalación limpia y primera reserva

El primer administrador se crea únicamente cuando se habilita explícitamente el bootstrap y se entregan sus datos por variables de entorno. No hay contraseña fija en el repositorio:

```powershell
$env:TURNERA_BOOTSTRAP_ADMIN_ENABLED="true"
$env:TURNERA_BOOTSTRAP_ADMIN_DNI="20123456"
$env:TURNERA_BOOTSTRAP_ADMIN_NOMBRE="Ada"
$env:TURNERA_BOOTSTRAP_ADMIN_APELLIDO="Administrador"
$env:TURNERA_BOOTSTRAP_ADMIN_EMAIL="admin@turnera.local"
$env:TURNERA_BOOTSTRAP_ADMIN_PASSWORD="UnaClaveLargaYUnica"
docker compose up --build
```

El bootstrap es idempotente: solo crea el administrador si la tabla no contiene ninguno. Después del primer arranque se debe establecer `TURNERA_BOOTSTRAP_ADMIN_ENABLED=false` y reiniciar. La contraseña se almacena con BCrypt.

Autenticar al administrador con `POST /api/auth/login` y enviar el JWT como `Authorization: Bearer <token>` (en Swagger, con **Authorize**) en cada request:

1. `POST /api/admin/especialidades` con `{"nombre":"Clínica Médica","descripcion":"Atención clínica"}` y guardar el `id`.
2. `POST /api/admin/doctores` con datos del médico, una contraseña propia y el `especialidadId`; guardar el `id`.
3. `PUT /api/admin/doctores/{id}/horarios` con, por ejemplo, `[ {"diaSemana":"LUNES","horaInicio":"09:00:00","horaFin":"12:00:00","duracionTurnoMinutos":30} ]`.
4. Registrar un paciente con `POST /api/pacientes` y autenticarlo con `POST /api/auth/login`.
5. Reservar con `POST /api/turnos/reservar` usando el JWT del paciente (el servidor toma el paciente del token), el id del médico y una fecha futura que caiga el lunes entre las 09:00 y las 11:30.

Las operaciones administrativas no tienen registro público: `/api/admin/**` responde `401` sin credenciales y `403` para pacientes o médicos. La creación de administradores no se expone como endpoint.

## Documentación interactiva

Con la aplicación en ejecución:

- [Swagger UI](http://localhost:8080/swagger-ui.html): exploración y prueba interactiva de los endpoints.
- [OpenAPI JSON](http://localhost:8080/v3/api-docs): especificación consumible por herramientas y clientes.

Los contratos de turnos documentan los cuerpos de éxito: `/api/turnos` devuelve una página cuyo `content` contiene `TurnoResponse`, y `/api/turnos/disponibles` devuelve un array de `TurnoDisponibleResponse`. El sobreturno declara `409` cuando el horario entra en conflicto. Los esquemas de respuesta omiten contraseñas y relaciones internas de persistencia. La cobertura de códigos y esquemas de los demás endpoints no se considera exhaustiva.

## Seguridad y permisos

Se sigue el flujo de Clase 05: `AuthController → AuthenticationService → AuthenticationManager → UserDetailsService → UsuarioRepository`. El registro delega la construcción, validación y persistencia en `PacienteService` dentro de una transacción. `BaseUsuario` implementa `UserDetails` para pacientes, médicos y administradores, sin cambiar la estructura de las tablas. `UsuarioRepository` reúne las consultas de las tres tablas y rechaza identidades ambiguas.

`JwtUtil` emite y valida; `JwtFilter` corre antes de `UsernamePasswordAuthenticationFilter`. Cada request verifica firma, vencimiento, identidad y rol contra la cuenta actual. Una cuenta desactivada o un rol modificado invalidan el uso del token anterior. El JWT llega en el header `Authorization: Bearer` (Swagger, Postman, tests) o en la cookie de sesión del navegador. No hay sesiones de servidor, form login ni autenticación Basic.

### Sesión del navegador: cookie HttpOnly

Para que la sesión del front sobreviva a una recarga (F5) sin que el JavaScript pueda leer el token, el login también entrega el JWT en una cookie. Se descartaron `localStorage` y `redux-persist` porque dejan el token al alcance de cualquier script inyectado (XSS).

| Ataque | Mitigación |
| --- | --- |
| XSS: robar el token | La cookie `turnera_sesion` es `HttpOnly`: `document.cookie` no la ve. El cuerpo de `/api/auth/me` no incluye el token. |
| CSRF: otro sitio usa la cookie | `SameSite=Strict`: el navegador no la manda en pedidos que salen de otro sitio. Además, token CSRF de doble envío: la cookie `XSRF-TOKEN` (legible) debe volver en el header `X-XSRF-TOKEN`, y otro sitio no puede leerla. |
| Token interceptado o eterno | `Secure` (solo HTTPS), `Path=/api` y `Max-Age` igual al vencimiento del JWT. `POST /api/auth/logout` la borra. |

Reglas del CSRF: se exige en `POST`, `PUT`, `PATCH` y `DELETE` cuando el pedido trae la cookie de sesión y no trae header `Authorization`. Los clientes Bearer no lo necesitan (el header no lo agrega el navegador solo). Login y registro quedan exentos porque solo aceptan JSON, que otro sitio no puede enviar sin pasar por CORS. Un token CSRF ausente o distinto responde `403` con `Falta el token CSRF o no es válido`.

Una cookie de sesión vencida o inválida no bloquea las rutas públicas: el backend la borra y el pedido sigue como anónimo; las rutas protegidas responden `401`. El front llega al backend por el proxy `/api` (Vite en desarrollo, nginx en Docker), así que ambos son el mismo origen y no hace falta CORS con credenciales.

### Configuración

- `jwt.secret` / `JWT_SECRET`: obligatorio, Base64 de al menos 32 bytes aleatorios. No tiene valor por defecto.
- `jwt.expiration` / `JWT_EXPIRATION`: duración en milisegundos; por defecto `3600000`, mínimo `1000`.
- `turnera.sesion.cookie.secure` / `TURNERA_SESION_COOKIE_SECURE`: por defecto `true`. Los navegadores aceptan cookies `Secure` en `http://localhost`; desactivarlo solo para probar por HTTP desde otro host.
- `turnera.sesion.cookie.nombre`: por defecto `turnera_sesion`.
- `.env` está ignorado por Git y Docker Compose lo lee. Maven no carga `.env`: usar variables del proceso o propiedades externas.

Para ejecutar desde PowerShell, generar una clave en la sesión y mantenerla mientras se reinicia el backend:

```powershell
$jwtBytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($jwtBytes)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($jwtBytes)
$env:JWT_EXPIRATION = "3600000"  # opcional: es el valor por defecto
.\mvnw.cmd spring-boot:run
```

Para Docker, guardar una clave generada de la misma forma como `JWT_SECRET=<valor Base64>` en el archivo local `.env`. No publicar ese archivo. Si cambia la clave, los JWT anteriores dejan de validar. La clave versionada en `src/test/resources/application-test.properties` es pública y exclusiva de pruebas.

### Matriz de acceso

| Método y ruta | Acceso |
| --- | --- |
| `GET /api/auth/me` | Autenticado: el usuario de la cookie de sesión o del Bearer |
| `/api/auth/**` | Público: registro, login y logout |
| `POST /api/pacientes` | Público: alias del registro, siempre crea PACIENTE |
| `GET /api/doctores`, `GET /api/especialidades` | Público: catálogo para elegir profesional |
| `POST /api/doctores`, `POST /api/especialidades` | ADMIN: altas administrativas |
| `GET /api/turnos/disponibles` | Público: horarios e id del médico, sin datos de pacientes |
| `GET /api/turnos` | Autenticado: PACIENTE solo sus turnos, MEDICO solo su agenda, ADMIN cualquiera. Filtrar por otro paciente u otra agenda responde `403` |
| `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` | Público: documentación de la API |
| `POST /api/turnos/reservar` | PACIENTE: reserva exclusivamente para sí mismo |
| `POST /api/turnos/sobreturno` | MEDICO: su propia agenda; ADMIN: cualquier médico activo |
| `POST /api/carrito/items` | PACIENTE: agrega turnos a su propio carrito |
| `GET /api/carrito`, `GET /api/carrito/{carritoId}`, `DELETE /api/carrito/items/{itemId}` | PACIENTE: solo su carrito; ADMIN: cualquiera. Un carrito ajeno responde `403` |
| `/api/admin/**` | ADMIN; prefijo reservado para futuras operaciones administrativas |
| Cualquier otra ruta | Requiere autenticación |

Sin token en una operación protegida, o con token inválido/vencido, se devuelve `401`. Un usuario autenticado sin permiso recibe `403`. Ambos usan `ApiErrorResponse`; los errores del filtro no pasan por el controller. Un header Authorization inválido también se rechaza en rutas públicas; para usarlas anónimamente, omitir el header.

### Probar el flujo Bearer

1. Registrar con `POST /api/auth/register` usando el JSON de registro anterior.
2. Llamar a `POST /api/auth/login` con email y contraseña.
3. Copiar `token`. En Swagger UI, pulsar **Authorize** y pegar solo el JWT.
4. En curl/Postman, enviar `Authorization: Bearer <token>`.

Reserva (`POST /api/turnos/reservar`, JWT de PACIENTE):

```json
{
  "doctor": {"id": 1},
  "fechaHoraInicio": "2030-01-01T10:00:00"
}
```

Sobreturno (`POST /api/turnos/sobreturno`, JWT de MEDICO o ADMIN):

```json
{
  "doctor": {"id": 1},
  "paciente": {"id": 2},
  "fechaHoraInicio": "2030-01-01T10:00:00",
  "fechaHoraFin": "2030-01-01T10:30:00",
  "justificacionSobreturned": "Control adicional"
}
```

El médico puede omitir `doctor`; el administrador debe indicarlo. `paciente` es el destinatario del sobreturno, no la identidad del actor. Ninguna operación confía en `usuarioId` o `rol` enviados por el cliente. Las reservas no aceptan identidad del paciente ni estado: el servidor asigna el principal y `RESERVADO`. Las respuestas son DTOs sin contraseñas ni relaciones clínicas.

Estos contratos reemplazan la recepción de entidades completas de turnos; los clientes deben usar los JSON anteriores. La duración se calcula desde la agenda del médico y las reservas superpuestas se rechazan.

### Material de referencia

Base: `Clase05 - Material/02-PasoAPaso-Autenticacion-Clase05 (1).txt`, `03-ResumenPasosSpringSecurity (1).txt` y el ejemplo `e-commerce-auth` (SecurityConfig, Usuario, AuthenticationService, JwtUtil y JwtFilter).

Se adapta ese flujo a Spring Boot 4.1 / Spring Security 7, usando la API vigente de [JJWT 0.13.0](https://github.com/jwtk/jjwt#installation) y [DaoAuthenticationProvider](https://docs.spring.io/spring-security/reference/servlet/authentication/passwords/dao-authentication-provider.html). Se agregan las exigencias de la [tarjeta SECURITY](https://trello.com/c/TQvx0pnh): stateless explícito, secreto externo, identidad desde el principal y errores JSON.

## Pruebas

Windows:

```powershell
.\mvnw.cmd test
```

Linux o macOS:

```bash
./mvnw test
```

La suite incluye pruebas unitarias, `spring-security-test`, MockMvc y pruebas HTTP reales con `HttpClient` contra Tomcat en un puerto aleatorio. H2 usa una base aislada por contexto. Se verifican BCrypt y persistencia, JWT firmado, credenciales incorrectas, firma alterada/ajena, expiración, permisos 401/403, cuentas desactivadas, cambios de rol, suplantación de paciente/médico, transiciones de estado con historial, el carrito de turnos (reglas de la agenda, duplicados y carritos ajenos), la sesión por cookie (atributos de la cookie, `/me`, logout y CSRF), ausencia de cookies de sesión y el contrato OpenAPI, incluido el endpoint `PATCH`. Las pruebas no requieren configurar un secreto real ni conectarse a MySQL.

## Arquitectura y tecnologías

| Área | Tecnología |
| --- | --- |
| Lenguaje | Java 17 |
| Framework | Spring Boot 4.1, Spring MVC |
| Persistencia | Spring Data JPA, Hibernate |
| Base de datos | MySQL 8.4; H2 para pruebas |
| Contratos API | OpenAPI 3.1, Springdoc, Swagger UI |
| Validación | Jakarta Validation |
| Seguridad | Spring Security, BCrypt, JJWT 0.13.0 |
| Build y pruebas | Maven Wrapper, JUnit, MockMvc |
| Contenedores | Docker, Docker Compose |

## Estructura del proyecto

```text
.
├── docs/                         # Documentación funcional del producto
├── src/main/java/.../config/     # Configuración general y OpenAPI
├── src/main/java/.../controller/ # Endpoints HTTP
├── src/main/java/.../dto/        # Contratos de entrada y salida
├── src/main/java/.../model/      # Entidades JPA y enumeraciones
├── src/main/java/.../repository/ # Acceso a datos
├── src/main/java/.../service/    # Lógica de aplicación
├── src/test/                     # Pruebas unitarias e integración
├── compose.yaml                  # Backend y MySQL para desarrollo
├── Dockerfile                    # Imagen del backend
└── pom.xml                       # Dependencias y build Maven
```

## Roadmap

El MVP prevé incorporar progresivamente:

- consulta y cancelación de turnos;
- configuración y consulta de disponibilidad;
- administración completa de estados;
- prevención de reservas superpuestas;
- integración con el frontend.

## Documentación del producto

La definición funcional, el alcance, la arquitectura propuesta y la estimación de esfuerzo se encuentran en la [Propuesta de Producto](docs/Propuesta%20de%20Producto.docx).

Proyecto integrador de **Aplicaciones Interactivas**, desarrollado por un equipo de cinco integrantes.

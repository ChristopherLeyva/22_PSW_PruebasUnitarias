# GUÍA DE PRUEBAS UNITARIAS — Microservicio de Comunicaciones (vg-ms-comms)

Curso: **Proceso de Software (PSW)** · Proyecto: `22_PSW_PruebasUnitarias`

---

## 1. Contexto del proyecto

Este repositorio contiene el entregable de **pruebas unitarias** elaborado sobre el
microservicio maestro y transaccional **`vg-ms-comms`** (Microservicio de Comunicaciones /
PRS-Edunova). El microservicio es el **centro de notificaciones** de la plataforma
educativa: gestiona bandejas de mensajes (inbox), envíos individuales y masivos
(comunicados), plantillas de notificación, historial, colas para notificaciones push
externas (Expo) y la autenticación de la app móvil mediante **OTP + sesiones JWT**.

Para este entregable se replicó la **capa de dominio y aplicación** (arquitectura
hexagonal: puertos de entrada/salida, casos de uso y servicios de aplicación) y se
desarrollaron **83 pruebas unitarias** con **JUnit 5 + Mockito + StepVerifier (Reactor)**
en las que la gestión de datos (repositorios y clientes externos) se **simula con mocks**.

---

## 2. Casos de uso

> Se describen 6 casos de uso del microservicio (mínimo exigido: **2 por microservicio**):
> envío individual, envío masivo, bandeja de entrada, plantillas, cola de push y
> autenticación móvil.

### CU-01 — Enviar notificación individual
| Atributo | Detalle |
|---|---|
| **Actor** | Sistema interno / admin (vía API `POST /api/notifications/send`) |
| **Disparador** | Una entidad del dominio (faltas, incidencias, comunicados) necesita notificar a un usuario |
| **Precondición** | Usuario destino existe; plantilla (`plantillaId`) registrada; canal válido (`web`, `externo`, `ambos`) |
| **Flujo principal** | 1. Validar usuario en user-service → 2. Buscar plantilla por código → 3. Resolver variables (`{alumno}`, `{fecha}`, etc.) → 4. Renderizar asunto/cuerpo → 5. Guardar registro en `notification_inbox` → 6. Guardar en `notification_history` → 7. Si canal es `externo`/`ambos`, encolar en `notification_queue` |
| **Flujo alternativo** | Si `idempotencyKey` ya fue procesada, se devuelve el registro existente sin duplicar |
| **Postcondición** | La notificación queda visible en la bandeja del destinatario y queda trazada en el historial |

### CU-02 — Enviar comunicación masiva (broadcast)
| Atributo | Detalle |
|---|---|
| **Actor** | Director/Admin (vía API `POST /api/broadcasts/send`) |
| **Disparador** | Se requiere informar a un segmento (todos los apoderados / por grado / por sección) |
| **Precondición** | El usuario envía la lista de destinatarios o un `segmentType` para resolverla; plantilla activa |
| **Flujo principal** | 1. Buscar plantilla → 2. Resolver segmento de destinatarios (user-service/enrollment-service) → 3. Enviar a cada destinatario (canal `web`) → 4. Registrar auditoría en `broadcast_messages` (`recipientCount`, `senderRole=DIRECTOR`, `status`) |
| **Flujo alternativo** | Segmento `grade`/`section` sin parámetros → lista vacía |
| **Postcondición** | `broadcast_messages` registra el envío y cada apoderado tiene su notificación en bandeja |

### CU-03 — Consultar y gestionar la bandeja de entrada (inbox)
| Atributo | Detalle |
|---|---|
| **Actor** | Usuario / recepcionista de notificaciones (vía API `/api/inbox`) |
| **Disparador** | El usuario abre la bandeja o marca notificaciones como leídas |
| **Flujo principal** | 1. Obtener bandeja paginada por `recipientUserId` → 2. Marcar una notificación como leída (solo si pertenece al usuario) → 3. Marcar todas como leídas |
| **Flujo alternativo** | Notificación inexistente o de otro usuario → `NotificationNotFoundException` |
| **Postcondición** | `isRead=true` y `readAt` establecido |

### CU-04 — Gestionar plantillas de notificación
| Atributo | Detalle |
|---|---|
| **Actor** | Admin/Tester (vía API `/api/templates`) |
| **Disparador** | Crear, consultar, actualizar o eliminar plantillas (`TPL_001…TPL_015`) |
| **Flujo principal** | 1. Crear plantilla (versión 1, activa por defecto) → 2. Listar activas → 3. Actualizar solo campos no nulos → 4. Eliminar |
| **Flujo alternativo** | Plantilla inexistente por id/código → `TemplateNotFoundException` |
| **Postcondición** | Catálogo de plantillas consistente y versionado |

### CU-05 — Procesar la cola de notificaciones push
| Atributo | Detalle |
|---|---|
| **Actor** | Scheduler interno (`@Scheduled`, `NotificationQueueProcessor`) |
| **Disparador** | Cada 30 s se consultan los ítems `PENDING` de `notification_queue` |
| **Flujo principal** | 1. Tomar ítem pendiente → 2. Si canal externo: llamar a Expo (`sendPush`) → 3. Marcar `SENT` |
| **Flujo alternativo** | Error de push: incrementar `retryCount`; al superar `maxRetries` (3) marcar `FAILED` |
| **Postcondición** | La cola queda sin ítems pendientes retornables |

### CU-06 — Autenticación móvil con OTP
| Atributo | Detalle |
|---|---|
| **Actor** | Usuario de la app móvil |
| **Disparador** | Login por teléfono o renovación de sesión |
| **Flujo principal** | 1. `requestOtp` genera OTP de 6 dígitos y lo guarda hasheado → 2. `verifyOtpAndLogin` valida OTP, registra dispositivo y emite JWT + refresh token → 3. `refreshToken` renueva el access token |
| **Flujo alternativo** | OTP vencido / incorrecto / agotado / ya usado → `OtpException`; refresh inválido → `SessionExpiredException` |
| **Postcondición** | Sesión activa en `mobile_session` y token JWT firmado HS256 |

---

## 3. Gestión de datos

El microservicio es **transaccional** y gestiona datos que respaldan la entrega confiable
y auditable de notificaciones. La simulación de esta gestión de datos se realiza con
**Mockito** en los tests (los repositorios y clientes HTTP son mocks).

| Entidad (tabla) | Campos clave | Justificación |
|---|---|---|
| `notification_inbox` | recipientUserId, senderUserId, plantillaId, title, body, channel, isRead, readAt, idempotencyKey, category, createdAt | **Bandeja del usuario**: es la fuente de verdad que el front consume. La `idempotencyKey` garantiza *envíos sin duplicados*; `isRead/readAt` soportan el caso de uso CU-03. |
| `notification_history` | destinatarioId, queueId, canal, plantillaId, variables(JSON), title, body, status, channelStatus, errorMessage, sentAt | **Trazabilidad/auditoría**: permite reconstruir qué se envió, con qué canal y resultado, y alimenta el historial paginado (CU-01). |
| `notification_templates` | code, eventName, description, channel, subject, bodyTemplate, isActive, version, timestamps | **Catálogo de plantillas** con versionado; desacopla el contenido de la lógica de envío y centraliza la personalización (CU-04). |
| `notification_queue` | destinatarioId, canal, plantillaId, variables, prioridad, status, retryCount, maxRetries, lastError | **Cola de entrega push** con reintentos: hace la entrega externa *asíncrona, resiliente y observable* (CU-05). |
| `broadcast_messages` | senderUserId, senderRole, segmentType, plantillaId, recipientCount, status, sentAt | **Auditoría de comunicados masivos**: mide alcance real y quién emitió (CU-02). |
| `mobile_otp_codes` | phoneNumber, codeHash, purpose, expiresAt, attempts, maxAttempts, verified | **OTP con seguridad**: se almacena el **hash SHA-256** (no el código plano), con expiración de 5 min y máximo de 3 intentos (CU-06). |
| `mobile_devices` / `mobile_sessions` | deviceId, platform, pushToken, trusted; userId, deviceId, refreshToken, isActive, expiresAt, lastActivityAt | **Registro de dispositivos y sesiones** para push dirigido y control de sesiones (logout/refresh) (CU-06). |

**Justificación de la separación:** la bandeja (lectura frecuente) está separada del
historial (auditoría), de la plantilla (contenido preconfigurado) y de la cola
(procesamiento asíncrono) para que cada dato respalde una responsabilidad distinta y se
pueda simular y probar por separado.

---

## 4. Funcionalidad del microservicio

El microservicio debe satisfacer las siguientes funcionalidades:

1. **Envío individual** de notificaciones por canal `web`, `externo` o `ambos`, con
   prioridad `normal`/`urgente`, persistiendo inbox + historial.
2. **Idempotencia**: evitar duplicados vía `idempotencyKey`.
3. **Envío agrupado** (`sendGrouped`) de hasta 100 notificaciones con estado resultante
   `SENT` / `PARTIAL` / `FAILED`.
4. **Comunicados masivos** (`enviarComunicado`) con auditoría en `broadcast_messages`
   y resolución de segmentos de destinatarios (todos / grado / sección).
5. **Historial paginado** de notificaciones por destinatario.
6. **Bandeja de entrada** paginada y acciones de marcado (una / todas) como leídas,
   respetando la propiedad del usuario.
7. **Gestión de plantillas** (CRUD, búsqueda por código/evento, plantillas activas).
8. **Renderizado de plantillas** con variables locales (`fecha`, `hora`, `institucion`)
   y externas (user-service, enrollment-service), conservando placeholders no resueltos.
9. **Cola de push** procesada por scheduler con reintentos y estados `PENDING/SENT/FAILED`.
10. **Autenticación móvil** OTP (solicitud, verificación, login), gestión de
    dispositivos/sesiones y **refresh token** con emisión de JWT HS256.

---

## 5. Requisitos de calidad

Criterios/requerimientos de calidad que debe cumplir el microservicio:

| Requisito de calidad | Cómo se cubre en las pruebas |
|---|---|
| **Correctitud funcional** (resultado esperado para entradas válidas) | Casos positivos verifican estados (`SENT`, `isRead=true`) y valores renderizados con asserts de JUnit/StepVerifier |
| **Manejo de errores y excepciones** (fallos de negocio y de integración) | `TemplateNotFoundException`, `NotificationNotFoundException`, `OtpException`, `SessionExpiredException`, `DeviceNotRegisteredException` con `expectError` |
| **Robustez / tolerancia a fallos** | user-service caído no rompe el envío (`onErrorResume`); push falla → reintento o `FAILED`; `findById` vacío → error 404 de negocio |
| **Seguridad** | El OTP se persiste sólo como hash SHA-256; el acceso requiere JWT firmado; los tests validan que el código no viaja en claro |
| **Concurrencia y aislamiento de dato** | `sendGrouped` y broadcast envían con concurrencia 10; la bandeja filtra por propietario (no se puede marcar ajeno) |
| **Escalabilidad / responsabilidad reactiva** | Paso de datos mediante `Mono`/`Flux` de Reactor; pruebas con `StepVerifier` validan terminación completa sin bloqueos |
| **Mantenibilidad** | Estructura hexagonal limpia: servicios dependen de puertos (interfaces), lo que permite simular datos con Mockito |
| **Trazabilidad** | Historial + broadcast auditados con `status`, `channelStatus`, `errorMessage` y timestamps |

---

## 6. Escenarios de pruebas unitarias por microservicio

> Se describen **12 escenarios** (mínimo exigido: **4 por microservicio**), cada uno con su
> técnica (positivo / negativo / excepción), cubriendo bandeja, envío masivo, plantillas,
> cola push, historial y móvil. Se implementan en `src/test/java/com/vg/comms/**`.

| ID | Escenario | Técnica | Dado (Dado) / Cuando (Cuando) / Entonces (Entonces) | Test que lo implementa |
|---|---|---|---|---|
| **E1** | Envío individual web correcto | **Positivo** | Dado: usuario válido, plantilla `TPL_001` y variables. Cuando: `send(request)`. Entonces: responde `SENT`, persiste inbox `web` e historial | `SendServiceTest.send_shouldSendAndPersistInboxAndHistory` |
| **E2** | Idempotencia por `idempotencyKey` | **Positivo** | Dado: inbox existente para la clave. Cuando: `send(request)` con misma clave. Entonces: devuelve el registro existente y **no** busca plantilla | `SendServiceTest.send_shouldReturnExistingWhenIdempotencyKeyAlreadyProcessed` |
| **E3** | Plantilla inexistente en envío | **Excepción** | Dado: `findByCode` vacío. Cuando: `send(request)`. Entonces: `TemplateNotFoundException` y no se persiste nada | `SendServiceTest.send_shouldFailWhenTemplateDoesNotExist` |
| **E4** | Canal externo encola para push | **Positivo** | Dado: canal `externo`, prioridad `urgente`. Cuando: `send(request)`. Entonces: se guarda `notification_queue` con canal/prioridad/`PENDING` | `SendServiceTest.send_shouldQueueWhenCanalIsExterno` |
| **E5** | Canal web no encola | **Negativo** | Dado: canal `web`. Cuando: `send(request)`. Entonces: `queueRepo.save` nunca se invoca | `SendServiceTest.send_shouldNotQueueWhenCanalIsWeb` |
| **E6** | Comunicado masivo correcto | **Positivo** | Dado: plantilla y 2 destinatarios. Cuando: `enviarComunicado(...)`. Entonces: audit con `recipientCount=2`, cada inbox `web`, canal por destinatario | `BroadcastServiceTest.enviarComunicado_shouldSendToAllRecipientsAndAudit` |
| **E7** | Broadcast con plantilla inexistente | **Excepción** | Dado: `findByCode("TPL_999")` vacío. Cuando: `enviarComunicado(...)`. Entonces: `TemplateNotFoundException`, sin auditoría | `BroadcastServiceTest.enviarComunicado_shouldFailWhenTemplateDoesNotExist` |
| **E8** | Segmentos sin parámetros | **Negativo** | Dado: segmento `grade`/`section` con `gradeId`/`sectionId` nulos. Cuando: `obtenerDestinatarios(...)`. Entonces: lista vacía, sin interacción con enrollment/user | `BroadcastServiceTest.obtenerDestinatarios_segmentGradeWithoutGradeId_shouldReturnEmpty` |
| **E9** | Bandeja paginada y marcado | **Positivo** | Dado: repositorio devuelve 2 ítems. Cuando: `obtenerBandeja`. Entonces: 2 notificaciones; luego `marcarLeida` fija `isRead=true` y `readAt` | `InboxServiceTest.obtenerBandeja_shouldReturnPaginatedInbox` / `marcarLeida_shouldMarkNotificationAsRead` |
| **E10** | Leer notificación de otro usuario | **Excepción** | Dado: inbox cuyo `recipientUserId` es otro. Cuando: `marcarLeida(id, userIdA)`. Entonces: `NotificationNotFoundException` | `InboxServiceTest.marcarLeida_shouldFailWhenNotificationBelongsToAnotherUser` |
| **E11** | Gestión de plantillas | **Positivo + Excepción** | Dado: repositorio con plantillas. Cuando: crear/listar/buscar/actualizar/eliminar. Entonces: defaults correctos (versión 1, activa); actualiza sólo no-nulos; inexistente → `TemplateNotFoundException` | `TemplateServiceTest.crear_shouldCreateTemplateWithDefaults`, `obtenerPorId_shouldFailWhenTemplateDoesNotExist`, `actualizar_shouldUpdateOnlyNonNullFields`, `eliminar_shouldDeleteExistingTemplate` |
| **E12** | Cola push con reintentos | **Positivo + Excepción** | Dado: ítem `PENDING` canal externo. Cuando: procesa la cola con push OK / error. Entonces: `SENT` si push OK; error sin reintentos → `FAILED` (`retryCount≥maxRetries`); error con reintentos → permanece `PENDING` | `NotificationQueueProcessorTest.processPendingQueue_channelExterno_shouldSendPushAndMarkSent`, `..._shouldMarkFailedWhenRetriesExhausted`, `..._shouldKeepPendingWhenRetriesAvailable` |
| **E13** | Login móvil OTP correcto | **Positivo** | Dado: OTP vigente con hash correcto. Cuando: `verifyOtpAndLogin(phone, "123456", ...)`. Entonces: devuelve `MobileAuthToken` (`Bearer`, accessToken, refreshToken) y la sesión queda activa | `MobileAuthServiceTest.verifyOtpAndLogin_correctCode_shouldReturnToken` |
| **E14** | OTP incorrecto / vencido / agotado | **Excepción** | Dado: hash distinto, OTP vencido o intentos al máximo. Cuando: `verifyOtpAndLogin(...)`. Entonces: `OtpException` (e incrementa `attempts` en el caso incorrecto) | `MobileAuthServiceTest.verifyOtpAndLogin_wrongCode_shouldIncrementAttemptsAndFail`, `..._expiredOtp_shouldFail`, `..._maxAttemptsReached_shouldFail` |
| **E15** | Refresh token | **Positivo + Excepción** | Dado: sesión activa y vigente → nuevo token; sesión vencida/inexistente → `SessionExpiredException` | `MobileAuthServiceTest.refreshToken_validSession_shouldReturnToken`, `refreshToken_invalidToken_shouldFail` |

---

## 7. Implementación de las pruebas

**Tecnologías:** Java 21+, Spring Boot WebFlux (reactive), **JUnit 5 (Jupiter)**,
**Mockito** (mockeo de repositorios y clientes externos) y **StepVerifier** de
`reactor-test` para validar flujos `Mono`/`Flux`.

**Estructura (espejo del código bajo prueba):**

```
src/test/java/com/vg/comms/
├── application/service/           SendServiceTest, BroadcastServiceTest, InboxServiceTest, TemplateServiceTest
│   └── mobile/                    MobileAuthServiceTest
├── domain/service/                TemplateRendererTest, TemplateVariableResolverTest, NotificationQueueProcessorTest
└── domain/model/                  NotificationInboxTest
    └── mobile/                    MobileOtpCodeTest, MobileSessionTest
```

**Convención de nombres (estandarizada y descriptiva):**
`{métodoBajoPrueba}_should{ComportamientoEsperado}_When{Condición}` — por ejemplo
`send_shouldQueueWhenCanalIsExterno`, `marcarLeida_shouldFailWhenNotificationBelongsToAnotherUser`.

**Uso claro de asserts:**
- Flujos reactivos → `StepVerifier` con `expectNext`, `assertNext`, `expectError` y `verifyComplete`.
- Modelos de dominio puros y valores capturados → `assertEquals`, `assertTrue/False`, `assertNotNull`.
- Verificación de efectos colaterales → `verify(repo).save(captor.capture())` + asserts sobre el valor capturado.

**Cobertura de tipos de casos:**
- **Positivos** (happy path): envío correcto, bandeja, OTP válido, refresh válido, etc.
- **Negativos** (dominio tolerante): usuario no existente sigue el flujo, canal web no encola, lista vacía sin parámetros.
- **Excepciones** (reglas de negocio): not found del catálogo, propiedad de la notificación, OTP inválido, sesión vencida, dispositivo no registrado, reintentos agotados.

---

## 8. Ejecución y validación (`mvn test`)

Requisitos: **JDK 21 o superior** y Maven.

```bash
mvn test
```

**Resultado (83 pruebas, 0 fallas):**

```
[INFO] Results:
[INFO] Tests run: 83, Failures: 0, Errors: 0, Skipped: 0
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

Resumen por clase:

| Clase de prueba | Métodos |
|---|---|
| `SendServiceTest` | 9 |
| `BroadcastServiceTest` | 9 |
| `InboxServiceTest` | 7 |
| `TemplateServiceTest` | 14 |
| `MobileAuthServiceTest` | 16 |
| `TemplateRendererTest` | 6 |
| `TemplateVariableResolverTest` | 6 |
| `NotificationQueueProcessorTest` | 6 |
| `NotificationInboxTest` / `MobileOtpCodeTest` / `MobileSessionTest` | 2 / 4 / 4 |
| **Total** | **83** |

---

## 9. Enlace del repositorio

Repositorio del proyecto: **https://github.com/ChristopherLeyva/22_PSW_PruebasUnitarias**

Microservicio de referencia: `vg-ms-comms` (Módulo Comunicaciones de la plataforma PRS/Edunova).
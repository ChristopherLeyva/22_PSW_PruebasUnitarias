# 22_PSW_PruebasUnitarias

Proyecto de **pruebas unitarias (JUnit 5 + Mockito + StepVerifier)** elaborado sobre el
microservicio maestro y transaccional **`vg-ms-comms`** (Microservicio de Comunicaciones /
PRS-Edunova).

## Contenido

- `GUIA_TESTING.md` — Informe de guía: casos de uso, gestión de datos, funcionalidad,
  requisitos de calidad y 12 escenarios de pruebas unitarias.
- `src/main/java` — Capa de **dominio y aplicación** del microservicio (arquitectura
  hexagonal): servicios `SendService`, `BroadcastService`, `InboxService`,
  `TemplateService`, `MobileAuthService` y servicios de dominio (`TemplateRenderer`,
  `TemplateVariableResolver`, `NotificationQueueProcessor`).
- `src/test/java` — **83 pruebas unitarias** con casos positivos, negativos y de
  excepción; la simulación de la gestión de datos se realiza con **Mockito**.

## Requisitos

- JDK 21 o superior
- Maven 3.8+

## Ejecutar las pruebas

```bash
mvn test
```

Resultado esperado:

```
Tests run: 83, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

## Enlace del repositorio

https://github.com/ChristopherLeyva/22_PSW_PruebasUnitarias
# API de pagos

API REST para registrar y consultar pagos de créditos. Utiliza Java 17, Spring Boot 4.1.0, PostgreSQL 17.10, arquitectura en capas, autenticación mediante API Key y Docker Compose.

## Ejecución con Docker

Requisitos: Docker Engine con Docker Compose v2.

1. Cree el archivo de variables de entorno local:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Reemplace ambos valores `replace-with-...` en `.env`. Nunca incluya este archivo en un commit.
3. Construya e inicie la API y PostgreSQL:

   ```powershell
   docker compose up --build --wait
   ```

4. Abra `http://localhost:8080/health`; la respuesta exacta es `OK`.

Para los inicios posteriores, utilice `docker compose up`. Detenga y elimine los contenedores con `docker compose down`; agregue `-v` únicamente cuando se puedan eliminar los datos de la base de datos local.

## Arquitectura

Las solicitudes de pagos siguen una única dirección: `controller -> service -> repository -> PostgreSQL`. El mapeo de los DTO está aislado de las responsabilidades de transporte, negocio y persistencia.

```text
src/main/java/com/koa/payments
|-- health/HealthController.java
|-- payment
|   |-- controller/PaymentController.java
|   |-- dto/{CreatePaymentRequest,PaymentResponse}.java
|   |-- entity/PaymentEntity.java
|   |-- exception/{DuplicatePaymentException,PaymentsNotFoundException}.java
|   |-- mapper/PaymentMapper.java
|   |-- repository/PaymentRepository.java
|   `-- service/PaymentService.java
|-- security/{ApiKeyFilter,SecurityConfig}.java
|-- shared/exception/GlobalExceptionHandler.java
`-- PaymentsApiApplication.java
```

El esquema de producción tiene una única fuente de verdad en [`src/main/resources/schema.sql`](src/main/resources/schema.sql). Spring lo inicializa y Hibernate valida el mapeo de las entidades durante el inicio.

## Endpoints

Solo `GET /health` es público. Todas las demás solicitudes requieren el encabezado `X-API-KEY`.

| Método | Ruta | Resultado |
|---|---|---|
| `GET` | `/health` | `200 OK` con `OK` como texto plano |
| `POST` | `/payments` | `201 Created`, `400 Bad Request` o `409 Conflict` |
| `GET` | `/payments/{numeroCredito}` | `200 OK` o `404 Not Found`; los pagos más recientes aparecen primero |

### Crear un pago

```powershell
curl.exe -i -X POST http://localhost:8080/payments `
  -H "Content-Type: application/json" `
  -H "X-API-KEY: <your-api-key>" `
  -d '{"numeroCredito":"12345","valor":250000,"fecha":"2026-02-18"}'
```

La primera solicitud devuelve `201`. Repetir los mismos valores de `numeroCredito`, `fecha` y `valor` devuelve `409 Conflict`. `valor` debe ser mayor que cero y ajustarse a `NUMERIC(19,2)` de PostgreSQL: como máximo 17 dígitos enteros y 2 dígitos decimales. Los valores no admitidos devuelven `400`; la API nunca los redondea silenciosamente.

### Listar los pagos de un crédito

```powershell
curl.exe -i http://localhost:8080/payments/12345 `
  -H "X-API-KEY: <your-api-key>"
```

La respuesta se ordena por `fecha` de forma descendente y utiliza `id` descendente como criterio de desempate determinista. Un crédito desconocido devuelve `404`; una API Key ausente o incorrecta devuelve `401`.

## Configuración

Ningún secreto está escrito directamente en el código ni incluido en la imagen. Docker Compose requiere todas las variables y falla durante la configuración cuando falta alguna.

| Variable | Propósito |
|---|---|
| `DB_NAME` | Base de datos PostgreSQL creada por Docker Compose |
| `DB_USERNAME` | Usuario de la aplicación en PostgreSQL |
| `DB_PASSWORD` | Contraseña de PostgreSQL |
| `API_KEY` | Valor esperado en el encabezado `X-API-KEY` |
| `DB_URL` | URL JDBC; Docker Compose la suministra a la aplicación |

Para una ejecución local directa, exporte `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` y `API_KEY`; después ejecute `./mvnw spring-boot:run` o `.\mvnw.cmd spring-boot:run` en Windows.

## Pruebas

La suite de pruebas utiliza PostgreSQL 17.10 mediante Testcontainers, por lo que Docker debe estar en ejecución.

```powershell
.\mvnw.cmd clean test
```

Las pruebas cubren las restricciones del esquema, la validación, la idempotencia garantizada por la base de datos, el manejo de conflictos por duplicados, el ordenamiento, las respuestas de error, el endpoint de salud, la seguridad mediante API Key y el SQL de reportes entregado.

## SQL e índices

Las consultas de reportes requeridas se encuentran en [`sql/queries.sql`](sql/queries.sql):

- total pagado, agrupado por `numero_credito`;
- los cinco créditos con mayor pago dentro de un rango inclusivo de fechas, con ordenamiento determinista en caso de empate.

El árbol B único creado por `uk_payments_credit_date_value (numero_credito, fecha, valor)` es el mecanismo definitivo de idempotencia, incluso ante solicitudes concurrentes. Su columna inicial `numero_credito` también acota las consultas del historial de un crédito antes de ordenar por fecha. `idx_payments_fecha_credito (fecha, numero_credito) INCLUDE (valor)` comienza con el predicado del rango de fechas y cubre la clave de agrupación y el valor agregado, lo que puede evitar lecturas de la tabla durante los reportes por rango. No se agregan índices que no se utilicen.

## Contrato de errores

Los errores de validación y de la aplicación utilizan respuestas `ProblemDetail` de Spring. Las solicitudes no válidas o mal formadas devuelven `400`, los duplicados devuelven `409`, los historiales de pagos inexistentes devuelven `404` y los fallos inesperados devuelven un `500` genérico con un `errorId`. Las API Keys ausentes o no válidas devuelven `401`. Los errores inesperados se registran con metadatos controlados sin devolver trazas de pila a los clientes.

La configuración de Compose entregada suprime los detalles de las tuplas gestionados por Hibernate y configura PostgreSQL para conservar errores genéricos de restricciones sin registrar detalles de las tuplas ni sentencias fallidas. Esta configuración de privacidad se aplica únicamente a este despliegue con Compose; los entornos externos de PostgreSQL requieren una configuración de registro equivalente.

## Análisis de producción

### 1. Errores HTTP 500 intermitentes

1. Correlacionar el `errorId` de la respuesta con los logs de la aplicación y la hora de la solicitud.
2. Revisar el tipo de excepción, el endpoint afectado, la versión desplegada y la tasa de solicitudes.
3. Inspeccionar los reinicios de contenedores, la presión de memoria o CPU, los pools de hilos y el agotamiento del pool de conexiones.
4. Comparar los fallos con la disponibilidad, los tiempos de espera, los bloqueos y la latencia de red de PostgreSQL.
5. Confirmar las variables de entorno y los despliegues recientes sin exponer secretos.
6. Reproducir el problema con datos sanitizados y agregar una prueba de regresión antes de publicar la corrección.

### 2. Respuestas lentas de la base de datos

1. Medir el tiempo de espera del pool y la latencia de la base de datos antes de aumentar los tiempos de espera o los recursos.
2. Identificar las sentencias lentas con `pg_stat_statements` e inspeccionar `EXPLAIN (ANALYZE, BUFFERS)` de forma segura.
3. Revisar los bloqueos, las transacciones prolongadas, la cantidad de conexiones, CPU, memoria, E/S de disco y capacidad de almacenamiento.
4. Verificar las estadísticas y el estado de autovacuum; ejecutar `ANALYZE` cuando la evidencia indique que las estadísticas están desactualizadas.
5. Comparar los predicados y las operaciones de ordenamiento o agrupación con los índices existentes; agregar un índice únicamente para un patrón de acceso comprobado.
6. Reducir las consultas sobredimensionadas o el alcance de las transacciones, realizar pruebas de carga sobre el cambio y monitorear métricas de regresión.

### 3. Métricas de un sistema financiero

1. Tasa de solicitudes, tasa de éxito y percentiles de latencia por endpoint y código de estado.
2. Cantidad y valor monetario de los pagos creados, además de tasas de duplicados, validaciones fallidas y respuestas `401`.
3. Diferencias de conciliación, escrituras fallidas y violaciones de restricciones de integridad de datos.
4. Latencia y errores de la base de datos, bloqueos, interbloqueos, uso del pool de conexiones y retraso de replicación cuando corresponda.
5. Heap de la JVM, recolección de basura, hilos, CPU, memoria del contenedor, reinicios y disponibilidad.
6. Alertas sobre el consumo del presupuesto de error del SLO y sobre volúmenes o valores de pago inusuales, sin incluir datos sensibles en etiquetas ni logs.

## Uso de herramientas de IA

Se utilizaron herramientas de IA como apoyo de programación en pareja para el análisis de requisitos, las sugerencias de implementación, el diseño de casos de prueba, la configuración de Docker, la revisión de SQL y la documentación. Cada cambio generado se inspeccionó frente al documento de la prueba técnica y la arquitectura del repositorio. La validación incluyó pruebas automatizadas contra PostgreSQL real, revisiones independientes de código y seguridad, y una ejecución integral con Docker Compose que cubrió autenticación, creación, idempotencia, ordenamiento, comportamiento de recurso no encontrado y ambas consultas de reportes.

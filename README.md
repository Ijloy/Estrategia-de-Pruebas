# Estrategia de Pruebas

Tarea **"Estrategia de Pruebas"**: tres ejercicios que recorren la pirámide de pruebas sobre un mismo proyecto Spring Boot.

**Autor:** Dereck Proaño · Universidad de las Américas (UDLA)

| | Ejercicio | Qué se prueba | Herramientas |
|---|---|---|---|
| **A** | Unitarias | Cálculo de comisiones por tramos, límites y redondeo | JUnit 5, Mockito, AssertJ, **PIT** |
| **B** | Integración + base de datos | Consultas por rango de fechas de un repositorio JPA | `@DataJpaTest`, H2, Flyway, **Testcontainers** (PostgreSQL) |
| **C** | Contratos | Cliente HTTP de `POST /payments/authorize` | **Pact** (consumidor), **WireMock** |

---

## Tecnologías

- Java 17+ · Spring Boot 3.5 · Maven
- Spring Data JPA · Flyway · H2 · PostgreSQL
- JUnit 5 · Mockito · AssertJ
- PIT (mutation testing) · Testcontainers · Pact JVM · WireMock

## Estructura

```
src/
├── main/java/com/udla/estrategiapruebas/
│   ├── comisiones/      → CommissionService, CommissionLedger        (Ejercicio A)
│   ├── transacciones/   → Transaction, TransactionRepository         (Ejercicio B)
│   └── pagos/           → PaymentClient (POST /payments/authorize)   (Ejercicio C)
├── main/resources/
│   ├── application.properties
│   └── db/migration/V1__crear_tabla_transactions.sql   (Flyway)
└── test/java/com/udla/estrategiapruebas/
    ├── comisiones/      → CommissionServiceTest
    ├── transacciones/   → TransactionRepositoryScenarios (casos comunes)
    │                      TransactionRepositoryH2Test, TransactionRepositoryPostgresTest
    └── pagos/           → PaymentAuthorizePactTest, PaymentClientWireMockTest
```

## Cómo ejecutar

Requisitos: **JDK 17 o superior** y **Maven**. Docker solo hace falta para la prueba con Testcontainers.

```bash
# Todas las pruebas
mvn test

# Por ejercicio
mvn test -Dtest=CommissionServiceTest
mvn test -Dtest='TransactionRepository*Test'
mvn test -Dtest='Payment*Test'

# Mutation testing (Ejercicio A) → reporte en target/pit-reports/index.html
mvn test-compile org.pitest:pitest-maven:mutationCoverage
```

---

## Ejercicio A · Pruebas unitarias (`CommissionService`)

### Reglas de negocio

| Monto de la venta | Comisión |
|---|---|
| hasta 1.000,00 (incluido) | 1 % |
| más de 1.000,00 hasta 5.000,00 (incluido) | 1,5 % |
| más de 5.000,00 | 2 % |

- El porcentaje del tramo se aplica al **monto completo**.
- Resultado redondeado a **2 decimales con `HALF_UP`**.
- Monto negativo o nulo → `IllegalArgumentException`.
- Se usa `BigDecimal` (nunca `double`) para evitar errores de precisión con dinero.

### Qué verifican las pruebas

| Grupo | Casos | Por qué |
|---|---|---|
| **Límites** | 999,99 · 1.000,00 · 1.000,01 · 4.999,99 · 5.000,00 · 5.000,01 | Análisis de valores límite: los errores `<` vs `<=` aparecen en los bordes |
| **Redondeo** | 0,50 → 0,01 · 1.003,00 → 15,05 · 0,49 → 0,00 | Valores donde solo `HALF_UP` da el resultado correcto (HALF_EVEN, DOWN o UP fallarían) |
| **Entradas inválidas** | -0,01 · -1.000 · `null` | Validaciones y mensajes de error |
| **Mockito** | `verify`, `ArgumentCaptor`, `never()`, `verifyNoInteractions` | El ledger registra la comisión correcta, y no registra nada si la entrada es inválida |

Las pruebas usan `@ParameterizedTest` con `@CsvSource`: una sola prueba se ejecuta con muchos valores.

### Mutation testing con PIT

PIT introduce errores pequeños en el código (cambia `<=` por `<`, cambia el modo de redondeo, elimina llamadas…) y vuelve a correr las pruebas. Si alguna prueba falla, el mutante está **muerto**; si todas pasan, el mutante **sobrevive** y las pruebas tienen un hueco.

- Mutadores: `STRONGER`
- Umbral mínimo: **90 %** de mutantes muertos (el build falla por debajo)
- Ámbito: clase `CommissionService`

| Mutación | La detecta |
|---|---|
| `monto <= 1000` → `monto < 1000` | 1.000,00 debe dar 10,00 (daría 15,00) |
| `HALF_UP` → `HALF_EVEN` | 0,50 debe dar 0,01 (daría 0,00) |
| Quitar `ledger.registrar(...)` | `verify(ledger).registrar(...)` |
| Quitar la validación de negativos | `montoNegativoLanzaError` |

---

## Ejercicio B · Integración con base de datos (`TransactionRepository`)

### Consultas

| Método | Rango | Uso |
|---|---|---|
| `findByCreatedAtBetweenOrderByCreatedAtAsc` | **cerrado** `[desde, hasta]` | Búsqueda general (Spring Data incluye ambos extremos) |
| `findByAccountIdAndCreatedAtBetween...` | cerrado, filtrando por cuenta | |
| `buscarEnPeriodo` (JPQL) | **semiabierto** `[desde, hasta)` | Reportes por día o mes: la transacción de medianoche no se cuenta dos veces |
| `totalPorCuentaEnPeriodo` | semiabierto | Suma por cuenta; devuelve 0 si no hay movimientos |

### Estrategia

- El esquema lo crea **Flyway** (`V1__crear_tabla_transactions.sql`) con SQL compatible con H2 y PostgreSQL. Hibernate solo valida (`ddl-auto=validate`).
- Los escenarios están en `TransactionRepositoryScenarios` y se ejecutan **dos veces**:
  - `TransactionRepositoryH2Test`: `@DataJpaTest` con H2 en memoria (rápido, sin dependencias).
  - `TransactionRepositoryPostgresTest`: **PostgreSQL real con Testcontainers** (`postgres:16-alpine`), usando `@ServiceConnection` y `@AutoConfigureTestDatabase(replace = NONE)`.
- Así se demuestra que la **migración a Postgres** no cambia el comportamiento.
- Sin Docker, la prueba de Testcontainers se omite automáticamente (`disabledWithoutDocker = true`) en lugar de fallar.

### Casos probados

Rango cerrado incluye ambos extremos · orden por fecha · filtro por cuenta · periodo semiabierto excluye el límite superior · rango vacío · rango invertido · suma por cuenta · suma sin movimientos = 0 · se conservan los decimales.

---

## Ejercicio C · Contratos (`POST /payments/authorize`)

### Contrato

```http
POST /payments/authorize
Content-Type: application/json

{"orderId":"ORD-1001","amount":150.75,"currency":"USD","cardToken":"tok_visa"}
```

| Respuesta | Significado | El cliente lanza / devuelve |
|---|---|---|
| `200 {"authorizationId":"AUTH-123","status":"APPROVED"}` | Pago aprobado | `aprobada() == true` |
| `200 {"status":"DECLINED"}` | Pago declinado | `aprobada() == false` |
| `4xx` | Solicitud rechazada | `PaymentRejectedException` |
| `5xx`, timeout, conexión cortada | Proveedor no disponible | `PaymentUnavailableException` |

### Pact: lo que se acuerda con el proveedor

`PaymentAuthorizePactTest` (consumidor `commission-app`, proveedor `payments-provider`) define 3 interacciones:

1. Pago **aprobado** (estado del proveedor: "la tarjeta tiene fondos").
2. Pago **declinado** (estado: "la tarjeta no tiene fondos").
3. **Monto negativo** → `422`.

Usa *matchers* por tipo (`stringType`, `decimalType`, regex `[A-Z]{3}` para la moneda) para que el contrato no dependa de valores exactos. Al pasar, genera el contrato en `target/pacts/commission-app-payments-provider.json`, que el proveedor verifica en su propio pipeline.

### WireMock: lo que el contrato no cubre

`PaymentClientWireMockTest` simula fallos del proveedor:

- `400`, `402`, `422` → rechazo
- `500`, `502`, `503` → indisponibilidad
- Respuesta lenta (2 s con timeout de 500 ms) → indisponibilidad
- Conexión cortada → indisponibilidad
- Respuesta sin `status` → indisponibilidad
- Además verifica el **JSON exacto** que envía el cliente (`equalToJson`).

---

## Resultados de la ejecución

Ejecutado en Windows 11 con Java 21 (Eclipse Adoptium), Maven 3.9.16 y Docker Desktop.

### 1. Todas las pruebas: `mvn test`

![Resultado de mvn test](capturas/01-mvn-test.png)

Ejecución completa de los tres ejercicios:

- **`Tests run: 70, Failures: 0, Errors: 0, Skipped: 0`** → las 70 pruebas pasaron y ninguna fue omitida.
- **`BUILD SUCCESS`** → el build terminó sin errores (1 min 06 s).
- La línea de arriba corresponde a **`TransactionRepositoryPostgresTest`**: 11 pruebas ejecutadas sobre **PostgreSQL real levantado con Testcontainers** (por eso tarda ~27 s, el tiempo de iniciar el contenedor). Esto evidencia la migración a Postgres del Ejercicio B.
- Las líneas `Hibernate: delete from transactions where id=?` son las sentencias SQL que se ejecutan al limpiar los datos antes de cada caso de prueba.

| Clase de prueba | Ejercicio | Pruebas |
|---|---|---|
| `CommissionServiceTest` | A | 35 |
| `TransactionRepositoryH2Test` | B (H2) | 10 |
| `TransactionRepositoryPostgresTest` | B (PostgreSQL + Testcontainers) | 11 |
| `PaymentAuthorizePactTest` | C (Pact) | 3 |
| `PaymentClientWireMockTest` | C (WireMock) | 11 |
| **Total** | | **70** |

### 2. Mutation testing en consola: `mvn test-compile org.pitest:pitest-maven:mutationCoverage`

![Resultado de PIT en consola](capturas/02-pit-consola.png)

Estadísticas de PIT sobre `CommissionService` (Ejercicio A):

- **`Line Coverage: 23/23 (100%)`** → las pruebas ejecutan todas las líneas de la clase.
- **`Generated 21 mutations Killed 21 (100%)`** → PIT introdujo 21 errores en el código (cambiar `<=` por `<`, cambiar el redondeo, eliminar validaciones, etc.) y las pruebas detectaron los 21.
- **`Mutations with no coverage 0. Test strength 100%`** → no queda código sin probar y cada mutante en código cubierto fue detectado.
- **`Ran 81 tests (3.86 tests per mutation)`** → número de ejecuciones de pruebas que hizo PIT para evaluar los mutantes.
- **`BUILD SUCCESS`** → se superó el umbral mínimo configurado (90 % de mutantes muertos y 90 % de cobertura de líneas).
- El mensaje sobre *Arcmutate Spring plugin* es solo un aviso de una extensión comercial de PIT; no afecta al resultado.

### 3. Reporte HTML de PIT: `target/pit-reports/index.html`

![Reporte HTML de PIT](capturas/03-pit-reporte.png)

El mismo resultado en el reporte que genera PIT:

- **Number of Classes: 1** → se analizó la clase `CommissionService`.
- **Line Coverage 23/23**, **Mutation Coverage 21/21** y **Test Strength 21/21**, todos al **100 %**.
- El desglose por paquete (`com.udla.estrategiapruebas.comisiones`) permite entrar a la clase y ver, línea por línea, cada mutación aplicada y la prueba que la detectó (*KILLED*).

---

## Pirámide de pruebas

```
            ▲   C · Contratos (Pact + WireMock)      pocas, verifican integración entre servicios
           ▲▲▲  B · Integración (@DataJpaTest)       algunas, con base de datos real
        ▲▲▲▲▲▲▲ A · Unitarias (JUnit + Mockito)      muchas, rápidas y aisladas
```

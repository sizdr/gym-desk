# Sistema Gimnasio

Aplicación de escritorio (JavaFX 21, Java 25, Maven) para administrar un gimnasio: socios, planes de membresía, cobro de membresías, métodos de pago, usuarios y configuración. Productos, ventas de mostrador e inventario quedaron fuera del alcance (ver [modelo-de-datos.md](modelo-de-datos.md#alcance)).

Arquitectura por capas (hexagonal): el dominio es Java puro y no depende de nada; la aplicación define casos de uso y puertos; infraestructura y UI implementan esos puertos o los consumen.

## Estado actual

| Capa | Estado |
|---|---|
| `domain` | Entidades, value objects y reglas creados a partir de la especificación |
| `application` | `Authenticate`, `GetGymInfo`, `GetSettings`/`UpdateSettings`, el catálogo de métodos de pago, los planes (con su ahorro), los usuarios (con el primer administrador) el cobro de membresías con su recibo y el resumen del día (tablero); `Authorizer`, `ValidationException` y `NotFoundException` en `shared/` |
| `infrastructure` | Conexión a PostgreSQL, migraciones (esquema, datos iniciales, planes, cobros y el recorte del alcance), transacciones `SERIALIZABLE` con reintento, repositorios de usuarios, configuración, folios, métodos de pago, planes, socios, membresías y cobros, `Argon2PasswordHasher`, recibo como archivo de texto, lectura del `.env` y creación del primer administrador al arrancar |
| `ui` | Arranque, acceso con `Authenticate`, menú lateral y cabecera con permisos por rol, Configuración y métodos de pago, el catálogo de Socios, y piezas comunes en `ui/common/`. El resto de las pantallas de negocio aún no existe: cada sección muestra qué le falta. Detalle y validación en [ui.md](ui.md) |

## Reporte técnico

[`reporte/Reporte-Gym-Desk.pdf`](reporte/Reporte-Gym-Desk.pdf) es el reporte del proyecto final, con los apartados de la guía. Su fuente es `reporte/reporte.html` (con `reporte.css`, las figuras de `reporte/img/` y las evidencias de `reporte/evidencias.md`). Se genera con:

```bash
scripts/docs/reporte/generar-reporte.sh
```

Levanta un PostgreSQL temporal en Docker con los scripts de `sql/`, corre las consultas y `06_pruebas.sql` para que los resultados del reporte salgan de la base, incluye el diccionario y lo imprime con Chrome (necesita también `pdftotext`). Las capturas salen de la app real sobre PostgreSQL con `./mvnw test -Dtest=ReporteCapturasTest -Dreporte.capturas=true` (luego se copian a `reporte/img/` y `reporte/evidencias.md`).

## Modelo de datos

Tablas, relaciones y reglas de la base: [modelo-de-datos.md](modelo-de-datos.md). El DBML de origen está en [modelo-de-datos.dbml](modelo-de-datos.dbml) y el diccionario de datos, en [diccionario-de-datos.md](diccionario-de-datos.md).

## Scripts SQL del proyecto final

La carpeta `sql/reconstruccion/` reconstruye la base sin la aplicación: esquema, datos de prueba, consultas, funciones, procedimiento y pruebas. Su orden de ejecución y la matriz de evidencias están en [`sql/README.md`](../sql/README.md). `sql/reconstruccion/crear-base.sh` los corre en el PostgreSQL de `docker-compose.yml`. En `sql/aplicacion/` está el SQL que ejecutan los repositorios de la aplicación.

## UI

Cómo está armada la capa de UI, cómo se arranca y qué se comprobó en cada entrega: [ui.md](ui.md).

## Contratos

Qué envía la UI a cada caso de uso, qué recibe y cómo falla (implementados y planeados): [contratos.md](contratos.md).

## Estructura

Paquete base: `dev.gimnasio.sistemagimnasio`. Lo marcado como *(planeado)* aún no existe en disco.

```
gym-desk/
├── pom.xml
├── docker-compose.yml           PostgreSQL de desarrollo (contraseña en .env, ver .env.example)
├── .github/workflows/           pruebas en GitHub Actions
├── docs/                        este README, contratos, modelo de datos y UI
├── scripts/dev/                 crear-admin-dev.sh (administrador de desarrollo)
├── scripts/demo/                crear-demo.sh y datos-demo.sql (base aparte para la demostración)
└── src/
    ├── main/java/dev/gimnasio/sistemagimnasio/
    │   ├── Launcher, App, Wiring        arranque y raíz de composición (conecta infraestructura y UI)
    │   │
    │   ├── domain/                      Java puro: reglas y conceptos del negocio
    │   │   ├── payment/                 Folio, CashPayment, PaymentMethod (lo comparten billing y sales)
    │   │   ├── shared/                  Money, DomainException
    │   │   ├── member/                  Member, Membership, Plan, MemberStatus, MembershipRules, Deactivation, Phone, Email
    │   │   ├── billing/                 MembershipPayment
    │   │   ├── sales/                   Sale, SaleLine
    │   │   ├── inventory/               Product, StockMovement, ProductCategory, MovementReason
    │   │   ├── settings/                GymSettings
    │   │   └── user/                    User, Role, Permission
    │   │
    │   ├── application/                 lo que el sistema hace
    │   │   ├── shared/                  Authorizer, ValidationException, NotFoundException
    │   │   ├── readmodel/               datos que comparten puertos, casos de uso y adaptadores: SearchMembersQuery, MemberSort,
    │   │   │                            PaymentRow, MembershipReceipt, GymHeader
    │   │   ├── port/out/                lo que la aplicación pide al exterior: UserRepository, UserCredentials, PasswordHasher,
    │   │   │                            SettingsRepository, FolioSeriesRepository, PaymentMethodRepository, PlanRepository,
    │   │   │                            MembershipPaymentRepository, MemberRepository, MembershipRepository, ReceiptPrinter, TransactionRunner
    │   │   └── usecase/                 una carpeta por caso de uso o por área: el caso, su command, su result y sus excepciones
    │   │       ├── authenticate/        Authenticate, AuthenticateCommand, AuthenticationException
    │   │       ├── gyminfo/             GetGymInfo, GymInfo
    │   │       ├── settings/            GetSettings, UpdateSettings, SettingsView, LogoFormat
    │   │       ├── paymentmethods/      List, Create, Update, SetActive y Delete de métodos de pago
    │   │       ├── plans/               ListPlans, PreviewPlanSavings, Create, Update, SetActive y DeletePlan
    │   │       ├── users/               ListUsers, Create, Update, SetActive y DeleteUser; CreateInitialAdmin
    │   │       ├── billing/             ListChargeOptions, PreviewMembershipCharge, ChargeMembership y el recibo
    │   │       └── (planeado)           alta, edición, borrado y búsqueda de socios, y resumen del día (ver contratos.md)
    │   │
    │   ├── infrastructure/              implementa los puertos
    │   │   ├── persistence/             DatabaseConfig, Database (HikariCP + Flyway), JdbiTransactionRunner, Postgres*Repository
    │   │   ├── security/                Argon2PasswordHasher
    │   │   ├── printing/                TextFileReceiptPrinter (recibo de cobro como archivo de texto)
    │   │   └── backup/                  (planeado) pg_dump diario
    │   │
    │   └── ui/                          una carpeta por pantalla (controlador + ViewModel); ver docs/ui.md
    │       ├── GymDeskUi                entrada de la capa de UI
    │       ├── startup/                 conexión, migraciones y reintento
    │       ├── login/                   acceso (LoginController, LoginViewModel)
    │       ├── shell/                   menú lateral, cabecera, rutas por permiso y avisos de secciones pendientes
    │       ├── common/                  Background, ErrorReport, FieldErrors, Session, Formats, Inputs, Dialogs, Themes…
    │       └── (planeado)               una carpeta por pantalla de negocio: plans/, settings/, members/, billing/…
    │
    ├── main/resources/
    │   ├── db/migration/                V1__esquema_inicial.sql (todo el modelo), V2__configuracion_inicial.sql (reglas y datos iniciales), V3__planes.sql (referencia mensual), V4__cobros.sql (tipo de cobro y operación), V5__alcance_proyecto.sql (quita productos, ventas e inventario)
    │   ├── fxml/  css/  fonts/  icons/  vistas, tema, Instrument Sans e iconos Lucide de la UI
    │   └── logback.xml                  registros a consola y archivo
    │
    ├── test/java/dev/gimnasio/sistemagimnasio/
    │   ├── domain/                      reglas del dominio, sin base ni JavaFX
    │   ├── application/                 casos de uso con repositorios falsos en memoria (application/fakes)
    │   ├── infrastructure/              repositorios y esquema contra PostgreSQL (Testcontainers) y el hasher
    │   └── ui/                          ViewModels y piezas comunes; capturas/ abre la UI real (opcional)
    └── test/resources/logback-test.xml  en las pruebas, solo avisos en consola
```

## Reglas de dependencia

- `domain` no importa nada de `application`, `infrastructure` ni `ui`, ni JavaFX ni librerías de persistencia.
- `application` depende solo de `domain`; define los puertos (`port/out`) que implementa `infrastructure`.
- Los puertos no importan casos de uso: lo que un puerto recibe o devuelve y también usa un caso de uso vive en `application/readmodel`.
- `ui` no importa `port/out`: solo habla con los casos de uso.
- `infrastructure` y `ui` dependen de `application` y `domain`, nunca entre sí.

## Tecnologías

En el `pom.xml`: JavaFX 21, PostgreSQL (driver JDBC), HikariCP, JDBI, Flyway, Argon2 (`argon2-jvm`), SLF4J 2 con Logback, JUnit 5 y Testcontainers.

La app corre en el classpath, sin `module-info.java`: Flyway y `argon2-jvm` no son módulos de Java, y `Launcher` arranca JavaFX sin necesitarlos.

## Desarrollo

```bash
./mvnw compile
./mvnw javafx:run    # lee DB_PASSWORD del .env
./mvnw test
```

Las pruebas corren también en GitHub Actions en cada PR y en cada cambio a `main` (`.github/workflows/pruebas.yml`). Allí, si las pruebas de PostgreSQL se omiten por un problema con Docker, el flujo falla en lugar de pasar en verde.

## Registros

Logback (`src/main/resources/logback.xml`) escribe en consola y en `~/.gym-desk/logs/gym-desk.log`, con un archivo por día (y otro más si pasa de 10 MB), 30 días de historial y 200 MB como máximo. La carpeta se cambia con la variable de entorno `GYM_DESK_LOG_DIR`. Ahí llegan los registros de la app (`System.Logger`, por `slf4j-jdk-platform-logging`) y los de HikariCP y Flyway. No se registran contraseñas.

## Base de datos (Docker)

Primera vez:

```bash
cp .env.example .env    # la primera vez: escribe tus contraseñas en .env
docker compose up -d
./mvnw javafx:run
```

`docker-compose.yml` levanta solo PostgreSQL 16 (base `gimnasio`, volumen persistente `pgdata`) con el usuario y la contraseña del `.env` (`DB_USER`, `DB_PASSWORD`); sin `DB_PASSWORD`, `docker compose` se niega a arrancar. El puerto 5432 solo escucha en `127.0.0.1`, así que otros equipos de la red no pueden conectarse. La app lee el mismo `.env`, así que la contraseña se escribe una sola vez.

La contraseña solo se aplica cuando el volumen se crea por primera vez. Con una base que ya existe, sigue siendo la de entonces; para cambiarla, cámbiala en la base y luego en `.env`:

```bash
docker compose exec db psql -U gimnasio -d gimnasio -c '\password gimnasio'
```

### Base de demostración

Para la demostración hay una base aparte, `gimnasio_demo`, en el mismo PostgreSQL. La de trabajo (`gimnasio`) no se toca, y los cobros de prueba nunca se mezclan con los reales (en la base los cobros no se pueden borrar).

```bash
scripts/demo/crear-demo.sh             # la crea; si ya existe, se detiene sin tocarla
scripts/demo/crear-demo.sh --rehacer   # la borra y la crea de nuevo, con las fechas de hoy
```

El script pide las cuentas para entrar (un administrador y, si quieres, una de Recepción y otra de Caja); las contraseñas no se guardan en ningún archivo, solo su hash Argon2id. Luego crea la base, le aplica las migraciones con el mismo código de la app (`MigrarDemo.java` → `Database.migrate`) y carga `scripts/demo/datos-demo.sql`: 23 socios en todos los estados, 8 planes, 4 métodos de pago y 25 cobros con los cuatro tipos, 3 de ellos de hoy. Las fechas son relativas al día en que se carga, en la zona horaria del equipo, así que siempre hay socios por vencer y vencidos.

Para usarla, cambia en tu `.env` `DB_URL=jdbc:postgresql://localhost:5432/gimnasio_demo`; para volver, regrésala a `.../gimnasio` (o borra la línea). `datos-demo.sql` se niega a cargarse en una base que no sea de demostración o que ya tenga cobros. `DemoDataTest` lo carga en un PostgreSQL de prueba y comprueba con el código de la app los estados, los ingresos de hoy, los folios, los tipos de cobro y esas protecciones.

### Variables de entorno

| Variable | Por defecto |
|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/gimnasio` |
| `DB_USER` | `gimnasio` |
| `DB_PASSWORD` | ninguno: es obligatoria; la misma con la que docker compose creó la base |
| `ADMIN_NAME` | `Administrador` |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | ninguno. Solo se usan si la base no tiene usuarios: al arrancar se crea con ellos el primer administrador. Después se pueden borrar del `.env`. |
| `GYM_DESK_LOG_DIR` | `~/.gym-desk/logs` (ver *Registros*). La lee Logback, así que solo cuenta como variable del sistema, no desde el `.env`. |

Cada variable se toma, en este orden, de las variables del sistema, del `.env` del directorio desde donde se ejecuta la app y, al final, del valor por defecto. Así puedes cambiar una sin editar el archivo (por ejemplo, en la configuración de ejecución de IntelliJ).

El `.env` tiene secretos y nunca se sube a git (`.gitignore` lo excluye); en el repositorio solo está `.env.example`, sin valores reales.

`Database.migrate` aplica con Flyway las migraciones de `db/migration`; `App` la llama al arrancar. Las pruebas de `infrastructure/persistence` levantan su propio PostgreSQL con Testcontainers y se omiten si Docker no está corriendo (ver [ui.md](ui.md#pruebas)).

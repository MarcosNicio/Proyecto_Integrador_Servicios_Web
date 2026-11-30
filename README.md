# Sistema Integrado de Gestión Veterinaria

Backend en Spring Boot para la gestión de citas, expediente clínico, inventario y caja de una veterinaria.

## Requisitos

- Java 21
- PostgreSQL 16 o superior
- Git

No es necesario instalar Maven: el proyecto incluye Maven Wrapper (`mvnw` / `mvnw.cmd`).

## Crear la base de datos en otra PC

El script con las 24 tablas y los datos iniciales está en [`database/veterinaria_db.sql`](database/veterinaria_db.sql).

### Opción 1: desde la terminal (psql)

1. Abre una terminal en la carpeta raíz del proyecto.

2. Si `psql` no se reconoce como comando, agrégalo al PATH o usa la ruta completa. En Windows suele estar en:

   ```
   C:\Program Files\PostgreSQL\<version>\bin\psql.exe
   ```

3. Crea la base de datos (te pedirá la contraseña del usuario `postgres`):

   ```bash
   psql -U postgres -h localhost -p 5433 -c "CREATE DATABASE veterinaria_db ENCODING 'UTF8';"
   ```

4. Ejecuta el script para crear las tablas y cargar los datos iniciales:

   ```bash
   psql -U postgres -h localhost -p 5433 -d veterinaria_db -f database/veterinaria_db.sql
   ```

   En Windows, si los acentos se ven mal, ejecuta antes en PowerShell:

   ```powershell
   $env:PGCLIENTENCODING = "UTF8"
   ```

> **Puerto:** el proyecto está configurado con el puerto **`5433`** porque la base se creó en PostgreSQL 18, que en la PC de desarrollo convive con PostgreSQL 16 (este último ocupa el `5432`). Cada versión instalada usa un puerto distinto: la primera toma el `5432` (el puerto por defecto), la siguiente el `5433`, etc. Si en tu PC PostgreSQL está en otro puerto (lo normal con una sola versión es `5432`), cambia `5433` por tu puerto en estos comandos y en la configuración del proyecto (ver [Configurar la conexión](#configurar-la-conexión)). Puedes confirmar el puerto en el valor de `port` del archivo `postgresql.conf` de tu versión.

### Opción 2: desde pgAdmin

1. Abre pgAdmin y conéctate a tu servidor.
2. Clic derecho en **Databases** → **Create** → **Database...**
3. Nombre: `veterinaria_db`, Encoding: `UTF8`, y guarda.
4. Selecciona `veterinaria_db` y abre **Tools** → **Query Tool**.
5. Abre el archivo `database/veterinaria_db.sql` (ícono de carpeta) y ejecútalo con **F5**.

### Verificar la instalación

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public';"
```

El resultado debe ser **24**.

### Volver a crear la base desde cero

El script falla si las tablas ya existen. Para reiniciar la base, bórrala y repite los pasos anteriores:

```bash
psql -U postgres -h localhost -p 5433 -c "DROP DATABASE IF EXISTS veterinaria_db;"
```

>  Esto elimina todos los datos de la base.

### Actualizar una base existente (migraciones)

Cuando el script cambia, no hace falta borrar la base: en `database/migraciones/` hay un archivo por cada cambio, que actualiza una base ya creada **sin borrar datos**. Una base creada desde cero con el script actual ya incluye todas las migraciones.

| Migración | Qué agrega | ¿Quién la corre? |
|---|---|---|
| `001_catalogos_checks_indices.sql` | Catálogo de consultorios, validaciones `CHECK` e índices | Quien haya creado su base antes del 23/11/2026 |

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -f database/migraciones/001_catalogos_checks_indices.sql
```

> Cada migración se corre **una sola vez**. Es todo o nada: si falla, no aplica ningún cambio. Si dice que una restricción "ya existe", esa base ya estaba actualizada.

### Validaciones e índices

Además de las llaves y los `UNIQUE`, la base rechaza datos imposibles aunque el backend no los valide. Por ejemplo:

| Validación | Ejemplo de lo que se rechaza |
|---|---|
| Rangos de horas y fechas | Una cita o un horario que termina antes de empezar |
| Precios, montos y costos | Valores negativos; pagos de 0 |
| Duraciones, pesos y cantidades | Un servicio de 0 minutos, una tarifa con peso máximo menor al mínimo, una venta de 0 piezas |
| Stock | Stock negativo |
| Renglones de una orden de cobro | Un renglón de tipo `SERVICIO` sin servicio, o de producto sin producto |

Si se rompe una validación, PostgreSQL rechaza el dato y la API responde **409** con el formato de [Manejo de errores](#manejo-de-errores). Aun así, cada módulo debe validar sus DTOs para devolver un mensaje claro (400).

También hay **23 índices** en las columnas que más se consultan (las mascotas de un cliente, las citas de un veterinario en un día, las notificaciones pendientes, etc.), porque PostgreSQL no indexa por sí solo las llaves foráneas. Todos se llaman `idx_*`, y las validaciones `chk_*`.

## Datos iniciales

El script carga:

- 3 tipos de consultorio (Consulta, Cirugía, Estética)
- 4 consultorios: Consultorio 1, Consultorio 2, Quirófano y Sala de Estética
- 5 categorías de servicio
- Horario de la clínica para los 7 días de la semana
- Usuario administrador para **desarrollo**:

  | Correo | Contraseña |
  |---|---|
  | `admin@veterinaria.com` | `admin123` |

  > Cámbiala antes de usar el sistema en producción.

### Si tu base se creó antes del 23/11/2026

La versión anterior del script traía al admin con un hash de ejemplo cuya contraseña nadie conocía, así que no se podía iniciar sesión. Para no recrear la base, actualiza solo ese dato:

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "UPDATE usuarios SET password_hash = '\$2a\$10\$kYmg.vd6XLls/qcLRqYQaOvINqml8sOgqi3U5gIVWBrrocxTvqv9S' WHERE correo = 'admin@veterinaria.com';"
```

> En pgAdmin (Query Tool) escribe el hash **sin** las diagonales invertidas: `'$2a$10$kYmg.vd6XLls/qcLRqYQaOvINqml8sOgqi3U5gIVWBrrocxTvqv9S'`.

## Configurar la conexión

La conexión está en `src/main/resources/application.properties`:

```properties
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5433/veterinaria_db}
spring.datasource.username=${DB_USERNAME:postgres}
spring.datasource.password=${DB_PASSWORD:}
```

La contraseña **no** se guarda en el repositorio: se lee de la variable de entorno `DB_PASSWORD`.

Si tu PostgreSQL usa otro puerto (por ejemplo `5432`), tienes dos opciones:

- **Sin tocar el código (recomendado):** define la variable `DB_URL` con tu puerto antes de ejecutar.
- **Cambiando el archivo:** reemplaza `5433` por tu puerto en `application.properties` (no subas ese cambio al repositorio).

Ejemplo en PowerShell:

```powershell
$env:DB_PASSWORD = "tu_contraseña"
$env:DB_URL = "jdbc:postgresql://localhost:5432/veterinaria_db"   # solo si tu puerto no es 5433
```

En Linux / macOS:

```bash
export DB_PASSWORD="tu_contraseña"
export DB_URL="jdbc:postgresql://localhost:5432/veterinaria_db"   # solo si tu puerto no es 5433
```

## Ejecutar el proyecto

Primero define `DB_PASSWORD` (y `DB_URL` si aplica) como se indica arriba, y luego:

```bash
# Windows
.\mvnw.cmd spring-boot:run

# Linux / macOS
./mvnw spring-boot:run
```

La aplicación se levanta en `http://localhost:8080`.

## Pruebas

Hay dos tipos: las **automáticas** (JUnit, se corren con Maven y comprueban todo en unos segundos) y las **manuales** (con la aplicación encendida, desde Swagger o PowerShell).

### Pruebas automáticas

**Requisitos:** la base `veterinaria_db` creada (con sus [migraciones](#actualizar-una-base-existente-migraciones) al día) y PostgreSQL encendido. Las pruebas usan la base real porque Hibernate valida que las entidades coincidan con las tablas.

```powershell
# Windows (PowerShell)
$env:DB_PASSWORD = "tu_contraseña"

.\mvnw.cmd test                                                            # todas
.\mvnw.cmd test "-Dtest=AuthRegistroTest"                                  # una clase
.\mvnw.cmd test "-Dtest=AuthControllerTest,AuthRegistroTest"               # varias clases
.\mvnw.cmd test "-Dtest=AuthRegistroTest#correoRepetidoDevuelve409AunqueCambienLasMayusculas"   # una sola prueba
```

```bash
# Linux / macOS
export DB_PASSWORD="tu_contraseña"
./mvnw test
./mvnw test -Dtest=AuthRegistroTest
```

> En PowerShell, `-Dtest=...` va **entre comillas**; sin ellas, PowerShell corta el parámetro.

Si todo sale bien, al final aparece:

```
[INFO] Tests run: 395, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

**No dejan basura en la base:** las pruebas que crean usuarios o clientes deshacen sus cambios al terminar. La única consecuencia visible es que los folios (`CLI-XXXX`) pueden saltarse números.

#### Qué prueba cada clase

| Clase | Pruebas | Qué comprueba |
|---|---|---|
| `VeterinariaApplicationTests` | 1 | La aplicación arranca y todas las entidades coinciden con la base |
| `common.config.CorsConfigTest` | 3 | El frontend en React (5173 / 3000) puede consumir la API y otros orígenes no |
| `common.config.OpenApiConfigTest` | 2 | Swagger UI y la especificación OpenAPI responden |
| `common.exception.GlobalExceptionHandlerTest` | 11 | Cada tipo de error responde con su código y el formato `ErrorResponse` |
| `common.util.JwtUtilTest` | 6 | Los tokens se generan, se validan y se rechazan si están alterados o vencidos |
| `common.security.SecurityConfigTest` | 6 | Rutas públicas y privadas, Swagger público y cifrado BCrypt |
| `common.security.JwtAuthenticationFilterTest` | 13 | El filtro JWT: token válido, ausente, inventado, falsificado o vencido, usuario desactivado, roles (401/403) |
| `auth.repository.UsuarioRepositoryTest` | 3 | El repositorio de usuarios contra la base |
| `auth.controller.AuthControllerTest` | 10 | Login: credenciales correctas e incorrectas, cuenta desactivada, validaciones y uso del token |
| `auth.controller.AuthMeTest` | 9 | `GET /api/auth/me` con tokens reales: perfil de cliente después del login, perfil de personal (veterinario y cajero), admin sin perfil, cuenta sin perfil, sin token, token inválido y cuenta desactivada (401), y login y registro siguen públicos |
| `auth.controller.AuthRegistroTest` | 13 | Registro: crea usuario y cliente vinculados, contraseña cifrada, token, login posterior, correo repetido y contraseñas débiles |
| `auth.service.AuthRegistroTransaccionTest` | 1 | Si falla la creación del cliente, tampoco se guarda el usuario |
| `personal.controller.PersonalControllerTest` | 19 | Personal: alta de veterinario y cajero, login del empleado nuevo, correo normalizado y repetido, cédula obligatoria, roles no permitidos, filtros, edición, desactivar/reactivar y permisos por rol |
| `servicios.controller.CategoriaServicioControllerTest` | 11 | Categorías de servicio: lista con y sin inactivas, detalle y 404, alta, nombre repetido (409), validaciones, edición, desactivar (409 si tiene servicios activos), reactivar y permisos por rol |
| `servicios.controller.ServicioControllerTest` | 13 | Catálogo de servicios: alta, tipo de consultorio activo / inexistente / desactivado, nombre repetido en la categoría, categoría inexistente o desactivada, validaciones, filtros de la lista, edición, desactivar y reactivar (400 si su categoría está inactiva) y permisos por rol |
| `servicios.controller.TarifaServicioControllerTest` | 17 | Tarifas y cotización: alta con especie normalizada, rangos contiguos, traslapes (409), validaciones, lista y filtro por especie, edición, borrado, cotización en los bordes de los rangos, precio base cuando ningún rango aplica y permisos por rol |
| `agenda.controller.ConsultorioControllerTest` | 15 | Consultorios: lista inicial y filtros por tipo y estado, detalle con nombre del tipo y 404, alta con nombre normalizado, nombre repetido (409), tipo inexistente (404) o desactivado (400), validaciones, edición (cambio de tipo, conservar el propio nombre, tipo desactivado), desactivar y reactivar, reactivar con el tipo desactivado (409) y permisos por rol |
| `agenda.controller.TipoConsultorioControllerTest` | 16 | Tipos de consultorio: lista con conteo de consultorios activos y filtro por estado, alta, nombre repetido (409), validaciones, edición, desactivar un tipo (409 si tiene consultorios o servicios activos, y los inactivos no cuentan), reactivar, el tipo desactivado deja de pasar la consulta del módulo de servicios y permisos por rol |
| `agenda.controller.DisponibilidadControllerTest` | 22 | Motor de disponibilidad: horarios cada duración del servicio, turno recortado al horario de la clínica, varios turnos, citas activas del veterinario, citas canceladas y no-show que liberan el horario, huecos que arrancan donde termina una cita más larga, bloqueos, consultorios del tipo (uno libre basta, todos ocupados, desactivados, servicio sin tipo), clínica cerrada, sin turno, servicio más largo que el hueco, horas que ya pasaron, fecha pasada (400), veterinario o servicio inexistente (404), persona que no es veterinario, veterinario de baja, servicio inactivo, parámetros inválidos y acceso por rol (401 sin sesión) |
| `agenda.controller.CitaControllerTest` | 18 | Agendar citas: el cliente agenda su mascota (queda `PENDIENTE` con consultorio y costo), costo con la tarifa de la especie y el peso (y precio base fuera de todo rango), admin y cajero agendan por cualquier cliente, mascota ajena (403), veterinario sin permiso (403) y sin sesión (401), el horario agendado deja de ofrecerse, mismo horario o encimado a medias (409), citas canceladas y no-show que liberan el horario, un consultorio distinto por cita simultánea y sin consultorio libre (409), servicio sin tipo de consultorio, fuera del turno o que no cabe en él (409), bloqueos, día sin turno, fecha pasada o con segundos (400), mascota, servicio o veterinario inexistentes (404), mascota de baja, servicio inactivo o persona que no es veterinario (400) y campos faltantes o notas muy largas (400) |
| `agenda.service.CitaConcurrenciaTest` | 2 | Agendado simultáneo con hilos reales (sin transacción de prueba): ocho peticiones al mismo horario con el mismo veterinario (gana una y siete reciben 409) y tres veterinarios al mismo horario con solo dos consultorios de Consulta (caben dos, en consultorios distintos). Sin el bloqueo de la fila del veterinario y de los consultorios, ambas fallan. Crean datos con el sufijo `@conc.test` y los borran antes y después |
| `agenda.controller.CitaReagendarControllerTest` | 13 | Reagendar citas: el cliente mueve su cita pendiente (solo cambia el horario), mover dentro de su propio horario y al mismo horario, horario ocupado o encimado a medias (409) y contiguo permitido, el horario liberado queda disponible para otra cita, cambio de veterinario (con horario libre, sin turno, ya ocupado), consultorio conservado si sigue libre y cambiado si se ocupó, sin consultorio libre (409), solo citas pendientes (409 en los otros cinco estados), cita ajena (403), admin y cajero sí, veterinario (403) y sin sesión (401), cita o veterinario inexistentes (404) y fecha pasada, segundos, persona que no es veterinario y campos faltantes (400) |
| `expediente.controller.ExpedienteControllerTest` | 4 | Historial clínico: consultas de la más reciente a la más antigua con sus recetas y las aplicaciones de cada una, carnet completo con la aplicación suelta, curva de peso (de la más antigua a la más reciente y sin las consultas que no midieron peso), antecedentes, mascota sin historial (listas vacías), permisos (cliente solo las suyas, veterinario y admin cualquiera, cajero 403, sin sesión 401) y mascota inexistente (404) |
| `expediente.controller.CarnetVacunacionControllerTest` | 4 | Carnet: vacuna suelta y desparasitación con fecha por omisión, sin descontar inventario, ligar a una consulta de la misma mascota (y no de otra), fecha de aplicación futura, próxima dosis no posterior, campos faltantes, mascota, producto o consulta inexistentes, mascota de baja, permisos (veterinario y admin registran; cliente y cajero 403; el dueño consulta su carnet) |
| `expediente.controller.ConsultaSoapControllerTest` | 8 | Guardar la consulta SOAP: consulta completa (peso de la mascota actualizado, receta, carnet, insumos descontados con su movimiento de inventario, cita `COMPLETADA` y orden de cobro de 754.00) y consulta mínima que solo cobra el servicio, permisos (el veterinario de la cita y el admin sí; otro veterinario, cajero y cliente 403; sin sesión 401), solo citas en atención y una sola consulta por cita (409), cita o producto inexistentes (404), insumos de tienda, inactivos o repetidos (400), stock insuficiente (409) y validaciones de campos, rangos y próxima dosis |
| `expediente.service.ConsultaSoapAtomicidadTest` | 1 | Con transacciones reales: si un insumo no tiene stock no queda nada de la consulta (ni receta, carnet, orden de cobro, peso nuevo, ni el descuento del insumo anterior) y la cita sigue en atención. Sus datos llevan el sufijo `@soap.atom.test` y se borran antes y después |
| `notificaciones.controller.NotificacionControllerTest` | 8 | Notificaciones: avisos automáticos al agendar y reagendar (bandeja `IN_APP` y correo en la bitácora), cliente sin cuenta web sin avisos, bandeja con filtros por tipo y categoría, programar (inmediata, a futuro en cola `PENDIENTE` y cola vencida despachada), recordatorio de 24 h una sola vez y solo para citas pendientes en la ventana, alerta de vacuna solo para la última dosis de cada biológico y sin duplicar, recibo de pago solo al completar el total, y permisos (bitácora, programar y ejecutar solo ADMIN; sin sesión 401) y validaciones |
| `common.util.PdfGeneradorTest` | 4 | Generador de PDFs sin base de datos: la receta es un PDF válido con membrete, veterinario y cédula, paciente, diagnóstico y dosificación; con datos opcionales vacíos no imprime `null`; el ticket trae folio, renglones, IVA, forma de pago y totales; y un ticket con 80 renglones ocupa varias páginas |
| `documentos.controller.DocumentoPdfControllerTest` | 4 | Descarga de PDFs: la receta (`application/pdf`, contenido, nombre del archivo y dirección guardada), permisos de la receta (veterinario y admin sí; otro cliente y cajero 403; sin sesión 401; inexistente 404), el recibo de una orden liquidada con su desglose y totales, y el recibo con la orden a medias (409), de otro cliente o del veterinario (403) y de cada uno de los pagos de una orden |
| `agenda.controller.HorarioClinicaControllerTest` | 19 | Horario de la clínica: consulta por cualquier rol con sesión, 401 sin sesión, guardado sin segundos, reenvío tal cual del `GET`, semana incompleta o con día repetido, día fuera de rango, campos faltantes, cierre antes de la apertura, hora inválida, turnos que quedarían fuera (409, no se guarda nada, lista de varios, más de diez) y permisos por rol |
| `agenda.repository.ConfigClinicaRepositoryTest` | 12 | Horario de la clínica, tipos de consultorio y consultorios contra la base: datos iniciales, búsquedas sin importar mayúsculas, filtros por tipo y activos, conteo de consultorios activos y reglas de la base (día repetido, cierre antes de la apertura, nombre de tipo repetido, consultorio sin tipo) |
| `personal.controller.BloqueoDisponibilidadControllerTest` | 18 | Bloqueos: alta con fechas sin segundos, ausencia que ya empezó, lista sin terminados salvo `incluirPasados`, motivo inválido, fin antes del inicio, bloqueo ya terminado, bloqueos encimados (409), seguidos permitidos, edición, borrado, historial intocable, bloqueo de otra persona (404) y permisos por rol |
| `personal.controller.HorarioPersonalControllerTest` | 25 | Turnos: alta con nombre del día y formato `HH:mm`, orden, segundos descartados, día fuera de rango, fin antes del inicio, turnos encimados (409), turnos seguidos permitidos, turnos fuera del horario de la clínica o en un día cerrado (409), turno que coincide exactamente con el horario, edición (sin chocar consigo mismo y hacia fuera del horario), borrado, turno de otra persona (404) y permisos por rol |
| `personal.service.PersonalAltaTransaccionTest` | 1 | Si falla el perfil de personal, tampoco se guarda la cuenta |
| `personal.repository.PersonalRepositoryTest` | 12 | Entidades de personal, turnos y bloqueos contra la base: vínculo con el usuario, filtros por rol, orden, bloqueos encimados y reglas de la base |

#### Si algo falla

| Error | Causa probable |
|---|---|
| `Connection refused` / `Connection to localhost:5433 refused` | PostgreSQL apagado o en otro puerto: define `DB_URL` (ver [Configurar la conexión](#configurar-la-conexión)) |
| `password authentication failed for user "postgres"` | `DB_PASSWORD` no está definida o es incorrecta |
| `Schema-validation: missing table` / `missing column` | La base no está al día: corre las migraciones o vuelve a crear la base |
| Errores raros después de cambiar de rama | Quedaron clases viejas compiladas: usa `.\mvnw.cmd clean test` |

### Pruebas manuales

Arranca la aplicación (`.\mvnw.cmd spring-boot:run`) y deja esa terminal abierta.

#### Desde Swagger

1. Abre http://localhost:8080/swagger-ui.html
2. Sección **Autenticación** → `POST /api/auth/login` → **Try it out** → cuerpo `{"correo": "admin@veterinaria.com", "password": "admin123"}` → **Execute**. Copia el `token` de la respuesta.
3. Botón **Authorize** (arriba a la derecha) → pega el token sin la palabra `Bearer` → **Authorize**.
4. Prueba cualquier endpoint, por ejemplo `GET /api/clientes`: debe responder **200**. Sin el paso 3 responde **401**.
5. Para el registro: `POST /api/auth/registro` con los datos de ejemplo que muestra Swagger. Debe responder **201** con el token y el folio del cliente.

#### Desde PowerShell

En **otra** terminal de PowerShell, pega primero esta función. Muestra el código HTTP y la respuesta de cada petición, aunque sea un error:

```powershell
$api = "http://localhost:8080/api"
function Invoke-Api($Metodo, $Ruta, $Cuerpo = $null, $Token = $null) {
    $p = @{ Method = $Metodo; Uri = "$api$Ruta"; ContentType = "application/json"; UseBasicParsing = $true }
    if ($Cuerpo) { $p.Body = $Cuerpo | ConvertTo-Json }
    if ($Token)  { $p.Headers = @{ Authorization = "Bearer $Token" } }
    try   { $r = Invoke-WebRequest @p; [pscustomobject]@{ Codigo = [int]$r.StatusCode; Respuesta = $r.Content | ConvertFrom-Json } }
    catch { [pscustomobject]@{ Codigo = [int]$_.Exception.Response.StatusCode; Respuesta = $_.ErrorDetails.Message | ConvertFrom-Json } }
}
```

Luego prueba cada caso:

```powershell
# 1. Login del admin → 200
$login = Invoke-Api POST "/auth/login" @{ correo = "admin@veterinaria.com"; password = "admin123" }
$login.Codigo
$token = $login.Respuesta.token

# 2. Ruta privada sin token → 401, con token → 200
(Invoke-Api GET "/clientes").Codigo
(Invoke-Api GET "/clientes" -Token $token).Codigo

# 3. Contraseña incorrecta → 401 "Correo o contraseña incorrectos"
(Invoke-Api POST "/auth/login" @{ correo = "admin@veterinaria.com"; password = "mala" }).Respuesta.message

# 4. Registro de un cliente → 201 con folio CLI-XXXX
$cliente = @{ correo = "prueba.manual@correo.com"; password = "MiClave123"; nombre = "Prueba"; apellidos = "Manual"; telefono = "5550001111" }
$reg = Invoke-Api POST "/auth/registro" $cliente
$reg.Codigo
$reg.Respuesta.cliente.codigoCliente

# 5. El mismo correo otra vez → 409 "El correo ya está registrado"
(Invoke-Api POST "/auth/registro" $cliente).Respuesta.message

# 6. Contraseña débil → 400 con el error del campo
$debil = $cliente.Clone(); $debil.correo = "otro@correo.com"; $debil.password = "Abc1"
(Invoke-Api POST "/auth/registro" $debil).Respuesta.errors

# 7. El cliente registrado inicia sesión → 200 con rol CLIENTE
(Invoke-Api POST "/auth/login" @{ correo = "prueba.manual@correo.com"; password = "MiClave123" }).Respuesta.rol
```

| Caso | Resultado esperado |
|---|---|
| 1. Login del admin | `200` |
| 2. Ruta privada | `401` sin token, `200` con token |
| 3. Contraseña incorrecta | `Correo o contraseña incorrectos` |
| 4. Registro | `201` y un folio como `CLI-0001` |
| 5. Correo repetido | `El correo ya está registrado` |
| 6. Contraseña débil | `password : La contraseña debe tener entre 8 y 72 caracteres` |
| 7. Login del cliente nuevo | `CLIENTE` |

#### Roles y pertenencia (módulo de clientes)

Comprueba los [permisos del módulo de clientes](#permisos-del-módulo-de-clientes): un CLIENTE solo puede ver y modificar **lo suyo**, y cada rol del personal solo lo que le corresponde. Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1.

Primero crea a los participantes: dos clientes (Ana y Beto), una mascota para cada uno y un cajero.

```powershell
# Dos clientes registrados → cada uno con su token y su perfil
$ana  = (Invoke-Api POST "/auth/registro" @{ correo = "ana.roles@correo.com";  password = "MiClave123"; nombre = "Ana";  apellidos = "Roles"; telefono = "5550002222" }).Respuesta
$beto = (Invoke-Api POST "/auth/registro" @{ correo = "beto.roles@correo.com"; password = "MiClave123"; nombre = "Beto"; apellidos = "Roles"; telefono = "5550003333" }).Respuesta
$tAna = $ana.token
$idAna = $ana.cliente.idCliente;  $idBeto = $beto.cliente.idCliente

# Una mascota para cada uno (Ana registra la suya, el admin la de Beto)
$mAna  = (Invoke-Api POST "/mascotas" @{ idCliente = $idAna;  nombre = "Firulais"; especie = "Perro"; sexo = "MACHO" } $tAna).Respuesta.idMascota
$mBeto = (Invoke-Api POST "/mascotas" @{ idCliente = $idBeto; nombre = "Michi";    especie = "Gato";  sexo = "HEMBRA" } $token).Respuesta.idMascota
```

El registro público solo crea clientes. El cajero se crea directo en la base, con la misma contraseña que el admin (`admin123`). Esta línea va en la terminal de **psql**, no en PowerShell:

```sql
INSERT INTO usuarios (correo, password_hash, rol, activo)
SELECT 'cajero.roles@correo.com', password_hash, 'CAJERO', true FROM usuarios WHERE correo = 'admin@veterinaria.com';
```

```powershell
$tCajero = (Invoke-Api POST "/auth/login" @{ correo = "cajero.roles@correo.com"; password = "admin123" }).Respuesta.token
```

Ahora prueba cada caso. Todos muestran solo el código HTTP:

```powershell
# 8. Ana consulta lo suyo → 200
(Invoke-Api GET "/clientes/$idAna" -Token $tAna).Codigo
(Invoke-Api GET "/clientes/usuario/$($ana.cliente.idUsuario)" -Token $tAna).Codigo
(Invoke-Api GET "/mascotas/$mAna" -Token $tAna).Codigo
(Invoke-Api GET "/mascotas/$mAna/antecedentes" -Token $tAna).Codigo

# 9. Ana intenta ver o modificar lo de Beto → 403
(Invoke-Api GET "/clientes/$idBeto" -Token $tAna).Codigo
(Invoke-Api GET "/clientes/codigo/$($beto.cliente.codigoCliente)" -Token $tAna).Codigo
(Invoke-Api PUT "/clientes/$idBeto" @{ nombre = "X"; apellidos = "X"; telefono = "5550000000" } $tAna).Codigo
(Invoke-Api GET "/mascotas/$mBeto" -Token $tAna).Codigo
(Invoke-Api GET "/mascotas/cliente/$idBeto" -Token $tAna).Codigo

# 10. Ana intenta pasarle su mascota a Beto → 403
(Invoke-Api PUT "/mascotas/$mAna" @{ idCliente = $idBeto; nombre = "Firulais"; especie = "Perro"; sexo = "MACHO" } $tAna).Codigo

# 11. Ana intenta quedarse con la cuenta de Beto (cambiando el idUsuario de su perfil) → 403
(Invoke-Api PUT "/clientes/$idAna" @{ idUsuario = $beto.cliente.idUsuario; nombre = "Ana"; apellidos = "Roles"; telefono = "5550002222" } $tAna).Codigo

# 12. Ana en funciones del personal → 403
(Invoke-Api GET "/clientes" -Token $tAna).Codigo
(Invoke-Api PATCH "/mascotas/$mAna/desactivar" -Token $tAna).Codigo
(Invoke-Api POST "/mascotas/$mAna/antecedentes" @{ tipo = "ALERGIA"; descripcion = "Polen" } $tAna).Codigo

# 13. El cajero ve a cualquier cliente → 200, pero no toca lo clínico → 403
(Invoke-Api GET "/clientes" -Token $tCajero).Codigo
(Invoke-Api GET "/clientes/$idBeto" -Token $tCajero).Codigo
(Invoke-Api POST "/mascotas/$mBeto/antecedentes" @{ tipo = "ALERGIA"; descripcion = "Polen" } $tCajero).Codigo
(Invoke-Api PATCH "/mascotas/$mBeto/desactivar" -Token $tCajero).Codigo

# 14. El admin registra el antecedente → 201
(Invoke-Api POST "/mascotas/$mBeto/antecedentes" @{ tipo = "ALERGIA"; descripcion = "Penicilina" } $token).Codigo

# 15. Mensaje del 403
(Invoke-Api GET "/clientes/$idBeto" -Token $tAna).Respuesta.message
```

| Caso | Resultado esperado |
|---|---|
| 8. Ana consulta lo suyo | `200` en las 4 |
| 9. Ana con lo de Beto | `403` en las 5 |
| 10. Pasar su mascota a otro cliente | `403` |
| 11. Cambiar la cuenta vinculada a su perfil | `403` |
| 12. Ana en funciones del personal | `403` en las 3 |
| 13. Cajero | `200`, `200`, `403`, `403` |
| 14. Admin crea un antecedente | `201` |
| 15. Mensaje | `No tienes permiso para acceder o modificar la información de otro cliente` |

#### Personal (alta y gestión)

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1.

```powershell
# 16. Alta de una veterinaria → 201
$vet = @{ correo = "laura.prueba@veterinaria.com"; password = "Inicial123"; rol = "VETERINARIO"; nombre = "Laura"; apellidos = "Zamora"; telefono = "5551112222"; cedulaProfesional = "12345678"; especialidadEspecies = "Perros, Gatos" }
$alta = Invoke-Api POST "/personal" $vet $token
$alta.Codigo
$idVet = $alta.Respuesta.idPersonal

# 17. El mismo correo otra vez → 409
(Invoke-Api POST "/personal" $vet $token).Codigo

# 18. Veterinario sin cédula → 400 con el mensaje
$sinCedula = $vet.Clone(); $sinCedula.correo = "otro.vet@veterinaria.com"; $sinCedula.Remove("cedulaProfesional")
(Invoke-Api POST "/personal" $sinCedula $token).Respuesta.message

# 19. Rol no permitido → 400 con el error del campo
$rolMalo = $vet.Clone(); $rolMalo.correo = "otro.vet@veterinaria.com"; $rolMalo.rol = "ADMIN"
(Invoke-Api POST "/personal" $rolMalo $token).Respuesta.errors

# 20. Alta de un cajero (sin cédula) → 201
(Invoke-Api POST "/personal" @{ correo = "pedro.prueba@veterinaria.com"; password = "Inicial123"; rol = "CAJERO"; nombre = "Pedro"; apellidos = "Alvarez"; telefono = "5553334444" } $token).Codigo

# 21. Lista filtrada: solo veterinarios → solo aparece Laura
(Invoke-Api GET "/personal?rol=VETERINARIO" -Token $token).Respuesta | Select-Object idPersonal, correo, rol, activo

# 22. Editar el perfil → 200 con el teléfono nuevo
(Invoke-Api PUT "/personal/$idVet" @{ nombre = "Laura"; apellidos = "Zamora"; telefono = "5559998888"; cedulaProfesional = "12345678" } $token).Respuesta.telefono

# 23. La veterinaria inicia sesión y consulta su perfil → 200
$tVet = (Invoke-Api POST "/auth/login" @{ correo = "laura.prueba@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api GET "/personal/mi-perfil" -Token $tVet).Respuesta.correo

# 24. La veterinaria intenta ver la lista del personal → 403
(Invoke-Api GET "/personal" -Token $tVet).Codigo

# 25. Desactivar → 204; su token deja de servir (401) y ya no puede iniciar sesión (403)
(Invoke-Api PATCH "/personal/$idVet/desactivar" -Token $token).Codigo
(Invoke-Api GET "/personal/mi-perfil" -Token $tVet).Codigo
(Invoke-Api POST "/auth/login" @{ correo = "laura.prueba@veterinaria.com"; password = "Inicial123" }).Codigo

# 26. Reactivar → 200 y vuelve a iniciar sesión
(Invoke-Api PATCH "/personal/$idVet/reactivar" -Token $token).Respuesta.activo
(Invoke-Api POST "/auth/login" @{ correo = "laura.prueba@veterinaria.com"; password = "Inicial123" }).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 16. Alta de veterinaria | `201` |
| 17. Correo repetido | `409` |
| 18. Veterinario sin cédula | `La cédula profesional es obligatoria para veterinarios` |
| 19. Rol `ADMIN` | Columna `rol`: `El rol debe ser VETERINARIO o CAJERO` |
| 20. Alta de cajero sin cédula | `201` |
| 21. Filtro por rol | Solo `laura.prueba@veterinaria.com`, con rol `VETERINARIO` |
| 22. Edición | `5559998888` |
| 23. Su propio perfil | `laura.prueba@veterinaria.com` |
| 24. Veterinaria en la lista del personal | `403` |
| 25. Desactivar | `204`, `401`, `403` |
| 26. Reactivar | `True`, `200` |

#### Horarios del personal

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1. Primero da de alta a un veterinario para asignarle turnos:

```powershell
# 27. Alta de un veterinario para las pruebas → 201
$alta = Invoke-Api POST "/personal" @{ correo = "mario.horarios@veterinaria.com"; password = "Inicial123"; rol = "VETERINARIO"; nombre = "Mario"; apellidos = "Horarios"; telefono = "5556667777"; cedulaProfesional = "87654321" } $token
$alta.Codigo
$idVet = $alta.Respuesta.idPersonal

# 28. Turno del lunes de 08:00 a 14:00 → 201 con nombreDia "Lunes"
$turno = Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 1; horaInicio = "08:00"; horaFin = "14:00" } $token
$turno.Codigo
$turno.Respuesta.nombreDia
$idTurno = $turno.Respuesta.idHorario

# 29. Turno que se encima (12:00-18:00) → 409 con el turno que choca
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 1; horaInicio = "12:00"; horaFin = "18:00" } $token).Respuesta.message

# 30. Turno seguido (14:00-18:00) → 201
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 1; horaInicio = "14:00"; horaFin = "18:00" } $token).Codigo

# 31. Fin antes del inicio → 400
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 2; horaInicio = "14:00"; horaFin = "08:00" } $token).Codigo

# 32. Día 7 → 400 con el error del campo
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 7; horaInicio = "08:00"; horaFin = "14:00" } $token).Respuesta.errors

# 33. Turno del sábado y lista de la semana → ordenada por día y hora
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 6; horaInicio = "09:00"; horaFin = "13:00" } $token).Codigo
(Invoke-Api GET "/personal/$idVet/horarios" -Token $token).Respuesta | Select-Object nombreDia, horaInicio, horaFin

# 34. Editar el turno del lunes para que termine a las 13:00 → 200
(Invoke-Api PUT "/personal/$idVet/horarios/$idTurno" @{ diaSemana = 1; horaInicio = "08:00"; horaFin = "13:00" } $token).Respuesta.horaFin

# 35. El veterinario consulta sus turnos → 3 turnos
$tVet = (Invoke-Api POST "/auth/login" @{ correo = "mario.horarios@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api GET "/personal/mi-perfil/horarios" -Token $tVet).Respuesta.Count

# 36. El veterinario intenta agregarse un turno → 403
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 3; horaInicio = "08:00"; horaFin = "14:00" } $tVet).Codigo

# 37. Borrar el turno del lunes → 204
(Invoke-Api DELETE "/personal/$idVet/horarios/$idTurno" -Token $token).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 27. Alta del veterinario | `201` |
| 28. Turno del lunes | `201` y `Lunes` |
| 29. Turno encimado | `El turno se encima con el turno del Lunes de 08:00 a 14:00` |
| 30. Turno seguido | `201` |
| 31. Fin antes del inicio | `400` |
| 32. Día 7 | Columna `diaSemana`: `El día de la semana debe estar entre 0 (domingo) y 6 (sábado)` |
| 33. Lista de la semana | `Lunes 08:00-14:00`, `Lunes 14:00-18:00`, `Sábado 09:00-13:00` |
| 34. Edición | `13:00` |
| 35. Sus turnos | `3` |
| 36. El veterinario se agrega un turno | `403` |
| 37. Borrar | `204` |

#### Bloqueos de agenda

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1. Primero da de alta a un veterinario:

```powershell
# 38. Alta de un veterinario para las pruebas → 201
$alta = Invoke-Api POST "/personal" @{ correo = "sofia.bloqueos@veterinaria.com"; password = "Inicial123"; rol = "VETERINARIO"; nombre = "Sofía"; apellidos = "Bloqueos"; telefono = "5558889999"; cedulaProfesional = "11223344" } $token
$alta.Codigo
$idVet = $alta.Respuesta.idPersonal

# 39. Vacaciones del 22 al 27 de diciembre de 2030 → 201
$vac = Invoke-Api POST "/personal/$idVet/bloqueos" @{ fechaInicio = "2030-12-22T00:00"; fechaFin = "2030-12-27T00:00"; motivo = "PERSONAL"; notas = "Vacaciones" } $token
$vac.Codigo
$idVac = $vac.Respuesta.idBloqueo

# 40. Cirugía que se encima con las vacaciones → 409 con el bloqueo que choca
(Invoke-Api POST "/personal/$idVet/bloqueos" @{ fechaInicio = "2030-12-26T10:00"; fechaFin = "2030-12-26T14:00"; motivo = "CIRUGIA" } $token).Respuesta.message

# 41. Día libre justo después de las vacaciones → 201
(Invoke-Api POST "/personal/$idVet/bloqueos" @{ fechaInicio = "2030-12-27T00:00"; fechaFin = "2030-12-28T00:00"; motivo = "DIA_LIBRE" } $token).Codigo

# 42. Bloqueo que ya terminó → 400
(Invoke-Api POST "/personal/$idVet/bloqueos" @{ fechaInicio = "2020-01-01T08:00"; fechaFin = "2020-01-02T08:00"; motivo = "PERSONAL" } $token).Respuesta.message

# 43. Motivo inválido → 400 con el error del campo
(Invoke-Api POST "/personal/$idVet/bloqueos" @{ fechaInicio = "2030-11-01T08:00"; fechaFin = "2030-11-01T14:00"; motivo = "VACACIONES" } $token).Respuesta.errors

# 44. Lista de bloqueos → ordenada por fecha
(Invoke-Api GET "/personal/$idVet/bloqueos" -Token $token).Respuesta | Select-Object motivo, fechaInicio, fechaFin

# 45. Alargar las vacaciones hasta el 29 → choca con el día libre del 27 → 409
(Invoke-Api PUT "/personal/$idVet/bloqueos/$idVac" @{ fechaInicio = "2030-12-22T00:00"; fechaFin = "2030-12-29T00:00"; motivo = "PERSONAL" } $token).Codigo

# 46. Adelantar el inicio de las vacaciones al 20 → 200
(Invoke-Api PUT "/personal/$idVet/bloqueos/$idVac" @{ fechaInicio = "2030-12-20T00:00"; fechaFin = "2030-12-27T00:00"; motivo = "PERSONAL"; notas = "Vacaciones" } $token).Respuesta.fechaInicio

# 47. La veterinaria consulta sus bloqueos → 2
$tVet = (Invoke-Api POST "/auth/login" @{ correo = "sofia.bloqueos@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api GET "/personal/mi-perfil/bloqueos" -Token $tVet).Respuesta.Count

# 48. La veterinaria intenta registrarse un bloqueo → 403
(Invoke-Api POST "/personal/$idVet/bloqueos" @{ fechaInicio = "2030-10-01T08:00"; fechaFin = "2030-10-01T14:00"; motivo = "CIRUGIA" } $tVet).Codigo

# 49. Cancelar las vacaciones → 204
(Invoke-Api DELETE "/personal/$idVet/bloqueos/$idVac" -Token $token).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 38. Alta del veterinario | `201` |
| 39. Vacaciones | `201` |
| 40. Cirugía encimada | `El bloqueo se encima con otro bloqueo (PERSONAL) del 2030-12-22 00:00 al 2030-12-27 00:00` |
| 41. Día libre seguido | `201` |
| 42. Bloqueo ya terminado | `El bloqueo ya terminó: la fecha de fin debe ser futura` |
| 43. Motivo inválido | Columna `motivo`: `El motivo debe ser PERSONAL, CIRUGIA o DIA_LIBRE` |
| 44. Lista | `PERSONAL 2030-12-22T00:00 → 2030-12-27T00:00` y `DIA_LIBRE 2030-12-27T00:00 → 2030-12-28T00:00` |
| 45. Alargar hasta chocar | `409` |
| 46. Adelantar el inicio | `2030-12-20T00:00` |
| 47. Sus bloqueos | `2` |
| 48. La veterinaria se registra un bloqueo | `403` |
| 49. Cancelar | `204` |

#### Usuario que inició sesión (`/me`)

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1.

```powershell
# 50. Admin → 200, rol ADMIN y sin perfiles
$me = Invoke-Api GET "/auth/me" -Token $token
$me.Codigo
$me.Respuesta | Select-Object correo, rol, cliente, personal

# 51. Sin token → 401 (aunque esté dentro de /api/auth)
(Invoke-Api GET "/auth/me").Codigo

# 52. Un cliente se registra, vuelve a iniciar sesión y obtiene su idCliente → número
$null = Invoke-Api POST "/auth/registro" @{ correo = "ana.me@correo.com"; password = "MiClave123"; nombre = "Ana"; apellidos = "Me"; telefono = "5551230000" }
$tCliente = (Invoke-Api POST "/auth/login" @{ correo = "ana.me@correo.com"; password = "MiClave123" }).Respuesta.token
$meCliente = (Invoke-Api GET "/auth/me" -Token $tCliente).Respuesta
$meCliente.cliente.idCliente

# 53. Con ese idCliente consulta sus mascotas → 200
(Invoke-Api GET "/mascotas/cliente/$($meCliente.cliente.idCliente)" -Token $tCliente).Codigo

# 54. Un cajero obtiene su idPersonal → número
$null = Invoke-Api POST "/personal" @{ correo = "caja.me@veterinaria.com"; password = "Inicial123"; rol = "CAJERO"; nombre = "Pedro"; apellidos = "Me"; telefono = "5553330000" } $token
$tCajero = (Invoke-Api POST "/auth/login" @{ correo = "caja.me@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api GET "/auth/me" -Token $tCajero).Respuesta.personal.idPersonal
```

| Caso | Resultado esperado |
|---|---|
| 50. Admin | `200`, `ADMIN`, `cliente` y `personal` vacíos |
| 51. Sin token | `401` |
| 52. Cliente después del login | Un número (su `idCliente`) |
| 53. Sus mascotas con ese id | `200` |
| 54. Cajero | Un número (su `idPersonal`) |

#### Horario de la clínica

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1. **Al terminar, el horario original se restablece** (caso 64).

```powershell
# 55. Consultar el horario → 7 días, de domingo a sábado. Se guarda una copia para restablecerlo al final
$original = (Invoke-Api GET "/config/horarios-clinica" -Token $token).Respuesta
$original | Select-Object nombreDia, horaApertura, horaCierre, laborable

# 56. Cerrar el sábado a las 14:00 (todavía no hay turnos) → 200
$nueva = $original | ForEach-Object { $d = $_.PSObject.Copy(); if ($d.diaSemana -eq 6) { $d.horaCierre = "14:00" }; $d }
$r = Invoke-Api PUT "/config/horarios-clinica" $nueva $token
$r.Codigo
$r.Respuesta[6].horaCierre

# 57. Alta de una veterinaria con un turno el sábado (10:00-13:00) y otro el domingo (09:00-12:00) → 201, 201, 201
$alta = Invoke-Api POST "/personal" @{ correo = "marta.clinica@veterinaria.com"; password = "Inicial123"; rol = "VETERINARIO"; nombre = "Marta"; apellidos = "Clínica"; telefono = "5554443333"; cedulaProfesional = "55667788" } $token
$alta.Codigo
$idVet = $alta.Respuesta.idPersonal
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 6; horaInicio = "10:00"; horaFin = "13:00" } $token).Codigo
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 0; horaInicio = "09:00"; horaFin = "12:00" } $token).Codigo

# 58. Cerrar el sábado a las 12:00 dejaría fuera el turno de Marta → 409 con el turno afectado
$recorte = $nueva | ForEach-Object { $d = $_.PSObject.Copy(); if ($d.diaSemana -eq 6) { $d.horaCierre = "12:00" }; $d }
(Invoke-Api PUT "/config/horarios-clinica" $recorte $token).Respuesta.message

# 59. Dejar el domingo como no laborable también dejaría fuera su turno → 409
$domingoCerrado = $nueva | ForEach-Object { $d = $_.PSObject.Copy(); if ($d.diaSemana -eq 0) { $d.laborable = $false }; $d }
(Invoke-Api PUT "/config/horarios-clinica" $domingoCerrado $token).Respuesta.message

# 60. No se guardó nada de los dos intentos → domingo sigue laborable y el sábado cierra a las 14:00
(Invoke-Api GET "/config/horarios-clinica" -Token $token).Respuesta | Where-Object diaSemana -in 0, 6 | Select-Object nombreDia, horaCierre, laborable

# 61. Cierre antes de la apertura → 400 con el día afectado
$malo = $nueva | ForEach-Object { $d = $_.PSObject.Copy(); if ($d.diaSemana -eq 1) { $d.horaApertura = "20:00"; $d.horaCierre = "08:00" }; $d }
(Invoke-Api PUT "/config/horarios-clinica" $malo $token).Respuesta.message

# 62. Menos de 7 días → 400
(Invoke-Api PUT "/config/horarios-clinica" ($original | Select-Object -First 6) $token).Respuesta.message

# 63. La veterinaria consulta el horario → 200, pero no puede modificarlo → 403
$tVet = (Invoke-Api POST "/auth/login" @{ correo = "marta.clinica@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api GET "/config/horarios-clinica" -Token $tVet).Codigo
(Invoke-Api PUT "/config/horarios-clinica" $original $tVet).Codigo

# 64. Restablecer el horario original → 200 (sus turnos caben en el horario original)
(Invoke-Api PUT "/config/horarios-clinica" $original $token).Codigo
(Invoke-Api GET "/config/horarios-clinica" -Token $token).Respuesta | Select-Object nombreDia, horaApertura, horaCierre, laborable
```

| Caso | Resultado esperado |
|---|---|
| 55. Consultar | Los 7 días, de `Domingo` a `Sábado` |
| 56. Cerrar el sábado a las 14:00 | `200` y `14:00` |
| 57. Alta y turnos | `201`, `201`, `201` |
| 58. Sábado cierra a las 12:00 | `No se guardó el horario: 1 turno quedaría fuera del horario de la clínica: Marta Clínica, Sábado 10:00-13:00. Ajusta o borra esos turnos y vuelve a intentarlo.` |
| 59. Domingo no laborable | El mismo mensaje, con `Marta Clínica, Domingo 09:00-12:00` |
| 60. Nada se guardó | Domingo `14:00` y `True`; sábado `14:00` y `True` |
| 61. Cierre antes de la apertura | `El día Lunes: la hora de cierre debe ser posterior a la hora de apertura` |
| 62. Menos de 7 días | `Debes enviar el horario de los 7 días de la semana (0 = domingo … 6 = sábado), cada uno una sola vez` |
| 63. La veterinaria | `200` al consultar, `403` al modificar |
| 64. Restablecer | `200` y el horario como estaba al inicio |

#### Turnos dentro del horario de la clínica

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1. Con el horario original: domingo de 09:00 a 14:00, lunes a viernes de 08:00 a 20:00 y sábado de 08:00 a 18:00.

```powershell
# 65. Alta de una veterinaria para las pruebas → 201
$alta = Invoke-Api POST "/personal" @{ correo = "nora.turnos@veterinaria.com"; password = "Inicial123"; rol = "VETERINARIO"; nombre = "Nora"; apellidos = "Turnos"; telefono = "5557778888"; cedulaProfesional = "99887766" } $token
$alta.Codigo
$idVet = $alta.Respuesta.idPersonal

# 66. Turno del domingo que empieza antes de que abra la clínica (08:00-12:00) → 409
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 0; horaInicio = "08:00"; horaFin = "12:00" } $token).Respuesta.message

# 67. Turno del sábado que termina después del cierre (10:00-19:00) → 409
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 6; horaInicio = "10:00"; horaFin = "19:00" } $token).Respuesta.message

# 68. Turno que coincide exactamente con el horario del domingo (09:00-14:00) → 201
$turno = Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 0; horaInicio = "09:00"; horaFin = "14:00" } $token
$turno.Codigo
$idTurno = $turno.Respuesta.idHorario

# 69. Editar ese turno para que empiece a las 08:00 (antes de abrir) → 409; a las 10:00 → 200
(Invoke-Api PUT "/personal/$idVet/horarios/$idTurno" @{ diaSemana = 0; horaInicio = "08:00"; horaFin = "14:00" } $token).Codigo
(Invoke-Api PUT "/personal/$idVet/horarios/$idTurno" @{ diaSemana = 0; horaInicio = "10:00"; horaFin = "14:00" } $token).Codigo

# 70. Dejar el domingo como no laborable → 409 por el turno de Nora (Parte "Horario de la clínica");
#     se borra el turno, se cierra el domingo → 200, y ya no se puede asignar un turno ese día → 409
$original = (Invoke-Api GET "/config/horarios-clinica" -Token $token).Respuesta
$domingoCerrado = $original | ForEach-Object { $d = $_.PSObject.Copy(); if ($d.diaSemana -eq 0) { $d.laborable = $false }; $d }
(Invoke-Api PUT "/config/horarios-clinica" $domingoCerrado $token).Codigo
(Invoke-Api DELETE "/personal/$idVet/horarios/$idTurno" -Token $token).Codigo
(Invoke-Api PUT "/config/horarios-clinica" $domingoCerrado $token).Codigo
(Invoke-Api POST "/personal/$idVet/horarios" @{ diaSemana = 0; horaInicio = "09:00"; horaFin = "12:00" } $token).Respuesta.message

# Restablecer el horario original → 200
(Invoke-Api PUT "/config/horarios-clinica" $original $token).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 65. Alta de la veterinaria | `201` |
| 66. Empieza antes de la apertura | `El turno queda fuera del horario de la clínica del Domingo (09:00 a 14:00)` |
| 67. Termina después del cierre | `El turno queda fuera del horario de la clínica del Sábado (08:00 a 18:00)` |
| 68. Coincide con el horario | `201` |
| 69. Editar hacia fuera / dentro | `409`, `200` |
| 70. Cerrar el domingo | `409` (hay un turno), `204` (se borra), `200` (se cierra), `La clínica no abre el Domingo: no se puede asignar un turno ese día`, y `200` al restablecer |

#### Tipos de consultorio y consultorios

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1. Los datos de prueba terminan en "Manual" para borrarlos al final.

```powershell
# 71. Listar los tipos → Consulta (2 consultorios activos), Cirugía (1) y Estética (1)
(Invoke-Api GET "/consultorios/tipos" -Token $token).Respuesta | Select-Object idTipoConsultorio, nombre, activo, consultoriosActivos

# 72. Crear un tipo → 201; el mismo nombre con otras mayúsculas y espacios → 409
$tipo = Invoke-Api POST "/consultorios/tipos" @{ nombre = "Rayos X Manual"; descripcion = "Diagnóstico por imagen" } $token
$tipo.Codigo
$idTipo = $tipo.Respuesta.idTipoConsultorio
(Invoke-Api POST "/consultorios/tipos" @{ nombre = " rayos x MANUAL " } $token).Respuesta.message

# 73. Crear un consultorio de ese tipo → 201 con el nombre del tipo; nombre repetido → 409; tipo inexistente → 404
$sala = Invoke-Api POST "/consultorios" @{ nombre = "Sala RX Manual"; idTipoConsultorio = $idTipo } $token
$sala.Codigo
$sala.Respuesta.nombreTipo
$idSala = $sala.Respuesta.idConsultorio
(Invoke-Api POST "/consultorios" @{ nombre = "sala rx manual"; idTipoConsultorio = $idTipo } $token).Respuesta.message
(Invoke-Api POST "/consultorios" @{ nombre = "Otra sala Manual"; idTipoConsultorio = 999999 } $token).Codigo

# 74. Filtrar los consultorios por tipo → solo la sala nueva
(Invoke-Api GET "/consultorios?idTipo=$idTipo" -Token $token).Respuesta | Select-Object nombre, nombreTipo, activo

# 75. Desactivar el tipo con un consultorio activo → 409; desactivar la sala → 204; ahora el tipo → 204
(Invoke-Api PATCH "/consultorios/tipos/$idTipo/desactivar" -Token $token).Respuesta.message
(Invoke-Api PATCH "/consultorios/$idSala/desactivar" -Token $token).Codigo
(Invoke-Api PATCH "/consultorios/tipos/$idTipo/desactivar" -Token $token).Codigo

# 76. Con el tipo desactivado no se crea otra sala (400) ni se reactiva la sala (409)
(Invoke-Api POST "/consultorios" @{ nombre = "Sala RX 2 Manual"; idTipoConsultorio = $idTipo } $token).Respuesta.message
(Invoke-Api PATCH "/consultorios/$idSala/reactivar" -Token $token).Respuesta.message

# 77. Reactivar el tipo (200) y después la sala (200)
(Invoke-Api PATCH "/consultorios/tipos/$idTipo/reactivar" -Token $token).Codigo
(Invoke-Api PATCH "/consultorios/$idSala/reactivar" -Token $token).Codigo

# 78. Un cajero consulta los consultorios (200) pero no puede crear (403)
$null = Invoke-Api POST "/personal" @{ correo = "ines.consultorios@veterinaria.com"; password = "Inicial123"; rol = "CAJERO"; nombre = "Inés"; apellidos = "Consultorios"; telefono = "5552221111" } $token
$tCajero = (Invoke-Api POST "/auth/login" @{ correo = "ines.consultorios@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api GET "/consultorios" -Token $tCajero).Codigo
(Invoke-Api POST "/consultorios" @{ nombre = "Sala Cajero Manual"; idTipoConsultorio = $idTipo } $tCajero).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 71. Tipos | Consulta `2`, Cirugía `1` y Estética `1` consultorios activos |
| 72. Crear tipo | `201`; el repetido: `Ya existe un tipo de consultorio con el nombre 'rayos x MANUAL'` |
| 73. Crear consultorio | `201` y `Rayos X Manual`; el repetido: `Ya existe un consultorio con el nombre 'sala rx manual'`; tipo inexistente: `404` |
| 74. Filtro por tipo | Solo `Sala RX Manual`, de `Rayos X Manual`, activa |
| 75. Desactivar | `No se puede desactivar el tipo 'Rayos X Manual': tiene 1 consultorio(s) activo(s). Desactiva primero sus consultorios`, `204`, `204` |
| 76. Tipo desactivado | `El tipo de consultorio 'Rayos X Manual' está desactivado` y `No se puede reactivar el consultorio 'Sala RX Manual': su tipo 'Rayos X Manual' está desactivado. Reactiva primero el tipo` |
| 77. Reactivar | `200`, `200` |
| 78. Cajero | `200` al consultar, `403` al crear |

#### Servicios, tarifas y cotización

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1. Los datos de prueba terminan en "Manual" para borrarlos al final.

```powershell
# 79. Listar las categorías → las 5 iniciales: Consulta General, Vacunación, Estética, Urgencia y Cirugía
(Invoke-Api GET "/categorias-servicio" -Token $token).Respuesta | Select-Object idCategoria, nombre, activo

# 80. Crear una categoría → 201; repetida con otras mayúsculas y espacios → 409
$cat = Invoke-Api POST "/categorias-servicio" @{ nombre = "Radiografías Manual"; descripcion = "Imagen" } $token
$cat.Codigo
$idCat = $cat.Respuesta.idCategoria
(Invoke-Api POST "/categorias-servicio" @{ nombre = " RADIOGRAFÍAS manual " } $token).Codigo

# 81. Crear un servicio con tipo de consultorio activo → 201; repetido → 409; duración 0 → 400; categoría inexistente → 404
$idTipoConsulta = ((Invoke-Api GET "/consultorios/tipos" -Token $token).Respuesta | Where-Object nombre -eq "Consulta").idTipoConsultorio
$srv = Invoke-Api POST "/servicios" @{ idCategoria = $idCat; nombre = "Radiografía simple Manual"; descripcion = "Una placa"; duracionMinutos = 20; precioBase = 300.50; idTipoConsultorio = $idTipoConsulta } $token
$srv.Codigo
$idSrv = $srv.Respuesta.idServicio
(Invoke-Api POST "/servicios" @{ idCategoria = $idCat; nombre = "radiografía simple manual"; duracionMinutos = 20; precioBase = 100 } $token).Codigo
(Invoke-Api POST "/servicios" @{ idCategoria = $idCat; nombre = "Otra Manual"; duracionMinutos = 0; precioBase = 100 } $token).Codigo
(Invoke-Api POST "/servicios" @{ idCategoria = 999999; nombre = "Otra Manual"; duracionMinutos = 20; precioBase = 100 } $token).Codigo

# 82. Un tipo de consultorio desactivado no se acepta en un servicio → 404 (integración con consultorios)
$idTipoOff = (Invoke-Api POST "/consultorios/tipos" @{ nombre = "Tipo Desactivado Manual" } $token).Respuesta.idTipoConsultorio
$null = Invoke-Api PATCH "/consultorios/tipos/$idTipoOff/desactivar" -Token $token
(Invoke-Api POST "/servicios" @{ idCategoria = $idCat; nombre = "Con tipo apagado Manual"; duracionMinutos = 20; precioBase = 100; idTipoConsultorio = $idTipoOff } $token).Respuesta.message

# 83. Tarifas de Perro: 0-10 y 10-25 → 201 y 201 (contiguas); 5-15 se encima → 409
$t1 = Invoke-Api POST "/servicios/$idSrv/tarifas" @{ especie = "perro"; pesoMinKg = 0; pesoMaxKg = 10; precioCalculado = 210 } $token
$t1.Codigo
$t1.Respuesta.especie
(Invoke-Api POST "/servicios/$idSrv/tarifas" @{ especie = "Perro"; pesoMinKg = 10; pesoMaxKg = 25; precioCalculado = 350 } $token).Codigo
(Invoke-Api POST "/servicios/$idSrv/tarifas" @{ especie = "Perro"; pesoMinKg = 5; pesoMaxKg = 15; precioCalculado = 1 } $token).Respuesta.message

# 84. Cotizar: 5 kg → 210; 10 kg → 350; 25 kg y 40 kg → precio base; hámster → precio base
foreach ($caso in @(@("Perro", 5), @("Perro", 10), @("Perro", 25), @("Perro", 40), @("Hámster", 1))) {
    $c = (Invoke-Api GET "/servicios/$idSrv/calcular-precio?especie=$($caso[0])&pesoKg=$($caso[1])" -Token $token).Respuesta
    "{0} {1} kg -> {2} (tarifaAplicada: {3})" -f $caso[0], $caso[1], $c.precioFinal, $c.tarifaAplicada
}

# 85. Cubrir los pesos altos con otro rango (25-100 = 500) → 201; ahora 25 kg y 40 kg cobran 500
(Invoke-Api POST "/servicios/$idSrv/tarifas" @{ especie = "Perro"; pesoMinKg = 25; pesoMaxKg = 100; precioCalculado = 500 } $token).Codigo
(Invoke-Api GET "/servicios/$idSrv/calcular-precio?especie=Perro&pesoKg=40" -Token $token).Respuesta.precioFinal

# 86. Desactivar la categoría con el servicio activo → 409; desactivar el servicio → 204; ahora la categoría → 204
(Invoke-Api DELETE "/categorias-servicio/$idCat" -Token $token).Respuesta.message
(Invoke-Api DELETE "/servicios/$idSrv" -Token $token).Codigo
(Invoke-Api DELETE "/categorias-servicio/$idCat" -Token $token).Codigo

# 87. Con la categoría desactivada: no se reactiva el servicio (400); se reactiva la categoría (200) y luego el servicio (200)
(Invoke-Api PATCH "/servicios/$idSrv/reactivar" -Token $token).Respuesta.message
(Invoke-Api PATCH "/categorias-servicio/$idCat/reactivar" -Token $token).Codigo
(Invoke-Api PATCH "/servicios/$idSrv/reactivar" -Token $token).Codigo

# 88. Un cajero consulta y cotiza (200), pero no puede crear (403)
$null = Invoke-Api POST "/personal" @{ correo = "rosa.servicios@veterinaria.com"; password = "Inicial123"; rol = "CAJERO"; nombre = "Rosa"; apellidos = "Servicios"; telefono = "5553332222" } $token
$tCajero = (Invoke-Api POST "/auth/login" @{ correo = "rosa.servicios@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api GET "/servicios" -Token $tCajero).Codigo
(Invoke-Api GET "/servicios/$idSrv/calcular-precio?especie=Perro&pesoKg=5" -Token $tCajero).Codigo
(Invoke-Api POST "/servicios" @{ idCategoria = $idCat; nombre = "Cajero Manual"; duracionMinutos = 20; precioBase = 100 } $tCajero).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 79. Categorías | Consulta General, Vacunación, Estética, Urgencia y Cirugía |
| 80. Crear categoría | `201` y `409` |
| 81. Crear servicio | `201`, `409`, `400`, `404` |
| 82. Tipo desactivado | `No se encontró un tipo de consultorio activo con ID: …` |
| 83. Tarifas | `201` y `PERRO`; `201` (10-25 contigua); `El rango de peso (5 kg - 15 kg) para la especie 'PERRO' se traslapa con una tarifa existente en este servicio` |
| 84. Cotizar | Perro 5 kg `210` (true); Perro 10 kg `350` (true); Perro 25 kg `300.50` (false); Perro 40 kg `300.50` (false); Hámster 1 kg `300.50` (false) |
| 85. Cubrir pesos altos | `201` y `500` |
| 86. Desactivar | `No se puede desactivar la categoría 'Radiografías Manual': tiene 1 servicio(s) activo(s). Desactiva primero sus servicios`, `204`, `204` |
| 87. Reactivar | `No se puede reactivar el servicio porque su categoría 'Radiografías Manual' se encuentra inactiva`, `200`, `200` |
| 88. Cajero | `200`, `200`, `403` |

#### Tipo de consultorio en uso por un servicio

Usa la misma función `Invoke-Api` y el `$token` del admin del caso 1. Un tipo que usan servicios activos no se puede desactivar.

```powershell
# 89. Crear un tipo sin consultorios y un servicio activo que lo usa → 201 y 201
$idTipo = (Invoke-Api POST "/consultorios/tipos" @{ nombre = "Tipo En Uso Manual" } $token).Respuesta.idTipoConsultorio
$srv = Invoke-Api POST "/servicios" @{ idCategoria = 1; nombre = "Servicio En Uso Manual"; duracionMinutos = 20; precioBase = 100; idTipoConsultorio = $idTipo } $token
$srv.Codigo
$idSrv = $srv.Respuesta.idServicio

# 90. Desactivar el tipo mientras el servicio está activo → 409 con el número de servicios
(Invoke-Api PATCH "/consultorios/tipos/$idTipo/desactivar" -Token $token).Respuesta.message

# 91. Desactivar el servicio → 204; ahora sí se puede desactivar el tipo → 204
(Invoke-Api DELETE "/servicios/$idSrv" -Token $token).Codigo
(Invoke-Api PATCH "/consultorios/tipos/$idTipo/desactivar" -Token $token).Codigo

# 92. Reactivar el tipo → 200, y reactivar el servicio → 200 (su tipo vuelve a estar activo)
(Invoke-Api PATCH "/consultorios/tipos/$idTipo/reactivar" -Token $token).Codigo
(Invoke-Api PATCH "/servicios/$idSrv/reactivar" -Token $token).Codigo

# 93. Con el servicio activo otra vez, cambiarle el tipo libera el tipo anterior → 200 y luego 204
$idConsulta = ((Invoke-Api GET "/consultorios/tipos" -Token $token).Respuesta | Where-Object nombre -eq "Consulta").idTipoConsultorio
(Invoke-Api PUT "/servicios/$idSrv" @{ idCategoria = 1; nombre = "Servicio En Uso Manual"; duracionMinutos = 20; precioBase = 100; idTipoConsultorio = $idConsulta } $token).Codigo
(Invoke-Api PATCH "/consultorios/tipos/$idTipo/desactivar" -Token $token).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 89. Tipo y servicio | `201` |
| 90. Desactivar el tipo en uso | `No se puede desactivar el tipo 'Tipo En Uso Manual': lo usan 1 servicio(s) activo(s). Desactiva o cambia primero esos servicios` |
| 91. Desactivar servicio y luego el tipo | `204`, `204` |
| 92. Reactivar | `200`, `200` |
| 93. Cambiarle el tipo al servicio | `200` y `204` |

##### Disponibilidad de la agenda (casos 94 a 98)

Usan el lunes `2031-06-09` (la clínica abre de 08:00 a 20:00 y el servicio dura 30 minutos):

```powershell
# 94. Crear una veterinaria, su turno del lunes de 09:00 a 11:00 y un servicio de 30 min en el tipo "Consulta" → 201, 201 y 201
$idConsulta = ((Invoke-Api GET "/consultorios/tipos" -Token $token).Respuesta | Where-Object nombre -eq "Consulta").idTipoConsultorio
$altaA = Invoke-Api POST "/personal" @{ correo = "vera.agenda@veterinaria.com"; password = "Inicial123"; rol = "VETERINARIO"; nombre = "Vera"; apellidos = "Agenda"; telefono = "5557778888"; cedulaProfesional = "11223344" } $token
$altaA.Codigo
$idVetA = $altaA.Respuesta.idPersonal
(Invoke-Api POST "/personal/$idVetA/horarios" @{ diaSemana = 1; horaInicio = "09:00"; horaFin = "11:00" } $token).Codigo
$srvA = Invoke-Api POST "/servicios" @{ idCategoria = 1; nombre = "Consulta Agenda Manual"; duracionMinutos = 30; precioBase = 400; idTipoConsultorio = $idConsulta } $token
$srvA.Codigo
$idSrvA = $srvA.Respuesta.idServicio

# 95. Horarios libres del lunes → 200 con 09:00, 09:30, 10:00 y 10:30
(Invoke-Api GET "/agenda/disponibilidad?veterinarioId=$idVetA&servicioId=$idSrvA&fecha=2031-06-09" -Token $token).Respuesta.slots | Select-Object horaInicio, horaFin

# 96. Con un bloqueo de 10:00 a 10:30 desaparece el horario de las 10:00 → 201 y luego 09:00, 09:30 y 10:30
(Invoke-Api POST "/personal/$idVetA/bloqueos" @{ fechaInicio = "2031-06-09T10:00"; fechaFin = "2031-06-09T10:30"; motivo = "CIRUGIA" } $token).Codigo
(Invoke-Api GET "/agenda/disponibilidad?veterinarioId=$idVetA&servicioId=$idSrvA&fecha=2031-06-09" -Token $token).Respuesta.slots.horaInicio

# 97. El martes no tiene turno → 200 con la lista vacía y el motivo
$martes = (Invoke-Api GET "/agenda/disponibilidad?veterinarioId=$idVetA&servicioId=$idSrvA&fecha=2031-06-10" -Token $token).Respuesta
$martes.slots.Count
$martes.motivoSinHorarios

# 98. Fecha pasada → 400, veterinario inexistente → 404, sin token → 401
(Invoke-Api GET "/agenda/disponibilidad?veterinarioId=$idVetA&servicioId=$idSrvA&fecha=2020-01-01" -Token $token).Codigo
(Invoke-Api GET "/agenda/disponibilidad?veterinarioId=999999&servicioId=$idSrvA&fecha=2031-06-09" -Token $token).Codigo
(Invoke-Api GET "/agenda/disponibilidad?veterinarioId=$idVetA&servicioId=$idSrvA&fecha=2031-06-09").Codigo
```

| Caso | Resultado esperado |
|---|---|
| 94. Veterinaria, turno y servicio | `201`, `201`, `201` |
| 95. Horarios del lunes | `09:00`-`09:30`, `09:30`-`10:00`, `10:00`-`10:30`, `10:30`-`11:00` |
| 96. Con el bloqueo | `201`; horarios `09:00`, `09:30`, `10:30` |
| 97. Martes sin turno | `0` horarios y `El veterinario no tiene turno ese día` |
| 98. Fecha pasada, veterinario inexistente, sin token | `400`, `404`, `401` |

##### Agendar citas (casos 99 a 104)

Continúan con la veterinaria, el servicio y el turno de los casos 94 a 98 (lunes `2031-06-09`, turno 09:00-11:00, bloqueo de 10:00 a 10:30, servicio de 30 minutos):

```powershell
# 99. Registrar a Ana y a Beto, y una mascota para cada uno → 201 y 201
$ana  = (Invoke-Api POST "/auth/registro" @{ correo = "ana.citas@correo.com";  password = "MiClave123"; nombre = "Ana";  apellidos = "Citas"; telefono = "5550003333" }).Respuesta
$beto = (Invoke-Api POST "/auth/registro" @{ correo = "beto.citas@correo.com"; password = "MiClave123"; nombre = "Beto"; apellidos = "Citas"; telefono = "5550004444" }).Respuesta
$tAna  = (Invoke-Api POST "/auth/login" @{ correo = "ana.citas@correo.com";  password = "MiClave123" }).Respuesta.token
$tBeto = (Invoke-Api POST "/auth/login" @{ correo = "beto.citas@correo.com"; password = "MiClave123" }).Respuesta.token
$mAna  = Invoke-Api POST "/mascotas" @{ idCliente = $ana.cliente.idCliente;  nombre = "Firulais"; especie = "Perro"; sexo = "MACHO" } $tAna
$mBeto = Invoke-Api POST "/mascotas" @{ idCliente = $beto.cliente.idCliente; nombre = "Michi"; especie = "Gato"; sexo = "HEMBRA" } $tBeto
$mAna.Codigo; $mBeto.Codigo
$idMAna = $mAna.Respuesta.idMascota; $idMBeto = $mBeto.Respuesta.idMascota

# 100. Ana agenda a las 09:00 → 201, estado PENDIENTE, Consultorio 1 y costo 400 (precio base: la mascota no tiene peso)
$cita = Invoke-Api POST "/citas" @{ idMascota = $idMAna; idServicio = $idSrvA; idVeterinario = $idVetA; fechaHoraInicio = "2031-06-09T09:00:00"; notas = "Primera visita" } $tAna
$cita.Codigo
$cita.Respuesta | Select-Object idCita, estado, fechaHoraInicio, fechaHoraFin, costoEstimado, nombreConsultorio

# 101. Beto pide el mismo horario con la misma veterinaria → 409; ya no se ofrece, solo quedan 09:30 y 10:30
(Invoke-Api POST "/citas" @{ idMascota = $idMBeto; idServicio = $idSrvA; idVeterinario = $idVetA; fechaHoraInicio = "2031-06-09T09:00:00" } $tBeto).Codigo
(Invoke-Api GET "/agenda/disponibilidad?veterinarioId=$idVetA&servicioId=$idSrvA&fecha=2031-06-09" -Token $tBeto).Respuesta.slots.horaInicio

# 102. Ana no puede agendar la mascota de Beto → 403; el admin sí agenda a nombre de Beto → 201
(Invoke-Api POST "/citas" @{ idMascota = $idMBeto; idServicio = $idSrvA; idVeterinario = $idVetA; fechaHoraInicio = "2031-06-09T09:30:00" } $tAna).Codigo
$citaBeto = Invoke-Api POST "/citas" @{ idMascota = $idMBeto; idServicio = $idSrvA; idVeterinario = $idVetA; fechaHoraInicio = "2031-06-09T09:30:00" } $token
$citaBeto.Codigo

# 103. Dos peticiones al mismo tiempo por el último horario (10:30) → una da 201 y la otra 409
$pedidos = @(@{ id = $idMAna; t = $tAna }, @{ id = $idMBeto; t = $tBeto })
$pedidos | ForEach-Object -Parallel {
    $cuerpo = @{ idMascota = $_.id; idServicio = $using:idSrvA; idVeterinario = $using:idVetA; fechaHoraInicio = "2031-06-09T10:30:00" } | ConvertTo-Json
    try   { [int](Invoke-WebRequest -Method POST -Uri "http://localhost:8080/api/citas" -ContentType "application/json" -Body $cuerpo -Headers @{ Authorization = "Bearer $($_.t)" } -UseBasicParsing).StatusCode }
    catch { [int]$_.Exception.Response.StatusCode }
} | Sort-Object

# 104. Hora pasada → 400; un día en que no tiene turno (el martes) → 409; cajero o admin sin sesión de cliente: sin token → 401
(Invoke-Api POST "/citas" @{ idMascota = $idMAna; idServicio = $idSrvA; idVeterinario = $idVetA; fechaHoraInicio = "2020-01-06T09:00:00" } $tAna).Codigo
(Invoke-Api POST "/citas" @{ idMascota = $idMAna; idServicio = $idSrvA; idVeterinario = $idVetA; fechaHoraInicio = "2031-06-10T09:00:00" } $tAna).Codigo
(Invoke-Api POST "/citas" @{ idMascota = $idMAna; idServicio = $idSrvA; idVeterinario = $idVetA; fechaHoraInicio = "2031-06-09T09:00:00" }).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 99. Clientes y mascotas | `201`, `201` |
| 100. Ana agenda a las 09:00 | `201`; estado `PENDIENTE`, de 09:00 a 09:30, `Consultorio 1`, costo `400` |
| 101. Beto pide el mismo horario | `409`; la disponibilidad ahora muestra `09:30` y `10:30` |
| 102. Mascota ajena / admin agenda por Beto | `403` / `201` |
| 103. Dos peticiones simultáneas | `201` y `409` (nunca dos `201`) |
| 104. Hora pasada / día sin turno / sin token | `400`, `409`, `401` |

##### Reagendar citas (casos 105 a 108)

Continúan con las citas de los casos 100 a 103 (la de Ana a las 09:00 y la de Beto a las 09:30, ambas el lunes `2031-06-09`; las 10:00 están bloqueadas y las 10:30 las tomó una de las dos peticiones del caso 103):

```powershell
# 105. Darle a la veterinaria turno de miércoles y mover la cita de Ana al miércoles 10:00 → 201 y 200 (mismo costo y consultorio)
(Invoke-Api POST "/personal/$idVetA/horarios" @{ diaSemana = 3; horaInicio = "09:00"; horaFin = "11:00" } $token).Codigo
$mov = Invoke-Api PUT "/citas/$($cita.Respuesta.idCita)/reagendar" @{ fechaHoraInicio = "2031-06-11T10:00:00" } $tAna
$mov.Codigo
$mov.Respuesta | Select-Object estado, fechaHoraInicio, fechaHoraFin, costoEstimado, nombreConsultorio

# 106. Beto intenta pasar su cita a las 10:30 (ya tomada) → 409; al horario que dejó libre Ana (lunes 09:00) → 200
(Invoke-Api PUT "/citas/$($citaBeto.Respuesta.idCita)/reagendar" @{ fechaHoraInicio = "2031-06-09T10:30:00" } $tBeto).Codigo
(Invoke-Api PUT "/citas/$($citaBeto.Respuesta.idCita)/reagendar" @{ fechaHoraInicio = "2031-06-09T09:00:00" } $tBeto).Codigo

# 107. Ana no puede mover la cita de Beto → 403; sin token → 401
(Invoke-Api PUT "/citas/$($citaBeto.Respuesta.idCita)/reagendar" @{ fechaHoraInicio = "2031-06-11T09:00:00" } $tAna).Codigo
(Invoke-Api PUT "/citas/$($citaBeto.Respuesta.idCita)/reagendar" @{ fechaHoraInicio = "2031-06-11T09:00:00" }).Codigo

# 108. Cuando Michi ya llegó a la clínica (EN_SALA_ESPERA) su cita no se puede mover → 200 y 409
(Invoke-Api PATCH "/recepcion/citas/$($citaBeto.Respuesta.idCita)/llegada" -Token $token).Codigo
(Invoke-Api PUT "/citas/$($citaBeto.Respuesta.idCita)/reagendar" @{ fechaHoraInicio = "2031-06-11T09:00:00" } $tBeto).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 105. Turno de miércoles y mover la cita de Ana | `201`, `200`; `PENDIENTE`, de 10:00 a 10:30 del miércoles, costo `400`, `Consultorio 1` |
| 106. Horario tomado / horario liberado | `409` / `200` |
| 107. Cita ajena / sin token | `403` / `401` |
| 108. Marcar llegada y luego reagendar | `200`, `409` |

##### Consulta SOAP (casos 109 a 113)

Continúan con la cita de Michi de los casos 106 a 108 (ya está en `EN_SALA_ESPERA`) y con la veterinaria Vera:

```powershell
# 109. Crear un insumo y un medicamento con stock, y pasar la cita de Michi a EN_ATENCION → 201, 201 y 200
$ins = Invoke-Api POST "/inventario/productos" @{ sku = "SUERO-MANUAL"; nombre = "Suero Manual"; tipo = "INSUMO_CLINICO"; unidadMedida = "pieza"; precioUnitario = 50; stockInicial = 5 } $token
$med = Invoke-Api POST "/inventario/productos" @{ sku = "ANTIB-MANUAL"; nombre = "Antibiótico Manual"; tipo = "MEDICAMENTO"; unidadMedida = "caja"; precioUnitario = 100; stockInicial = 10 } $token
$ins.Codigo; $med.Codigo
$idIns = $ins.Respuesta.idProducto; $idMed = $med.Respuesta.idProducto
$idCitaM = $citaBeto.Respuesta.idCita
(Invoke-Api PATCH "/recepcion/citas/$idCitaM/atencion" -Token $token).Codigo

# 110. Un insumo sin stock suficiente → 409 y no se guarda nada (la cita sigue en atención y el stock intacto)
$tVera = (Invoke-Api POST "/auth/login" @{ correo = "vera.agenda@veterinaria.com"; password = "Inicial123" }).Respuesta.token
(Invoke-Api POST "/consultas-soap" @{ idCita = $idCitaM; motivoConsulta = "Vómito"; diagnostico = "Gastroenteritis"; insumos = @(@{ idProducto = $idIns; cantidad = 6 }) } $tVera).Codigo
(Invoke-Api GET "/recepcion/citas/$idCitaM" -Token $token).Respuesta.estado
(Invoke-Api GET "/inventario/productos/$idIns" -Token $token).Respuesta.stockActual

# 111. El cliente no puede guardar consultas → 403; sin token → 401
$cuerpoSoap = @{ idCita = $idCitaM; motivoConsulta = "Vómito"; diagnostico = "Gastroenteritis" }
(Invoke-Api POST "/consultas-soap" $cuerpoSoap $tBeto).Codigo
(Invoke-Api POST "/consultas-soap" $cuerpoSoap).Codigo

# 112. La veterinaria guarda la consulta completa → 201, cita COMPLETADA y total 754.00 (400 + 2 x 100 + 1 x 50, más 16 % de IVA)
$soap = Invoke-Api POST "/consultas-soap" @{
    idCita = $idCitaM; motivoConsulta = "Vómito desde ayer"; pesoKg = 4.2; temperaturaC = 38.6
    frecuenciaCardiaca = 140; frecuenciaRespiratoria = 30; diagnostico = "Gastroenteritis leve"; observacionesPlan = "Dieta blanda"
    receta = @{ medicamentosDosis = "Metronidazol 250 mg cada 12 h"; indicaciones = "Con comida" }
    insumos = @(@{ idProducto = $idMed; cantidad = 2 }, @{ idProducto = $idIns; cantidad = 1 })
    aplicaciones = @(@{ tipo = "VACUNA"; nombreBiologico = "Rabia"; lote = "L-1"; fechaProximaDosis = "2032-06-09" })
} $tVera
$soap.Codigo
$soap.Respuesta | Select-Object idConsulta, estadoCita, pesoKg, idOrdenCobro, totalOrdenCobro | Format-List

# 113. Comprobar el efecto: stock 8 y 4, peso de Michi 4.2, la orden aparece en la bandeja de caja, y no se guarda dos veces → 409
(Invoke-Api GET "/inventario/productos/$idMed" -Token $token).Respuesta.stockActual
(Invoke-Api GET "/inventario/productos/$idIns" -Token $token).Respuesta.stockActual
(Invoke-Api GET "/mascotas/$idMBeto" -Token $token).Respuesta.pesoActualKg
(Invoke-Api GET "/caja/ordenes/pendientes" -Token $token).Respuesta | Where-Object idOrden -eq $soap.Respuesta.idOrdenCobro | Select-Object idOrden, estado, total
(Invoke-Api POST "/consultas-soap" $cuerpoSoap $tVera).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 109. Productos y cita en atención | `201`, `201`, `200` |
| 110. Insumo sin stock | `409`; la cita sigue `EN_ATENCION`; stock `5` |
| 111. Cliente / sin token | `403` / `401` |
| 112. Consulta completa | `201`; `COMPLETADA`; total `754.00` |
| 113. Efectos y repetir | stock `8` y `4`; peso `4.2`; orden `PENDIENTE_COBRO` con total `754.00`; `409` |

##### Historial y carnet (casos 114 a 116)

Continúan con la consulta guardada de Michi en el caso 112:

```powershell
# 114. Beto (el dueño) ve el historial de Michi → 200 con 1 consulta, su receta, 1 vacuna en el carnet y el peso 4.2 en la curva
$hist = Invoke-Api GET "/expediente/mascota/$idMBeto" -Token $tBeto
$hist.Codigo
$hist.Respuesta.consultas.Count
$hist.Respuesta.consultas[0].recetas[0].medicamentosDosis
$hist.Respuesta.carnet.Count
$hist.Respuesta.curvaPeso.pesoKg

# 115. Ana no ve el historial de Michi → 403; el admin sí → 200; sin token → 401
(Invoke-Api GET "/expediente/mascota/$idMBeto" -Token $tAna).Codigo
(Invoke-Api GET "/expediente/mascota/$idMBeto" -Token $token).Codigo
(Invoke-Api GET "/expediente/mascota/$idMBeto").Codigo

# 116. La veterinaria registra una vacuna suelta para Michi → 201; con fecha futura → 400; Beto no puede registrar → 403; el carnet de Michi ya tiene 2 registros
(Invoke-Api POST "/carnet-vacunacion" @{ idMascota = $idMBeto; tipo = "VACUNA"; nombreBiologico = "Triple felina"; lote = "L-9"; fechaProximaDosis = "2032-06-09" } $tVera).Codigo
(Invoke-Api POST "/carnet-vacunacion" @{ idMascota = $idMBeto; tipo = "VACUNA"; nombreBiologico = "Triple felina"; fechaAplicacion = "2099-01-01" } $tVera).Codigo
(Invoke-Api POST "/carnet-vacunacion" @{ idMascota = $idMBeto; tipo = "VACUNA"; nombreBiologico = "Triple felina" } $tBeto).Codigo
(Invoke-Api GET "/carnet-vacunacion/mascota/$idMBeto" -Token $tBeto).Respuesta.nombreBiologico
(Invoke-Api GET "/carnet-vacunacion/mascota/$idMBeto" -Token $tAna).Codigo
```

| Caso | Resultado esperado |
|---|---|
| 114. Historial del dueño | `200`; `1` consulta con su receta `Metronidazol 250 mg cada 12 h`; `2` en el carnet si ya se hizo el caso 116, si no `1`; peso `4.2` |
| 115. Otro cliente / admin / sin token | `403` / `200` / `401` |
| 116. Vacuna suelta / fecha futura / cliente | `201` / `400` / `403`; el carnet muestra `Triple felina` y `Rabia`; otro cliente `403` |

##### Notificaciones (casos 117 a 119)

Continúan con las citas de Ana de los casos 100 y 105 (agendar y reagendar avisan por la bandeja y por correo):

```powershell
# 117. Ana ve en su bandeja los avisos de su cita (uno al agendar y otro al reagendar) → 200 y 2 avisos CONFIRMACION_CITA de la categoría CITAS
$bandeja = Invoke-Api GET "/notificaciones/mis-notificaciones" -Token $tAna
$bandeja.Codigo
$bandeja.Respuesta | Select-Object tipo, canal, categoria, estado, destino

# 118. El admin ejecuta los recordatorios bajo demanda → 200 con el resumen; la bitácora del admin muestra los correos (simulados, estado ENVIADA)
(Invoke-Api POST "/notificaciones/ejecutar-recordatorios" -Token $token).Codigo
(Invoke-Api GET "/notificaciones?canal=EMAIL&tipo=CONFIRMACION_CITA" -Token $token).Respuesta | Select-Object correoUsuario, estado

# 119. Un cliente no puede ver la bitácora ni ejecutar recordatorios → 403; sin token → 401
(Invoke-Api GET "/notificaciones" -Token $tAna).Codigo
(Invoke-Api POST "/notificaciones/ejecutar-recordatorios" -Token $tAna).Codigo
(Invoke-Api GET "/notificaciones/mis-notificaciones").Codigo
```

| Caso | Resultado esperado |
|---|---|
| 117. Bandeja de Ana | `200`; 2 avisos `CONFIRMACION_CITA`, canal `IN_APP`, estado `ENVIADA`, destino `/cliente/citas` |
| 118. Recordatorios y bitácora | `200`; correos de `ana.citas@correo.com` en `ENVIADA` |
| 119. Cliente / sin token | `403`, `403` / `401` |

##### Documentos PDF (casos 120 a 122)

Continúan con la consulta de Michi del caso 112 (con su receta y su orden de cobro de 754.00). Como las descargas no son JSON, usan esta función aparte, que guarda el PDF en la carpeta temporal y devuelve el código HTTP:

```powershell
function Get-Pdf($Ruta, $Token = $null, $Archivo = $null) {
    $h = @{}; if ($Token) { $h.Authorization = "Bearer $Token" }
    try {
        $r = Invoke-WebRequest -Uri "$api$Ruta" -Headers $h -UseBasicParsing -OutFile $Archivo -PassThru
        "$([int]$r.StatusCode) $($r.Headers['Content-Type'])"
    } catch { [int]$_.Exception.Response.StatusCode }
}

# 120. Beto (el dueño) descarga la receta de Michi → 200 application/pdf (abre el archivo para verla); Ana no puede → 403; sin token → 401
$idReceta = $soap.Respuesta.receta.idReceta
Get-Pdf "/recetas/$idReceta/pdf" $tBeto "$env:TEMPeceta.pdf"
(Get-Item "$env:TEMPeceta.pdf").Length
Get-Pdf "/recetas/$idReceta/pdf" $tAna
Get-Pdf "/recetas/$idReceta/pdf"

# 121. La orden de la consulta (754.00): con un abono de 300 todavía no hay recibo → 409; al liquidar se descarga → 200 application/pdf
$idOrden = $soap.Respuesta.idOrdenCobro
$abono = Invoke-Api POST "/caja/ordenes/$idOrden/cobrar" @{ pagos = @(@{ metodoPago = "EFECTIVO"; monto = 300 }) } $token
$idPago = $abono.Respuesta.pagos[0].idPago
Get-Pdf "/pagos/$idPago/pdf" $token
(Invoke-Api POST "/caja/ordenes/$idOrden/cobrar" @{ pagos = @(@{ metodoPago = "TARJETA"; monto = 454; referenciaPago = "AUT-1" }) } $token).Respuesta.estado
Get-Pdf "/pagos/$idPago/pdf" $tBeto "$env:TEMPecibo.pdf"
(Get-Item "$env:TEMPecibo.pdf").Length

# 122. Ana no puede bajar el recibo de Beto → 403; la veterinaria no accede a recibos → 403; pago inexistente → 404
Get-Pdf "/pagos/$idPago/pdf" $tAna
Get-Pdf "/pagos/$idPago/pdf" $tVera
Get-Pdf "/pagos/999999/pdf" $token
```

| Caso | Resultado esperado |
|---|---|
| 120. Receta del dueño / otro cliente / sin token | `200 application/pdf` con tamaño mayor a 0; `403`; `401` |
| 121. Recibo con la orden a medias / liquidada | `409`; `PAGADA` y luego `200 application/pdf` |
| 122. Otro cliente / veterinaria / inexistente | `403`, `403`, `404` |

#### Borrar las cuentas de prueba

Las pruebas manuales **sí guardan datos**. Para borrar una cuenta de prueba (primero su perfil de cliente, después el usuario):

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "DELETE FROM clientes WHERE id_usuario = (SELECT id_usuario FROM usuarios WHERE correo = 'prueba.manual@correo.com'); DELETE FROM usuarios WHERE correo = 'prueba.manual@correo.com';"
```

Para las pruebas de roles (Ana, Beto y el cajero) hay que borrar también sus mascotas y antecedentes, en este orden:

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "DELETE FROM antecedentes_clinicos WHERE id_mascota IN (SELECT m.id_mascota FROM mascotas m JOIN clientes c ON c.id_cliente = m.id_cliente JOIN usuarios u ON u.id_usuario = c.id_usuario WHERE u.correo LIKE '%.roles@correo.com'); DELETE FROM mascotas WHERE id_cliente IN (SELECT c.id_cliente FROM clientes c JOIN usuarios u ON u.id_usuario = c.id_usuario WHERE u.correo LIKE '%.roles@correo.com'); DELETE FROM clientes WHERE id_usuario IN (SELECT id_usuario FROM usuarios WHERE correo LIKE '%.roles@correo.com'); DELETE FROM usuarios WHERE correo LIKE '%.roles@correo.com';"
```

Para el cliente de la prueba de `/me`:

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "DELETE FROM clientes WHERE id_usuario = (SELECT id_usuario FROM usuarios WHERE correo = 'ana.me@correo.com'); DELETE FROM usuarios WHERE correo = 'ana.me@correo.com';"
```

Para los tipos y consultorios de prueba (la API no los borra, solo los desactiva; se borran primero los servicios que los usan, después los consultorios y al final el tipo):

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "DELETE FROM servicios WHERE nombre LIKE '%Manual'; DELETE FROM consultorios WHERE nombre LIKE '%Manual'; DELETE FROM tipos_consultorio WHERE nombre LIKE '%Manual';"
```

Para los servicios y categorías de prueba (la API no los borra, solo los desactiva; sus tarifas se borran solas). Se borran primero los servicios, después las categorías y, al final, el tipo de consultorio de prueba:

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "DELETE FROM servicios WHERE nombre LIKE '%Manual'; DELETE FROM categorias_servicio WHERE nombre LIKE '%Manual'; DELETE FROM tipos_consultorio WHERE nombre LIKE '%Manual';"
```

Para el personal de prueba basta con borrar sus usuarios: su perfil, turnos y bloqueos se borran solos (`ON DELETE CASCADE`):

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "DELETE FROM usuarios WHERE correo IN ('laura.prueba@veterinaria.com', 'pedro.prueba@veterinaria.com', 'mario.horarios@veterinaria.com', 'sofia.bloqueos@veterinaria.com', 'caja.me@veterinaria.com', 'marta.clinica@veterinaria.com', 'nora.turnos@veterinaria.com', 'ines.consultorios@veterinaria.com', 'rosa.servicios@veterinaria.com');"
```

Para los datos de los casos 94 a 113 (consultas, órdenes de cobro, citas, los clientes Ana y Beto con sus mascotas, la veterinaria con su turno y bloqueo, los productos y el servicio de prueba). Se borran primero lo más dependiente (órdenes, consultas, movimientos de inventario y citas), luego mascotas y clientes, y al final el personal, los productos y el servicio:

```bash
psql -U postgres -h localhost -p 5433 -d veterinaria_db -c "DELETE FROM pagos WHERE id_orden IN (SELECT id_orden FROM ordenes_cobro WHERE id_cita IN (SELECT id_cita FROM citas WHERE id_veterinario IN (SELECT p.id_personal FROM personal p JOIN usuarios u ON u.id_usuario = p.id_usuario WHERE u.correo = 'vera.agenda@veterinaria.com'))); DELETE FROM ordenes_cobro WHERE id_cita IN (SELECT id_cita FROM citas WHERE id_veterinario IN (SELECT p.id_personal FROM personal p JOIN usuarios u ON u.id_usuario = p.id_usuario WHERE u.correo = 'vera.agenda@veterinaria.com')); DELETE FROM consultas_soap WHERE id_veterinario IN (SELECT p.id_personal FROM personal p JOIN usuarios u ON u.id_usuario = p.id_usuario WHERE u.correo = 'vera.agenda@veterinaria.com'); DELETE FROM movimientos_inventario WHERE id_producto IN (SELECT id_producto FROM inventario_productos WHERE sku LIKE '%-MANUAL'); DELETE FROM citas WHERE id_veterinario IN (SELECT p.id_personal FROM personal p JOIN usuarios u ON u.id_usuario = p.id_usuario WHERE u.correo = 'vera.agenda@veterinaria.com'); DELETE FROM mascotas WHERE id_cliente IN (SELECT c.id_cliente FROM clientes c JOIN usuarios u ON u.id_usuario = c.id_usuario WHERE u.correo LIKE '%.citas@correo.com'); DELETE FROM clientes WHERE id_usuario IN (SELECT id_usuario FROM usuarios WHERE correo LIKE '%.citas@correo.com'); DELETE FROM usuarios WHERE correo LIKE '%.citas@correo.com' OR correo = 'vera.agenda@veterinaria.com'; DELETE FROM servicios WHERE nombre LIKE '%Manual'; DELETE FROM inventario_productos WHERE sku LIKE '%-MANUAL';"
```

## Documentación de la API (Swagger UI)

Con la aplicación en ejecución:

- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **Especificación OpenAPI (JSON):** http://localhost:8080/v3/api-docs

Para probar endpoints protegidos:

1. Ejecuta `POST /api/auth/login` (sección **Autenticación**) con `admin@veterinaria.com` / `admin123`.
2. Copia el valor de `token` de la respuesta.
3. Haz clic en **Authorize**, pega el token (sin el prefijo `Bearer`) y acepta. Desde ese momento, Swagger lo envía en cada petición.

## CORS (conexión con el frontend en React)

El navegador bloquea las peticiones de una página a un servidor con distinto origen (protocolo + dominio + puerto). Como el frontend en React corre en otro puerto que el backend (`8080`), la API indica qué orígenes tienen permiso mediante CORS.

La configuración está en `src/main/java/com/veterinaria/common/config/CorsConfig.java` y aplica a todas las rutas `/api/**`:

| Regla | Valor |
|---|---|
| Orígenes permitidos | Los definidos en `app.cors.allowed-origins` |
| Métodos | `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS` |
| Headers | `Authorization` (token JWT), `Content-Type`, `Accept` |
| Credenciales | Permitidas |
| Cache del preflight | 1 hora |

Orígenes permitidos por defecto (`application.properties`):

- `http://localhost:5173` → React con **Vite** (puerto por defecto)
- `http://localhost:3000` → React con **Create React App**

Si el frontend usa otro puerto o se publica en internet, cambia la lista sin tocar el código con la variable de entorno `CORS_ALLOWED_ORIGINS` (separada por comas):

```powershell
$env:CORS_ALLOWED_ORIGINS = "http://localhost:5173,https://mi-frontend.com"
```

> No uses `*` como origen: permitiría que cualquier sitio web consuma la API.

Si en la consola del navegador aparece `has been blocked by CORS policy`, revisa que la URL exacta del frontend (incluido el puerto) esté en la lista.

## Manejo de errores

Todos los errores de la API se responden con el mismo formato, gracias al manejador global `common/exception/GlobalExceptionHandler.java`:

```json
{
  "timestamp": "2026-11-23T10:15:00",
  "status": 404,
  "error": "Not Found",
  "message": "Mascota no encontrada con id 999",
  "path": "/api/mascotas/999"
}
```

En errores de validación se agrega `errors` con el mensaje de cada campo:

```json
{
  "status": 400,
  "message": "Datos inválidos",
  "errors": {
    "nombre": "El nombre es obligatorio",
    "correo": "Formato de correo inválido"
  }
}
```

### Excepciones disponibles para los módulos

En los servicios basta con lanzar la excepción adecuada; el manejador arma la respuesta:

| Excepción | Código | Cuándo usarla |
|---|---|---|
| `ResourceNotFoundException` | 404 | El registro buscado no existe |
| `BusinessException` | 400 | Se rompe una regla del negocio (ej. cita en fecha pasada) |
| `ConflictException` | 409 | Choca con datos existentes (ej. correo ya registrado) |
| `UnauthorizedException` | 401 | No se pudo comprobar quién es el usuario (ej. contraseña incorrecta en el login) |
| `ForbiddenException` | 403 | Se sabe quién es, pero no puede hacerlo (ej. un cliente que consulta la mascota de otro) |

```java
Mascota mascota = mascotaRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Mascota no encontrada con id " + id));
```

### Otros errores que se manejan automáticamente

| Situación | Código |
|---|---|
| DTO con `@Valid` que no cumple sus validaciones | 400 (con `errors`) |
| JSON mal formado, parámetro faltante o de tipo incorrecto | 400 |
| Ruta inexistente | 404 |
| Método HTTP no permitido en la ruta | 405 |
| La base de datos rechaza el dato (duplicado, llave foránea) | 409 |
| Error inesperado | 500 con mensaje genérico (el detalle solo se registra en el log) |

## JWT (tokens de autenticación)

La utilidad `common/util/JwtUtil.java` crea y verifica los tokens JWT que el frontend envía en cada petición (`Authorization: Bearer <token>`). Será usada por el módulo `auth` (login y filtro de seguridad).

| Método | Qué hace |
|---|---|
| `generarToken(correo, rol)` | Crea un token firmado con el correo, el rol y la fecha de caducidad |
| `esTokenValido(token)` | Verifica la firma y que no haya caducado |
| `obtenerCorreo(token)` | Devuelve el correo guardado en el token |
| `obtenerRol(token)` | Devuelve el rol guardado en el token |

### Configuración

| Propiedad | Variable de entorno | Por defecto |
|---|---|---|
| `app.jwt.secret` | `JWT_SECRET` | Clave de desarrollo (**cambiar en producción**) |
| `app.jwt.expiration-ms` | `JWT_EXPIRATION_MS` | `86400000` (24 horas) |

La clave secreta firma los tokens: quien la conozca puede fabricar tokens válidos, así que en producción debe definirse con `JWT_SECRET` y **nunca subirse al repositorio**. Debe tener al menos 32 caracteres; si es más corta, la aplicación no arranca.

```powershell
$env:JWT_SECRET = "una-clave-larga-y-aleatoria-de-al-menos-32-caracteres"
```

> Los datos del token no van cifrados (cualquiera puede leerlos): nunca se guardan contraseñas ni datos sensibles en él.

## Módulo de autenticación (`auth`)

Gestiona las cuentas de acceso al sistema (tabla `USUARIOS`): inicio de sesión, registro de clientes y protección de la API con JWT.

| Endpoint | Acceso | Qué hace |
|---|---|---|
| `POST /api/auth/login` | Público | Inicia sesión y devuelve un token |
| `POST /api/auth/registro` | Público | Crea la cuenta de un cliente y devuelve un token |

### Entidad y roles

- **`Usuario`** (`auth/entity/Usuario.java`): representa una fila de `USUARIOS` (correo, contraseña cifrada, rol, activo y fecha de creación). La contraseña **nunca** se guarda en texto plano.
- **`Rol`** (`auth/entity/Rol.java`): valores permitidos para el rol de un usuario.

| Rol | Acceso principal |
|---|---|
| `ADMIN` | Personal, configuración de la clínica y catálogos |
| `VETERINARIO` | Consultas, expediente clínico y recetas |
| `CAJERO` | Cobros, pagos y recibos |
| `CLIENTE` | Sus mascotas, citas e información personal |

### Repositorio

`UsuarioRepository` (`auth/repository/UsuarioRepository.java`):

| Método | Uso |
|---|---|
| `findByCorreo(correo)` | Buscar al usuario en el login |
| `existsByCorreo(correo)` | Evitar correos repetidos en el registro |

### Iniciar sesión: `POST /api/auth/login`

Endpoint público (no pide token). Recibe:

```json
{ "correo": "admin@veterinaria.com", "password": "admin123" }
```

Si las credenciales son correctas, responde **200**:

```json
{
  "token": "eyJhbGciOiJIUzUxMiJ9...",
  "tipo": "Bearer",
  "expiraEnMs": 86400000,
  "correo": "admin@veterinaria.com",
  "rol": "ADMIN"
}
```

El frontend guarda `token` y lo envía en cada petición como `Authorization: Bearer <token>`. Con `rol` decide qué opciones mostrar, y con `expiraEnMs` sabe cuándo vence la sesión (24 horas por defecto).

| Caso | Código | `message` |
|---|---|---|
| Credenciales correctas | **200** | — |
| Falta el correo o la contraseña, o el correo tiene un formato inválido | **400** | `Datos inválidos` (con `errors` por campo) |
| El correo no existe **o** la contraseña está mal | **401** | `Correo o contraseña incorrectos` |
| Credenciales correctas, pero la cuenta está desactivada | **403** | `Tu cuenta está desactivada. Contacta al administrador` |

**Medidas de seguridad** (en `auth/service/AuthService.java`):

- **Mismo mensaje** si el correo no existe o si la contraseña está mal, para no revelar qué correos están registrados.
- **Mismo tiempo de respuesta** en ambos casos: si el correo no existe, se compara la contraseña contra un hash ficticio, porque BCrypt tarda a propósito y una respuesta más rápida delataría lo mismo que el mensaje.
- La cuenta desactivada se revisa **después** de la contraseña, para no revelar ese dato a quien no la conoce.
- El correo se acepta sin importar mayúsculas ni espacios al inicio o al final.

Ejemplo desde PowerShell:

```powershell
$r = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/auth/login `
     -ContentType "application/json" -Body '{"correo":"admin@veterinaria.com","password":"admin123"}'
Invoke-RestMethod http://localhost:8080/api/clientes -Headers @{ Authorization = "Bearer $($r.token)" }
```

### Registro de clientes: `POST /api/auth/registro`

Endpoint público para que el **dueño de la mascota cree su propia cuenta** desde el frontend. El personal de la clínica (veterinarios, cajeros) no se registra aquí: lo da de alta el administrador.

```json
{
  "correo": "ana.lopez@correo.com",
  "password": "MiClave123",
  "nombre": "Ana",
  "apellidos": "López Pérez",
  "telefono": "5551234567",
  "direccion": "Av. Juárez 123, Centro"
}
```

`direccion` es opcional. En **una sola transacción**:

1. Crea el usuario con rol `CLIENTE` (correo en minúsculas, contraseña cifrada con BCrypt).
2. Crea su perfil en `CLIENTES` con `ClienteService` del módulo de clientes, vinculado por `id_usuario`, con su folio `CLI-XXXX`.
3. Genera un token, así el cliente queda con la sesión iniciada.

Si falla cualquier paso, no se guarda nada: nunca queda una cuenta sin perfil de cliente, ni al revés.

Responde **201**:

```json
{
  "token": "eyJhbGciOiJIUzUxMiJ9...",
  "tipo": "Bearer",
  "expiraEnMs": 86400000,
  "correo": "ana.lopez@correo.com",
  "rol": "CLIENTE",
  "cliente": {
    "idCliente": 1,
    "codigoCliente": "CLI-0001",
    "idUsuario": 2,
    "nombre": "Ana",
    "apellidos": "López Pérez",
    "telefono": "5551234567",
    "direccion": "Av. Juárez 123, Centro",
    "responsablesExtra": [],
    "mascotas": []
  }
}
```

| Campo | Regla |
|---|---|
| `correo` | Obligatorio, formato de correo, máximo 120 caracteres. Se guarda en minúsculas y sin espacios |
| `password` | Obligatoria, **de 8 a 72 caracteres, con al menos una letra y un número**. El máximo es 72 porque BCrypt ignora lo que pase de 72 bytes |
| `nombre`, `apellidos`, `telefono` | Obligatorios; máximo 80, 100 y 20 caracteres (los mismos límites del módulo de clientes) |
| `direccion` | Opcional, máximo 255 caracteres |

| Caso | Código | `message` |
|---|---|---|
| Cuenta creada | **201** | — |
| Datos inválidos | **400** | `Datos inválidos` (con `errors` por campo) |
| El correo ya existe (sin importar mayúsculas) | **409** | `El correo ya está registrado` |

> **Pendiente:** si recepción ya dio de alta a un cliente sin cuenta (`POST /api/clientes`) y después ese cliente se registra, quedarían dos perfiles. Más adelante habrá que vincular la cuenta al perfil existente (por ejemplo, buscando por teléfono).

> **Folios:** los números de folio pueden saltarse (por ejemplo, de `CLI-0003` a `CLI-0009`). Es normal: PostgreSQL no reutiliza los ids de registros que se deshicieron, como los de las pruebas automáticas.

### Usuario que inició sesión: `GET /api/auth/me`

Devuelve la cuenta del token y su perfil según el rol. El frontend lo llama **justo después del login**: el login solo devuelve el correo y el rol, y aquí obtiene el `idCliente` o el `idPersonal` que necesitan los demás endpoints (por ejemplo, `GET /api/mascotas/cliente/{idCliente}` para "Mis mascotas").

```http
GET /api/auth/me
Authorization: Bearer <token>
```

Respuesta `200` de un **cliente**:

```json
{
  "idUsuario": 5,
  "correo": "ana.lopez@correo.com",
  "rol": "CLIENTE",
  "activo": true,
  "cliente": {
    "idCliente": 3,
    "codigoCliente": "CLI-0003",
    "idUsuario": 5,
    "nombre": "Ana",
    "apellidos": "López Pérez",
    "telefono": "5551234567",
    "direccion": null,
    "responsivaUrl": null,
    "responsablesExtra": [],
    "mascotas": []
  },
  "personal": null
}
```

| Rol | `cliente` | `personal` |
|---|---|---|
| `CLIENTE` | Su perfil de cliente (el mismo formato que `GET /api/clientes/{id}`) | `null` |
| `VETERINARIO`, `CAJERO` | `null` | Su perfil de personal (el mismo formato que `GET /api/personal/{id}`) |
| `ADMIN` | `null` | `null` |

- Si la cuenta no tiene perfil (por ejemplo, un cliente cuyo perfil se borró), ese campo llega en `null` en lugar de dar error.
- Nunca incluye la contraseña.

| Situación | Respuesta |
|---|---|
| Token válido de una cuenta activa | `200` |
| Sin token | `401` `Se requiere iniciar sesión para acceder a este recurso` |
| Token alterado o vencido | `401` `El token es inválido o ha expirado` |
| La cuenta se desactivó después del login | `401` `El usuario no existe o está desactivado` |

### Seguridad (Spring Security)

La configuración está en `common/security/SecurityConfig.java`. Spring Security revisa cada petición **antes** de que llegue a los controladores:

| Regla | Detalle |
|---|---|
| Rutas públicas (sin token) | `/api/auth/**` (login y registro) y Swagger (`/swagger-ui/**`, `/v3/api-docs/**`) |
| Excepción | `/api/auth/me` **sí** requiere token. La regla va antes que las rutas públicas, porque Spring aplica la primera que coincide |
| Resto de la API | Requiere un token JWT válido |
| Sesiones | No se usan (*stateless*): cada petición trae su token JWT |
| CSRF | Desactivado: solo aplica a sesiones con cookies, y aquí el token va en el header |
| CORS | Activado con `http.cors(...)`, que usa las reglas de `CorsConfig` |

#### Filtro JWT

`common/security/JwtAuthenticationFilter.java` revisa cada petición antes de las reglas anteriores:

1. Lee el header `Authorization: Bearer <token>`.
2. Valida la firma y la caducidad del token con `JwtUtil`.
3. Busca al usuario en `USUARIOS` y comprueba que siga **activo**. Si se desactiva a alguien, pierde el acceso de inmediato, sin esperar a que caduque su token.
4. Registra al usuario con su rol. El rol se toma de la base, no del token, para que un cambio de rol aplique de inmediato.

Si el token falta o falla, el filtro no lanza errores: la petición sigue sin identificar. Si la ruta es pública, funciona normal; si es privada, responde 401.

#### Respuestas 401 y 403

Usan el mismo formato de [Manejo de errores](#manejo-de-errores):

| Código | Significa | Cuándo | `message` |
|---|---|---|---|
| **401** | "No sé quién eres" | No se envió token (o falta el prefijo `Bearer `) | `Se requiere iniciar sesión para acceder a este recurso` |
| **401** | | El token está mal formado, alterado o vencido | `El token es inválido o ha expirado` |
| **401** | | El usuario del token ya no existe o está desactivado | `El usuario no existe o está desactivado` |
| **403** | "Sé quién eres, pero no puedes" | El rol del usuario no tiene permiso | `No tienes permiso para acceder a este recurso` |

```json
{
  "timestamp": "2026-11-23T10:15:00",
  "status": 401,
  "error": "Unauthorized",
  "message": "El token es inválido o ha expirado",
  "path": "/api/clientes"
}
```

> **Para el frontend:** ante un **401**, borra el token guardado y manda al usuario al login. Ante un **403**, el usuario sí inició sesión, pero no tiene acceso a esa función.

#### Proteger endpoints por rol

Cada módulo protege sus endpoints con `@PreAuthorize` (activado con `@EnableMethodSecurity`):

```java
@PreAuthorize("hasRole('ADMIN')")
@DeleteMapping("/{id}")
public ResponseEntity<Void> eliminar(@PathVariable Integer id) { ... }

@PreAuthorize("hasAnyRole('ADMIN', 'VETERINARIO')")
@GetMapping("/{id}/expediente")
public ExpedienteDTO expediente(@PathVariable Integer id) { ... }
```

Sin `@PreAuthorize`, el endpoint queda disponible para **cualquier usuario que haya iniciado sesión**, con cualquier rol.

Para saber quién hace la petición (por ejemplo, para que un cliente solo vea sus mascotas), recibe `Authentication` en el método del controlador. `authentication.getName()` devuelve el correo del usuario.

#### Permisos del módulo de clientes

El módulo de clientes y mascotas aplica dos controles:

1. **Por rol**, con `@PreAuthorize` en cada endpoint:

| Endpoints | ADMIN | VETERINARIO | CAJERO | CLIENTE |
|---|:-:|:-:|:-:|:-:|
| `GET /api/clientes`, `POST /api/clientes`, `GET /api/mascotas` (directorios y alta en mostrador) | ✅ | ✅ | ✅ | ❌ |
| Perfil del cliente, sus responsables, sus mascotas y consulta de antecedentes | ✅ | ✅ | ✅ | ✅ solo lo suyo |
| `PATCH .../desactivar`, `PATCH .../reactivar`, crear/editar/borrar antecedentes | ✅ | ✅ | ❌ | ❌ |

2. **Por pertenencia**, con `ValidadorAccesoCliente`: si quien llama es CLIENTE, el servicio comprueba que el perfil o la mascota sean suyos. Si no, responde **403** con `No tienes permiso para acceder o modificar la información de otro cliente` (o `... mascotas de otro cliente`). Además, un CLIENTE no puede cambiar la cuenta de usuario vinculada a su perfil ni pasar su mascota a otro cliente. El personal no tiene esta restricción.

Un CLIENTE consulta su propio perfil con `GET /api/clientes/usuario/{idUsuario}`. El `idUsuario` viene en la respuesta del registro, en `cliente.idUsuario`. Las pruebas manuales de estos permisos están en [Roles y pertenencia](#roles-y-pertenencia-módulo-de-clientes).

#### Contraseñas con BCrypt

Las contraseñas se cifran con **BCrypt** (bean `PasswordEncoder`) antes de guardarse en `password_hash`:

- **Es de un solo sentido:** del hash no se puede obtener la contraseña original.
- **Usa una "sal" aleatoria:** la misma contraseña genera un hash distinto cada vez.
- **En el login no se descifra nada:** `passwordEncoder.matches(contraseñaEscrita, hashGuardado)` compara la contraseña escrita con el hash guardado.

#### Pruebas con rutas protegidas

En los tests de endpoints privados, `@WithMockUser` simula un usuario autenticado, sin necesidad de un token real:

```java
@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser                       // cualquier usuario identificado
class MiControladorTest { ... }

@Test
@WithMockUser(roles = "ADMIN")      // usuario con rol ADMIN
void adminPuedeEliminar() { ... }
```

## Módulo de personal (`personal`)

Gestiona a los empleados de la clínica (veterinarios y cajeros), sus turnos semanales y los bloqueos de su agenda. La agenda del Sprint 3 usará estos datos para calcular los horarios libres de cada veterinario.

> **Estado:** módulo completo: entidades y repositorios, alta y gestión del personal, horarios y bloqueos de agenda.

### Entidades

| Entidad | Tabla | Qué guarda |
|---|---|---|
| `Personal` | `PERSONAL` | Perfil del empleado: nombre, apellidos, teléfono, cédula profesional y especies que atiende. Está vinculado a **una** cuenta de `USUARIOS` |
| `HorarioPersonal` | `HORARIOS_PERSONAL` | Un turno de trabajo: día de la semana, hora de inicio y hora de fin. Una persona puede tener varios turnos el mismo día |
| `BloqueoDisponibilidad` | `BLOQUEOS_DISPONIBILIDAD` | Un periodo en que la persona no está disponible: fecha y hora de inicio y de fin, motivo y notas |
| `MotivoBloqueo` (enum) | | `PERSONAL`, `CIRUGIA`, `DIA_LIBRE` |

- **Días de la semana:** `0` = domingo, `1` = lunes … `6` = sábado, la misma numeración que `HORARIOS_CLINICA`.
- **Correo, rol y estado activo:** vienen de la cuenta en `USUARIOS`, porque `PERSONAL` no tiene columna `activo`. Dar de baja a un empleado es desactivar su usuario, y el filtro JWT ya le impide iniciar sesión.
- **Reglas que ya cuida la base:** un usuario solo puede tener un perfil de personal, el fin de un turno o bloqueo debe ser posterior a su inicio, y el día debe estar entre 0 y 6.

### Repositorios

| Repositorio | Búsquedas |
|---|---|
| `PersonalRepository` | Por cuenta de usuario (`findByUsuarioIdUsuario`), por correo de quien inició sesión (`findByUsuarioCorreo`), si una cuenta ya tiene perfil (`existsByUsuarioIdUsuario`), todo el personal o solo un rol, ordenados por apellidos |
| `HorarioPersonalRepository` | Turnos de una persona (toda la semana o un día) y un turno solo si pertenece a esa persona |
| `BloqueoDisponibilidadRepository` | Bloqueos de una persona (todos o solo los que aún no terminan), un bloqueo solo si pertenece a esa persona, y `buscarEncimados` |

`buscarEncimados(idPersonal, inicio, fin)` devuelve los bloqueos de esa persona que chocan con el rango indicado. Dos rangos chocan si cada uno empieza antes de que termine el otro. Si uno termina justo cuando empieza el otro (10:00-12:00 y 12:00-14:00), **no** chocan. Lo usarán la validación de bloqueos y la agenda.

### Endpoints del personal

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `POST /api/personal` | ADMIN | Da de alta a un veterinario o cajero: crea su cuenta y su perfil en una sola operación | `201` |
| `GET /api/personal` | ADMIN | Lista al personal ordenado por apellidos. Filtros opcionales: `?rol=VETERINARIO` o `CAJERO`, `?activo=true` o `false` | `200` |
| `GET /api/personal/{id}` | ADMIN | Detalle de un empleado | `200` / `404` |
| `PUT /api/personal/{id}` | ADMIN | Edita nombre, apellidos, teléfono, cédula y especies | `200` |
| `PATCH /api/personal/{id}/desactivar` | ADMIN | Desactiva su cuenta: no puede iniciar sesión y su token deja de servir. Sus datos se conservan | `204` |
| `PATCH /api/personal/{id}/reactivar` | ADMIN | Vuelve a activar su cuenta | `200` |
| `GET /api/personal/mi-perfil` | VETERINARIO, CAJERO | El empleado consulta **su propio** perfil, según su token | `200` / `404` |

#### Alta de un empleado

```http
POST /api/personal
Authorization: Bearer <token del ADMIN>
Content-Type: application/json
```

```json
{
  "correo": "laura.zamora@veterinaria.com",
  "password": "Inicial123",
  "rol": "VETERINARIO",
  "nombre": "Laura",
  "apellidos": "Zamora Ruiz",
  "telefono": "5551112222",
  "cedulaProfesional": "12345678",
  "especialidadEspecies": "Perros, Gatos"
}
```

Respuesta `201`. El mismo formato sale en la lista, el detalle, la edición, la reactivación y `mi-perfil`:

```json
{
  "idPersonal": 1,
  "idUsuario": 2,
  "correo": "laura.zamora@veterinaria.com",
  "rol": "VETERINARIO",
  "activo": true,
  "nombre": "Laura",
  "apellidos": "Zamora Ruiz",
  "telefono": "5551112222",
  "cedulaProfesional": "12345678",
  "especialidadEspecies": "Perros, Gatos"
}
```

La respuesta **nunca** incluye la contraseña. Con esa contraseña inicial, el empleado ya puede iniciar sesión en `POST /api/auth/login`.

#### Reglas

| Regla | Si no se cumple |
|---|---|
| `rol` solo puede ser `VETERINARIO` o `CAJERO`: los clientes se registran solos y el ADMIN ya existe | `400`, `errors.rol` |
| La contraseña tiene de 8 a 72 caracteres, con al menos una letra y un número (igual que el registro). Se guarda cifrada con BCrypt | `400`, `errors.password` |
| El correo se guarda sin espacios y en minúsculas, y no puede estar registrado | `409` `El correo ya está registrado` |
| Un **veterinario** debe tener cédula profesional, al darlo de alta y al editarlo: identifica legalmente al médico y saldrá en las recetas. Para un cajero es opcional | `400` `La cédula profesional es obligatoria para veterinarios` |
| Nombre, apellidos y teléfono son obligatorios. La cédula y las especies son opcionales; si llegan vacías se guardan como `null` | `400` con el error de cada campo |
| El alta es **todo o nada**: si falla el perfil, tampoco se guarda la cuenta | |
| La edición no cambia el correo, el rol ni la contraseña | |
| Desactivar o reactivar dos veces seguidas no da error | |

Para el frontend: el `idPersonal` es el que usarán los turnos, los bloqueos y, en el Sprint 3, las citas (`id_veterinario`).

### Horarios del personal

Turnos de trabajo semanales de cada empleado (por ejemplo, "lunes de 08:00 a 14:00"). En el Sprint 3 la agenda los cruzará con el horario de la clínica y los bloqueos para calcular los espacios libres de cada veterinario.

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `POST /api/personal/{id}/horarios` | ADMIN | Agrega un turno | `201` |
| `GET /api/personal/{id}/horarios` | ADMIN | Turnos de la semana, de domingo a sábado y por hora de inicio | `200` |
| `PUT /api/personal/{id}/horarios/{idHorario}` | ADMIN | Edita un turno | `200` |
| `DELETE /api/personal/{id}/horarios/{idHorario}` | ADMIN | Borra un turno | `204` |
| `GET /api/personal/mi-perfil/horarios` | VETERINARIO, CAJERO | El empleado consulta **sus** turnos, según su token | `200` |

#### Agregar un turno

```http
POST /api/personal/1/horarios
Authorization: Bearer <token del ADMIN>
Content-Type: application/json
```

```json
{ "diaSemana": 1, "horaInicio": "08:00", "horaFin": "14:00" }
```

Respuesta `201` (mismo formato en la lista, la edición y `mi-perfil/horarios`):

```json
{
  "idHorario": 5,
  "idPersonal": 1,
  "diaSemana": 1,
  "nombreDia": "Lunes",
  "horaInicio": "08:00",
  "horaFin": "14:00"
}
```

- `diaSemana`: `0` = domingo, `1` = lunes … `6` = sábado. `nombreDia` viene ya convertido para el frontend.
- Las horas viajan como `"HH:mm"`. Si llegan segundos (`"08:00:45"`), se descartan.

#### Reglas

| Regla | Si no se cumple |
|---|---|
| `diaSemana` va de 0 a 6 | `400`, `errors.diaSemana` |
| `horaFin` es posterior a `horaInicio`: un turno no cruza la medianoche | `400` `La hora de fin debe ser posterior a la hora de inicio (el turno no puede cruzar la medianoche)` |
| El turno cae en un día en que la clínica abre ([horario de la clínica](#horario-de-la-clínica)) | `409` `La clínica no abre el Domingo: no se puede asignar un turno ese día` |
| El turno cabe en el horario de la clínica de ese día. Un turno que coincide exactamente con la apertura y el cierre sí cabe | `409` `El turno queda fuera del horario de la clínica del Sábado (08:00 a 18:00)` |
| Los turnos de una persona en un mismo día **no se enciman**: con 08:00-14:00 no se puede agregar 12:00-18:00 | `409` `El turno se encima con el turno del Lunes de 08:00 a 14:00` |
| Turnos seguidos sí se permiten (08:00-13:00 y 13:00-17:00), igual que varios turnos el mismo día (08:00-13:00 y 16:00-20:00) | |
| Al editar, el turno no se compara consigo mismo (se puede alargar o mover sin conflicto) | |
| El turno debe pertenecer al empleado de la ruta: `/personal/1/horarios/9` con un turno de otra persona responde 404 | `404` |
| El empleado debe existir | `404` |

> Las reglas de horario de la clínica se aplican al **agregar y al editar** un turno, después de revisar el rango y antes de revisar el choque con otros turnos. El sentido contrario (cambiar el horario de la clínica) lo cubre [Horario de la clínica](#horario-de-la-clínica): no se guarda si algún turno quedaría fuera. Así ningún turno puede quedar fuera del horario de atención.

### Bloqueos de agenda

Periodos en que un empleado **no está disponible** aunque le toque turno: vacaciones, una cirugía programada o un día libre. En el Sprint 3 la agenda no ofrecerá citas en esos periodos.

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `POST /api/personal/{id}/bloqueos` | ADMIN | Registra un bloqueo | `201` |
| `GET /api/personal/{id}/bloqueos` | ADMIN | Bloqueos vigentes y futuros, ordenados por fecha de inicio. Con `?incluirPasados=true` incluye también los que ya terminaron | `200` |
| `PUT /api/personal/{id}/bloqueos/{idBloqueo}` | ADMIN | Edita un bloqueo que aún no termina | `200` |
| `DELETE /api/personal/{id}/bloqueos/{idBloqueo}` | ADMIN | Cancela un bloqueo que aún no termina | `204` |
| `GET /api/personal/mi-perfil/bloqueos` | VETERINARIO, CAJERO | El empleado consulta **sus** bloqueos (acepta `?incluirPasados=true`) | `200` |

#### Registrar un bloqueo

```http
POST /api/personal/1/bloqueos
Authorization: Bearer <token del ADMIN>
Content-Type: application/json
```

```json
{
  "fechaInicio": "2026-12-22T00:00",
  "fechaFin": "2026-12-27T00:00",
  "motivo": "PERSONAL",
  "notas": "Vacaciones de fin de año"
}
```

Respuesta `201` (mismo formato en la lista, la edición y `mi-perfil/bloqueos`):

```json
{
  "idBloqueo": 3,
  "idPersonal": 1,
  "fechaInicio": "2026-12-22T00:00",
  "fechaFin": "2026-12-27T00:00",
  "motivo": "PERSONAL",
  "notas": "Vacaciones de fin de año"
}
```

- `motivo`: `PERSONAL` (permiso o vacaciones), `CIRUGIA` (cirugía programada) o `DIA_LIBRE`.
- Las fechas viajan como `"yyyy-MM-ddTHH:mm"`. Si llegan segundos, se descartan.

#### Reglas

| Regla | Si no se cumple |
|---|---|
| `motivo` es `PERSONAL`, `CIRUGIA` o `DIA_LIBRE` | `400`, `errors.motivo` |
| `fechaFin` es posterior a `fechaInicio` | `400` `La fecha de fin debe ser posterior a la fecha de inicio` |
| `fechaFin` es **futura**: no se registran bloqueos que ya terminaron. `fechaInicio` sí puede ser de hace un rato (una ausencia que empezó en la mañana) | `400` `El bloqueo ya terminó: la fecha de fin debe ser futura` |
| Los bloqueos de una persona **no se enciman**. Bloqueos seguidos sí se permiten (uno termina el día 27 a las 00:00 y otro empieza a esa hora) | `409` `El bloqueo se encima con otro bloqueo (PERSONAL) del 2026-12-22 00:00 al 2026-12-27 00:00` |
| Un bloqueo que **ya terminó** queda como historial: no se edita ni se borra | `400` `Un bloqueo que ya terminó no se puede editar ni borrar` |
| Al editar, el bloqueo no se compara consigo mismo | |
| `notas` es opcional, de máximo 255 caracteres | `400`, `errors.notas` |
| El bloqueo debe pertenecer al empleado de la ruta, y el empleado debe existir | `404` |

> **Pendiente para el Sprint 3 (agenda):** cuando existan las citas, decidir qué pasa si se bloquea un periodo en el que el veterinario ya tiene citas agendadas (avisar o impedirlo).

## Configuración de la clínica (`agenda`)

Horario de atención de la clínica y espacios físicos (tipos de consultorio y consultorios). Las clases están en el paquete `agenda` porque el motor de citas del Sprint 3 las usará: solo ofrecerá citas en días laborables, dentro del horario y en un consultorio libre del tipo que pide el servicio.

> **Estado:** módulo completo: entidades y repositorios, horario de la clínica, tipos de consultorio y consultorios.

### Entidades

| Entidad | Tabla | Qué guarda |
|---|---|---|
| `HorarioClinica` | `HORARIOS_CLINICA` | Un registro por día de la semana: hora de apertura, hora de cierre y si es laborable |
| `TipoConsultorio` | `TIPOS_CONSULTORIO` | Clase de espacio (Consulta, Cirugía, Estética): nombre, descripción y si está activo |
| `Consultorio` | `CONSULTORIOS` | Espacio físico (Consultorio 1, Quirófano…): su tipo, nombre y si está activo |

- **Días de la semana:** `0` = domingo … `6` = sábado, igual que los turnos del personal.
- **Datos iniciales** (los carga `veterinaria_db.sql`): lunes a viernes de 08:00 a 20:00, sábado de 08:00 a 18:00 y domingo de 09:00 a 14:00; los tipos Consulta, Cirugía y Estética; y los consultorios Consultorio 1, Consultorio 2, Quirófano y Sala de Estética.
- **Reglas que ya cuida la base:** cada día aparece una sola vez, el cierre es posterior a la apertura (también en días no laborables), el nombre de un tipo no se repite y todo consultorio tiene tipo.
- **Relación con el módulo de servicios:** cada servicio guarda el `idTipoConsultorio` que necesita y solo acepta tipos **activos**. Un tipo que usan servicios activos no se puede desactivar.
- **Desactivar en lugar de borrar:** los consultorios y tipos no se borran, porque las citas pasadas los siguen referenciando. Se desactivan para que no se usen en citas nuevas.

### Repositorios

| Repositorio | Búsquedas |
|---|---|
| `HorarioClinicaRepository` | Horario de un día (`findByDiaSemana`) y la semana completa de domingo a sábado |
| `TipoConsultorioRepository` | Todos o solo los activos (por nombre) y búsqueda por nombre sin importar mayúsculas |
| `ConsultorioRepository` | Todos o solo los activos, los de un tipo (todos o activos), búsqueda por nombre sin importar mayúsculas y cuántos consultorios activos tiene un tipo |

### Horario de la clínica

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `GET /api/config/horarios-clinica` | Cualquier usuario con sesión | La semana completa, de domingo a sábado. El cliente también lo necesita para saber cuándo abre la clínica | `200` |
| `PUT /api/config/horarios-clinica` | ADMIN | Reemplaza el horario de **los 7 días** en una sola petición | `200` |

#### Modificar el horario

```http
PUT /api/config/horarios-clinica
Authorization: Bearer <token del ADMIN>
Content-Type: application/json
```

```json
[
  { "diaSemana": 0, "horaApertura": "09:00", "horaCierre": "14:00", "laborable": true },
  { "diaSemana": 1, "horaApertura": "08:00", "horaCierre": "20:00", "laborable": true },
  { "diaSemana": 2, "horaApertura": "08:00", "horaCierre": "20:00", "laborable": true },
  { "diaSemana": 3, "horaApertura": "08:00", "horaCierre": "20:00", "laborable": true },
  { "diaSemana": 4, "horaApertura": "08:00", "horaCierre": "20:00", "laborable": true },
  { "diaSemana": 5, "horaApertura": "08:00", "horaCierre": "20:00", "laborable": true },
  { "diaSemana": 6, "horaApertura": "08:00", "horaCierre": "18:00", "laborable": true }
]
```

La respuesta `200` (y el `GET`) devuelve la misma lista, y cada día trae además `nombreDia` ("Domingo", "Lunes"…) para que el frontend no tenga que convertir el número:

```json
{ "diaSemana": 6, "nombreDia": "Sábado", "horaApertura": "08:00", "horaCierre": "18:00", "laborable": true }
```

- `diaSemana`: `0` = domingo … `6` = sábado, igual que los turnos del personal.
- Las horas viajan como `"HH:mm"`. Si llegan segundos, se descartan.
- **Para el frontend:** se puede reenviar tal cual lo que devolvió el `GET` (el campo `nombreDia` se ignora). Para cerrar un día basta con poner `"laborable": false`, pero **hay que seguir enviando sus horas** (por ejemplo, las que ya tenía), porque la base exige un cierre posterior a la apertura aunque el día esté cerrado.

#### Reglas

| Regla | Si no se cumple |
|---|---|
| Deben venir **los 7 días**, cada uno una sola vez | `400` `Debes enviar el horario de los 7 días de la semana (0 = domingo … 6 = sábado), cada uno una sola vez` |
| `diaSemana` va de 0 a 6; `horaApertura`, `horaCierre` y `laborable` son obligatorios | `400` `Elemento 4 de la lista: El día de la semana debe estar entre 0 (domingo) y 6 (sábado)` (indica qué elemento falla) |
| `horaCierre` es posterior a `horaApertura`, **también en un día no laborable** | `400` `El día Lunes: la hora de cierre debe ser posterior a la hora de apertura` |
| La lista no es un arreglo JSON, o una hora no existe (`"25:00"`) | `400` |
| **Ningún turno del personal puede quedar fuera del nuevo horario** | `409`, **sin guardar nada** |

**Cuándo un turno queda fuera:** el día pasa a no laborable y alguien tiene turno ese día, o el turno empieza antes de la nueva apertura, o termina después del nuevo cierre. Un turno que coincide exactamente con la apertura y el cierre sí cabe. Se revisan los turnos de **todo** el personal, también de cuentas desactivadas, para que al reactivar a alguien su turno no quede fuera.

Ejemplo: el sábado pasa a cerrar a las 14:00 y Laura tiene turno de 10:00 a 18:00. Respuesta `409`:

```json
{
  "status": 409,
  "error": "Conflict",
  "message": "No se guardó el horario: 1 turno quedaría fuera del horario de la clínica: Laura Zamora, Sábado 10:00-18:00. Ajusta o borra esos turnos y vuelve a intentarlo."
}
```

- La operación es **todo o nada**: si hay conflicto, no cambia ni un día (aunque otros días del mismo `PUT` fueran válidos).
- El mensaje lista los primeros 10 turnos afectados y, si hay más, dice cuántos faltan (`; y 2 más`).
- Para resolverlo, el ADMIN ajusta o borra primero esos turnos (`PUT` o `DELETE /api/personal/{id}/horarios/{idHorario}`) y vuelve a guardar el horario.
- Guardar el mismo horario dos veces seguidas no da error.

> **Pendiente (Sprint 3):** qué hacer con las citas ya agendadas en horas que dejen de ser laborables.

### Tipos de consultorio

Las clases de espacio físico (Consulta, Cirugía, Estética…). Cada servicio indica qué tipo necesita, y la agenda busca un consultorio libre de ese tipo.

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `GET /api/consultorios/tipos` | Cualquier usuario con sesión | Lista ordenada por nombre. Filtro opcional `?activo=true` o `false` | `200` |
| `POST /api/consultorios/tipos` | ADMIN | Crea un tipo | `201` |
| `PUT /api/consultorios/tipos/{id}` | ADMIN | Edita nombre y descripción | `200` |
| `PATCH /api/consultorios/tipos/{id}/desactivar` | ADMIN | Desactiva el tipo (no se puede si tiene consultorios activos o lo usan servicios activos) | `204` |
| `PATCH /api/consultorios/tipos/{id}/reactivar` | ADMIN | Lo reactiva | `200` |

```json
POST /api/consultorios/tipos
{ "nombre": "Rayos X", "descripcion": "Diagnóstico por imagen" }
```

```json
{
  "idTipoConsultorio": 4,
  "nombre": "Rayos X",
  "descripcion": "Diagnóstico por imagen",
  "activo": true,
  "consultoriosActivos": 0
}
```

`consultoriosActivos` es el número de consultorios activos del tipo, para que el frontend sepa si se puede desactivar.

### Consultorios

Los espacios físicos donde se atienden las citas (Consultorio 1, Quirófano…).

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `GET /api/consultorios` | Cualquier usuario con sesión | Lista ordenada por nombre. Filtros opcionales: `?idTipo=` y `?activo=true` o `false` | `200` |
| `GET /api/consultorios/{id}` | Cualquier usuario con sesión | Detalle | `200` / `404` |
| `POST /api/consultorios` | ADMIN | Crea un consultorio | `201` |
| `PUT /api/consultorios/{id}` | ADMIN | Edita nombre y tipo | `200` |
| `PATCH /api/consultorios/{id}/desactivar` | ADMIN | Deja de ofrecerse para citas nuevas | `204` |
| `PATCH /api/consultorios/{id}/reactivar` | ADMIN | Lo vuelve a ofrecer | `200` |

```json
POST /api/consultorios
{ "nombre": "Consultorio 3", "idTipoConsultorio": 1 }
```

```json
{
  "idConsultorio": 5,
  "nombre": "Consultorio 3",
  "activo": true,
  "idTipoConsultorio": 1,
  "nombreTipo": "Consulta"
}
```

#### Reglas

| Regla | Si no se cumple |
|---|---|
| El nombre es obligatorio: máximo 80 caracteres en un tipo y 60 en un consultorio | `400`, `errors.nombre` |
| El nombre no se repite, sin importar mayúsculas ni espacios en los extremos (cada cosa por separado: tipos con tipos y consultorios con consultorios) | `409` `Ya existe un consultorio con el nombre 'Consultorio 3'` |
| El tipo de un consultorio es obligatorio y debe existir | `400` (falta) / `404` `Tipo de consultorio no encontrado con id 99` |
| Un consultorio nuevo, o que cambia de tipo, debe asignarse a un tipo **activo**. Al editar solo el nombre, conserva su tipo aunque esté desactivado | `400` `El tipo de consultorio 'Laboratorio' está desactivado` |
| **No se puede desactivar un tipo con consultorios activos**: primero se desactivan sus consultorios | `409` `No se puede desactivar el tipo 'Rayos X': tiene 1 consultorio(s) activo(s). Desactiva primero sus consultorios` |
| **No se puede desactivar un tipo que usan servicios activos**: primero se desactivan esos servicios o se les cambia el tipo. Los servicios inactivos no cuentan. Si hay consultorios y servicios activos, se avisa primero de los consultorios | `409` `No se puede desactivar el tipo 'Cirugía': lo usan 2 servicio(s) activo(s). Desactiva o cambia primero esos servicios` |
| **No se puede reactivar un consultorio cuyo tipo está desactivado**: primero se reactiva el tipo | `409` `No se puede reactivar el consultorio 'Sala RX': su tipo 'Rayos X' está desactivado. Reactiva primero el tipo` |
| Desactivar o reactivar dos veces seguidas no da error | |
| **No hay `DELETE`:** las citas pasadas referencian los consultorios, así que solo se desactivan | |

- Con estas reglas **nunca hay un consultorio activo de un tipo desactivado**.
- **Relación con el módulo de servicios:** al crear o editar un servicio, solo se acepta un tipo de consultorio **activo**. Y un tipo que usan servicios activos **no se puede desactivar**, así que nunca hay un servicio activo apuntando a un tipo desactivado. Si se desactiva un servicio, o se le cambia el tipo, el tipo queda libre.
- Sí se puede desactivar el último consultorio activo de un tipo que usan servicios (por ejemplo, por una remodelación). La agenda del Sprint 3 es la que avisará que no hay consultorio disponible para esos servicios.

> **Pendiente (Sprint 3):** qué hacer con las citas futuras de un consultorio que se desactiva.

## Módulo de servicios (`servicios`)

El catálogo de lo que ofrece la clínica (consulta, vacuna, baño…), agrupado en categorías, con su precio base y, opcionalmente, **tarifas distintas según la especie y el peso** de la mascota. La agenda del Sprint 3 usará la duración y el tipo de consultorio de cada servicio, y la cotización calcula el precio de una cita.

### Entidades

| Entidad | Tabla | Qué guarda |
|---|---|---|
| `CategoriaServicio` | `CATEGORIAS_SERVICIO` | Agrupa servicios (Consulta General, Vacunación, Estética, Urgencia, Cirugía): nombre único, descripción y si está activa |
| `Servicio` | `SERVICIOS` | Nombre, descripción, duración en minutos, precio base, categoría, tipo de consultorio que requiere (opcional) y si está activo |
| `TarifaServicio` | `TARIFAS_SERVICIO` | Precio de un servicio para una especie y un rango de peso |

### Categorías: `/api/categorias-servicio`

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `GET /api/categorias-servicio` | Cualquier usuario con sesión | Lista las activas. Con `?incluirInactivas=true`, todas | `200` |
| `GET /api/categorias-servicio/{id}` | Cualquier usuario con sesión | Detalle | `200` / `404` |
| `POST /api/categorias-servicio` | ADMIN | Crea una categoría | `201` |
| `PUT /api/categorias-servicio/{id}` | ADMIN | Edita nombre y descripción | `200` |
| `DELETE /api/categorias-servicio/{id}` | ADMIN | Desactiva la categoría (baja lógica) | `204` |
| `PATCH /api/categorias-servicio/{id}/reactivar` | ADMIN | La reactiva | `200` |

### Servicios: `/api/servicios`

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `GET /api/servicios` | Cualquier usuario con sesión | Lista los activos. Filtros opcionales: `?idCategoria=`, `?nombre=` (parte del nombre) e `?incluirInactivos=true` | `200` |
| `GET /api/servicios/{id}` | Cualquier usuario con sesión | Detalle, con sus tarifas | `200` / `404` |
| `POST /api/servicios` | ADMIN | Crea un servicio | `201` |
| `PUT /api/servicios/{id}` | ADMIN | Edita un servicio | `200` |
| `DELETE /api/servicios/{id}` | ADMIN | Desactiva el servicio (baja lógica) | `204` |
| `PATCH /api/servicios/{id}/reactivar` | ADMIN | Lo reactiva | `200` |

```json
POST /api/servicios
{
  "idCategoria": 2,
  "nombre": "Vacuna antirrábica",
  "descripcion": "Dosis anual",
  "duracionMinutos": 15,
  "precioBase": 300.50,
  "idTipoConsultorio": 1
}
```

`idTipoConsultorio` es opcional: es el tipo de consultorio que necesita el servicio (ver [Tipos de consultorio](#tipos-de-consultorio)).

### Tarifas por especie y peso

| Método y ruta | Quién | Qué hace | Respuesta |
|---|---|---|---|
| `POST /api/servicios/{id}/tarifas` | ADMIN | Agrega una tarifa | `201` |
| `GET /api/servicios/{id}/tarifas` | Cualquier usuario con sesión | Lista las tarifas, por especie y peso. Filtro opcional `?especie=` | `200` |
| `PUT /api/servicios/{id}/tarifas/{idTarifa}` | ADMIN | Edita una tarifa | `200` |
| `DELETE /api/servicios/{id}/tarifas/{idTarifa}` | ADMIN | Borra una tarifa | `204` |

```json
POST /api/servicios/5/tarifas
{ "especie": "Perro", "pesoMinKg": 0, "pesoMaxKg": 10, "precioCalculado": 210.00 }
```

La especie se guarda en mayúsculas y sin espacios (`" perro "` → `PERRO`).

#### Cómo se cuentan los rangos de peso

Cada rango **incluye su peso mínimo pero no el máximo**: `[mín, máx)`. El peso máximo de un rango es el inicio del siguiente. Así, los rangos se escriben tal como se piensan, sin truco:

| Rango | Incluye |
|---|---|
| `0` a `10` | desde 0 kg hasta justo antes de 10 kg |
| `10` a `25` | desde 10 kg (inclusive) hasta justo antes de 25 kg |

- **0-10 y 10-25 no se traslapan**: un perro de exactamente 10 kg cuenta en el segundo rango.
- **0-10 y 5-15 sí se traslapan** (`409`), igual que dos rangos que se cubren total o parcialmente.
- Cada especie tiene sus propios rangos: un gato de 0 a 10 kg no choca con un perro de 0 a 10 kg. Tampoco chocan los rangos de servicios distintos.
- **El peso máximo de un rango nunca cuenta dentro de él.** Si el último rango es 10-25, un perro de exactamente 25 kg no entra y se cobra el precio base. Para cubrir los pesos altos hay que agregar otro rango (por ejemplo `25` a `100`) o hacer más grande el último.
- Los pesos van de 0 a 999.99 kg, con máximo 2 decimales.

### Cotización: `GET /api/servicios/{id}/calcular-precio`

Cualquier usuario con sesión. Recibe la especie y el peso (`?especie=Perro&pesoKg=12`):

1. Busca una tarifa de esa especie (sin importar mayúsculas) cuyo rango incluya el peso.
2. Si la hay, ese es el precio.
3. Si no hay ninguna, **se cobra el precio base** del servicio.

```json
{
  "idServicio": 5,
  "nombreServicio": "Vacuna antirrábica",
  "especie": "PERRO",
  "pesoKg": 12,
  "precioBase": 300.50,
  "precioFinal": 350.00,
  "tarifaAplicada": true,
  "idTarifaAplicada": 8,
  "rangoAplicado": "10.00 kg - 25.00 kg"
}
```

`tarifaAplicada` indica si se usó una tarifa o el precio base (`false`, y entonces `idTarifaAplicada` y `rangoAplicado` vienen vacíos).

Ejemplo con precio base de $300.50 y las tarifas de Perro `0-10` = $210 y `10-25` = $350:

| Cotización | Precio | Por qué |
|---|---|---|
| Perro 5 kg | $210 | Está en 0-10 |
| Perro 10 kg | $350 | El 10 ya es del rango 10-25 |
| Perro 24.99 kg | $350 | Está en 10-25 |
| Perro 25 kg | $300.50 | El 25 no está en ningún rango: precio base |
| Perro 40 kg | $300.50 | Ningún rango lo cubre: precio base |
| Hámster 1 kg | $300.50 | No hay tarifas de esa especie: precio base |

> El precio base funciona como el precio "para todo lo demás". Elige uno que tenga sentido como valor por defecto y define un último rango alto para las especies que varían por peso.

### Reglas

| Regla | Si no se cumple |
|---|---|
| Los nombres de categoría (máximo 80 caracteres) no se repiten, sin importar mayúsculas ni espacios | `409` |
| Un servicio no repite nombre dentro de su categoría (en otra categoría sí puede) | `409` |
| La categoría de un servicio debe existir y estar activa | `404` (no existe) / `400` (inactiva) |
| Duración de 1 a 1440 minutos; precio base de 0 con máximo 8 enteros y 2 decimales | `400`, `errors.<campo>` |
| El tipo de consultorio de un servicio debe existir y estar **activo** | `404` `No se encontró un tipo de consultorio activo con ID: 7` |
| **No se puede desactivar una categoría con servicios activos**: primero se desactivan sus servicios | `409` `No se puede desactivar la categoría 'Estética': tiene 2 servicio(s) activo(s). Desactiva primero sus servicios` |
| No se puede reactivar un servicio cuya categoría está inactiva | `400` |
| Tarifa: peso mínimo desde 0, peso máximo mayor al mínimo, precio desde 0, especie obligatoria | `400` |
| Tarifa: el rango no se traslapa con otro de la misma especie en el mismo servicio | `409` `El rango de peso (5 kg - 15 kg) para la especie 'PERRO' se traslapa con una tarifa existente en este servicio` |
| Al editar una tarifa, no se compara consigo misma | |
| Cotizar: el peso es mayor a 0 y el servicio está activo | `400` |
| Desactivar un servicio o una categoría dos veces seguidas no da error | |
| **No se borran servicios ni categorías:** se desactivan, para conservar el historial | |

- **Con estas reglas nunca hay un servicio activo dentro de una categoría desactivada.**
- Los servicios inactivos no aparecen en la lista salvo con `incluirInactivos=true`.

## Agenda: disponibilidad de horarios (`agenda`)

Calcula en qué horarios puede agendarse una cita. Incluye el cálculo de horarios libres y el agendado de citas. La máquina de estados (llegada, atención, cancelación, no-show) y la consulta de la agenda son del módulo `/api/recepcion`. `GET /api/recepcion/mis-citas` ya devuelve las citas de un cliente, por eso aquí no hay otro `mis-citas`.

### Horarios libres: `GET /api/agenda/disponibilidad`

Cualquier usuario con sesión lo consulta (el cliente lo usa al elegir fecha y hora).

| Parámetro | Descripción |
|---|---|
| `veterinarioId` | ID de la persona del personal (debe ser VETERINARIO con cuenta activa) |
| `servicioId` | ID del servicio (debe estar activo); su duración define el largo de cada horario |
| `fecha` | `AAAA-MM-DD`; no puede ser anterior a hoy |

```json
{
  "veterinarioId": 2,
  "nombreVeterinario": "Vera Agenda",
  "servicioId": 14,
  "nombreServicio": "Consulta Agenda Manual",
  "fecha": "2031-06-09",
  "duracionMinutos": 30,
  "slots": [
    { "horaInicio": "09:00", "horaFin": "09:30" },
    { "horaInicio": "09:30", "horaFin": "10:00" }
  ],
  "motivoSinHorarios": null
}
```

Si no hay horarios, `slots` viene vacío y `motivoSinHorarios` dice por qué (por ejemplo `La clínica no abre ese día` o `El veterinario no tiene turno ese día`).

### Cómo se calculan los horarios

1. La clínica debe abrir ese día de la semana (`HORARIOS_CLINICA`, día laborable).
2. Se toman los turnos del veterinario ese día y se **recortan al horario de la clínica**.
3. Se restan sus **bloqueos** (vacaciones, cirugías, días libres).
4. Se restan sus **citas activas**. Las citas `CANCELADA` y `NO_SHOW` **liberan** el horario.
5. Cada hueco libre se parte en horarios de la duración del servicio, **empezando donde empieza el hueco**. Si una cita de 45 minutos termina a las 09:45, el siguiente horario empieza a las 09:45.
6. Se descartan los horarios que ya pasaron (si la fecha es hoy).
7. Si el servicio pide un tipo de consultorio, solo se ofrece un horario si hay **al menos un consultorio activo de ese tipo libre** a esa hora. Si el servicio no tiene tipo, no se revisan consultorios.

### Reglas

| Regla | Si no se cumple |
|---|---|
| La fecha no puede ser anterior a hoy | `400` `No se puede consultar disponibilidad de una fecha pasada` |
| El veterinario debe existir | `404` |
| La persona debe tener rol VETERINARIO | `400` `La persona indicada no es veterinario` |
| El veterinario debe tener la cuenta activa | `400` `El veterinario está dado de baja` |
| El servicio debe existir y estar activo | `404` / `400` `El servicio no está activo` |
| Faltan parámetros o la fecha no es `AAAA-MM-DD` | `400` |
| Sin sesión | `401` |

- Un día sin horarios **no es un error**: responde `200` con la lista vacía y el motivo.
- Las consultas usan los estados `CANCELADA` y `NO_SHOW` de `EstadoCita` para liberar horarios; si algún día se agrega otro estado que libere el horario, hay que sumarlo a `ESTADOS_QUE_LIBERAN` en `DisponibilidadService`.

### Agendar una cita: `POST /api/citas`

Pueden agendar el **CLIENTE** (solo mascotas suyas), el **CAJERO** y el **ADMIN** (a nombre de cualquier cliente). El veterinario no agenda.

```json
{
  "idMascota": 5,
  "idServicio": 14,
  "idVeterinario": 2,
  "fechaHoraInicio": "2031-06-09T09:00:00",
  "notas": "Primera visita"
}
```

Responde `201` con el detalle de la cita (el mismo formato que `GET /api/recepcion/citas/{id}`): estado `PENDIENTE`, hora de fin (inicio + duración del servicio), consultorio asignado y costo estimado.

**Qué hace el sistema por ti**
- **Consultorio:** asigna el primer consultorio activo del tipo que pide el servicio que esté libre a esa hora. Si el servicio no pide tipo, la cita queda sin consultorio.
- **Costo estimado:** la tarifa de la especie y el peso de la mascota; si la mascota no tiene peso o ninguna tarifa aplica, el precio base.
- **Doble reserva:** vuelve a comprobar el horario al guardar, dentro de una transacción que bloquea la fila del veterinario y los consultorios del tipo. Si dos personas piden el mismo horario a la vez, una recibe `201` y la otra `409`.

| Regla | Si no se cumple |
|---|---|
| Mascota, servicio, veterinario y fecha y hora de inicio son obligatorios; las notas, máximo 2000 caracteres | `400`, `errors.<campo>` |
| La hora de inicio debe ser en minutos exactos (sin segundos) | `400` |
| No se agenda en una fecha y hora pasadas | `400` |
| La mascota, el servicio y el veterinario deben existir | `404` |
| La mascota no puede estar dada de baja, el servicio debe estar activo y la persona debe ser veterinario con cuenta activa | `400` |
| Un cliente solo agenda mascotas suyas | `403` |
| El veterinario debe tener turno ese día, la cita debe caber entera en su turno y en el horario de la clínica, y no encimarse con un bloqueo ni con otra cita activa | `409` `El veterinario no está disponible en ese horario` |
| Debe haber un consultorio libre del tipo que pide el servicio | `409` `No hay consultorio libre del tipo que requiere el servicio en ese horario` |
| La cita no puede cruzar la medianoche | `409` |
| Rol sin permiso (veterinario) | `403`; sin sesión `401` |

- El horario no tiene que ser exactamente uno de los que devolvió la disponibilidad: basta con que quepa entero en un hueco libre. Lo normal es usar uno de esos horarios.
- Las citas `CANCELADA` y `NO_SHOW` no ocupan ni al veterinario ni al consultorio.

### Reagendar una cita: `PUT /api/citas/{idCita}/reagendar`

Mueve una cita a otro horario y, si se quiere, a otro veterinario. Pueden hacerlo el **CLIENTE** (solo citas de sus mascotas), el **CAJERO** y el **ADMIN**.

```json
{
  "fechaHoraInicio": "2031-06-11T10:00:00",
  "idVeterinario": 3
}
```

`idVeterinario` es opcional: si se omite, sigue con el mismo. Responde `200` con el detalle de la cita. El servicio, la mascota y el costo estimado **no cambian**; la hora de fin se recalcula con la duración del servicio.

- La cita **no choca consigo misma**: se puede mover unos minutos dentro de su propio horario.
- **Conserva su consultorio** si sigue libre en el nuevo horario; si no, toma el primer consultorio libre del tipo del servicio.
- Usa los mismos bloqueos que agendar (fila del veterinario y consultorios del tipo), así que dos movimientos o un movimiento y una cita nueva al mismo horario no se encinan.

| Regla | Si no se cumple |
|---|---|
| La nueva fecha y hora de inicio son obligatorias, en minutos exactos y no pasadas | `400` |
| La cita debe existir; el veterinario nuevo, si se indica, también | `404` |
| El veterinario nuevo debe ser veterinario con la cuenta activa | `400` |
| Un cliente solo mueve citas de sus mascotas | `403` |
| **Solo se reagenda una cita `PENDIENTE`** (no las que ya llegaron, están en atención, completadas, canceladas o no-show) | `409` `Solo se puede reagendar una cita pendiente; esta está en estado EN_SALA_ESPERA` |
| El veterinario debe tener turno, el horario debe caber en su turno y en el de la clínica, y no encimarse con un bloqueo ni con otra cita activa | `409` `El veterinario no está disponible en ese horario` |
| Debe haber un consultorio libre del tipo que pide el servicio | `409` |
| Rol sin permiso (veterinario) | `403`; sin sesión `401` |

## Expediente clínico (`expediente`)

Guarda la consulta médica de una cita en formato SOAP y todo lo que depende de ella, y permite consultar el historial clínico y el carnet de vacunación de una mascota. Las tablas son `CONSULTAS_SOAP`, `RECETAS_MEDICAS` y `CARNET_VACUNACION`. Para el cobro usa el contrato de caja `crearPreCuentaDesdeConsulta`; para el inventario, `registrarSalidaConsulta`.

### Guardar la consulta: `POST /api/consultas-soap`

Solo el **veterinario de la cita** (o el **ADMIN**). El cajero y el cliente reciben `403`.

```json
{
  "idCita": 12,
  "motivoConsulta": "Vómito desde ayer",
  "pesoKg": 4.2,
  "temperaturaC": 38.6,
  "frecuenciaCardiaca": 140,
  "frecuenciaRespiratoria": 30,
  "diagnostico": "Gastroenteritis leve",
  "observacionesPlan": "Dieta blanda",
  "receta": { "medicamentosDosis": "Metronidazol 250 mg cada 12 h", "indicaciones": "Con comida" },
  "insumos": [ { "idProducto": 4, "cantidad": 2 } ],
  "aplicaciones": [ { "tipo": "VACUNA", "nombreBiologico": "Rabia", "lote": "L-1", "fechaProximaDosis": "2032-06-09" } ]
}
```

Solo `idCita`, `motivoConsulta` y `diagnostico` son obligatorios; el resto es opcional.

**Todo en una sola transacción** (si algo falla no se guarda nada):
1. Guarda la consulta (una sola por cita).
2. Si se midió el peso, **actualiza el peso de la mascota**; la cotización del servicio ya usa el peso nuevo.
3. Emite la **receta** (solo el texto; el PDF es del Sprint 5).
4. Registra las vacunas o desparasitaciones en el **carnet**, con la fecha de hoy.
5. **Descuenta del inventario** cada insumo (`SALIDA_CONSULTA`, referencia `Consulta #id`).
6. Pasa la cita a `COMPLETADA`.
7. Crea la **orden de cobro** en `PENDIENTE_COBRO` con el servicio de la cita y los insumos, con el IVA configurado en caja. Caja no vuelve a descontar esos insumos.

Responde `201` con la consulta, la receta, los insumos, el carnet, `idOrdenCobro` y `totalOrdenCobro`.

| Regla | Si no se cumple |
|---|---|
| Cita, motivo y diagnóstico obligatorios; temperatura 25 a 45 °C, frecuencia cardiaca 1 a 400, respiratoria 1 a 200, peso mayor a 0 | `400`, `errors.<campo>` |
| La cita debe existir; los productos también | `404` |
| Solo el veterinario de la cita o el admin | `403` |
| La cita debe estar `EN_ATENCION` | `409` `La consulta solo se guarda para una cita en atención; esta está en estado PENDIENTE` |
| Una sola consulta por cita | `409` |
| Los insumos deben estar activos, no ser de tienda ni repetirse | `400` |
| Debe haber stock suficiente de cada insumo | `409` `Stock insuficiente para el producto ...` |
| La próxima dosis del carnet debe ser posterior a hoy | `400` |
| Sin sesión | `401` |

### Historial clínico: `GET /api/expediente/mascota/{idMascota}`

Lo ven el **veterinario** y el **ADMIN** de cualquier mascota, y el **CLIENTE** solo las suyas (`403` si no). El cajero recibe `403`: es información clínica.

Responde `200` con:
- `mascota`: datos básicos y peso actual.
- `antecedentes`: alergias, enfermedades crónicas y cirugías, del más reciente al más antiguo.
- `consultas`: cada consulta SOAP de la más reciente a la más antigua, con su veterinario, constantes vitales, diagnóstico, plan, **recetas** y las **aplicaciones del carnet** hechas en esa consulta.
- `carnet`: el carnet completo (incluye lo registrado fuera de consultas), de la aplicación más reciente a la más antigua.
- `curvaPeso`: el peso medido en cada consulta, **de la más antigua a la más reciente** (las consultas sin peso no aparecen).

Una mascota sin historial responde `200` con las listas vacías; una mascota inexistente, `404`. Se hace una consulta a la base por tabla, no una por consulta médica.

### Carnet de vacunación: `/api/carnet-vacunacion`

**`POST /api/carnet-vacunacion`**: registra una vacuna o desparasitación (solo **veterinario** o **ADMIN**). Sirve para lo aplicado fuera de una consulta, o para ligarlo a una consulta ya guardada con `idConsulta`. Lo aplicado *dentro* de la consulta se registra con `POST /api/consultas-soap`.

```json
{
  "idMascota": 5,
  "tipo": "VACUNA",
  "nombreBiologico": "Triple felina",
  "lote": "L-9",
  "fechaAplicacion": "2031-06-10",
  "fechaProximaDosis": "2032-06-10",
  "idProducto": 7,
  "idConsulta": 3
}
```

Solo `idMascota`, `tipo` (`VACUNA` o `DESPARASITACION`) y `nombreBiologico` son obligatorios.

| Regla | Si no se cumple |
|---|---|
| Mascota, tipo y biológico obligatorios; biológico máximo 120 caracteres y lote 50 | `400`, `errors.<campo>` |
| La mascota, la consulta y el producto, si se indican, deben existir | `404` |
| La mascota no puede estar dada de baja | `400` |
| La fecha de aplicación (hoy por omisión) no puede ser futura | `400` |
| La próxima dosis debe ser posterior a la aplicación | `400` |
| La consulta indicada debe ser de esa misma mascota | `400` |
| Rol sin permiso (cliente, cajero) | `403`; sin sesión `401` |

**No descuenta inventario**: `idProducto` solo deja constancia de qué producto se usó. Si salió del almacén, se registra su salida aparte o se incluye como insumo al guardar la consulta.

**`GET /api/carnet-vacunacion/mascota/{idMascota}`**: el carnet de la mascota, de la aplicación más reciente a la más antigua. Lo ven veterinario y ADMIN, y el CLIENTE solo el de sus mascotas (`403` si no); el cajero recibe `403`.

## Notificaciones y recordatorios (`notificaciones`)

Avisos al cliente por la **bandeja de la aplicación** (`IN_APP`) y por **correo** (`EMAIL`) para cuatro eventos: `CONFIRMACION_CITA`, `RECORDATORIO_24H`, `ALERTA_VACUNA` y `RECIBO_PAGO`. Tabla `NOTIFICACIONES`. Un cliente sin cuenta web, o con la cuenta inactiva, no recibe avisos y eso no impide agendar ni cobrar.

**Cuándo se generan**
- **Al agendar o reagendar una cita:** `CONFIRMACION_CITA`.
- **Al liquidar el 100 % de una orden en caja:** `RECIBO_PAGO` (los abonos parciales no avisan).
- **Cada hora:** `RECORDATORIO_24H` para las citas `PENDIENTE` que empiezan en las próximas 24 horas.
- **Cada día a las 08:00:** `ALERTA_VACUNA` cuando la **última** aplicación de un biológico tiene la próxima dosis dentro de la ventana (7 días antes o después por omisión). Una dosis ya reforzada no avisa.
- **Cada 15 minutos:** despacha la cola de avisos programados cuya hora ya llegó.
- Los recordatorios y las alertas **no se duplican** aunque el proceso corra varias veces.

### Endpoints: `/api/notificaciones`

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `GET /mis-notificaciones` | Cualquier usuario con sesión | Su bandeja (`IN_APP` ya enviadas), con filtros opcionales `?tipo=` y `?categoria=CITAS\|VACUNAS\|PAGOS`. Cada aviso trae `titulo`, `categoria` y la ruta `destino` del frontend |
| `GET /` | ADMIN | Bitácora de todos los canales, filtrable por `idUsuario`, `tipo`, `canal` y `estado` |
| `POST /programar` | ADMIN | Emite un aviso de inmediato o, con `fechaProgramada` futura, lo deja `PENDIENTE` en la cola (`201`) |
| `POST /ejecutar-recordatorios` | ADMIN | Corre ahora los recordatorios de 24 h, las alertas de vacunas y la cola, y devuelve el resumen |

### Configuración (`application.properties`)

| Propiedad (variable de entorno) | Por omisión | Para qué |
|---|---|---|
| `app.notificaciones.email.enabled` (`NOTIFICACIONES_EMAIL_ENABLED`) | `false` | `false`: el correo solo se registra en el log (modo simulado). `true`: envía por SMTP real |
| `app.notificaciones.scheduler.enabled` | `true` | Activa o apaga los procesos programados |
| `app.notificaciones.vacunas.dias-anticipacion` | `7` | Días de la ventana de alertas de vacunas |
| `spring.mail.properties.mail.smtp.*timeout` (`MAIL_TIMEOUT_MS`...) | `5000` ms | Tiempo máximo del servidor SMTP |

- Si el correo falla, el aviso queda `FALLIDA` y **no se deshace** la cita ni el cobro.
- Con el correo real activado, el envío ocurre dentro de la operación de agendar o cobrar, por eso hay un límite de 5 segundos al SMTP: un servidor lento no debe mantener bloqueadas las agendas.
- Un cuerpo inválido en un endpoint de ADMIN responde `400` antes de revisar el rol; con un cuerpo válido, un rol sin permiso recibe `403`.

## Documentos PDF (`documentos`)

Descarga de la **receta médica** y del **recibo de pago** en PDF. El generador (`common/util/PdfGenerador`, con OpenPDF) solo recibe datos ya armados y devuelve los bytes, sin consultar la base; el servicio `DocumentoPdfService` junta los datos y los controladores responden `application/pdf` con disposición `inline` (el navegador lo muestra).

| Endpoint | Quién | Contenido |
|---|---|---|
| `GET /api/recetas/{idReceta}/pdf` | ADMIN, VETERINARIO y el CLIENTE dueño de la mascota | Membrete de la clínica, folio `REC-000012`, veterinario con su cédula, paciente (especie, raza y peso), propietario, motivo, diagnóstico, medicamentos y dosis, indicaciones y plan |
| `GET /api/pagos/{idPago}/pdf` | ADMIN, CAJERO y el CLIENTE de la orden | Folio del recibo, datos del cliente, renglones con cantidad, precio e importe, subtotal, IVA, total, forma de pago, monto de ese pago y total pagado de la orden |

| Regla | Si no se cumple |
|---|---|
| La receta o el pago deben existir | `404` |
| Un cliente solo descarga documentos de sus mascotas u órdenes | `403` |
| El cajero no accede a recetas y el veterinario no accede a recibos (es información clínica o de caja) | `403` |
| **El recibo solo existe cuando la orden está liquidada (`PAGADA`)**; mientras haya abonos pendientes, ningún pago de esa orden da recibo | `409` |
| Sin sesión | `401` |

- Cada pago de una orden mixta tiene su propio recibo, con su folio, su forma de pago y su monto, y el total pagado de la orden.
- La primera descarga guarda la dirección del documento (`RECETAS_MEDICAS.archivo_pdf_url` y `PAGOS.recibo_pdf_url`). El PDF **se genera en cada descarga** con los datos del momento; no se guarda el archivo.
- El membrete se configura en `application.properties` (o con variables de entorno): `app.clinica.nombre` (`CLINICA_NOMBRE`), `app.clinica.direccion`, `app.clinica.telefono` y `app.clinica.rfc`. Mientras no se cambien, el membrete dice "por configurar".

# Runbook M13 — Ensayo Operativo CDRL

## 1. Diagnóstico

Ejecutar desde la raíz del proyecto en el entorno Bash/WSL utilizado por el repositorio, con Docker Compose disponible. Confirmar la presencia de `.env` sin imprimir su contenido y verificar que corresponde al entorno local de ensayo.

```bash
test -f .env || { echo 'Falta .env' >&2; exit 1; }
docker compose ps
make setup
```

Comprobar que PostgreSQL y MongoDB estén disponibles, que el esquema y los índices estén aplicados y que las credenciales administrativas, de aplicación y de lector correspondan a sus roles. Las variables referenciadas por las pruebas incluyen `MONGO_DB`, `MONGO_READER_USER`, `MONGO_READER_PASSWORD`, `MONGO_ROOT_USER` y `MONGO_ROOT_PASSWORD`; host y puerto deben coincidir con la configuración local.

Guardar la identificación de la revisión y el registro de verificación:

```bash
mkdir -p artifacts
run_id=$(date -u +%Y%m%dT%H%M%SZ)
git rev-parse HEAD > "artifacts/m13-commit-${run_id}.txt"
set -o pipefail
make verify 2>&1 | tee "artifacts/m13-verify-${run_id}.log"
```

Si falla, identificar la primera fase con error: preparación, suite, restore M06, benchmark M08 o control M09. Un error de conexión, autenticación o validación durante la inserción no demuestra que el rol lector tenga correctamente restringida la escritura.

Conservar los artefactos de cada ejecución antes de repetirla, porque los nombres fijos pueden sobrescribirse. Revisar el script real antes de usarlo: los fragmentos aportados incluyen un terminador `EOF` mal concatenado y referencias a variables cuyo origen no se muestra.

## 2. Recuperación

1. Confirmar qué fixture se restaurará, su estado de referencia y el alcance de los datos que sustituirá. Conservar una copia del estado que deba preservarse antes de una operación que lo modifique.
2. Si faltan servicios, ejecutar `make setup` y confirmar disponibilidad y autenticación. La recuperación de servicios se debe registrar por separado del tiempo de restauración de datos.
3. En una ejecución de diagnóstico independiente, invocar el restore **una sola vez** y conservar su salida y código de retorno:

```bash
set -o pipefail
bash scripts/restore_fixture.sh 2>&1 | tee "artifacts/m13-restore-${run_id}.log"
```

4. Extraer el RTO de esa misma ejecución y contrastarlo con **RTO <= 5 s**. Si el valor falta o no es válido, registrar la medición como no disponible y detener la aceptación; no asignar 1 s por defecto.
5. Comparar identificadores, cantidades y contenido esperado con el fixture de referencia, incluyendo colecciones y tablas afectadas. La mera finalización del comando no acredita integridad.
6. Para medir RPO, registrar el punto temporal del respaldo y el último evento confirmado antes del fallo; comprobar qué eventos reaparecen tras la restauración. Mientras no exista esa comparación, consignar `no medido`.

Esta ejecución de diagnóstico no debe añadirse automáticamente al drill como una segunda restauración para extraer métricas. El drill debe capturar el resultado de su única restauración.

## 3. Rollback

Distinguir la restauración de un fixture de la reversión del esquema v2 a v1. Antes de revertir el esquema, identificar la versión actual, los documentos afectados y el estado al que se desea volver.

1. Conservar respaldo y evidencia del estado previo. Aislar los datos del ensayo para evitar cambios sobre información compartida.
2. Confirmar que existe el fixture o respaldo requerido y que el script real permite limitar el alcance. El registro M07 muestra una reversión sobre 10 005 documentos; no asumir que solo afecta al documento sintético.
3. Si no existe fixture, detener el procedimiento antes de modificar datos y registrar el fallo. No ejecutar una reversión global como prueba exploratoria.
4. Con fixture válido, ejecutar el procedimiento de rollback definido en el repositorio para esa versión. No se prescribe un comando concreto porque no se aportó su ruta ni su contrato de ejecución.
5. Comparar documentos, campos, cantidades y versiones antes y después. Comprobar también que los datos fuera del alcance permanecen intactos.
6. Para verificar el caso sin fixture, ejecutar el procedimiento real en una base aislada, comprobar código de salida no cero, diagnóstico explícito y ausencia de cambios. La actualización vacía del test adjunto no sustituye esta comprobación.

Si la reversión falla, conservar los diagnósticos y recuperar desde el respaldo validado conforme al apartado 2; verificar integridad antes de reanudar el ensayo.

## 4. Verificación

Ejecutar el flujo integrado desde un estado conocido y conservar la salida completa:

```bash
set -o pipefail
make verify 2>&1 | tee "artifacts/m13-verify-${run_id}.log"
```

Para una repetición acotada del drill, una vez satisfechos sus prerrequisitos:

```bash
bash scripts/run_operational_drill.sh
```

No ejecutar ambas opciones de forma consecutiva si solo se necesita una medición: `make verify` ya invoca el drill según el registro aportado.

### Pruebas automatizadas

Confirmar código de salida cero, `BUILD SUCCESS` y ausencia de fallos, errores y omisiones no justificadas. La referencia suministrada es 53 pruebas aprobadas; cambios en el número requieren revisar la suite de esa revisión. Comparar el código Java real con el adjunto antes de atribuir cobertura, porque el texto pegado contiene duplicaciones.

### Carga

Revisar `artifacts/m08-benchmark.json`: muestra de 20, 10 000 fixtures, entorno local, unidades explícitas y percentiles coherentes. Conservar cada ejecución por separado. Los p95 aportados son offset 10–25 y cursor 3–4, en unidades sin confirmar; son referencias observadas, no umbrales de aceptación.

### Recuperación

Exigir RTO medido directamente, cumplimiento de 5 s y comprobaciones de integridad contra el fixture. Registrar el RPO como no medido hasta disponer de evidencia. No reutilizar una métrica por defecto ni la de otra ejecución.

### Seguridad

Comprobar que el lector se autentica y puede leer; intentar una inserción válida con identificador único; verificar que falla por autorización y que el evento no quedó almacenado. Si la inserción tiene éxito, declarar fallo, conservar la evidencia, corregir permisos y retirar únicamente el evento de prueba con un usuario autorizado. Un fallo de infraestructura o autenticación deja la comprobación inconclusa.

### Artefacto consolidado y cierre

Revisar `artifacts/m13-verify.json` y asegurar que es JSON válido, sin claves repetidas, vinculado al commit real y a la ejecución. Incluir estados por fase y el origen de las métricas. El estado global solo puede ser `passed` si todos los criterios obligatorios están acreditados; cualquier fase fallida debe provocar salida no cero. Las métricas ausentes deben declararse como no disponibles.

Conservar juntos el log, los resultados de pruebas, el benchmark, la salida de restore, la evidencia de seguridad y el consolidado. Los mensajes `M13 Operational Drill passed` y `M13 verification passed` son referencias del registro histórico; por sí solos no bastan para cerrar la verificación mientras persistan las limitaciones del script.

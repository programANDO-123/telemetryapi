# Reporte M13 — Ensayo Operativo CDRL

## 1. Objetivo

Evaluar en Docker Compose local la ejecución integrada de carga, restauración y control de escritura de CDRL, mediante `make setup` y `make verify`, con 10 000 fixtures y una muestra de 20 por ejecución del benchmark. Documentar resultados, fallos ensayados y límites de la evidencia.

Este reporte se elaboró a partir de los fragmentos, resultados y registros suministrados. No representa una nueva ejecución. La revisión exacta queda sin identificar porque el manifiesto conserva `commit: PENDING_TAG`.

## 2. Matriz de requisitos vs pruebas

| Requisito | Prueba o evidencia | Resultado y alcance |
| --- | --- | --- |
| Ejecutar carga, recuperación y seguridad | `make verify`; `run_operational_drill.sh`; caso normal de `OperationalDrillTest` | El registro muestra las cuatro fases, consolidación y mensajes de éxito de M13. El estado global del script no garantiza por sí solo que seguridad haya pasado. |
| Comparar offset y cursor | `benchmark_m08.sh`; resultados JSON aportados | Cuatro mediciones con 10 000 fixtures y muestra de 20. Cursor presenta menor p95 en todas ellas. |
| Restaurar el fixture | `restore_fixture.sh`; `restore: ok`; bloque `recovery` | Restauración reportada como exitosa. No se aporta salida suficiente para comprobar integridad completa. |
| Mantener RTO <= 5 s | Caso `limiteRto`; constante `SLO_SECONDS = 5` | El consolidado informa 1 s. El script puede introducir ese valor por defecto; falta corroborar la medición directa. |
| Impedir escrituras del lector | Caso `limiteSeguridad`; `unauthorized_write_blocked: passed` | Bloqueo reportado. El shell acepta cualquier error y Java comprueba una excepción MongoDB genérica; falta acreditar denegación específica de autorización. |
| Rechazar rollback sin fixture sin alterar datos | Caso `falloDeclaradoRollback` | El fragmento realiza una actualización sin coincidencias sobre una base temporal vacía. No ejecuta el rollback real ni demuestra que este falle y lo reporte. |
| Superar la suite automatizada | Salida Maven adjunta | 53 pruebas, 0 fallos, 0 errores y 0 omitidas; `BUILD SUCCESS`. El registro incluye `OperationalDrillTest`. También se aportó otro resumen de 49 pruebas. |
| Medir RPO | Comparación del punto recuperado frente al estado previo | No medido en la evidencia suministrada. |

El archivo Java pegado contiene duplicaciones y bloques mal fusionados. El éxito de Maven corresponde a la ejecución registrada y no valida la compilación literal de ese texto.

## 3. Métricas medidas (p95, RTO, RPO)

### Carga y paginación

Todas las entradas declaran `sample: 20`, `fixtures: 10000` y `environment: docker-compose local`. Las etiquetas A–D identifican entradas, no una secuencia cronológica confirmada.

| Entrada | Offset p50 | Offset p95 | Cursor p50 | Cursor p95 |
| --- | ---: | ---: | ---: | ---: |
| A: resultado inicial | 7 | 13 | 2 | 3 |
| B: primer benchmark pegado | 6 | 11 | 2 | 3 |
| C: segundo benchmark pegado | 12 | 25 | 3 | 4 |
| D: bloque `load` del consolidado | 7 | 10 | 2 | 3 |

Los JSON no especifican unidades. Se conservan los valores originales sin atribuirles milisegundos. El p95 de offset varía entre 10 y 25 y el de cursor entre 3 y 4. Cursor obtiene un p95 entre 3,3 y 6,25 veces menor en las comparaciones de cada entrada. No se calcula un percentil combinado ni se declara cumplimiento de un SLO de latencia no aportado.

### Recuperación y pérdida de datos

| Métrica | Resultado | Interpretación |
| --- | --- | --- |
| RTO | 1 s reportado | Inferior al SLO de 5 s si procede de una medición válida. Puede ser un valor por defecto del script. |
| SLO de RTO | <= 5 s | Definido en la prueba adjunta; requiere salida directa de recuperación para confirmar cumplimiento. |
| RPO | No medido | No hay punto de respaldo identificado ni comparación de eventos o transacciones perdidos. |
| Restauración | `ok` / `passed` reportado | No acredita por sí sola consistencia completa ni recuperación de infraestructura. |

### Suite automatizada

El registro del 29 de noviembre de 2026 muestra **53 pruebas, 0 fallos, 0 errores y 0 omitidas**, con `BUILD SUCCESS` y un tiempo Maven de 2 min 19 s. Ese tiempo pertenece a Maven y no es el RTO ni la duración completa de `make verify`. El resumen de 49 pruebas se conserva como evidencia de otra ejecución, sin sumarlo al de 53.

## 4. Fallos simulados

- **Recuperación del fixture:** el drill invoca `restore_fixture.sh`. El fragmento lo ejecuta dos veces; la segunda invocación se utiliza para extraer RTO. No se documenta una caída real de contenedor, corrupción concreta o pérdida de red.
- **Escritura con usuario lector:** se intenta insertar un evento como `m09_reader`. El resultado reportado es bloqueo exitoso, aunque falta distinguir autorización denegada de otros errores y verificar ausencia del evento.
- **Rollback sin fixture:** la prueba adjunta usa una base temporal vacía y comprueba cero documentos afectados. Es evidencia limitada de una operación sin coincidencias; el rechazo explícito del rollback real sigue sin demostrarse.
- **Reversión de esquema M07:** el registro muestra migración v1 a v2, rollback y reaplicación. El rollback informa 10 005 documentos coincidentes y modificados, por lo que su alcance excede el documento sintético insertado. Esto no equivale a la prueba de rollback sin fixture.

## 5. Límites conocidos

- Entorno local, muestra pequeña y ausencia de información sobre concurrencia, calentamiento, hardware y distribución de consultas.
- Unidades de latencia no declaradas y ausencia de muestras crudas para recalcular percentiles.
- Restauración duplicada, extracción frágil del RTO y sustitución por 1 s cuando falta el dato.
- RPO y consistencia posterior a la restauración no acreditados.
- Posibles falsos positivos de seguridad por aceptar cualquier fallo del cliente o excepción MongoDB genérica.
- Estado global `passed` fijo y mensaje de éxito aun cuando `security_status` sea `failed`.
- Salidas de diagnóstico descartadas y credenciales de desarrollo incrustadas en el fragmento shell.
- Fragmentos de shell mal concatenados y código Java duplicado; no puede asumirse que sean idénticos a los ejecutados.
- JSON pegado con claves repetidas (`tests`, `benchmark`), sin una estructura única válida que preserve todas las ejecuciones.
- Commit sin identificar y falta de evidencia de recuperación de infraestructura o de pruebas sostenidas.

## 6. Conclusión

La ejecución registrada de `make verify` finaliza correctamente, con 53 pruebas aprobadas y mensajes de éxito del ensayo M13. Los cuatro resultados de carga favorecen a cursor frente a offset bajo las condiciones locales declaradas.

La aceptación documental de M13 se limita a ese alcance. La evidencia disponible no permite certificar RTO medido de 1 s, RPO cero, denegación específica de autorización ni rechazo seguro del rollback real sin fixture. Para cerrar esas garantías se deben corregir los puntos señalados y conservar los resultados de una nueva ejecución vinculada a un commit real.

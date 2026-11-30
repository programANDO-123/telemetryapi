# ADR-013 — Límites operativos del ensayo

## Estado

Aceptado por el equipo para M13.

## Contexto

El ensayo operativo CDRL integra carga y paginación (M08), restauración de fixtures (M06) y control de escritura en MongoDB (M09), mediante `make verify` y `scripts/run_operational_drill.sh`. El entorno declarado es Docker Compose local, con 10 000 fixtures y una muestra de 20 por ejecución del benchmark.

Se aportaron cuatro resultados de carga, resúmenes de suites de 49 y 53 pruebas y un registro de ejecución que confirma 53 pruebas sin fallos, errores ni omisiones, seguido de los mensajes de éxito de M13. El JSON consolidado informa recuperación en 1 segundo y escritura no autorizada bloqueada.

La evidencia tiene límites: el script ejecuta la restauración dos veces y utiliza 1 segundo por defecto si no extrae el RTO; no registra RPO; cualquier error del comando de escritura se interpreta como bloqueo correcto; y el estado global se escribe como `passed` aunque la seguridad resulte fallida. El código Java adjunto contiene fragmentos duplicados y métodos incompletamente fusionados, por lo que no permite reconstruir con certeza el código que produjo el registro exitoso.

## Decisión

1. Acotar la aceptación de M13 al entorno local y a la carga declarada. Los resultados no constituyen una garantía de capacidad, disponibilidad o recuperación en producción.
2. Adoptar el SLO de recuperación de **RTO <= 5 segundos**, definido en la prueba adjunta. El valor de 1 segundo del consolidado se conserva como resultado reportado, pendiente de corroboración con una medición directa sin valores por defecto.
3. Conservar cada ejecución de carga por separado. Los percentiles suministrados son descriptivos; no se fija un umbral de latencia porque no se aportó uno. Las unidades deben confirmarse en el benchmark antes de etiquetarlas como milisegundos.
4. Registrar el **RPO como no medido**. No declarar pérdida de datos cero sin comparar el estado recuperado con un punto de referencia identificado.
5. Exigir, para una aceptación verificable de seguridad, que el lector pueda autenticarse y leer, que la inserción falle específicamente por falta de autorización y que no exista el documento de prueba. Errores de conexión, autenticación o validación no acreditan este requisito.
6. Ejecutar la recuperación una sola vez por medición y conservar salida, código de retorno, tiempos y comprobaciones de integridad. Si una fase falla o no puede medirse, el consolidado debe reflejarlo y la ejecución no debe declararse aprobada.
7. Limitar el rollback a datos de ensayo con fixture conocido y alcance definido. Sin fixture, detener la operación antes de modificar datos y registrar el motivo. La prueba sobre una colección vacía no demuestra este comportamiento del script real.
8. Vincular los artefactos al commit real, fecha, configuración y ejecución. `PENDING_TAG` no identifica una revisión reproducible. Generar JSON válido, sin claves duplicadas.

Estas condiciones describen el criterio operativo acordado; las deficiencias observadas en los fragmentos suministrados siguen requiriendo corrección y nueva verificación.

## Alternativas consideradas

- **Aceptar únicamente el mensaje final de éxito:** descartado porque puede ocultar fallos de seguridad o métricas sustituidas por valores por defecto.
- **Tratar el entorno local como representativo de producción:** descartado por falta de pruebas de concurrencia, red, volumen sostenido y recuperación de infraestructura.
- **Promediar los p95 de distintas ejecuciones:** descartado porque no produce el p95 conjunto. Se conservan los resultados individuales.
- **Ejecutar el rollback global sin fixture:** descartado por falta de un estado de referencia y por el alcance potencial sobre datos ajenos al ensayo.

## Consecuencias

- El ensayo ofrece evidencia funcional local y una comparación reproducible de paginación bajo las condiciones declaradas.
- El cierre técnico debe distinguir el éxito registrado de las garantías todavía no acreditadas: RTO directo, RPO, autorización específica y rollback real sin fixture.
- Se requiere mejorar la propagación de fallos, eliminar credenciales incrustadas y conservar diagnósticos en lugar de descartarlos.
- Los resultados de 49 y 53 pruebas se mantienen como ejecuciones distintas; no se suman ni se atribuye cobertura adicional sin revisar las pruebas efectivamente ejecutadas.
- La evaluación de producción necesitará otro ensayo con alcance, volumen, concurrencia y objetivos explícitos.

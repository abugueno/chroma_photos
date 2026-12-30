# Relevo para implementar 0.15

> Registro histórico del plan 0.15. Para trabajar hoy, empieza por [AGENTS.md](../AGENTS.md).

Pega este encargo en una conversación nueva desde el repositorio que contiene el plan.

> Lee docs/versions/V0.15.md y ejecuta únicamente A. Revisa git status y el estado de main, conserva cambios ajenos y trabaja en una rama propia desde main actualizado. Si el plan sigue en un PR, léelo en esa rama antes de cambiar de base. Inspecciona Engine.kt, Presets.kt y las pruebas relacionadas. Implementa el catálogo y sus pruebas sin modificar el editor ni el almacenamiento. Corre bash tests/check.sh :app:assembleDebug --console=plain. Resume archivos, resultados comprobados, pendientes y próxima tarea. Recomienda un modelo y nivel de razonamiento para la conversación siguiente. No publiques versiones ni instales en el teléfono.

Para continuar, sustituir A por la siguiente entrega y adaptar el alcance y archivos al cuadro del [plan](versions/V0.15.md). Usar como base la entrega previa integrada. Para diseño leer [referencias](research/REFERENCIAS.md). Para navegación consultar la [auditoría](AUDITORIA-UX-0.13.md). No hace falta volver a cargar las capturas para programar A.

Al cerrar cada entrega registrar commit, pruebas ejecutadas, pruebas pendientes y decisiones nuevas. Distinguir las pruebas JVM de las realizadas en Android. Para el cierre ejecutar también `bash tests/check.sh :app:assembleDebug :app:assembleRelease :app:bundleRelease --console=plain`. No incluir credenciales, contenidos personales ni respaldos. Una compilación local no sustituye la publicación oficial firmada.

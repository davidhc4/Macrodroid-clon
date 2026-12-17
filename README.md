# Macrodroid-clon

## Rutinas para Android

App de automatización en español inspirada en los flujos de MacroDroid, con una interfaz propia. Requiere Android 8.0 o posterior.

- Crea, edita, activa y prueba macros. La app guarda los cambios en el dispositivo.
- Usa disparadores manuales o de conexión y desconexión del cargador.
- Configura una notificación o vibración y una restricción de carga por macro.
- Reutiliza las plantillas de carga y consulta el historial de ejecuciones.
- Configura el fondo AMOLED y el límite del historial.

Para compilar, abre el proyecto en Android Studio con el SDK 35 y usa la tarea Gradle `assembleDebug`. En Android 13 o posterior, concede el permiso de notificaciones para probar esa acción. El receptor de eventos de carga funciona mientras la actividad sigue viva. Android puede detenerla al cerrar la app o liberar memoria.

Esta versión inicial cubre un subconjunto de las opciones de las capturas. Quedan pendientes, entre otras, la ejecución persistente, las acciones múltiples, la búsqueda de plantillas y las integraciones con Wear OS, HTTP, correo y mosaicos rápidos.

El APK de prueba firmado está en [releases/Rutinas-0.1.0.apk](releases/Rutinas-0.1.0.apk).

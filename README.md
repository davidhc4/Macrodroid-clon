# Rutinas para Android · Macrodroid-clon

[Descargar Rutinas 0.2.0 para Android](https://raw.githubusercontent.com/davidhc4/Macrodroid-clon/main/releases/Rutinas-0.2.0.apk)

Versión de prueba para Android 8.0 o posterior con WebView actualizado. El APK conserva el identificador y la firma de la versión 0.1.0. Instálalo como actualización para migrar las macros locales.

## Probar el contador de Gmail

1. En Plantillas, selecciona **Contador de Gmail**.
2. Toca el disparador para configurar la aplicación, el título o el texto. Por defecto cuenta una vez cada notificación individual nueva e ignora los resúmenes de grupo y los avisos persistentes.
3. Guarda la macro y habilita **Ajustes → Leer notificaciones** para Rutinas en Android. Este permiso da acceso a las notificaciones que Android comparte con la aplicación. El filtro se ejecuta en el teléfono. El registro guarda el resultado y el nombre de la macro, sin el texto de los mensajes.
4. Recibe un correo con las notificaciones de Gmail activadas. Consulta **Inicio → Variables** y busca `intelligence_mail_count`. Gmail puede agrupar mensajes o actualizar una notificación existente. El contador mide avisos individuales.
5. **Probar** ejecuta las acciones directamente, incluso en macros pausadas, y respeta las restricciones. Para verificar el disparador usa un aviso real.

## Automatizaciones

- Una macro puede iniciarse por cualquiera de sus disparadores. Debe cumplir todas las restricciones. Las acciones se ejecutan en orden. El menú de cada bloque permite editar, duplicar, mover o borrar.
- Los eventos disponibles son ejecución manual, recepción o eliminación de una notificación, hora diaria, conexión y desconexión del cargador, pantalla encendida o apagada, desbloqueo y batería baja.
- Las acciones permiten avisar, vibrar, mostrar un mensaje, asignar o incrementar un entero global, esperar, leer en voz alta, cambiar el volumen multimedia y abrir una aplicación. En segundo plano Android requiere pulsar una notificación para abrir otra app.
- Las restricciones permiten comprobar la carga, el nivel de batería, el estado de pantalla, el horario y valores de variables. En texto se admiten `{hora}` y variables como `{contador}`.
- En Ajustes se pueden exportar las macros en JSON. Al importarlas se añaden desactivadas. El archivo incluye la configuración y los filtros. Los valores actuales de variables y el historial se conservan por separado en el teléfono.

## Alcance

El servicio de eventos del dispositivo muestra un aviso permanente cuando hace falta. Tras reiniciar el teléfono abre Rutinas. El ahorro de batería puede retrasar u omitir eventos. La hora diaria depende del reloj de Android y las esperas pendientes duran mientras el proceso siga vivo. Para leer avisos se necesita acceso especial y para enviar avisos se necesita permiso de notificaciones.

Quedan pendientes las variables locales, los complementos externos, geovallas, Wear OS, el catálogo en línea y otras funciones de MacroDroid. El formato JSON es propio de Rutinas.

## Código y licencia

La interfaz local se ejecuta en WebView. El motor Java adapta [Easer 89d5334](https://github.com/renyuneyun/Easer/tree/89d5334590b9da6f72d4670f263a1b28da0d5fc4), de Rui Zhao y colaboradores. Cambios de 2026 en Rutinas bajo [GPL v3 o posterior](LICENSE).

- `LogicGraph.java` adapta el grafo de Easer con orden estable. `ScriptStructure.java` convierte cada macro en raíces de evento, restricciones sucesivas y un perfil final.
- `Engine.java` adapta la pausa mínima de EventLotus y operaciones de VolumeLoader y LaunchAppLoader. Las condiciones, variables, persistencia y operaciones se ejecutan en el proceso de Rutinas.
- `NotificationEvents.java` adapta NotificationEventListenerService con filtros locales, control de repeticiones y eventos de eliminación.
- Los iconos proceden de [Lucide 0.468.0](app/src/main/assets/LUCIDE-LICENSE.txt). El diseño se creó para Rutinas.

Para compilar el código actual usa JDK 17, Android SDK 35 y `./gradlew assembleDebug`. La firma de desarrollo generada por Gradle depende del equipo. El APK distribuido se compiló con Eclipse ECJ 3.39.0, D8, AAPT2, zipalign y apksigner de Android Build Tools 35.0.0.

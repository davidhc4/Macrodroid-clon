# Rutinas para Android · Macrodroid-clon

[Descargar Rutinas 0.3.0 para Android](https://raw.githubusercontent.com/davidhc4/Macrodroid-clon/main/releases/Rutinas-0.3.0.apk)

Versión de prueba para Android 8.0 o posterior con WebView actualizado. El APK conserva el identificador y la firma de la versión 0.1.0. Instálalo como actualización para migrar las macros locales.

## A.R.I.S. Morning Protocol

1. Abre **Inicio → A.R.I.S. Morning Protocol → Voz y música** con el botón de ajustes junto a la prueba. Guarda el nombre del saludo. El nombre, la voz y la playlist quedan en el teléfono.
2. Permite el acceso a las notificaciones de Android y los avisos de Rutinas. Activa el interruptor de Morning Protocol y el general de Rutinas. En HyperOS selecciona inicio automático y batería sin restricciones. El servicio intenta reanudarse al reiniciar el teléfono. Si aparece desconectado, vuelve a abrir Rutinas y revisa el acceso especial a notificaciones.
3. Pulsa **Intelligence · Mail Monitor**. Si ya tienes el contador, se abrirá esa macro. Si es nueva, guárdala. Revisa en Macros que esté activa. Elige filtros de título y texto si quieres limitar los avisos. También puedes configurar Gmail para que solo notifique correo de alta prioridad.
4. Con volumen multimedia audible, pulsa **Probar voz e informe**. Esta prueba omite la alarma y la música, conserva el contador y carga las voces disponibles en el perfil. El tono 40 y la velocidad 45 se aproximan con factores 0,8 y 0,9 del motor de Android. La séptima voz española local puede variar entre motores. El registro indica la voz elegida.
5. Para probar el disparador real, pausa temporalmente cualquier otra automatización que lea la misma alarma. Con la pantalla bloqueada, deja sonar el Reloj, pospón y luego detén la alarma cuando vuelva a sonar. Comprueba el resultado en **A.R.I.S. → Registro**. Solo la última acción debe producir una lectura.

### Cómo se decide la lectura

- **Awakening** observa el paquete `com.android.deskclock`. Busca la retirada de un aviso cuyo título encaje en `^\d{1,2}:\d{2} alarma$`. Guarda en memoria su clasificación por si Android omite el título al retirarlo. Pasados dos segundos, si detectó «Posponer», sigue otra alarma activa o Android perdió la conexión, omite el informe. Este método depende de los textos del Reloj en español. La retirada de un aviso es una señal indirecta de que se pulsó Detener.
- **Chronos y Pulse** usan el reloj del dispositivo y los datos de batería. La temperatura es la de la batería. El motor espera a que termine cada lectura antes de continuar.
- **Atmosphere** consulta [Open-Meteo](https://open-meteo.com/) por HTTPS con coordenadas fijas de Fusagasugá y zona America/Bogota. La respuesta de cada ejecución se valida de nuevo. Si tarda más de 15 s, falta información esencial o el pronóstico corresponde a otro día, se lee el aviso de contingencia y continúa Intelligence. Datos meteorológicos de Open-Meteo bajo [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
- **Intelligence** usa `intelligence_mail_count`. Lee el total de avisos individuales de Gmail y descuenta solo la cantidad leída al completarse la voz. Excluye resúmenes de grupo, notificaciones persistentes y actualizaciones de una misma clave activa. El informe omite remitentes, asuntos y códigos. La cantidad depende de cómo agrupa Gmail las notificaciones.
- **Soundtrack** es opcional. Guarda el enlace de una playlist en Voz y música. Al concluir el informe real, si la sesión de YouTube Music admite reproducción por URI, Rutinas envía la petición. También deja un aviso para abrir la lista manualmente. El resultado con la pantalla bloqueada depende de la sesión y de HyperOS.

El protocolo tiene un panel propio y usa el motor de Rutinas para el monitor de correo. El archivo de exportación contiene las macros, incluido el monitor guardado. El perfil de A.R.I.S., el interruptor de despertar, el historial y los valores de variables son ajustes locales. **Registrar evento** permite agregar mensajes propios al registro desde el editor de acciones.

## Probar el contador de Gmail

1. En Plantillas, selecciona **A.R.I.S. Intelligence - Mail Monitor**.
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

El servicio de eventos del dispositivo muestra un aviso permanente cuando hace falta. Si el servicio no se reinicia automáticamente, abre Rutinas. El ahorro de batería puede retrasar u omitir eventos. La hora diaria depende del reloj de Android y las esperas pendientes duran mientras el proceso siga vivo. Para leer avisos se necesita acceso especial y para enviar avisos se necesita permiso de notificaciones.

Quedan pendientes las variables locales, los complementos externos, geovallas, Wear OS, el catálogo en línea y otras funciones de MacroDroid. El formato JSON es propio de Rutinas.

## Código y licencia

La interfaz local se ejecuta en WebView. El motor Java adapta [Easer 89d5334](https://github.com/renyuneyun/Easer/tree/89d5334590b9da6f72d4670f263a1b28da0d5fc4), de Rui Zhao y colaboradores. Cambios de 2026 en Rutinas bajo [GPL v3 o posterior](LICENSE).

- `LogicGraph.java` adapta el grafo de Easer con orden estable. `ScriptStructure.java` convierte cada macro en raíces de evento, restricciones sucesivas y un perfil final.
- `Engine.java` adapta la pausa mínima de EventLotus y operaciones de VolumeLoader y LaunchAppLoader. Las condiciones, variables, persistencia y operaciones se ejecutan en el proceso de Rutinas.
- `NotificationEvents.java` adapta NotificationEventListenerService con filtros locales, control de repeticiones y eventos de eliminación.
- Los iconos proceden de [Lucide 0.468.0](app/src/main/assets/LUCIDE-LICENSE.txt). El diseño se creó para Rutinas.

Para compilar el código actual usa JDK 17, Android SDK 35 y `./gradlew assembleDebug`. La firma de desarrollo generada por Gradle depende del equipo. El APK 0.3.0 se compiló con Gradle y se firmó con apksigner. Ejecuta `./gradlew testDebugUnitTest` para verificar las reglas de decisión.

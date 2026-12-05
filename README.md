# Fotograma

Cámara Android con controles Material 3 Expressive, filtros de foto y una biblioteca privada. En el primer inicio aparece una guía de uso. Después, la app abre directamente en el visor en vertical u horizontal.

- **Foto.** Elige un filtro de foto en **Estilos**. Se aplica al disparar. JPEG y HEIF admiten hasta 2400 píxeles en el lado largo. RAW guarda un DNG del sensor en Foto y Pro cuando el lente lo admite. Foto Live usa JPEG.
- **Video.** Cambia a Video y pulsa el disparador para empezar o detener la grabación. La app graba con audio si le concedes acceso al micrófono. Si lo deniegas, guarda video silencioso.
- **Biblioteca.** Abre una foto o un video para verlo. Usa el disquete para guardar una copia en `Pictures/Fotograma` o `Movies/Fotograma`. Mantén pulsada una miniatura para exportar o borrar varios archivos. Los recortes se guardan como copias en la biblioteca privada. Las capturas privadas se eliminan al desinstalar la app o borrar sus datos.

## Controles de cámara

Arriba a la izquierda está Formato y a la derecha están Flash o Linterna, Live y Configuración. Expande los accesos de la derecha para ver Noche y Proporción. El botón de seis puntos a la derecha del obturador abre el panel inferior, que reúne Flash o Linterna, Profundidad, Live, Temporizador, Exposición, Estilos, Proporción, Noche, Cuadrícula, Nivelador, Formato y HDR.

- **Selección rápida.** Temporizador, Live, Proporción y Flash abren un panel bajo el obturador. Exposición, Profundidad y HDR se ajustan en una escala. La flecha vuelve al panel desde el que abriste el ajuste.
- **Estilos.** Abre **Controles → Estilos** y desplázate por las secciones Video y Foto. Cada sección guarda su propia selección. Los estilos de foto incluyen tonos de película, marcos, una hoja de contacto y simulaciones de infrarrojo y separación RGB.
- **Formato y resolución.** Pulsa o mantén pulsado JPEG en el visor para elegir el límite del lado largo. Los glifos muestran 1200, 1800 o 2400 píxeles y el selector calcula los megapíxeles aproximados para la proporción elegida. HEIF y RAW aparecen como opciones inactivas.
- **Calidad de video.** Pulsa MP4 para elegir SDR o HDR HLG, resolución SD, HD o FHD y 24, 30 o 60 FPS. Las opciones disponibles dependen del lente y la resolución.
- **Configuración.** Toca el engranaje junto a los controles superiores para elegir la proporción de foto, la calidad de video, las guías, el nivelador y la ubicación aproximada. Las opciones de video dependen del lente.
- **Pro.** Toca un ajuste en la fila del visor para abrir su escala. Puedes cambiar enfoque, balance de blancos, obturación, ISO, compensación EV y contraste. Los valores manuales dependen del lente. ISO y obturación pasan juntos de automático a manual. En AF bloqueado, toca el visor para fijar el enfoque.
- **Temperatura y tinte.** En **Pro → WB**, puedes combinar un preajuste de balance de blancos con una corrección de temperatura (2500–9500 K) y tinte (−50 a +50). El botón de restablecer vuelve a 6500 K y tinte 0. La corrección se aplica antes del estilo al guardar las fotos de Pro y se muestra en el visor a partir de Android 12.
- **Noche.** En Foto, activa Noche desde los controles superiores expandidos o el panel inferior. Si el lente ofrece la extensión de Noche, Fotograma la utiliza. En los demás lentes, reduce ruido y aclara sombras en una sola toma al guardarla. Activar Noche desactiva Live.
- **Retrato.** Toca `ƒ` para ajustar el desenfoque. Si el lente carece de una extensión de retrato con intensidad ajustable, Fotograma usa un modelo incluido en la app para distinguir a las personas del fondo al guardar. El análisis se realiza en el teléfono. El ajuste 0 desactiva el desenfoque.
- **HDR.** Fotograma usa la extensión de HDR o la escena HDR de Camera2 cuando el lente la ofrece. La foto se revela como JPEG. Activar HDR de foto en los controles desactiva Live y Noche. El video usa HLG de 10 bits cuando el lente y el codificador lo permiten.
- **Foto Live.** Después de tocar el disparador, Fotograma graba un clip silencioso de unos tres segundos y toma la foto durante el clip. Puedes reproducirlo desde la foto en Biblioteca y exportar el JPEG y el MP4 por separado. Live y HDR de foto son modos de captura alternativos.
- **Panorámica.** Toma tres fotos de izquierda a derecha y deja aproximadamente un tercio de solape entre tomas. Fotograma une las tres imágenes y aplica el estilo elegido a la panorámica resultante.
- **Metadatos.** Al guardar un JPEG, Fotograma incrusta el filtro, el estado de HDR, los datos EXIF disponibles y la ubicación autorizada. Las copias recortadas conservan esos datos. En **Configuración → Datos EXIF** puedes excluir GPS, cámara y ajustes al compartir o exportar JPEG y HEIF. Los archivos DNG requieren sus metadatos de sensor.

## Abrir en Android Studio

1. Clona el repositorio y abre su carpeta raíz en Android Studio.
2. Instala Android SDK Platform 37 desde **Tools → SDK Manager** y selecciona JDK 21 como JVM de Gradle.
3. Sincroniza el proyecto y ejecuta el módulo `app` en un teléfono con Android 10 o posterior.

También puedes verificar la compilación con `./gradlew :app:assembleDebug` o `gradlew.bat :app:assembleDebug` en Windows.

## Compilar y firmar

En Android Studio, abre **Build → Generate Signed Bundle / APK**, selecciona `app` y la variante `release`, y usa tu almacén de claves. El ID de la app es `app.veiledlight.studio`.

### Publicar actualizaciones

La página **Configuración → Actualizaciones** consulta GitHub Releases, descarga el APK firmado y abre el instalador de Android. La primera vez, Android puede pedir autorización para instalar desde Fotograma. El canal predeterminado es **midnightly**, para versiones experimentales. Reserva **aftermorning** para las versiones estables.

1. Aumenta `versionCode` y actualiza `versionName` en `app/build.gradle`.
2. Publica una etiqueta `midnightly-vX.Y.Z` que coincida con `versionName`. Usa `aftermorning-vX.Y.Z` cuando corresponda publicar una versión estable.
3. GitHub Actions firma el APK con los cuatro secretos `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` y `ANDROID_KEY_PASSWORD`, verifica la firma y adjunta el archivo a la Release.

Mantén la misma clave y un `versionCode` creciente entre ambos canales. Android impide instalar versiones anteriores encima de una más reciente.

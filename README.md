# Fotograma

Cámara Android con controles translúcidos, filtros de foto y una biblioteca privada. En el primer inicio aparece una guía de uso. Después, la app abre directamente en el visor en vertical u horizontal.

- **Foto.** El filtro se aplica al disparar. Las fotos se guardan como JPEG con hasta 2400 píxeles en el lado largo.
- **Video.** Cambia a Video y pulsa el disparador para empezar o detener la grabación. Puedes elegir Original, VHS, 8 mm, Slide P, V FunS o V Classic desde **Controles → Estilos**. La app graba con audio si le concedes acceso al micrófono. Si lo deniegas, guarda video silencioso.
- **Biblioteca.** Abre una foto o un video para verlo. Pulsa **Exportar a la galería** para guardar una copia en `Pictures/Fotograma` o `Movies/Fotograma`. Las capturas privadas se eliminan al desinstalar la app o borrar sus datos.

## Controles de cámara

Arriba a la izquierda está Formato y a la derecha están Flash o Linterna, Live y Configuración. Expande los accesos de la derecha para ver Noche y Proporción. El botón de seis puntos a la derecha del obturador abre el panel inferior, que reúne Flash o Linterna, Profundidad, Live, Temporizador, Exposición, Estilos, Proporción, Noche, Cuadrícula, Nivelador, Formato y HDR.

- **Selección rápida.** Temporizador, Live, Proporción y Flash abren un panel bajo el obturador. Exposición, Profundidad y HDR se ajustan en una escala. La flecha vuelve al panel desde el que abriste el ajuste.
- **Estilos.** Abre **Controles → Estilos** y desplázate por las secciones Video y Foto. Cada sección guarda su propia selección. Los estilos de foto incluyen tonos de película, marcos, una hoja de contacto y simulaciones de infrarrojo y separación RGB.
- **Formato y resolución.** Pulsa o mantén pulsado JPEG en el visor para elegir el límite del lado largo. Los glifos muestran 1200, 1800 o 2400 píxeles y el selector calcula los megapíxeles aproximados para la proporción elegida. HEIF y RAW aparecen como opciones inactivas.
- **Calidad de video.** Pulsa MP4 para elegir SDR o HDR HLG, resolución SD, HD o FHD y 24, 30 o 60 FPS. Las opciones disponibles dependen del lente, la resolución y el filtro.
- **Configuración.** Toca el engranaje junto a los controles superiores para elegir la proporción de foto, la calidad de video, las guías, el nivelador y la ubicación aproximada. Las opciones de video dependen del lente.
- **Pro.** Toca un ajuste en la fila del visor para abrir su escala. Puedes cambiar enfoque, balance de blancos, obturación, ISO, compensación EV y contraste. Los valores manuales dependen del lente. ISO y obturación pasan juntos de automático a manual. En AF bloqueado, toca el visor para fijar el enfoque.
- **Temperatura y tinte.** En **Pro → WB**, puedes combinar un preajuste de balance de blancos con una corrección de temperatura (2500–9500 K) y tinte (−50 a +50). El botón de restablecer vuelve a 6500 K y tinte 0. La corrección se aplica antes del estilo al guardar las fotos de Pro y se muestra en el visor a partir de Android 12.
- **Noche.** En Foto, activa Noche desde los controles superiores expandidos o el panel inferior. Si el lente ofrece la extensión de Noche, Fotograma la utiliza. En los demás lentes, reduce ruido y aclara sombras en una sola toma al guardarla. Activar Noche desactiva Live.
- **Retrato.** Toca `ƒ` para ajustar el desenfoque. Si el lente carece de una extensión de retrato con intensidad ajustable, Fotograma usa un modelo incluido en la app para distinguir a las personas del fondo al guardar. El análisis se realiza en el teléfono. El ajuste 0 desactiva el desenfoque.
- **HDR.** Fotograma usa la extensión de HDR o la escena HDR de Camera2 cuando el lente la ofrece. La foto se revela como JPEG. Activar HDR de foto en los controles desactiva Live y Noche. El video usa HLG de 10 bits con el filtro Original cuando el lente y el codificador lo permiten.
- **Foto Live.** Después de tocar el disparador, Fotograma graba un clip silencioso de unos tres segundos y toma la foto durante el clip. Puedes reproducirlo desde la foto en Biblioteca y exportar el JPEG y el MP4 por separado. Live y HDR de foto son modos de captura alternativos.
- **Panorámica.** Toma tres fotos de izquierda a derecha y deja aproximadamente un tercio de solape entre tomas. Fotograma une las tres imágenes y aplica el estilo elegido a la panorámica resultante.
- **Metadatos.** En la biblioteca, pulsa **Metadatos** para ver el filtro y HDR aplicados, los datos EXIF disponibles y la ubicación, si se autorizó y se obtuvo. Fotograma conserva ISO y exposición de la foto cuando los proporciona la cámara.

## Abrir en Android Studio

1. Clona el repositorio y abre su carpeta raíz en Android Studio.
2. Instala Android SDK Platform 37 desde **Tools → SDK Manager** y selecciona JDK 21 como JVM de Gradle.
3. Sincroniza el proyecto y ejecuta el módulo `app` en un teléfono con Android 10 o posterior.

También puedes verificar la compilación con `./gradlew :app:assembleDebug` o `gradlew.bat :app:assembleDebug` en Windows.

## Compilar y firmar

En Android Studio, abre **Build → Generate Signed Bundle / APK**, selecciona `app` y la variante `release`, y usa tu almacén de claves. El ID de la app es `app.veiledlight.studio`.

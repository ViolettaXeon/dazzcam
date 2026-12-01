# Fotograma

Cámara Android con controles translúcidos, filtros de foto y una biblioteca privada. En el primer inicio aparece una guía de uso. Después, la app abre directamente en el visor en vertical u horizontal.

- **Foto.** Elige Original, 16 mm, Blanco y negro, Luz fría, Baja exposición, HOGA, CCD R, Classic U, Inst C o CPM35 desde **Filtros**. El filtro se aplica al disparar. Las fotos se guardan como JPEG con hasta 2400 píxeles en el lado largo.
- **Video.** Cambia a Video y pulsa el disparador para empezar o detener la grabación. Puedes elegir Original, VHS, 8 mm, Slide P, V FunS o V Classic desde **Filtros**. La app graba con audio si le concedes acceso al micrófono. Si lo deniegas, guarda video silencioso.
- **Biblioteca.** Abre una foto o un video para verlo. Pulsa **Exportar a la galería** para guardar una copia en `Pictures/Fotograma` o `Movies/Fotograma`. Las capturas privadas se eliminan al desinstalar la app o borrar sus datos.

## Abrir en Android Studio

1. Clona el repositorio y abre su carpeta raíz en Android Studio.
2. Instala Android SDK Platform 37 desde **Tools → SDK Manager** y selecciona JDK 21 como JVM de Gradle.
3. Sincroniza el proyecto y ejecuta el módulo `app` en un teléfono con Android 10 o posterior.

También puedes verificar la compilación con `./gradlew :app:assembleDebug` o `gradlew.bat :app:assembleDebug` en Windows.

## Compilar y firmar

En Android Studio, abre **Build → Generate Signed Bundle / APK**, selecciona `app` y la variante `release`, y usa tu almacén de claves. El ID de la app es `app.veiledlight.studio`.

# Fotograma

Prototipo para Android de una cámara fotográfica con un efecto original inspirado en película de 16 mm. CameraX muestra el encuadre y el efecto se aplica al disparar. El revelado combina una curva de color cálida, grano, viñeta y una fuga de luz suave. Las fotos se guardan como JPEG en `Pictures/Fotograma`, con un máximo de 2400 píxeles en el lado largo.

## Abrir en Android Studio

1. Clona este repositorio y abre su carpeta raíz en Android Studio.
2. Instala Android SDK Platform 35 desde **Tools → SDK Manager** y usa JDK 17 o el JDK integrado compatible con Gradle 8.9.
3. Sincroniza el proyecto con Gradle y ejecuta el módulo `app` en un teléfono con Android 10 o posterior.
4. En el teléfono, concede permiso de cámara, toma una foto y búscala en el álbum Fotograma.

También puedes verificar la compilación con `./gradlew :app:assembleDebug` o `gradlew.bat :app:assembleDebug` en Windows.

## Compilar y firmar

En Android Studio, abre **Build → Generate Signed Bundle / APK**, selecciona `app` y la variante `release`, y usa tu propio almacén de claves. El repositorio contiene el proyecto fuente y el Gradle Wrapper. La implementación del efecto genera el grano y la fuga de luz por código.

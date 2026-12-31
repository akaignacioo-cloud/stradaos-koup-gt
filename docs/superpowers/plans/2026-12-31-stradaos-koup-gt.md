# Plan de Implementación: StradaOS Koup GT Edition

**Spec:** `docs/superpowers/specs/2026-12-31-stradaos-koup-gt-design.md`
**Rama:** `feat/koup-gt`

## Tareas

### Tarea 1: Recorte y optimización de la foto del Kia Cerato Koup
- Procesar `/home/antigravity/upload/44d7b779-4fde-48e1-a0ef-4ccd992b9c72/photo-20261230-155237-iecjrd.jpg` con Python + PIL.
- Extraer el área del auto, remover el fondo degradado con anti-aliasing y descontaminación de bordes, escalar a máx. 720 px de ancho.
- Guardar en `app/src/main/assets/koup_gt_car.png` y verificar visualmente sobre fondo oscuro y claro.

### Tarea 2: Módulo de optimización de pantalla `PerfOpt.java` + mejoras de rendimiento
- Crear `PerfOpt.java` (detección de pantalla modesta/low-RAM + preferencia `perf_mode`: `auto`, `smooth`, `quality`).
- Optimizar `Gauge.java` (caché offscreen de dial estático + reutilización de `SweepGradient` + throttling en modo fluido).
- Optimizar `LiveMapView.java` y `MapStyle.java` (`RGB_565` en teselas base opacas en modo fluido, cadencia adaptable `FRAME_MS`, método `trimMemory(int)`).
- Optimizar `CarPhoto.java` (caché en memoria + limpieza en `onTrimMemory` + `inSampleSize`).
- Optimizar `VehiclePanel.java` (blur ligero en modo fluido) y `Main.java` (sin overdraw de fondo de ventana en temas opacos, `slowScreen()` usando `PerfOpt`, limpieza en `onTrimMemory()`, selector en `Ajustes → Sistema`).

### Tarea 3: Tema exclusivo gratuito `KoupGT.java` + registro en `Prem.java` y `Main.java`
- Crear `KoupGT.java`: paleta carbono/rojo Kia GT (oscuro y claro), fondo `RGB_565` cacheado, componente `CarStage` (podio + sombra pre-renderizada), miniatura `Thumb` para la galería.
- Registrar `KoupGT.ID` en `Prem.java` como tema gratuito (`free()`), dejando intactos los 7 temas de pago y toda lógica de `Lic`/`Trial`/`Pay`.
- Implementar `koupGtMetrics()` y `buildKoupGT()` en `Main.java` (horizontal y vertical), integrando mapa, clima, velocímetro, foto del Koup, barra de mantenimiento, reproductor, tarjeta Koup/OBD y botón **Taller Koup**.

### Tarea 4: `KoupTaller.java`, `KoupPreset.java` y enriquecimiento `dtc_es.tsv`
- Crear `KoupPreset.java` para precargar en primer arranque: tema `koup_gt`, modo oscuro, acento rojo GT, datos del vehículo, foto `koup_gt_car.png`, mantenimientos oficiales del manual y nombre de vehículo OBD.
- Crear `KoupTaller.java` (diálogo/panel táctil offline con 4 pestañas: Ficha & Fluidos, Fusibles Interior, Fusibles Motor Nu 2.0, OBD-II & Códigos Kia).
- Enriquecer `app/src/main/assets/obd/dtc_es.tsv` con códigos críticos de Kia Nu 2.0 MPI + fusibles asociados.
- Conectar botón `Taller Koup` en barra superior de Koup GT, tarjeta Koup, acción de dock `koup_taller`, y `Ajustes → Tu vehículo`.
- Actualizar `Acerca de` con crédito GPL-3.0 al autor original (`lordnordic-debug / StradaOS`) y desactivar aviso de auto-actualización incompatible en el fork.

### Tarea 5: Firma, compilación Release y verificación integral
- Configurar `applicationId 'com.stradaos.launcher.koupgt'`, `versionName '2.61.0-koup-gt'`, `appLabel: 'StradaOS Koup GT'`, y firma release v1+v2 con keystore dedicado en `app/build.gradle`.
- Compilar `./gradlew assembleRelease` y verificar con `apksigner verify --verbose` y `aapt dump badging`.
- Comprobar que no existan lambdas, APIs incompatibles ni modificaciones a `Lic.java`/`Trial.java`/`Store.java`.
- Copiar el APK final `StradaOS-KoupGT-2.61.0.apk` al directorio de artefactos y preparar instrucciones claras en español para instalar por pendrive USB.

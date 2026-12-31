# Diseño: StradaOS Koup GT Edition (Kia Cerato Koup 2015)

**Fecha:** 2026-12-31
**Base:** StradaOS v2.61.0 (GPL-3.0, `github.com/lordnordic-debug/StradaOS`)
**Vehículo objetivo:** Kia Cerato Koup 2015 (YD) · Nu 2.0L MPI (G4NA) · 6MT · ECU Continental SIM2K-241
**Plataforma:** Pantalla Android automotriz (API 16+ / Android 4.1 a 15, instalación vía APK por pendrive USB)

## 1. Principios y Restricciones
- **Respeto total a la licencia GPL-3.0 y temas de pago:** No se modifica ni desbloquea ningún tema de pago de StradaOS (`Faro`, `Carbono`, `Premium Cards`, `Sport Cockpit`, `Mirage Glass`, `Cristal`, `Halo`). El APK se compila en variante `release` firmada (v1+v2) con `applicationId = "com.stradaos.launcher.koupgt"` (sin sufijo `.debug`), garantizando que `debugUnlock()` permanezca en `false`.
- **Compatibilidad API 16:** Código Java 8 sin lambdas, sin `java.util.Objects` ni `StandardCharsets`, sin Google Play Services, APIs modernas protegidas con `if (Build.VERSION.SDK_INT >= ...)`.
- **Listo desde el primer arranque:** Al abrir por primera vez, el launcher inicia directamente en el tema **Koup GT** en modo oscuro con acento rojo Kia GT (`#E51A2E`), la foto recortada del Cerato Koup plateado precargada, mantenimientos oficiales del manual y el panel offline **Taller Koup**.

## 2. Componentes a Construir

### 2.1 Foto del vehículo recortada (`assets/koup_gt_car.png`)
- Recorte limpio con canal alfa de la foto enviada por el usuario (`/home/antigravity/upload/44d7b779-4fde-48e1-a0ef-4ccd992b9c72/photo-20261230-155237-iecjrd.jpg`), eliminando marco de galería y fondo degradado azul-naranja sin halos de color.
- Optimizada a máx. 720 px de ancho para bajo consumo de RAM. Precargada en `filesDir/car_custom.png` al primer inicio (respetando cambios posteriores del usuario).

### 2.2 Tema exclusivo gratuito `KoupGT.java` ("Koup GT")
- Registrado en `Prem.java` como tema gratuito (`Prem.free("koup_gt") == true`), primero en la galería con su propia miniatura `KoupGT.Thumb`.
- **Paleta:** Carbono oscuro `#0B0D12` con reflejo metálico sutil y acento rojo Kia GT (`#E51A2E`), y modo claro plata-vidrio `#ECEFF4`. Fondo pre-renderizado una sola vez en `RGB_565` a media resolución.
- **Distribución Horizontal (1024×600 y anchas):**
  - Barra superior: hora grande, fecha en rojo GT, saludo/nombre del auto, botón rápido **Taller Koup**, OBD, Wi-Fi, Bluetooth y Ajustes.
  - Columna izquierda (~31%): Mapa en vivo/offline (`LiveMapView`) arriba + tarjeta compacta de clima abajo.
  - Columna central (~38%): Escenario **Koup GT** — velocímetro deportivo (`Gauge` mixto + lectura digital + barra de RPM con OBD) arriba, foto del Cerato Koup plateado sobre podio iluminado en el centro (pre-renderizado en bitmap para 0 costo por cuadro), y barra de próximo mantenimiento abajo.
  - Columna derecha (~31%): Reproductor multimedia con carátula redonda y controles táctiles arriba + tarjeta de estado rápido Koup / telemetría OBD abajo (si no hay OBD conectado aún, muestra presión 32 PSI · aceite 5W-30 · acceso directo a Taller Koup; si hay OBD en vivo, muestra Refrigerante, Batería y RPM).
  - Barra inferior tipo píldora con borde luminoso rojo GT.
- **Distribución Vertical (pantallas retrato):** Mapa arriba, escenario Koup GT al centro, reproductor + tarjeta Taller Koup debajo, barra píldora al pie.

### 2.3 Panel offline `KoupTaller.java` ("Taller Koup") + `KoupPreset.java` + DTC Kia
- Accesible desde la barra superior de Koup GT, tocando el auto o la tarjeta Koup, como función de dock (`koup_taller`) y desde `Ajustes → Tu vehículo`.
- 4 pestañas táctiles 100% offline con datos verificados del Manual del Propietario Kia Cerato Koup 2015:
  1. **Ficha y Fluidos:** Motor Nu 2.0 MPI G4NA, ECU SIM2K-241, 6MT, aceite 4,0 L 5W-20/5W-30 API SM+/ACEA A5, caja manual 1,9–2,0 L GL-4 75W-85, refrigerante 6,0 L, frenos/embrague DOT-3/4, neumáticos 215/45R17 @ 32 psi, torque pernos 88–107 N·m, bencina 93–97 RON (50 L).
  2. **Fusibles Interior (pág. 7-62..7-65):** 10 fusibles clave (MEMORIA 7,5A OBD, MDPS 7,5A, INTERRUPTOR FRENO 10A, ENC1 20A, INICIO 7,5A, AIRBAG 15A, A/A 7,5A, MÓDULO1 10A, MÓDULO3 7,5A, PDM1 20A).
  3. **Fusibles Motor Nu 2.0 (pág. 7-66..7-70):** 10 fusibles clave de caja motor y subcaja PCB (ECU 4 15A, ECU 2 10A, SENSOR 2 10A, SENSOR 1 10A, INYECTOR 10A, Bobina ENC 1 20A, BOMBA COMBUSTIBLE 15A, COMP A/A 10A, ABS 3 10A, B/UP LAMP 10A).
  4. **OBD-II Kia:** Estado del monitor OBD, botón para abrir `VehiclePanel` o configurar ELM327, recomendación de adaptadores compatibles (Vgate vLinker MC+ BT / OBDLink MX+) y buscador offline de los 19 códigos Kia G4NA críticos con referencia cruzada a fusibles.
- **`assets/obd/dtc_es.tsv`:** Enriquecido con los códigos Kia Nu 2.0 MPI y notas de fusibles/revisión.
- **Mantenimientos precargados (`KoupPreset.java`):** Solo en instalación limpia (`koup_seeded_v1`), carga intervalos de aceite (10.000 km), caja manual 6MT, refrigerante, frenos DOT-3/4, rotación/presión 32 psi, filtro de aire y Revisión Técnica.

### 2.4 Optimización de Pantalla y Memoria (`PerfOpt.java`)
Diseñada específicamente para radios Android de 1–2 GB RAM y SoC modestos (AC8227L, Allwinner T3/T5, Unisoc):
- **Detección automática + selector en Ajustes → Sistema → Rendimiento de pantalla** (`Auto`, `Fluido (ahorro RAM)`, `Calidad`).
- **Eliminación de sobre-dibujado (overdraw):** Limpieza de fondo de ventana cuando el tema dibuja bitmap opaco a pantalla completa.
- **Velocímetro `Gauge.java` sin alocaciones por fotograma:** Cacheo offscreen del dial estático (aro, pista, 21 marcas y números) y reutilización del `SweepGradient` sin crear objetos cada 16 ms; cadencia adaptable en modo fluido.
- **Mapa `LiveMapView.java` + `MapStyle.java`:** Teselas base opacas decodificadas y filtradas en `RGB_565` (50% menos RAM) en modo fluido, cadencia adaptable (45 ms en pantallas lentas vs 33 ms), y liberación controlada de caché en `Main.onTrimMemory()`.
- **Caché de foto del auto en `CarPhoto.java`:** Evita re-leer y decodificar el PNG desde disco en cada reconstrucción de pantalla; libera memoria bajo presión (`onTrimMemory`).
- **Difuminado ligero en `VehiclePanel.java`:** Factor 1/8 y 2 pasadas en modo fluido para apertura sin tirones.

## 3. Verificación
- Inspección visual de `koup_gt_car.png` sobre fondo oscuro y claro.
- Compilación limpia `./gradlew assembleRelease` (firmado v1+v2 con keystore dedicado del fork) y `./gradlew assembleDebug`.
- Verificación del APK final con `apksigner verify --verbose`, `aapt dump badging` (packageId, minSdk 16, label, assets) y revisión estática de compatibilidad API 16 (sin lambdas, sin `Objects`/`StandardCharsets`, sin bypass de licencias).

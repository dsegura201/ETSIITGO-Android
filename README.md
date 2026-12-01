<p align="center">
  <img src="assets/portada.png" alt="ETSIIT Go · Tu guía por la ETSIIT" width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-nativa-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android">
  <img src="https://img.shields.io/badge/Java-8-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java">
  <img src="https://img.shields.io/badge/API-24%2B-1d4ed8?style=for-the-badge" alt="API 24+">
  <img src="https://img.shields.io/badge/Nearby-Connections-4285F4?style=for-the-badge&logo=google&logoColor=white" alt="Nearby">
  <img src="https://img.shields.io/badge/NPI-UGR-b91c1c?style=for-the-badge" alt="NPI · UGR">
</p>

<h1 align="center">📍 ETSIIT Go</h1>

<p align="center">
  <b>Tu guía por la ETSIIT.</b><br>
  Aplicación Android de <i>Nuevos Paradigmas de Interacción</i> (NPI) para orientarse en la Escuela Técnica Superior de Ingenierías Informática y de Telecomunicación de la Universidad de Granada.
</p>

---

## ✨ Qué puedes hacer

| | Función | Descripción |
|:-:|---|---|
| 🧭 | **Rutas con fotos** | Un recorrido paso a paso por dentro de la facultad, con una flecha azul sobre fotos reales |
| 🗺️ | **Planos de planta** | Cada planta del edificio, con zoom táctil |
| 🤚 | **Gestos con el móvil** | Avanza o retrocede en la guía pasando la mano por encima del móvil o sacudiéndolo |
| 🚌 | **Cómo llegar** | Desde la ETSIIT hasta el transporte público (metro y bus), paso a paso y con GPS |
| 🧲 | **Brújula** | Una flecha que apunta al destino mientras caminas |
| 🔊 | **Medidor de ruido** | En la biblioteca mide los decibelios con el micrófono y avisa con una vibración |
| 🗓️ | **Horario personal** | Tus clases organizadas por días y cuatrimestres |
| 🎓 | **Profesores y servicios** | Despachos, eventos y lugares de interés |
| 👥 | **Amigos por QR** | Añade amigos escaneando su código QR |
| 🌐 | **Español e inglés** | Eliges idioma, asignaturas y grupo en el primer arranque |

---

## 📱 Capturas

<table align="center">
  <tr>
    <td align="center"><img src="assets/app_idioma.png" width="180"><br><sub><b>Idioma y perfil</b></sub></td>
    <td align="center"><img src="assets/app_inicio.png" width="180"><br><sub><b>Inicio</b></sub></td>
    <td align="center"><img src="assets/app_ruta_biblioteca.png" width="180"><br><sub><b>Ruta a la biblioteca</b></sub></td>
    <td align="center"><img src="assets/app_horario.png" width="180"><br><sub><b>Mi horario</b></sub></td>
    <td align="center"><img src="assets/app_como_llegar.png" width="180"><br><sub><b>Cómo llegar</b></sub></td>
  </tr>
</table>

### 🤚 Guía con fotos y gestos

Puedes avanzar tocando la pantalla, pasando la mano por encima del móvil (sensor de **proximidad**) o sacudiéndolo (**acelerómetro**). Es útil si llevas las manos ocupadas.

<p align="center">
  <img src="assets/app_guia_fotos.png" alt="Guía con fotos" width="48%">
  <img src="assets/app_gestos.png" alt="Gestos con el móvil" width="48%">
</p>

### 👥 Amigos por QR

Escaneas el código de otra persona con la cámara y, cuando lo acepta, quedáis como amigos. La conexión directa entre móviles usa **Nearby Connections**, sin internet.

<p align="center">
  <img src="assets/app_amigos_qr.png" alt="Amigos por QR" width="60%">
</p>

### 🗺️ Planos del edificio

<p align="center">
  <img src="assets/planos.jpg" alt="Planos de las plantas de la ETSIIT" width="85%">
</p>

### 🚌 Cómo llegar desde la ETSIIT

Fotos reales del recorrido hasta el metro y las paradas de autobús, con la flecha que marca el camino.

<p align="center">
  <img src="assets/ruta_metro.jpg" alt="Fotos del recorrido hasta el metro" width="85%">
</p>

---

## 🛠️ Tecnología

| Componente | Versión de este proyecto | Descarga o documentación |
|---|---|---|
| ☕ Lenguaje | Java, nivel de fuente y destino Java 8. Interfaz Android con XML | [Java en Android](https://developer.android.com/build/jdks) |
| 🧩 Android Gradle Plugin | 9.4.1 | [Compatibilidad de AGP 9.4](https://developer.android.com/build/releases/agp-9-4-0-release-notes) |
| 🐘 Gradle | 9.6.0, fijado en el Wrapper | [Distribución de Gradle 9.6.0](https://services.gradle.org/distributions/gradle-9.6.0-bin.zip) |
| 🤖 SDK de Android | Compilación y destino API 34. Mínimo API 24 (Android 7.0) | [Android Studio y SDK Manager](https://developer.android.com/studio) |
| 📷 Code Scanner | 2.3.2 · `com.github.yuriy-budiyev:code-scanner:2.3.2` | [Repositorio](https://github.com/yuriy-budiyev/code-scanner) · [JitPack](https://jitpack.io/#yuriy-budiyev/code-scanner/2.3.2) |
| 🔳 ZXing Core | 3.5.3 · `com.google.zxing:core:3.5.3` | [Maven Central](https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/) |
| 📡 Play Services Nearby | 19.3.0 · `com.google.android.gms:play-services-nearby:19.3.0` | [Google Maven](https://dl.google.com/dl/android/maven2/com/google/android/gms/play-services-nearby/19.3.0/play-services-nearby-19.3.0.pom) · [Guía de Nearby](https://developers.google.com/nearby/connections/android/get-started) |

---

## 🚀 Cómo abrirlo y compilarlo

### 1. Abrir el proyecto

Descarga y descomprime el ZIP de entrega o clona el repositorio. En Android Studio, elige **Open** y abre la carpeta **`NpiEtsiit`**, que contiene `settings.gradle`.

### 2. Preparar el entorno

- **JDK 17 como mínimo** (AGP 9.4). La compilación de esta entrega se comprobó con el JDK 25.0.3 incluido en Android Studio. Configúralo en *Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK*, o en `JAVA_HOME` si compilas desde terminal. El nivel Java 8 se refiere al código compilado, y el JDK es el que ejecuta Gradle.
- En **SDK Manager** instala **Android SDK Platform 34**, **Build-Tools 36.0.0** y **Platform-Tools**.
- La primera sincronización necesita internet: el Wrapper obtiene Gradle y Gradle resuelve las bibliotecas desde Google Maven, Maven Central y JitPack, según `settings.gradle`.

### 3. Compilar e instalar

1. Sincroniza el proyecto en Android Studio. Si te pide la ubicación del SDK, selecciónala en la configuración local de la máquina.
2. Conecta un móvil Android con depuración USB o inicia un dispositivo en **Device Manager**, y acepta la autorización de depuración en el móvil.
3. Selecciona la configuración **app**, el dispositivo y pulsa **Run**.

Para generar el APK desde la terminal de Windows, ejecuta desde `NpiEtsiit`:

```powershell
.\gradlew.bat :app:assembleDebug
adb devices
adb -s NUMERO_DE_SERIE install -r app/build/outputs/apk/debug/app-debug.apk
```

En Linux o macOS usa `./gradlew :app:assembleDebug`. El APK queda en `NpiEtsiit/app/build/outputs/apk/debug/app-debug.apk` y el identificador de la aplicación es `es.ugr.npi.etsiit`. Para preparar dos móviles, repite la instalación con el número de serie de cada uno. Si no tienes `adb` en el PATH, añade `platform-tools` del SDK o invócalo desde esa carpeta.

> 📡 Nearby requiere **Google Play Services** y los permisos que solicita la app en ambos teléfonos.

---

## 🗂️ Dónde está cada parte

| Ruta dentro de `NpiEtsiit` | Contenido |
|---|---|
| `app/src/main/java/es/ugr/npi/etsiit/` | Activities, modelos, lógica de rutas y horario, detectores, ruido, QR y Nearby |
| `app/src/main/res/` | Layouts XML, textos ES/EN, iconos, fotos y planos |
| `app/src/main/assets/content.json` | Catálogo local de lugares, recorridos, horario, profesores, eventos y servicios |
| `app/src/main/AndroidManifest.xml` | Activity de inicio, pantallas, permisos y capacidades opcionales |
| `app/build.gradle` y `settings.gradle` | Dependencias, SDK y repositorios |
| `tools/` | Validador del catálogo, utilidades y pruebas de lógica |

<details>
<summary><b>🧪 Validación del contenido y herramientas opcionales</b></summary>

<br>

Para validar cambios de contenido, ejecuta `python tools/validate_content.py` desde `NpiEtsiit`. La comprobación de esta entrega devuelve **0 errores y 56 avisos**. Los avisos de rutas se basan en la tabla tradicional y conviene contrastarlos con `graph.photoRoutes`. `ScheduleTest.java` conserva expectativas del catálogo completo anterior; con las 12 clases actuales requiere adaptar los casos de prueba. La memoria desarrolla los flujos de código y las comprobaciones realizadas.

Las herramientas opcionales de generación de fotos y QR usan [Pillow](https://pypi.org/project/Pillow/) y, para generar QR, [qrcode](https://pypi.org/project/qrcode/). El lector opcional de imágenes de QR usa [OpenCV](https://pypi.org/project/opencv-python/) y [NumPy](https://pypi.org/project/numpy/). Los scripts no fijan versiones para estas herramientas y la compilación Android no depende de ellas.

</details>

---

## 🎬 Más información

- 📄 [Memoria técnica](./Memoria%20ETSIITGo.pdf)
- 🎥 [Vídeo de la aplicación](./VideoApp.mp4)

<p align="center">
  Proyecto en equipo de 5 personas · Universidad de Granada · Curso 2026/27
</p>

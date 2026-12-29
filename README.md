<p align="center">
  <img src="assets/forkix-logo.png" alt="Logo oficial de FORKIX" width="168" />
</p>

<h1 align="center">FORKIX</h1>

<p align="center">
  Tienda de apps Android centrada en la privacidad: escáner de rastreadores, planificador de reemplazos, recibo de ahorro y soporte de apps parcheadas.
</p>

<p align="center">
  <a href="https://github.com/bsolutionrd/Forkix/releases">
    <img src="https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Fbsolutionrd%2FForkix%2Fmain%2Fweb%2Fdownloads.json&style=for-the-badge" alt="Descargas de FORKIX desde v1.0.14" />
  </a>
  <a href="https://github.com/bsolutionrd/Forkix/releases/latest">
    <img src="https://img.shields.io/github/v/release/bsolutionrd/Forkix?label=Versi%C3%B3n&color=059669&style=for-the-badge" alt="Última versión de FORKIX" />
  </a>
</p>

<p align="center">
  <strong>Paquete:</strong> <code>com.forkix.app</code>
  ·
  <strong>Licencia:</strong> GPL-3.0
</p>

## Descargar FORKIX (APK)

Descarga la última versión oficial desde GitHub Releases:

**[Descargar FORKIX-release.apk](https://github.com/bsolutionrd/Forkix/releases/latest)**

1. Abre el Release más reciente.
2. Descarga el archivo `FORKIX-release.apk`.
3. En el teléfono, permite instalar apps de orígenes desconocidos para el navegador o el gestor de archivos que uses.
4. Abre el APK e instálalo. El contador de esta página suma solo las descargas de releases desde **v1.0.14** en adelante. Las descargas anteriores fueron pruebas internas y no entran en ese total.

El APK de depuración `FORKIX-debug.apk` también se publica en el mismo Release, pensado para pruebas.

## Qué es FORKIX

FORKIX es una tienda de aplicaciones Android escrita en Kotlin y Jetpack Compose. Está pensada para quien quiere un teléfono más privado y con menos suscripciones de pago.

Con FORKIX puedes:

- Explorar un catálogo de apps de código abierto y apps parcheadas (Morphe, Piko y compilaciones comunitarias).
- Escanear el teléfono en busca de rastreadores y apps de pago con alternativas libres.
- Armar un plan de reemplazo e instalar las apps en orden.
- Generar un recibo de ahorro con el estimado anual y los rastreadores evitados.
- Seguir repositorios de GitHub, GitLab, Codeberg o F-Droid desde Radar.
- Revisar actualizaciones, apps guardadas y la instalación con Shizuku.
- Descubrir colecciones temáticas, guardar deseos, leer reseñas y ver el puntaje de privacidad A-F.
- Exportar o restaurar una copia de seguridad, instalar en lote y compartir apps por QR o enlace.
- Agregar repositorios F-Droid externos y navegar el catálogo sin conexión.
- Verificar SHA-256 y firma antes de instalar, y limpiar APK viejos desde Ajustes.
- Apoyar el desarrollo de FORKIX desde Ajustes → **Donar proyecto**, que abre [GitHub Sponsors](https://github.com/sponsors/bsolutionrd).

Los permisos y su justificación están en [docs/permisos.md](docs/permisos.md). El Worker de reseñas se documenta en [backend/reviews-worker/README.md](backend/reviews-worker/README.md); no se despliega desde este repositorio de forma automática.

Las descargas van directo a la URL oficial de cada desarrollador o a espejos comunitarios. FORKIX no aloja ni modifica APK de terceros.

## Diseño

La interfaz usa **Material 3** nativo, con:

- Modo claro, modo oscuro y seguir el sistema
- Paleta Cyber Privacidad (esmeralda y cian)
- Color dinámico (Material You) opcional
- Navegación de cinco pestañas: **Tienda**, **Mejorar**, **Plan**, **Radar** y **Ajustes**
- Español como idioma predeterminado, con cambio de idioma en Ajustes

## Capturas de la app

Estas son las vistas aprobadas de FORKIX: Tienda en modo claro, detalle de app, escáner de privacidad en modo oscuro, plan de reemplazo y recibo de ahorro.

<p align="center">
  <img src="assets/captura-tienda-escaner.jpg" alt="FORKIX: Tienda en modo claro, detalle de app y escáner de privacidad" width="920" />
</p>

<p align="center">
  <img src="assets/captura-plan-recibo.jpg" alt="FORKIX: Plan de reemplazo en modo oscuro y claro, y recibo de ahorro" width="920" />
</p>

## Estructura del repositorio

- `app/` — Aplicación Android
- `assets/forkix-logo.png` — Logo oficial
- `assets/captura-tienda-escaner.jpg` — Tienda, detalle y escáner
- `assets/captura-plan-recibo.jpg` — Plan y recibo de ahorro
- `catalog-pipeline/` — Script de Python para construir el catálogo en la rama `data`
- `fastlane/metadata/android/es-ES/` — Textos de ficha en español
- `.github/workflows/build-apk.yml` — Compilación automática de APK

## Compilar

Requisitos: JDK 17 o superior y Android SDK con la plataforma 37.

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Los APK quedan en:

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

También puedes ejecutar las pruebas unitarias:

```bash
./gradlew :app:testDebugUnitTest
```

En GitHub Actions, el workflow `Compilar APK de FORKIX` genera `FORKIX-debug.apk` y `FORKIX-release.apk` en cada push a `main`, en pull requests, en etiquetas `v*` y de forma manual. Si se publica una etiqueta `v*`, esos APK se adjuntan al Release.

## Licencia y créditos

FORKIX se distribuye bajo la **GNU General Public License v3.0**. Consulta [LICENSE](LICENSE).

Este proyecto es una versión modificada y renombrada del trabajo original de **Handset Contributors**, publicado en [`sunraku-dev7/handset-store`](https://github.com/sunraku-dev7/handset-store). La atribución y las notas de terceros están en [NOTICE](NOTICE).

Las modificaciones y el rebranding a FORKIX fueron realizados por Luis Ernesto Perez Acosta / bsolutionrd.

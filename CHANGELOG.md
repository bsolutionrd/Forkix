# Historial de cambios

## 1.0.15 — FORKIX

- Se incorporan **TodoConvierte** y **KlarityHD** al catálogo y a la sección destacada **Apps de Perez Systems**, con sus logos oficiales.
- TodoConvierte convierte fotos, PDF, audio y video en el teléfono, sin anuncios ni cuenta. FORKIX toma el APK de Android e ignora las compilaciones de iPhone.
- KlarityHD prepara fotos y videos para publicarlos como estados de WhatsApp sin perder calidad.
- El resolutor de GitHub elige siempre el APK de Android, ignora `.ipa`, las releases `ios-` y `SHA256SUMS.txt`, y muestra la versión y el tamaño reales.
- Versión `1.0.15` (`versionCode` 16).

## 1.0.14 — FORKIX

- FORKIX avisa con la app cerrada o en segundo plano cuando hay actualizaciones de apps instaladas, apps nuevas de Perez Systems y nuevas versiones de FORKIX.
- Pide el permiso de notificaciones en Android 13 o superior y muestra en Ajustes el estado de Notificaciones y el acceso para quitar la optimización de batería.
- Añade en Ajustes el botón **Donar proyecto**, que abre GitHub Sponsors.
- Versión `1.0.14` (`versionCode` 15).

## 1.0.13 — FORKIX

- Se incorpora **BlackBlockADS** al catálogo y a la sección destacada **Apps de Perez Systems**, con su logo oficial.
- FORKIX detecta actualizaciones de BlackBlockADS consultando su `version.json` y descarga el APK directo desde el sitio oficial.
- La sección destacada de la Tienda se llama **Apps de Perez Systems** y el título cabe en una sola línea.
- El catálogo toma la última versión del gestor **Morphe**, incluidas las pre-releases oficiales (`2.13.0-dev.1` o la que publique MorpheApp).
- **YouTube Morphe** muestra la versión más reciente publicada por los compiladores comunitarios, incluida `21.50.524` cuando está disponible, y compara bien las versiones instaladas con sufijos `-dev`.
- Versión `1.0.13` (`versionCode` 14).

## 1.0.12 — FORKIX

- Primera compilación firmada con el certificado oficial fijo de Perez Systems / Black Solution.
- A partir de esta versión, todas las futuras actualizaciones dentro de la app se instalarán directamente encima, sin errores de firma ni necesidad de desinstalar.
- Versión `1.0.12` (`versionCode` 13).

## 1.0.11 — FORKIX

- Limpieza completa de las referencias restantes a Handset Store: diálogos de instalación, notificaciones, base de datos, identificadores internos y catálogo pasan a FORKIX.
- El diálogo de error de instalación muestra FORKIX y el conflicto de firma en español.
- La sección destacada de la Tienda se llama «Apps de Perez Systems / Black Solution».
- Plavia, NeblixVPN, Baterion y TodoVisor usan sus logos oficiales cuadrados, sin recorte.
- Versión `1.0.11` (`versionCode` 12).

## 1.0.10 — FORKIX

- Notificación del sistema cuando sale una versión nueva de FORKIX, con las novedades visibles en la propia notificación.
- Hoja de actualización in-app con la sección Novedades, las versiones instalada y nueva, y los botones Actualizar ahora y Más tarde.
- Descarga de `FORKIX-release.apk` dentro de la app, con progreso en tiempo real, e instalación automática al terminar.
- Botón «Buscar actualización de FORKIX» en Ajustes para comprobar la versión en vivo.
- Las notas de cada Release se toman automáticamente de `CHANGELOG.md`.
- Versión `1.0.10` (`versionCode` 11).

## 1.0.9 — FORKIX

- El catálogo apunta por completo a `bsolutionrd/Forkix@data`, con espejo de respaldo en GitHub y sin fallback a servidores de terceros.
- Se suman las apps propias de bsolutionrd: Plavia, NeblixVPN, Baterion y TodoVisor, con una sección destacada en la Tienda.
- El encabezado de la Tienda muestra el logo oficial de FORKIX.
- El diálogo «Enviar comentarios» abre el correo hacia `soporte@perezsystems.com`. Si no hay app de correo, copia el texto y el destinatario.
- La compilación de Release puede firmarse con el keystore oficial cuando existan los secretos de GitHub; si no, sigue usando la firma de depuración.
- Barrido de textos visibles al español, incluidos avisos de instalación, VirusTotal, recibo de ahorro y notificaciones.
- Versión `1.0.9` (`versionCode` 10).

## 1.0.8 — FORKIX

- Actualizaciones automáticas en segundo plano: FORKIX puede descargar e instalar apps del catálogo y de Morphe sin abrir la tienda.
- Instalación silenciosa con Shizuku, o con PackageInstaller en Android 12+ cuando FORKIX es el instalador de la app.
- Si Android pide confirmación, el APK queda en caché y aparece la notificación «Actualización lista · Toca para instalar».
- Ajustes nuevos: Actualizaciones automáticas, Incluir apps parcheadas (Morphe) y Solo con Wi-Fi.
- Las apps no oficiales respetan el consentimiento previo del aviso de apps parcheadas.
- Sección de descarga del APK y contador de descargas en el README.
- Primer Release oficial preparado como `v1.0.8`.

## 1.0.7 — FORKIX

- Rebranding completo a FORKIX, con paquete `com.forkix.app`.
- Logo oficial e icono adaptativo de Android.
- Interfaz Material 3 con modo claro, oscuro y seguir el sistema.
- Navegación de cinco pestañas: Tienda, Mejorar, Plan, Radar y Ajustes.
- Español como idioma predeterminado.
- Recibo de ahorro con la marca FORKIX.
- Compilación automática de APK en GitHub Actions.

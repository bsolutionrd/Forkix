# Historial de cambios

## 1.1.5 — FORKIX

- MicroG-RE queda en dos fichas: **MicroG-RE (Morphe)** (`app.morphe.android.gms`, serie 8.x) y **MicroG-RE (legado)** (`app.revanced.android.gms`, última 7.x). La 8.x ya no se ofrece como actualización de la app vieja.
- YouTube Morphe y YT Music Morphe actuales piden MicroG 8.0 con el paquete nuevo. La ficha de legado explica que hay que instalar MicroG-RE (Morphe) y que la vieja se puede desinstalar después de actualizar YouTube Morphe.
- El catálogo publica el APK universal con icono; en el teléfono se elige la ABI correcta y no la variante `-noicon` por defecto.
- El pipeline lee el paquete real de cada APK y no publica la entrada si no coincide con el `packageName` del catálogo.
- Antes de instalar, FORKIX lee el paquete y el versionCode del APK. Si no coincide, no crea la sesión, muestra el error en español y marca la ficha.
- Cualquier resultado de PackageInstaller que no sea éxito aparece en la fila y en el aviso, con el detalle técnico copiable. El botón ya no vuelve en silencio a Actualizar.
- Ajustes > Herramientas > Registro de instalaciones guarda las últimas 50 entradas y permite copiarlas o compartirlas.
- Versión `1.1.5` (`versionCode` 22).

## 1.1.4 — FORKIX

- Tras cancelar el diálogo de Android, el siguiente toque en Actualizar abandona la sesión anterior, crea una sesión nueva y vuelve a mostrar el diálogo.
- Si FORKIX está en primer plano, la confirmación se abre desde la Activity. Si viene de segundo plano, la notificación abre el diálogo al tocarla.
- Las actualizaciones automáticas ya no abren el diálogo del sistema mientras usas FORKIX ni cambian el botón entre Abrir, Instalar y Actualizar. Si hace falta confirmar, la fila y la notificación dicen Toca para instalar.
- Si la instalación se cancela o falla, se muestra el mensaje (Instalación cancelada u otro) y Reintentar. El botón ya no vuelve en silencio a Actualizar.
- MicroG-RE muestra la versión completa, por ejemplo `8.0.2-dev.11`, sin recortar el sufijo `-dev`.
- Versión `1.1.4` (`versionCode` 21).

## 1.1.3 — FORKIX

- El estado de cada ficha se calcula en vivo desde el teléfono. Si desinstalas una app, desaparece el aviso de «otra fuente» y el botón vuelve a Instalar.
- Un fallo de instalación muestra su mensaje concreto y Reintentar. El aviso de otra fuente solo sale si esa app sigue instalada con otra firma, con el botón Cambiar a la versión de FORKIX y, en las apps Morphe, la opción de volver a parchear con Morphe Manager.
- Si el paquete sigue en otro usuario o perfil (Carpeta segura, Dual Messenger), FORKIX lo detecta y explica cómo desinstalarlo para todos los usuarios.
- Al reintentar, se reutiliza el APK ya descargado cuando el SHA-256 coincide, sin bajar otra vez archivos grandes como YouTube Morphe.
- Versión `1.1.3` (`versionCode` 20).

## 1.1.2 — FORKIX

- Las descargas de todas las apps (catálogo, Perez Systems, Morphe, F-Droid externo, lote, automáticas, historial y la propia FORKIX) usan un solo motor: hasta 4 conexiones por rangos, búfer grande, reanudación, SHA-256 durante la descarga y un máximo configurable de descargas simultáneas (2 por defecto).
- La notificación y la fila muestran la velocidad y el tiempo restante. Si un espejo Morphe va lento, FORKIX elige el más rápido entre los que tienen la versión más nueva.
- El estado compara versionCode cuando existe y, si no, versiones con sufijos `-dev.N`. Si lo instalado es más nuevo, no aparece una flecha hacia atrás.
- Las apps con firma distinta quedan en «Instalada desde otra fuente», no en Al día. MicroG-RE con versión nueva sale en actualizaciones disponibles.
- El catálogo toma el versionName real del APK (Instagram Morphe y el resto de compilaciones Piko/Morphe) y la última versión Android de Baterion y KlarityHD.
- Refresh catalog corre al cambiar el pipeline o el overlay, y cada 6 horas.
- La pantalla Actualizaciones cabe en 360 dp: título sin corte, pestaña Pendientes y botón Actualizar todo en una línea.
- Versión `1.1.2` (`versionCode` 19).

## 1.1.1 — FORKIX

- Las apps instaladas fuera de FORKIX se actualizan cuando la firma coincide, aunque vengan de Play Store u otra tienda. Android pide confirmación si otra tienda es dueña de las actualizaciones.
- Si la firma no coincide, la app queda como «Instalada desde otra fuente», sale del contador de actualizaciones, del widget y de las automáticas, y la ficha ofrece cambiar a la versión de FORKIX o ignorarla.
- En YouTube Morphe y otras apps parcheadas, si la firma es la de Morphe Manager o el paquete es distinto, la ficha explica que se puede volver a parchear desde Morphe Manager o cambiar a la versión de FORKIX.
- El botón de una app ya instalada dice Abrir, Actualizar o Cambiar a FORKIX. Ya no aparece Reinstalar por un formato distinto de versión.
- Los errores de instalación se muestran en español: firma incompatible, espacio insuficiente, versión más vieja, cancelado o bloqueado por otra tienda.
- Las huellas del catálogo pasan a ser el SHA-256 real del certificado. BlackBlockADS sigue firmado con clave debug; KlarityHD cambió de clave debug a la clave oficial de Perez Systems entre versiones.
- Versión `1.1.1` (`versionCode` 18).

## 1.1.0 — FORKIX

- Copia de seguridad y restauración de las apps instaladas desde FORKIX y de tus ajustes, con instalación en lote al recuperar.
- Reseñas y estrellas por app, con promedio en la ficha y en la lista.
- Widget en la pantalla de inicio con las actualizaciones pendientes y el botón Actualizar todo.
- Historial de versiones para volver a una versión anterior, con aviso si Android pide desinstalar.
- Repositorios externos F-Droid: agrégalos, quítalos o actívalos y encuéntralos en la búsqueda.
- Actualizaciones automáticas solo con Wi-Fi o solo cargando, y catálogo guardado para navegar sin conexión.
- Puntaje de privacidad A-F según rastreadores y permisos sensibles, con explicación al tocarlo.
- Alerta de permisos nuevos antes de actualizar; en automático esa app se pausa y te avisa.
- Escaneo de apps instaladas fuera de FORKIX, con rastreadores, permisos y alternativas libres.
- Lista de deseos con corazón, pantalla Mis deseos y aviso cuando hay versión nueva.
- Ignora o congela actualizaciones: fija una app o salta una versión concreta.
- Instalación en lote con selección múltiple y cola visible de descarga e instalación.
- Comparte una app o una lista por QR o enlace `forkix://app/<id>`.
- Verificación de SHA-256 y de la firma antes de instalar, con sello Verificada.
- Limpieza automática de APK viejos y botón en Ajustes que muestra el espacio liberado.
- Pantalla Descubrir con colecciones de Privacidad, Música, Productividad, Morphe, Apps de Perez Systems y Recién llegadas.
- Versión `1.1.0` (`versionCode` 17).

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

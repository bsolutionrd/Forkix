# Permisos de FORKIX

FORKIX pide solo los permisos que necesita para ser una tienda de apps con escáner local.

| Permiso | Para qué se usa |
| --- | --- |
| `INTERNET` | Descargar el catálogo, APK, reseñas y actualizaciones. |
| `ACCESS_NETWORK_STATE` | Saber si hay red y si es de uso medido, para el ajuste Solo con Wi-Fi. |
| `REQUEST_INSTALL_PACKAGES` | Instalar APK descargados. |
| `REQUEST_DELETE_PACKAGES` | Ofrecer desinstalar cuando hay que bajar de versión o reemplazar una app. |
| `QUERY_ALL_PACKAGES` | Ver qué apps están instaladas, comparar versiones, permisos y firmas, y escanear rastreadores. Está justificado porque FORKIX es una tienda y un escáner de privacidad. |
| `POST_NOTIFICATIONS` | Avisar de actualizaciones, deseos, permisos nuevos y nueva versión de FORKIX. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | Mantener descargas e instalaciones en segundo plano. |
| `RECEIVE_BOOT_COMPLETED` | Reprogramar la revisión de actualizaciones al encender el teléfono. |
| `WAKE_LOCK` | Terminar una comprobación breve en segundo plano. |
| `VIBRATE` | Respuesta háptica de la interfaz. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Pedir, solo si el usuario lo abre desde Ajustes, que Android no corte los avisos. |
| `moe.shizuku.manager.permission.API_V23` | Instalación silenciosa opcional con Shizuku. |

No se piden ubicación, cámara, micrófono, contactos ni almacenamiento amplio. La copia de seguridad usa el selector de archivos del sistema.

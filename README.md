# FORKIX

Tienda de aplicaciones Android, escáner de rastreadores y planificador de reemplazos, escrita en Kotlin y Jetpack Compose.

FORKIX es una versión modificada y renombrada de Handset Store (`sunraku-dev7/handset-store`). Consulta [NOTICE](NOTICE) para la atribución GPL-3.0.

## Estructura del repositorio

- `app/` — Aplicación Android (explorar, escanear apps instaladas, planificar reemplazos, descargar APK)
- `catalog-pipeline/` — Script de Python (`build_catalog.py`) para construir los datos del catálogo en la rama `data`

Las descargas van directo a la URL oficial de GitHub/F-Droid de cada desarrollador o a espejos comunitarios.

## Compilar

```bash
./gradlew :app:assembleRelease
```

## Licencia

GPL-3.0. Conserva el archivo [LICENSE](LICENSE) original y la atribución en [NOTICE](NOTICE).

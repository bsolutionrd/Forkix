# Canal de catálogo de FORKIX

Construye los archivos JSON y binarios del catálogo que la app Android lee desde la rama `data`.

## Cómo funciona

1. `sources.json` lista cada app del catálogo junto con su repositorio de origen (`github`, `gitlab`, `codeberg`, `fdroid` o `direct`). Las fuentes `direct` pueden declarar `direct_url`, `version_json_url` y `official_site`.
2. `build_catalog.py` consulta la última versión de cada repositorio, elige un APK compatible y escribe:
   - `apps.json`
   - `index.json`
   - `catalog/<pp>.hs1`
   - `versions/<pp>.json`
   - `detail/<aa>/<bb>.json`
   - `releases/<aa>/<bb>.json`
   - `catalog-manifest.json`
3. `.github/workflows/catalog.yml` se ejecuta a mano (`workflow_dispatch`), al cambiar `catalog-pipeline/**` o el overlay, y cada 6 horas, para publicar el resultado en la rama `data`, que la app carga por jsDelivr y raw.githubusercontent.com.

## Ejecución local

```bash
GITHUB_TOKEN=... python3 catalog-pipeline/build_catalog.py --out dist --min-apps 80
```

Ejecuta `python3 catalog-pipeline/build_catalog.py --self-test` para verificar el codificador binario sin red.

## Apps parcheadas

Las compilaciones parcheadas de Morphe, Piko y RVB se enlazan en el nivel `UNOFFICIAL` desde espejos comunitarios, para que la app avise antes de instalarlas. El resolutor compara el constructor principal con los espejos y publica el APK de Morphe con la versión más alta, incluidas compilaciones experimentales o pre-release cuando son las más recientes. El gestor Morphe también toma pre-releases oficiales de `MorpheApp/morphe-manager`.

MicroG-RE está partido en dos fichas: **MicroG-RE (Morphe)** (`app.morphe.android.gms`, serie 8.x) y **MicroG-RE (legado)** (`app.revanced.android.gms`, última 7.x). El pipeline lee el `packageName` real de cada APK y no publica una entrada si no coincide con el catálogo. Para MicroG se prefiere el APK universal con icono; `-noicon` solo entra si no hay otra variante.

## Licencia

Los créditos y licencias de terceros están en [NOTICE](../NOTICE). Los metadatos generados enlazan al repositorio y a la licencia originales de cada app.

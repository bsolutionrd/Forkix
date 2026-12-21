# Catalog pipeline

Builds the static JSON and binary catalog files that the Android app reads from the `data` branch.

## How it works

1. `sources.json` lists every app in the catalog along with its upstream repo (`github`, `gitlab`, `codeberg`, or `fdroid`).
2. `build_catalog.py` checks each upstream repo's latest release, picks a matching APK asset, and writes:
   - `apps.json`
   - `index.json`
   - `catalog/<pp>.hs1`
   - `versions/<pp>.json`
   - `detail/<aa>/<bb>.json`
   - `releases/<aa>/<bb>.json`
   - `catalog-manifest.json`
3. `.github/workflows/catalog.yml` can be run manually (`workflow_dispatch`) to publish output to the `data` branch, which the app loads via jsDelivr and raw.githubusercontent.com.

## Running locally

```bash
GITHUB_TOKEN=... python3 catalog-pipeline/build_catalog.py --out dist --min-apps 80
```

Run `python3 catalog-pipeline/build_catalog.py --self-test` to verify the binary encoder offline.

## Patched apps

Patched Morphe/Piko/RVB builds are linked under the `UNOFFICIAL` tier from community build mirrors so the app warns users before installing.

## Licensing

Third-party format credits and licenses are listed in [NOTICE](../NOTICE). Generated release metadata links back to each app's original repository and license.

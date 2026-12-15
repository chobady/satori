# Satori — note per chi modifica il codice

- Ogni push su `main` compila l'APK e pubblica una release (tag `v<VERSIONE>-<build>`, es. `v1.2.0-57`).
  Satori si aggiorna confrontando il numero di build (versionCode = numero della build di GitHub Actions).
- **Versione leggibile nel file `VERSION`** (es. `1.2.0`), mostrata in Impostazioni e nel nome della release.
  Va aumentata a ogni modifica dell'app, con voce in cima a `CHANGELOG.md`:
  correzioni → PATCH (1.2.0 → 1.2.1), funzioni nuove → MINOR (1.2.x → 1.3.0), cambiamenti grossi → MAJOR.
- Modifiche solo a `app/src/test/**`, file `.md` o `screens.yml` non creano una release.
- Foto delle schermate (Robolectric, 1080×2424): workflow "Screenshot" (avvio manuale), risultati sul ramo `screens`.

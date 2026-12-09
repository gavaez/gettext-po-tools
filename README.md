# Gettext PO Tools

A plugin for JetBrains IDEs (PyCharm, IntelliJ IDEA, WebStorm, …) for working with gettext translation
catalogs (`.po`, `.pot`) and keeping them in sync with Python, JavaScript and TypeScript code.

![Translations tab: fuzzy message with the diff of its previous source text](docs/screenshots/translations.png)

## Features

**Catalogs**
- Highlighting, folding, structure view, placeholder checks for `python-format` / `python-brace-format`.
- **Translations** editor tab: message list with search and filters, adding and deleting messages, plural forms, fuzzy flag,
  diff between the previous and current source text of fuzzy messages.
- Compilation to `.mo` (built-in compiler or GNU `msgfmt`), optionally on save.
- Export to JSON: flat, Jed / gettext.js, grouped by context.
- **Open in Poedit**.

**Code**
- Ctrl+Click, completion and hover for `_("…")`, `gettext`, `ngettext`, `pgettext`, Django `*_lazy`, `t("…")` in JS/TS.
- Inspection for messages missing from catalogs or untranslated in some languages.
- Find Usages and Rename of a message across all catalogs and code; editing of the plural form (`msgid_plural`).
- **Create Catalog from Code** / **Update from Code**: extraction like `xgettext` and merging like `msgmerge`,
  with obsolete entries and fuzzy matching.

Settings: **Settings | Tools | Gettext PO**.

| Plural forms | Code: inspections and Find Usages |
|---|---|
| ![Plural message with three forms](docs/screenshots/plural.png) | ![Python code and Find Usages of a message](docs/screenshots/code.png) |

## Development

Requirements: JDK 25 is downloaded automatically (Gradle toolchains); PyCharm 2026.2+ is the target platform.

```bash
./gradlew test                         # unit and platform tests
./gradlew runIde -PopenProject=demo    # sandbox IDE with the demo project
./gradlew buildPlugin                  # build/distributions/poedit-<version>.zip
./gradlew verifyPlugin                 # JetBrains Plugin Verifier against recommended IDEs
./gradlew screenshots                  # docs/screenshots/*.png from the demo project (the IDE closes itself)
```

Add `-PlocalIdePath=/Applications/PyCharm.app` to build against an installed IDE instead of downloading one,
and `-PverifyLocalIdes=/path/to/IDE1,/path/to/IDE2` to verify against installed IDEs.

## Continuous integration

GitHub Actions (`.github/workflows`):
- **Build** — on every push to `main` and pull request: tests (with GNU gettext installed), plugin build,
  Plugin Verifier; the plugin zip is attached to the run as an artifact.
- **Release** — on a `v*` tag: checks the tag against `pluginVersion`, builds, publishes to the Marketplace
  if the `PUBLISH_TOKEN` secret is set (signed if the signing secrets are set too), and creates a GitHub release
  with the zip and the changelog section.

## Releasing

1. Move the `[Unreleased]` notes in `CHANGELOG.md` under a new `## [x.y.z]` heading and set `pluginVersion`
   in `gradle.properties`. The notes of that version become the "What's New" text on the Marketplace.
2. Run `./gradlew test verifyPlugin`.
3. Push a tag `vX.Y.Z` — the Release workflow does the rest, using the repository secrets
   `PUBLISH_TOKEN`, `CERTIFICATE_CHAIN`, `PRIVATE_KEY`, `PRIVATE_KEY_PASSWORD`.
   Or sign and publish locally (credentials only in the environment):

   ```bash
   export CERTIFICATE_CHAIN="$(cat chain.crt)" PRIVATE_KEY="$(cat private.pem)" PRIVATE_KEY_PASSWORD=…
   export PUBLISH_TOKEN=…   # https://plugins.jetbrains.com/author/me/tokens
   ./gradlew publishPlugin
   ```

   Versions with a suffix (`1.1.0-beta.1`) go to the `beta` channel.
   The very first upload has to be done manually at https://plugins.jetbrains.com/plugin/add
   with `build/distributions/poedit-<version>.zip`.

A signing key can be created with:

```bash
openssl genpkey -aes-256-cbc -algorithm RSA -out private.pem -pkeyopt rsa_keygen_bits:4096
openssl req -key private.pem -new -x509 -days 3650 -out chain.crt
```

## License

Copyright (C) 2026 Aleksandr Nikitin <nikitin82@gmail.com>

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the License,
or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the [LICENSE](LICENSE)
file for details.

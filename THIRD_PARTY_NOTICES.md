# Third-party notices

jUtils Center is licensed under the **Apache License 2.0** (see `LICENSE`). This notice lists the third-party components included in the app.

## JavaFX 25.0.5.1

JavaFX is distributed under the **GPLv2 + Classpath Exception**. The JavaFX SDK distribution includes a `legal/` directory with the applicable notices; the packaged app-image includes them under `lib/app/legal/`.

## Fonts (SIL Open Font License 1.1)

The following fonts are embedded in `src/main/resources/org/jutils/center/fonts/`:

- **Barlow** — © 2017 The Barlow Project Authors. OFL 1.1. https://github.com/jpt/barlow
- **VT323** — © 2011 Peter Hull. OFL 1.1. https://github.com/pho-llc/vt323
- **IBM Plex Mono** — © 2017 IBM Corp. OFL 1.1. https://github.com/IBM/plex. IBM Plex is a trademark of IBM; no endorsement is implied.

The full OFL 1.1 texts and copyright notices are vendored in `LICENSES/`.

## Real-data libraries

- **OSHI 6.9.3** — Apache License 2.0. Cross-platform live-metrics backend.
- **jHardware 1.4.0** — Apache License 2.0, Maven Central.
- **jSensors 4.0.1** — Apache License 2.0 wrapper; `lib/linux/LICENSE` is **LGPL 2.1** (libsensors) and `lib/win/LICENSE` is **MPL 2.0** for bundled Windows DLLs. Texts in `LICENSES/`.
- **jProcesses 1.7.0** — Apache License 2.0.
- **JNA 5.18.1** — Apache License 2.0 / LGPL 2.1 dual license.
- **WMI4Java 1.6.3 / jPowerShell 3.x** — Apache License 2.0 (Windows transitive dependencies; not used on Linux).


## Distribution checklist

- `LICENSE`, `NOTICE`, `THIRD_PARTY_NOTICES.md` and `LICENSES/` are copied into
  the app-image input by `tools/package-linux.sh`.
- JavaFX GPLv2+CE and its additional license info are included.
- Windows DLLs bundled by jSensors are MPL 2.0; Linux libsensors is LGPL 2.1.
- `LICENSES/SOURCE-OFFER.txt` points to the corresponding upstream sources
  for the GPL/LGPL/MPL components and is copied into the app-image.

# Remu — Standalone Source

Clean source package for Minecraft **1.21.11** with Fabric.

## Requirements

- JDK 21 or newer; set `JAVA_HOME` to your JDK installation.
- Internet access for Gradle dependencies on the first build.
- Minecraft 1.21.11, Fabric Loader 0.18.4 or newer, and a compatible Fabric API for playing.

## Build

Extract the ZIP before building. On Windows, run `build.bat`, or open PowerShell in this folder:

```powershell
.\gradlew.bat clean build
```

On Linux or macOS:

```sh
sh gradlew clean build
```

The Gradle wrapper downloads the required Gradle version automatically. The output is:

```text
build/libs/remu-standalone-1.21.11.jar
```

## Install

1. Create a Minecraft 1.21.11 Fabric profile.
2. Put the built JAR and compatible Fabric API in that profile's `mods` folder.
3. Remove other Remu loader or standalone JARs from that profile to avoid duplicates.
4. Launch the profile.

This build uses the standalone entrypoint. It is not the production loader or a deployment package.

## Contents

- `src/main/java` — client source code.
- `src/main/resources` — assets and Fabric metadata.
- `lib` — bundled build dependencies.
- `gradle/wrapper`, `gradlew`, `gradlew.bat` — Gradle wrapper.
- `build.gradle`, `settings.gradle`, `gradle.properties` — standalone build configuration.
- `build.bat` — Windows build shortcut.

Production deployment scripts, server projects, admin credentials, signing keys, customer license files, personal configs, logs, backups, and build caches are excluded. This README is the only Markdown document added to the clean package.

## Troubleshooting

- **Java not found:** install a JDK and check `java -version` and `JAVA_HOME`.
- **Dependency download fails:** check your connection and retry the build.
- **Wrong Minecraft version:** this package targets 1.21.11, not 26.2.
- **Launch failure:** check the profile's `logs/latest.log` and confirm Fabric API is installed and duplicate client JARs are removed.

## Verification

The exported source passed `clean build`, and the generated JAR's standalone entrypoint was verified. No gameplay test was performed for this export. The clean package does not include the original test suite.

## License

Remu's original code in this package is licensed under the MIT License. See `LICENSE`.
Third-party code, dependencies, fonts, and assets retain their respective licenses and notices.

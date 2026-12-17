# Entwicklungsumgebung

## Werkzeuge

| Was | Version | Woher |
|---|---|---|
| Gradle | 8.14.3 | Wrapper (`./gradlew`) |
| JDK | 17 in CI, 21 in der Cloud-Sitzung | Bytecode-Ziel ist überall Java 17 |
| Android SDK | Platform 36, Build-Tools 35.0.0 | `sdkmanager` |
| Android Gradle Plugin | 8.13.2 | `build.gradle.kts` |
| Kotlin | 2.1.0 | `build.gradle.kts` |

## Android SDK in einer neuen Cloud-Sitzung

Der Container ist flüchtig, deshalb muss das SDK in jeder neuen Sitzung neu geladen werden (ca. 1 Minute):

```bash
SDK=$HOME/android-sdk
mkdir -p $SDK && cd $SDK
curl -sSfLo cmd.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
unzip -q cmd.zip && mkdir -p cmdline-tools/latest
mv cmdline-tools/bin cmdline-tools/lib cmdline-tools/NOTICE.txt cmdline-tools/source.properties cmdline-tools/latest/
yes | cmdline-tools/latest/bin/sdkmanager --sdk_root=$SDK "platforms;android-36" "build-tools;35.0.0" "platform-tools"
echo "sdk.dir=$SDK" > /home/user/ailnard-bc-op9-app/local.properties
```

`local.properties` steht in `.gitignore`.

## Bauen und prüfen

```bash
./gradlew --quiet :core:test :app:assembleGithubDebug :app:assemblePlayDebug
```

## Installieren

Push auf `main` → GitHub Actions → Play-Track „interner Test“ (und GitHub-Release als Rückfallweg). Siehe `README.md`.
Debug-APKs sind anders signiert und lassen sich nicht über die Play-Version installieren.

# KmerHosting Mobile

The native app KmerHosting customers use to manage their services: servers, hosting, domains, email, invoices and support.
Android first, in Kotlin and Jetpack Compose. The iPhone app will be in SwiftUI, on the same shared logic.

The app manages services that already exist. It sells nothing and links to no payment.

## Layout

| Folder | Content |
| --- | --- |
| `shared/` | Kotlin Multiplatform: API calls, session, models, formats, languages. No Android code. |
| `app/src/main/kotlin/…/ui/` | The screens, in pure Compose. No `android.*` import: the phone is reached through `ui/platform/Platform.kt`. |
| `app/src/main/kotlin/…/platform/` | Android: storage, browser, files, fingerprint, notifications. |
| `app/src/main/assets/i18n/` | 25 translations. The English sentence is the key and the fallback. |
| `tools/workbench/` | Draws the real screens on a computer and compares them with the approved designs. |

## Build

JDK 17 or later and the Android SDK 37.

```sh
./gradlew :app:assembleDebug
./gradlew :shared:jvmTest
```

The workbench needs neither Android Studio nor the Android SDK:

```sh
tools/workbench/run.sh 2.1,3.2
```

## Security

Only public client values are in this repository. Tokens are encrypted on the phone with a key of its secure hardware
and are never logged or backed up. To report a problem, write to support@kmerhosting.com.

## License

[AGPL-3.0](LICENSE). Fonts, icons and flags keep their own licenses, in `licenses/`.

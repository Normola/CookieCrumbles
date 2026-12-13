This is a Kotlin Multiplatform project targeting Android, iOS.

* [/iosApp](./iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

### Planned features

- **Ingredients / shopping list page:** a page listing every ingredient the recipe (or the whole meal) needs,
  so you know what to buy before you start cooking.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

### Recipe server

The app lists and downloads recipes from the CookieCrumbles recipe server, and saves each one it opens so it can be
cooked offline. It only reads: recipes are added on the server's management page. Without a server, it still has the
built-in sample meal and anything saved earlier.

Set the server in `local.properties` (which git ignores):

```properties
cookiecrumbles.serverUrl=http://localhost:8080
cookiecrumbles.appKey=the server's APP_KEY
```

`http://localhost:8080` reaches a server on your computer from a phone plugged in over USB, after
`adb reverse tcp:8080 tcp:8080` (run it again after each reconnect). Plain `http` is only allowed to localhost; a
hosted server needs `https`. The app key ends up inside the APK, where anyone can read it, so it only keeps casual
visitors out of the recipe list.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- iOS tests: `./gradlew :shared:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…

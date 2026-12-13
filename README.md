# CookieCrumbles

CookieCrumbles turns recipes into a timed plan, with one lane per piece of kitchen equipment (grill, pans, oven,
toaster…), so every dish of a meal is ready at the same moment. While you cook, it tells you what to do next,
warns you early enough to get things ready, and re-plans the whole meal when something is done early or needs
longer.

Android first, built with Kotlin Multiplatform and Compose Multiplatform so an iPhone version can share the same code.

| Pick a recipe | Cooking, in lanes |
|---|---|
| <img src="docs/screenshots/recipes.png" width="300" alt="Recipe list with search box, category chips and recipes grouped under Breakfast and Unsorted"> | <img src="docs/screenshots/cooking.png" width="560" alt="Cooking screen: lanes for grill, pans, pot, toaster, oven and board, with the time to serve and a do-now card"><br><br><img src="docs/screenshots/before-you-start.png" width="560" alt="Before starting: the plan laid out, with a get-ready list to tick off"><br><br><img src="docs/screenshots/alert.png" width="560" alt="Full-screen alert: waiting on you, open 2 tins of beans, with It's ready and Not yet buttons"> |

## Features

### Recipes

- **Recipe library from the server.** The app lists the recipes on the CookieCrumbles recipe server and pulls new
  ones in each time you come back to the list, or when you tap Refresh. Recipes are added on the server's
  management page (from a link or pasted text, read by Claude), never from the phone.
- **Always the latest copy.** Opening a recipe fetches it again, so fixes made on the server show up straight away.
- **Works offline.** Every recipe you open is saved on the phone. With no connection, saved recipes still open
  (with a note that it's the saved copy), and ✕ forgets the phone's copy without touching the server.
- **Search.** Type any words to match against the recipe name, its categories, its search terms (ingredients,
  cuisine, method) and the site it came from. Every word has to match somewhere.
- **Categories.** Recipes are grouped by category in meal order (Breakfast, Starter, Soup, Salad, Main, Side,
  Dessert, Baking, Snack, Sauce, Drink), then any custom categories alphabetically. Recipes without one go in
  **Unsorted**, always last. A recipe in two categories shows up in both. Chips across the top show one category
  at a time; the list of chips is built from the recipes you actually have.
- **Sorting.** A–Z, or Newest first, within each group.
- **Sample meal.** A built-in fry-up for four, to try the app without a server.

### Planning

- **Finish together.** The plan is worked out backwards from the serve time, so every dish lands at once.
- **Lanes by station.** Each grill, pan, pot, toaster, oven and board gets its own lane. Steps you're doing now
  are solid; upcoming steps are striped. Dotted lines show prep that has to happen before a step.
- **Prep-aware.** Each step can say what needs doing beforehand and how long that takes (whisk the eggs, preheat
  the oven), and the plan leaves room for it.
- **No two things at once.** When two hands-on moments would clash, the least forgiving step keeps its time and
  the more forgiving one moves, within how long it can wait. The serve time never moves for this.
- **Portrait and landscape.** Landscape shows lanes across with a side panel; portrait has the lanes going down
  the screen.

### Cooking

- **Get ready first.** Before the clock starts there's a start list to tick off. The clock starts when you're
  set up (or tap Start anyway).
- **What's next.** A card shows the step to do now, or what's coming up and how long until it, plus what follows
  it. Everything on the heat is listed with its time left.
- **Alerts you can't miss.** Prep reminders, "up next", "now" and "serve" alerts come as a full-screen colour
  flash with a tone (on the alarm channel, so they're heard with media volume down), spoken aloud and with
  vibration.
- **Waits for you.** Steps that are done when they look done ("until golden") hold until you tap Done. If prep
  isn't done, the dish waits for you, and so do dishes that haven't started.
- **Adjust as you go.** Mark a step Done now, add +1 min or +3 min, or switch it to Until I say. The whole meal
  re-plans, and you're told if the serve time moved and which dish is now holding it up.
- **Pause and speed.** Pause the clock, skip ahead a minute, or run the clock faster to rehearse a meal.

### Planned

- **Ingredients / shopping list page:** a page listing every ingredient the recipe (or the whole meal) needs,
  so you know what to buy before you start cooking.

## Project layout

- [/shared](./shared/src) holds the code shared by every platform: the planner and cooking session
  ([plan](./shared/src/commonMain/kotlin/uk/co/undergroundbunker/cookiecrumbles/plan)), the recipe format, server
  client and offline store ([recipes](./shared/src/commonMain/kotlin/uk/co/undergroundbunker/cookiecrumbles/recipes)),
  and the Compose screens ([ui](./shared/src/commonMain/kotlin/uk/co/undergroundbunker/cookiecrumbles/ui)).
- [/androidApp](./androidApp) is the Android app: alerts (tones, speech, vibration) and the server settings.
- [/iosApp](./iosApp/iosApp) is the iOS entry point.
- [/prototype](./prototype) is the original web prototype of the swim-lane idea.

## Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

## Recipe server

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

## Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- iOS tests: `./gradlew :shared:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…

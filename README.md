# Kanbu

An Android anime tracker for MyAnimeList, styled after the old AnYme app (night-blue theme,
classic cover cards, status / progress / score row), with AnYme's Kanon features built in:
episode notes and favourite characters.

## Features

- **Home**: your list in Watching / Completed / On hold / Dropped / Planned tabs, AnYme-style cards
- **Explore**: this season, weekly schedule, top airing, most popular, top rated, upcoming, random pick
- **Search**: by title, as you type
- **Anime page**: add to list, change status, +1 episode, score 1–10, synopsis, recommendations
- **Episode notes** (Kanon): up to 512 characters per episode, listed per show and on the Favourites tab
- **Favourite characters** (Kanon): tap the heart on any character
- **MyAnimeList sync**: sign in once; every change is pushed to MAL, and "Sync now" pulls your list.
  Works offline, and anything that failed to send goes out on the next sync.

Anime data comes from [AniList](https://anilist.co) (free, no key), falling back to [Jikan](https://jikan.moe) and then
MyAnimeList's official API (needs the Client ID below). Shows are matched by their MAL ID, so sync
lines up. Notes and favourites are stored on the phone only.

## Set up MyAnimeList sign-in

1. Go to https://myanimelist.net/apiconfig and click **Create ID**.
2. App Type: **Android**. App Redirect URL: `kanbu://oauth`. Fill in the rest however you like.
3. Copy the **Client ID** into `local.properties`:

   ```
   mal.clientId=your_client_id_here
   ```

4. Rebuild. The Profile tab then shows **Sign in with MyAnimeList**.

`local.properties` is git-ignored, so the Client ID stays out of version control.

## Build

Needs JDK 17 and the Android SDK (platform 35). On this PC they're installed at:

- JDK: `%LOCALAPPDATA%\Programs\Temurin\jdk-17.0.21.1+2`
- SDK: `%LOCALAPPDATA%\Android\Sdk`

```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\Temurin\jdk-17.0.21.1+2"
.\gradlew.bat assembleDebug
```

The APK lands in `app\build\outputs\apk\debug\app-debug.apk`. If the build fails on very long
Windows paths, add `-Pkanbu.buildRoot=C:/kb` to put build output on a short path.

Run the unit tests with `.\gradlew.bat testDebugUnitTest`.

## Project layout

```
app/src/main/java/com/ricky/kanbu/
  KanbuApp.kt            app container (HTTP, database, services)
  MainActivity.kt        navigation, bottom bar, MAL sign-in redirect
  data/Catalog.kt        Jikan first, MAL fallback
  data/LibraryRepository.kt  local-first list + MAL sync
  data/jikan/            Jikan v4 client and models
  data/mal/              MAL OAuth (PKCE), list API, public catalog API
  data/local/            Room: library, notes, favourites
  ui/theme/              AnYme night-blue palette
  ui/components/         cards, tabs, loading/error states
  ui/screens/            Home, Explore, Search, Detail, Favourites, Profile
```

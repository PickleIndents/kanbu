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
- **Favourite characters** (Kanon): tap the heart on any character; a "Most favourited" tab shows
  the characters Kanbu users love most
- **MyAnimeList sync**: sign in once; every change is pushed to MAL, and "Sync now" pulls your list.
  Works offline, and anything that failed to send goes out on the next sync.
- **Device sync for notes and favourites**: through the kanbu-sync server (Kanbu's take on Kanon),
  signed in with the same MAL account. Switch it off, export your data or delete it from the Profile tab.

Anime data comes from [AniList](https://anilist.co) (free, no key), falling back to [Jikan](https://jikan.moe) and then
MyAnimeList's official API (needs the Client ID below). Shows are matched by their MAL ID, so sync
lines up.

## Notes and favourites sync

The app talks to the kanbu-sync Worker (Cloudflare Worker + D1). Its URL is set at build time:

```
# local.properties (optional; this is the default)
sync.baseUrl=https://kanbu-sync.kanbusync.workers.dev
```

- After MAL sign-in the app trades the MAL access token for a sync session (`POST /v1/auth/mal`).
  The server checks it with MAL and never stores MAL tokens.
- Every note and favourite carries `updatedAt`, `deleted` and `pending`. Deletions are kept as
  markers until every device has seen them (90 days). The newest edit wins.
- Sync runs on app start, a few seconds after an edit, on the Sync buttons and right after sign-in:
  push pending changes in chunks of 500, then pull from the saved cursor.
- AniList character IDs are stored as `1000000000 + AniList ID`, so they never clash with MyAnimeList
  character IDs and stay positive, as the server requires.

To test the sync client against a local copy of the server, start it with the test sign-in turned on
and point the tests at it:

```powershell
npx wrangler dev --local --port 8811 --var DEV_FAKE_MAL:1      # in the kanbu-sync folder
.\gradlew.bat testDebugUnitTest -Pkanbu.syncTestUrl=http://127.0.0.1:8811
```

### Google Play

- Account deletion URL: https://kanbu-sync.kanbusync.workers.dev/delete-account
- Data safety: declare **user content (episode notes)** and an **account identifier** (MyAnimeList
  user ID and name) stored on the server, collected for app functionality, deletable by the user.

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

Run the unit tests with `.\gradlew.bat testDebugUnitTest`. Add `-Pkanbu.liveTests=true` to also
run the tests that call the real AniList API.

## Project layout

```
app/src/main/java/com/ricky/kanbu/
  KanbuApp.kt            app container (HTTP, database, services)
  MainActivity.kt        navigation, bottom bar, MAL sign-in redirect
  data/Catalog.kt        AniList first, then Jikan, then MAL
  data/LibraryRepository.kt  local-first list + MAL sync
  data/KanonRepository.kt    notes and favourites (stamped for sync)
  data/sync/             kanbu-sync client and sync loop
  data/anilist/          AniList GraphQL client
  data/jikan/            Jikan v4 client and models
  data/mal/              MAL OAuth (PKCE), list API, public catalog API
  data/local/            Room: library, notes, favourites (+ migration 1 -> 2)
  ui/theme/              AnYme night-blue palette
  ui/components/         cards, tabs, loading/error states
  ui/screens/            Home, Explore, Search, Detail, Favourites, Profile
```

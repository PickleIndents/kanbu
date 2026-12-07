<p align="center">
  <img src="docs/logo.svg" alt="Kanbu" width="140">
</p>

<p align="center">
  A free, open-source anime tracker for Android, synced with your MyAnimeList account.<br>
  The look and feel of the old <a href="https://github.com/zunjae/AnYme">AnYme</a> app, rebuilt with episode notes, alerts and a built-in player.
</p>

<p align="center">
  <a href="https://github.com/PickleIndents/kanbu/releases/latest">Latest release</a> ·
  <a href="https://github.com/PickleIndents/kanbu/releases">All builds</a> ·
  <a href="https://github.com/zunjae/AnYme">Original AnYme repo</a>
</p>

## Get Kanbu

- [Android APK (latest build)](https://github.com/PickleIndents/kanbu/releases/latest): download `Kanbu-x.y.z.apk` from the assets and install it. Android 8.0 or newer.
- Updates install over the previous version, since every release is signed with the same key.
- Older versions are on the [releases page](https://github.com/PickleIndents/kanbu/releases).

## Features

- Your MAL-synced list in watch-state tabs (Watching, Planning to watch, Completed, Dropped and more)
- Local MAL library plus advanced search by multiple constraints
- Anime pages with characters, songs, news, videos, studios and score distribution
- Stats with level, score chart and bookmarks
- Episode alerts and background sync
- Episode notes and favourite characters, synced across your devices through your MAL account

### Debrid support

- TorBox and Premiumize show only sources already cached, so they play straight away
- The right episode is picked out of season batches

### Minimalist player

- Skip opening / Skip ending at the right moment, using [AniSkip](https://aniskip.com) times
- Resumes where you stopped, and marks the episode watched on MAL automatically
- Open the video in VLC, MX Player or any other player instead

## Build it yourself

Only needed if you want to self-host; otherwise grab the [latest build](https://github.com/PickleIndents/kanbu/releases/latest).

1. Register an app at https://myanimelist.net/apiconfig (type **Android**, redirect URL `kanbu://oauth`).
2. Add the Client ID to `local.properties`:

   ```
   mal.clientId=your_client_id_here
   ```

3. Optional, for playing episodes: Kanbu finds episodes via an intermediate server. Add its address and token (or enter them in Settings → Debrid services):

   ```
   search.baseUrl=https://your-episode-search-address
   search.token=your_episode_search_token
   ```

4. Optional, for release builds signed with your own key (so updates install over each other):

   ```
   release.storeFile=C:\\path\\to\\your.keystore
   release.storePassword=...
   release.keyAlias=...
   release.keyPassword=...
   ```

5. Build with JDK 17 and the Android SDK (platform 35):

   ```powershell
   .\gradlew.bat assembleDebug
   ```

   or `.\gradlew.bat assembleRelease` for a signed release.

`local.properties` is ignored by git, so your keys and tokens stay on your machine.

## Credits

Kanbu is an independent remake inspired by [AnYme](https://github.com/zunjae/AnYme) by zunjae, which is no longer maintained. Kanbu is not affiliated with MyAnimeList.

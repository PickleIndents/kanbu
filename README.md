# Kanbu: the new and improved Anyme (now deprecated) alternative

An Android anime tracker for MyAnimeList, with looks and features inspired (actually decompiled the APK to dig them out) by the old AnYme app.

## Features of Kanbu

- Your MAL-synced list in multiple watch-state tabs (like Planning to watch, completed, dropped, etc)
- Both local MAL library and advanced search by multiple constraints
- Anime pages with characters, songs, news, videos, studios, and score distribution
- Stats with level, score chart, and bookmarks
- Episode alerts and background sync
- Episode notes and favourite characters, synced across your devices (through a remote server synced to your MAL account ID)
  
### Debrid Support

- Custom minimalist in-app player with auto-skip feature for anime openings
- TorBox and Premiumize show only sources already cached, which play straight away
- The right episode is picked out of season batches

### Custom Minimalist Player

- Skip opening / Skip ending at the right moment, using [AniSkip](https://aniskip.com) times
- Resumes where you stopped, and marks the episode watched on MAL automatically
- Open the video in VLC, MX Player, or any other player

## Setup (if you want to self-host, otherwise download the build APK from builds)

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

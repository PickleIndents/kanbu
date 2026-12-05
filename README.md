# Kanbu

An Android anime tracker for MyAnimeList, with a night-blue look inspired by the old AnYme app.

## Features

- Your MAL list in Watching / Planned / On hold / Completed / Dropped tabs, synced with MyAnimeList
- Search your list, plus title, advanced, seasonal and recommendation search
- Discover: this season, schedule, top rated, popular, genre and theme rows
- Anime pages with characters, songs, news, videos, studios and score charts
- Romaji, English or Japanese titles
- Stats with level, score chart and bookmarks
- Episode alerts and background sync
- Episode notes and favourite characters, synced across your devices
- Side menu with your MAL profile picture and an 18+ switch (swipe right to open)
- Debrid accounts (Real-Debrid, AllDebrid, Premiumize, TorBox) with an in-app player

### Watching with debrid

- The Watch button plays the next episode through your debrid service (pick a streaming site or another service under "Pick a different site")
- Nyaa results ranked for season, episode, sub/dub, resolution, codec and source
- TorBox and Premiumize show only sources already cached, which play straight away
- The right episode is picked out of season batches

### Player

- Skip opening / Skip ending at the right moment, using [AniSkip](https://aniskip.com) times
- Resumes where you stopped, and marks the episode watched on MAL at 85%
- Double-tap the left or right side to jump 10 seconds
- Japanese audio with English subtitles by default (English audio after a dub search)
- Open the video in VLC, MX Player or any other player

## Setup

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

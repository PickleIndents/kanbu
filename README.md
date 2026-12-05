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
- Debrid accounts (Real-Debrid, AllDebrid, Premiumize, TorBox) with an in-app player
- Play any episode from an anime page: Nyaa search ranked for season, sub/dub and quality, cached sources first

## Setup

1. Register an app at https://myanimelist.net/apiconfig (type **Android**, redirect URL `kanbu://oauth`).
2. Add the Client ID to `local.properties`:

   ```
   mal.clientId=your_client_id_here
   ```

3. Optional, for playing episodes: add your [anime-search](../README.md) Worker's token (or enter it in Settings → Debrid services):

   ```
   search.token=your_worker_api_token
   search.baseUrl=https://anime-search.your-subdomain.workers.dev
   ```

4. Build with JDK 17 and the Android SDK (platform 35):

   ```powershell
   .\gradlew.bat assembleDebug
   ```

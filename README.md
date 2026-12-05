# Kanbu

An Android anime tracker for MyAnimeList, with a night-blue look inspired by the old AnYme app.

## Features

- Your MAL list in Watching / Completed / On hold / Dropped / Planned tabs, synced with MyAnimeList
- Explore: this season, weekly schedule, top rated, popular, upcoming, random pick
- Search, anime pages with characters and recommendations
- Episode notes and favourite characters, synced across your devices

## Setup

1. Register an app at https://myanimelist.net/apiconfig (type **Android**, redirect URL `kanbu://oauth`).
2. Add the Client ID to `local.properties`:

   ```
   mal.clientId=your_client_id_here
   ```

3. Build with JDK 17 and the Android SDK (platform 35):

   ```powershell
   .\gradlew.bat assembleDebug
   ```

# Kartolica
An Android app for maintaining personal maps with markers and photos. Offline-first: everything works without a network, and synchronization between your devices is triggered manually.

## Features
- Create maps and markers with photos (up to 5 photos per marker, with thumbnails).
- Fully offline: maps and markers are stored locally (Room), synchronization is started with a button in Settings.
- Sync between the devices of the same account via Supabase (for signed-in users only).
- Guest mode without registration: view and create maps and markers without sending anything to the server.
- Location tracking with a direction beam.

## Tech Stack
- Kotlin, Jetpack Compose, Navigation Compose.
- Yandex MapKit (lite build).
- Supabase: authentication and PostgreSQL (REST) for synchronization.
- Room - local database and sync queue.
- OkHttp/Ktor - network engine with retries.
- Coil - image loading; exifinterface - correct photo orientation.

## Synchronization (overview)
- Offline-first: changes are written to the local database and the sync_queue first; push runs during a manual sync.
- Pull fetches changes by the updated_at timestamp; conflicts are resolved last-write-wins.
- The queue self-heals: if the parent map is missing on the server, the marker is re-enqueued and follows it.
- Photos are stored locally only and are not transferred between devices.

## How to Run
1. Clone the repository: `git clone <URL>`.
2. Create or update `keys.properties` in the project root and add the following keys: `YANDEX_MAPS_API_KEY`, `SUPABASE_URL` and `SUPABASE_ANON_KEY`
3. Make sure `keys.properties` is listed in `.gitignore` so the secrets aren’t committed to the repo.
4. Build and run the project in Android Studio.

## License and Third‑Party Services
- Project license: MIT (see `LICENSE.md`).
- Maps: Yandex (terms: yandex.ru/legal/maps_api).
- Backend: Supabase (client libraries under Apache 2.0).

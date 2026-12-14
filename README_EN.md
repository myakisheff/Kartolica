# Kartolica
An Android app for creating, viewing, and sharing custom maps with markers and photos.

## Features
- Create your own maps and add markers with photos.
- Browse other users’ maps and save places of interest.
- Work offline: markers are stored locally, and synchronization happens automatically when a network connection is available.
- Use without registration: in this mode, you can view maps and save markers locally.

## Tech Stack
- Kotlin + Android Jetpack.
- Yandex MapKit.
- Supabase (database and authentication).
- Object Storage for media files.

## How to Run
1. Clone the repository: `git clone <URL>`.
2. Create or update `local.properties` in the project root and add the following keys: `YANDEX_MAPS_API_KEY`, `SUPABASE_URL` and `SUPABASE_ANON_KEY`
3. Make sure `local.properties` is listed in `.gitignore` so the secrets aren’t committed to the repo.
4. Build and run the project in Android Studio.

## License and Third‑Party Services
- Project license: MIT (see `LICENSE.md`).
- Maps: Yandex (terms: yandex.ru/legal/maps_api).
- Backend: Supabase (client libraries under Apache 2.0).

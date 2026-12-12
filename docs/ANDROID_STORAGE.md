# Android storage & permissions

- ARCV uses **All files access** (`MANAGE_EXTERNAL_STORAGE`) on Android 11+ and legacy storage permissions on Android 8–10. A file manager needs this to browse and extract anywhere; it is requested in context by an explanatory screen, never silently.
- Distribution is sideloaded (GitHub). Google Play restricts this permission to apps whose core purpose is file management — check the current policy before publishing there.
- `Android/data` and `Android/obb` of other apps are not browsable on Android 11+ without special access. ARCV lists what the OS lets it read and never pretends otherwise. Shizuku/root: not implemented.
- Long operations run in an app-scoped coroutine and, when started from the foreground, a **foreground service of type `dataSync`** keeps the process alive and shows progress. Android 15 limits `dataSync` services (roughly 6 h per day); ARCV does not special-case that yet.
- Other apps receive files only through `FileProvider` (`content://`) — never `file://`.
- `ArcvDocumentsProvider` exposes storage in the system picker; every document id is validated against real volume roots.
- Notification permission (Android 13+) is requested once, when the first long operation starts. Denying it only hides the shade notification.

# LahLah Post, Android

Kotlin, Jetpack Compose, minSdk 26. Package `sg.com.tertiarycourses.lahlahpost` (debug builds add `.debug`).
iOS twin: `~/projects/tertiary/mobile/iOS/lahlahpostapp` (`com.tertiaryinfotech.lahlahpost`).
Backend: `~/projects/tertiary/lahlahpost`, live at `https://lahlahpost.tertiaryinfotech.com`.

- Google Play: corporate account only (`sales@tertiarycourses.com.sg`, developer 6132721113732535566).
- `Mode` (Models.kt) has the two kinds of post and their channels. Social marketing uses `/api/internal/social-copy` and `/api/internal/image`, so the website must be deployed first.
- `ThemeChoice.kt`: light by default, kept in its own file because signing out clears the settings.
- `ui/HeroStage.kt` is the sign-in hero and mirrors iOS's `HeroStage.swift`: change both. It is worked out from the time alone, which is read only while drawing. It holds still when the phone's animations are off, so turn them on in an emulator to see it move.
- `PostDraft.kt` holds every rule for sending a post and the form fields the server expects. iOS's `PostDraft.swift` mirrors it, tests included: change both.
- Sign-in is the website's `sp_session` cookie, in private storage that backup leaves out. A 401 returns the user to sign-in.
- The app never mentions plans, prices or upgrading. `Api.forPhone` strips that from server messages.
- The TikTok section follows TikTok's posting rules: nothing chosen for the user, disclosure, linked terms. Don't add defaults.
- `src/debug/.../Dev.kt` has the launch options and the in-memory demo server; `src/release` has an empty twin.
- The upload key is in `keystore/` (gitignored). Back it up.

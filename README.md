# Disketarr

An **unofficial, personal** Android client for the self-hosted **Floppy** media tracker.  
Built with Kotlin and Jetpack Compose against the Floppy REST API.

## Features

- Setup flow for Floppy base URL + API token (HTTP/HTTPS, LAN/Tailscale friendly)
- Search across movies, TV, anime, manga, comics, games, books, music, podcasts, board games
- List and grid result layouts with pagination
- Media details:
  - One title block with a compact title bar that appears on scroll
  - Track, and untrack only while a title is planned (Floppy deletes its history with a tracked entry)
  - Mark watched / unmark
  - One ratings section with the source score, IMDb score and your own 0.0–10.0 rating
  - Clear Rate/Edit rating action; rating an untracked title creates a statusless rating-only entry
  - Track/untrack, mark watched and reminder changes update the page immediately
  - Watched badge and Track/Untrack chip sit beside the title in one style; the whole Reminders chip is tappable
  - Track, untrack, mark-watched and history-delete actions update the visible badge/history without a success banner
  - TV/anime rewatch passes (Floppy v26.12.10+): start or end a show or season rewatch, with per-episode rewatch progress
  - Optional "Rating after watched" prompt (Settings → Preferences) when marking a title or episode watched
  - Compact facts: status, runtime, seasons/episodes and director
  - Tappable genre chips that open every tracked title in that genre
  - Season & episode progress for shows
  - Per-series reminder bell
  - Per-title watch history with editable and deletable entries
  - Log another watch for movies
  - Add or remove the title from any of your Floppy lists
  - Cast and full crew lists, with tappable person profiles: Watched Content first, then Filmography, with list or grid layout
  - Tappable production companies with studio profiles and credited titles
- Lists: browse your lists, open a list's titles, create, rename and delete manual lists, sort them like the web UI, and add or remove titles. Smart lists are shown read-only because their contents follow Floppy's rules.
- "Appears on" button on a title: opens every list it belongs to using the same list cards as the Lists screen, with the most populated lists first; the list picker on a title has a name search.
- Configurable bottom navigation: choose which tabs (Shows, Movies, Anime, Lists, Stats) appear and reorder them from Settings; Settings is always pinned last
- Browse tabs: Discover, Planned, In progress, History, Upcoming, Watched
- Shows History and Upcoming group entries by date with collapsible days
- Show/anime History can be filtered by watched date; Upcoming by month
- Movie History can be filtered by All, In progress, Paused, Completed or Dropped
- My-rating filters include presets plus an exact rating or custom range
- History loads 30 items initially for faster first paint
- Saved server profiles for quick switching
- Offline cache (Room) for previously viewed pages
- Daily upcoming-episode reminders (WorkManager) with configurable lead time
- Deep links: `disketarr://details/{source}/{type}/{id}[?library=anime][&season=3]`
- Home-screen widget with upcoming episodes (scrollable list)
- Statistics split by Shows/Series and Movies, with a date-range picker
  (including a custom range) and a media-type display filter
- Categories filter (Movies/TV/Anime) to show/hide bottom tabs
- Library aware: a title tracked in Floppy's TV library shows in the Shows tab, one tracked in its Anime library in the Anime tab - the app asks Floppy which library a title is in rather than guessing
- The Anime tab follows Floppy's *anime library mode*: when the anime are filed in the TV library, there is no Anime library to show and the tab disappears
- Search recents + debounced typing
- Multiple themes (Blue, Purple, Ocean, Forest, Light) following system dark mode

## Lists

Lists are available from the bookmark icon in the Shows, Movies and Anime
headers and from the bottom bar when you add the **Lists** item there.

- Browse every list with its cover, item count, visibility, completion, tags and
  a **Smart** badge where Floppy marks a list as rule-driven.
- Sort by Last item added, Last watched, Name, Items count or Newest first. The
  choice is remembered across launches, and Newest first is the default.
- Search lists and load more than the first page without leaving the screen.
- Create manual lists with a name, description, tags and private/unlisted/public
  visibility. Public lists can allow recommendations. Rename or delete a list
  from its detail screen.
- Manage sharing from a list: see the owner, add or remove collaborators who can
  edit it, and add or remove view-only users. Usernames must be typed exactly;
  Floppy's app API has no global user search.
- Open a title: an **Appears on (n)** button opens every list containing it as
  the same cards used on the Lists screen. **Manage lists** adds or removes the
  title, or creates a new list and adds the title in one step.
- List detail shows every title in Floppy's saved **Custom** order, with
  pagination, pull-to-refresh, a list/grid toggle and a link back to the media
  detail screen. Reordering stays in Floppy.
- Search within a list and order the results by **Custom**, **Title** or
  **Rating**. Both run on Floppy, so they cover every page, not just the loaded
  one. Progress and status sorting need a Floppy API change.
- **Edit list titles** lets you remove titles with a trash icon and a
  confirmation; the icon is hidden until edit mode so a normal tap only opens
  the title.
- Manual lists have an **Add title** card (grid) or button (list) that opens a
  search scoped to that list. Tap the plus on a result to add it directly.
- Smart lists are read-only in the app: Floppy fills them from their rules, so
  item changes and edit/delete actions are disabled. Manage their rules in
  Floppy.
- Lists can contain a whole season but never a single episode. The app uses
  Floppy's season-specific list routes and keeps the season's library.
- Missing `lists:read` or `lists:write` scopes are reported as a 403 with the
  exact scope to add in Floppy.

## Bottom navigation

**Settings → Categories → Reorder items** is the single editor for both order
and visibility. Tick or untick Shows, Movies, Anime, Lists and Stats, and use
the arrows to change where each item appears. Settings is always shown and
pinned last. The Anime tab still follows Floppy's anime library mode, so a
ticked Anime entry stays hidden when Floppy files anime in the TV library. The
chosen order and visibility are saved locally and used on the next launch.

## Title layout

Person profiles, list detail, genre and search headers share a **Display options**
menu. It stores the layout and phone column count separately for each screen:
choose List or Grid, and **Auto**, **3** or **4** columns in grid mode. Auto is
three columns on phones; tablets always use the adaptive grid. Grid cards use a
fixed height and show the poster and title, with a watched badge for completed
titles and no remove button. Manual list grids end with an **Add title** card
that opens the list-scoped search; list layout shows the same action as a
button. Removing a title from a list is only possible in **Edit list titles**
mode.

## Watch history

A movie or show with history has a **History** tab on its detail page. It lists
each recorded watch with its status, score, progress, dates and notes. Tap the
edit button on an entry to change those fields, or the delete button to remove
that play. Deleting one of several entries leaves the other watches and the
tracked title in place; deleting the last entry also removes the title from the
tracked library.

For movies, **Log another watch** appends a new history entry. Floppy keeps only
one show-level history entry for a TV series, so repeat TV watches are logged per
season or episode in Floppy rather than from this tab.

**Untrack is only offered for planned titles.** Floppy's delete endpoint removes
the tracked entry and all of its consumption records, which is the entire watch
history. The app hides Untrack once a title has been watched; preserving history
while removing a tracked title would require a Floppy API change.

The Movies **History** tab is backed by Floppy's tracked library, so its status
filter can show All, In progress, Paused, Completed or Dropped titles.

## Genres

Tap a genre on a title to open every tracked movie, TV show and anime carrying
that genre. The genre screen has a list/grid switch and paginates through the
results.

## Details layout

The Overview tab starts with the backdrop and a single title block. Status,
runtime, seasons/episodes and the director sit below it. The source score and
IMDb score share one **Ratings** card with your own rating, so the same number
is never shown twice under different names. Source ratings are on the left and
**Your rating** is on the right; tap the value or the **Rate**/**Edit** button to
open the slider. Rating an untracked title adds a statusless rating-only entry,
so it does not appear as “In progress” in History. The title bar stays out of the way
until the title block scrolls past, then shows a compact title; the back button
is always available. A trailer button is not shown because Floppy's detail
payload does not include trailer data.

## Screenshots

| Shows | Movies | Statistics |
| --- | --- | --- |
| ![Shows](docs/screenshots/shows.jpg) | ![Movies](docs/screenshots/movies.jpg) | ![Statistics](docs/screenshots/statistics.jpg) |

| Details | Settings |
| --- | --- |
| ![Details](docs/screenshots/details.jpg) | ![Settings](docs/screenshots/settings.jpg) |

## Tech Stack

- Kotlin + Jetpack Compose (Material 3)
- Hilt (DI), Navigation Compose
- Retrofit + OkHttp + Moshi
- Room (offline cache)
- Coil (images)
- WorkManager (reminders)
- EncryptedSharedPreferences (secure token storage)

## Requirements

- Android Studio (latest stable)
- Android SDK (compileSdk 35)
- Min SDK 26+
- A running Floppy instance and an App token (see below). The app-token API
  used here was last checked against **Floppy v26.12.5**.

## API token permissions

The app talks to Floppy's REST API, so the token needs a few scopes. Create one
under **Floppy → Settings → Integrations → App tokens**, and tick exactly these:

| Scope | What the app uses it for |
| --- | --- |
| `catalog:read` | Search, the Discover rows, person filmographies, and studio profiles |
| `lists:read` | Your Floppy lists, the titles in them, and their sharing details |
| `lists:write` | Creating, editing and deleting lists, adding or removing titles, and managing collaborators/viewers |
| `statistics:read` | The Statistics tab |
| `user:read` | Reading Floppy's *anime library mode*, which decides whether the app shows an Anime tab |
| `watchlist:read` | The library: the Shows/Movies/Anime tabs, tracked-media lists, details, seasons and episodes, history, and the calendar behind the Upcoming tab |
| `watchlist:write` | Tracking and untracking a title, marking an episode watched or unwatched, and rating |

Floppy's default **Tracking** preset only covers `watchlist:read/write` and
`catalog:read`. The other four have to be ticked as well, or the matching part
of the app stays empty - no lists to browse or edit, no statistics, and the Anime
tab may not match Floppy's setting.

Two things to know:

- A missing scope shows up as **HTTP 403**, not as a connection error.
  **Settings → Permissions & Diagnostics** probes every route the app uses and
  prints the scope it needs, so a 403 there points at the scope to add.
- `user:read` is the one that is easy to forget. Without it the app cannot see
  whether your anime live in the TV or in the Anime library, and it falls back to
  what it last knew.

The token is sent as `Authorization: Bearer <token>` and `X-API-Key: <token>`, and
is stored in EncryptedSharedPreferences on the device.

## Getting Started

1. Open the project in Android Studio and sync Gradle.
2. Build & run on an emulator or device.
3. Enter your Floppy base URL and API token in **Settings → Login**.
4. Save & test the connection.
5. If something is empty, open **Settings → Permissions & Diagnostics** and look
   for a 403 - it names the scope the token is missing.

## Build

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

## Releases

Pushing a tag starting with `v` (e.g. `v0.3.0`) triggers the GitHub Actions release
workflow, which builds the release APK and attaches it to a GitHub Release.
Bump `versionName` and `versionCode` in the release commit before tagging: the
tag supplies the name and the committed version code is kept.

### Release signing

The APK must be signed with a **stable key**: Android only accepts an update
when it carries the same certificate as the installed app, so a key that
changes per release makes every new version uninstallable over the old one
("App not installed as package conflicts with an existing package").

The release key lives outside the repository, in the repository secrets:

| Secret | Value |
| --- | --- |
| `RELEASE_STORE_BASE64` | `base64 -w0 release.jks` |
| `RELEASE_STORE_PASSWORD` | The keystore password |
| `RELEASE_KEY_ALIAS` | The key alias, e.g. `disketarr` |
| `RELEASE_KEY_PASSWORD` | The key password |

Without them the workflow falls back to the *debug* key of the runner, which
changes whenever the runner image is refreshed - so the first release with a
real key needs a one-time uninstall on every device.

To build a signed release locally, put the same values in a git-ignored
`keystore.properties` and in the environment (`RELEASE_STORE_FILE`,
`RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`).

**Keep `release.jks` and its passwords somewhere safe** (a password manager):
without them the app can never be updated in place again.

## Project Structure

- `app/src/main/java/io/github/catadoxy/disketarr/ui` — screens, navigation, theme
- `app/src/main/java/io/github/catadoxy/disketarr/viewmodel` — ViewModels and UI state
- `app/src/main/java/io/github/catadoxy/disketarr/data` — models, API client, cache, settings
- `app/src/main/java/io/github/catadoxy/disketarr/di` — Hilt modules
- `app/src/main/java/io/github/catadoxy/disketarr/workers` — WorkManager tasks
- `app/src/test/java/...` — unit tests

## Notes

- Cleartext HTTP is enabled for self-hosted instances without TLS (see `network_security_config.xml`).
- Self-signed HTTPS is supported: the app trusts user-installed CAs, so install the server's CA on the device (Settings → Security → Encryption & credentials → Install a certificate → CA certificate) before connecting.
- Base URLs without a scheme default to `http://` for LAN/loopback addresses and `https://` otherwise.
- If an external auth layer (Authelia/SSO) fronts Floppy, ensure `/api/v1/*` is reachable by mobile clients.
- Settings includes saved server profiles, bottom-bar visibility and order, reminder lead time, and a permissions/diagnostics probe.
- Floppy files a tracked title in one *library* (`tv`, `anime`, `movie` or `season`), and the same title can be in more than one of them. The app addresses a title by its library, so a title tracked in the TV library shows up in the Shows tab and the same title in the Anime library in the Anime tab. Which library the anime belong to is Floppy's `anime_library_mode` setting, and the app follows it.
- The app asks Floppy for a library rather than filtering the answer: `media_type=tv` is the TV library, `media_type=anime` the Anime one. The anime move between the two when the mode changes, and a title's own library field does not follow, so the list - not the field - is what says where a title belongs. The cached pages are keyed by the mode and dropped when it changes.
- The widget's *Shows* list reads the TV library, the Anime library or both - the **Source** setting, offered only when Floppy has an Anime library of its own. Its sort can run in either direction. A show whose aired episodes are all watched is left out while more are still to come. A refresh that cannot reach Floppy keeps the last list that loaded, so the widget does not blank out. Marking an episode watched from the widget keeps the row in place showing "Marking watched...", queues the write, and switches the row to the next episode when Floppy confirms. With no active network the widget says "No network connection" and leaves the row unchanged.

## Disclaimer

This is a **personal project**, written for my own use and shared as-is. It is
**not affiliated with, endorsed by, sponsored by, or supported by the Floppy
project or its maintainers in any way**, and it is not an official Floppy
client. Any issues with this app belong here; issues with Floppy itself belong
to the Floppy project.

Floppy is a separate, self-hosted application. "Floppy" and any related names
or marks belong to their respective owners and are used here only to describe
what this app connects to.

## License

[GPL-3.0](LICENSE). The app is free software: you can redistribute it and/or
modify it under the terms of the GNU General Public License as published by the
Free Software Foundation, either version 3 of the License, or (at your option)
any later version.
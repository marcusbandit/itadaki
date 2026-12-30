# Itadaki

A personal fork of [Mihon](https://github.com/mihonapp/mihon). It installs next to Mihon as
`com.marcusrosado.itadaki` and updates itself from this repo's releases.

## What it changes

- The app has its own name and icon, so it can't be mistaken for an official Mihon build.
- The library opens on automatic sections built from reading status, ahead of the manual categories: Reading (Caught up,
  Behind), Plan to read, Completed, On hold (On hold, Hiatus) and Dropped. A linked tracker's status decides the
  section. For a series on no tracker, your own category does when it is named like a section, such as Reading or On
  Hold, and read progress otherwise. Those categories get no tab of their own. A finished series read to the end is
  Completed even while a tracker says reading, and the app sets those trackers to completed when tracking updates are
  on.
- A series in Reading whose source is on hiatus moves to On hold > Hiatus once you're caught up. Until then it stays in
  Behind, and it moves back when the source status changes again or a new chapter arrives. A series in Plan to read
  stays there until you start it.
- Mark as on hiatus, in a series' ⋮ menu or in the library's ⋮ after long-pressing covers, puts it in Hiatus
  whatever the source says, or once you're caught up if you're reading it. That ends when a new chapter arrives. Until
  then its page says On hiatus in the status line. Remove from hiatus keeps a series you're caught up with out until its
  source status changes. Every library update checks Hiatus entries and the ones you marked, whatever the restrictions
  and category settings say. Backups keep which series are in Hiatus and which have left it.
- A series in Hiatus goes on hold on its trackers, from Reading or Plan to read, and gets its earlier status there back
  when it leaves, or leaves the library. A series you put on hold, dropped or completed yourself keeps that status, and
  picking a status for a tracker in the app takes the series out of Hiatus. With tracking updates off, only a hiatus you
  marked by hand goes to the trackers.
- Incognito mode shows one more section, Hidden. Series added to the library in incognito mode go there, and Hide and
  Unhide, in a series' ⋮ menu or after long-pressing covers in incognito mode, move existing ones. A hidden series is in
  no other section or category. Outside incognito mode it's also missing from search, Updates, History, Upcoming and the
  migration list, and it never shows in the widget or in library update notifications. Reading it saves its progress,
  but not its history, and doesn't update trackers. Its new chapters aren't downloaded automatically.
- Settings > Library > Library tabs orders the tabs. Every status and every category can go anywhere, such as a category
  before Reading, and the button on Reading and On hold swaps the two sections inside. It also picks the start tab, such
  as Reading > Behind, that the library opens on.
- The heart asks for a reading status first, above your own categories. The status goes to the series' trackers. A
  series on no tracker is looked up on the ones you're logged in to, and added there when exactly one result has its
  title. Otherwise the app keeps the status itself until you link a tracker, which then gets it, or until you read on.
  Long-press the heart to change it later. Series added in incognito mode go to Hidden and get no status.
- An extension with its Incognito mode switch on only shows in incognito mode. Outside it, the extension and its sources
  are missing from Browse, the extension list, global search, migration and extension updates, and what you read from
  them is missing from History and the card above the library's covers. A second switch, shown in incognito mode, hides
  an extension without that.
- While a series has downloads, the download menu on its page starts with an entry that deletes them all, queued ones
  included.
- A line in a series' chapter list marks how far its tracker says you've read, whichever scanlator's chapters are shown.
  The flag at the top scrolls to it.
- A series' page takes its colours from its cover, which shows whole at the top, beside the title, on a blurred copy
  of itself. The large button goes on with the next chapter, or says when one is expected once you've read them all.
  Read chapters at the old end of the list fold into one row, unless a filter is on.
- A chapter that several scanlators released has one row on its series' page. It shows one version: one you're halfway
  through or have read, then a downloaded one, then the scanlator you've picked most often in that series. The number
  beside it unfolds the others, each of which opens, downloads and selects on its own. Selecting the chapter row selects
  every version. A chapter is read once any version is, and marking it read or unread marks them all. Chapter counts,
  unread badges, the library's sections, Continue reading, Updates, the updates widget, new chapter notifications,
  downloads, duplicates, migrations and what trackers are sent count each chapter once, and the reader goes on to the
  next chapter in the same scanlator's version where there is one. In the reader, a bookmark is shown and set for all
  of a chapter's versions, and deleting after reading deletes them all. Entries
  with the same number by one scanlator, or without one, stay apart, and so do two with chapters of lower and higher
  numbers between them in the source's list, since a new season can start its numbers again. Filters, downloads and
  the library's start button go by every version: a chapter is downloaded or bookmarked when any version is, and shows
  the version that passes the filter. In Updates, a chapter shows the download of whichever version has one, or its
  place in the queue. A new version of a chapter you had brings nothing new, so it doesn't notify, end
  a hiatus or move the next update check.
- A card above the library's covers goes on with the series you last read, while it has something left to read. It
  scrolls away with the covers, and makes way as soon as you search.
- The library's search answers every letter at once, and the covers move straight to their new places. Search globally
  comes after the results. An empty search in the library, History or Browse ends when you tap elsewhere, close the
  keyboard or leave the tab.
- The library's own sort, Up next, starts with the series you read last, unless you're caught up on it. The others you
  have chapters left of follow by how much of them you've read, how few are left and how long you've left them alone.
  Waiting for a chapter or a hiatus doesn't count as leaving it alone. Seeing less than a quarter of a chapter doesn't
  count as reading.
- Updates come in one card per day, with a series' new chapters in one row. The arrow lists them one by one. What you've
  read folds into one row at the end of its day, unless a filter is on. History has the same cards.
- On phones the tab bar floats over the page, as wide as the screen, and taps that just miss it do nothing.
- On an unfolded phone or a tablet the tab bar stands upright in the bottom left corner. Each tab's buttons, such as
  refresh, stand in the corner above it, and search in a tall button between them, under your thumb. Its field stands at
  the top of the page. In the library, Caught up and Behind follow the Reading chip in the same row, and the continue
  reading card has the top right to itself.
- Every section and category of the library has its own sort, filters and display. Their settings open on Sort, from
  their button or by tapping Library again. Display draws the layouts, sets the columns, shows on a cover what the badges
  look like, and turns the continue reading card off for the whole library. Lists of covers in Browse have as many
  columns as All.
- On an unfolded phone the library's settings are a card over the right half of the covers, which show every change at
  once. Sort, Filter and Display are each synced with the folded phone, or have their own choices for the unfolded one.
  Phones that don't unfold don't have that button.
- A series' page opens at once with the cover and title you tapped, and the rest fills in as it loads. A screen that is
  leaving lets taps through to the one below, so you can open the next series right away.
- Covers show their titles below them unless you pick another display mode, in the library and in sources.
- Browse has the library's look: chips for its tabs and listings, and sources, extensions and the migration list in
  cards grouped by language or state. An extension's button shows its install progress and cancels it, an update is
  one tap, and an extension that doesn't load is tinted, with Trust on its button when it's untrusted.
- Global search lists the sources with titles first, marks the ones still searching, and has Retry on the ones that
  failed. Sources without titles go to the end, one line each.
- Pull to reload and loading screens show Material's shape-changing spinner. When you pull, it grows below the bar at
  the top, in the page's colours.
- Short waits show that same spinner everywhere, and progress is a wavy ring or bar. The storage meter stays a plain bar,
  since it measures space. The theme picker and the backup buttons are connected buttons.
- While series move to another source, a card shows the one being moved, its old and new source, and how many are done.
- The sun in the reader's bottom bar opens the brightness, which stays closed until then and closes with the menu. The
  slider runs from 0 to 100, and its darkest fifth dims the page below the screen's lowest light. The switch goes
  between your own brightness and the phone's, and keeps your number for next time. Moving the slider turns your own
  brightness on.
- The reader's settings are one page. This series sets its reading mode and rotation, with Default to go back to the
  app's choice once it has its own. Rotation is free, portrait or landscape, and Lock keeps portrait or landscape from
  turning with the phone. A series set to upside-down portrait keeps it until you pick something else. All series has
  the tap zones, drawn as they work in the open reading mode and turned as Invert tap zones turns them, the background,
  three switches, and the rest in Colors, Wide pages and zoom, and Page turning. While Colors is open, the page behind
  isn't dimmed and the bars hide, so you can judge the colors.
- Library updates run every 12 hours on any unmetered network by default, and skip only finished series.
- The library's update button checks the sections and categories you pick, whatever the restrictions say. Its arrow
  opens the list to pick them from. Caught up and Hiatus are picked to begin with.

## Updating from Mihon

Nothing comes from Mihon by itself. Now and then its changes are brought in by hand, all in one go, and tried out before
they reach `main`. The `mihon` branch holds one commit per import, each with Mihon's code as it was:

```bash
git fetch --no-tags https://github.com/mihonapp/mihon.git main
new=$(git commit-tree "FETCH_HEAD^{tree}" -p mihon -m "Import Mihon at $(git rev-parse --short FETCH_HEAD)")
git branch -f mihon "$new"
git switch -c update-mihon main
git merge mihon
```

Fix the conflicts, run `./gradlew check` and try the app. Land it with a merge commit, never a squash or a rebase, or
the next import conflicts with this one again. Push `mihon` too. Mihon's workflows stay deleted.

New code lives under `mihon/bandit/` in `app` and `domain` and in the fork's resources, and Mihon's files carry only
small hooks into it. Mihon's composables for the series page's header and chapter rows, the library's tabs and display
settings, the reader's bottom bar and settings, the updates list and global search's result rows stay in place unused,
so its changes to them don't conflict.

## Releases

Every push to `main` is built, signed and published by `.github/workflows/bandit-release.yml` as
`v<Mihon version>-bandit.<n>`, which the in-app updater installs. Pull requests are built by
`.github/workflows/bandit-build.yml`.

## Setup

The release workflow needs:

| Name | Kind | What |
| --- | --- | --- |
| `BANDIT_SIGNING_KEY` | secret | Release keystore, base64 |
| `BANDIT_KEYSTORE_PASSWORD` | secret | Keystore password |
| `BANDIT_KEY_ALIAS` | secret | Key alias |
| `BANDIT_KEY_PASSWORD` | secret | Key password |
| `BANDIT_CERT_SHA256` | variable | SHA-256 of the signing certificate; releases signed with anything else are refused |

Every release must be signed with the same key, or updates stop installing over the app. Keep a copy of the keystore
somewhere safe outside the repo; GitHub can't hand a secret back.

## Testing tracking

Debug builds never reach AniList. They talk to `tools/demo-anilist`, a stand-in that runs on the computer the phone or
emulator is connected to:

```bash
python3 tools/demo-anilist/server.py
adb reverse tcp:8961 tcp:8961
```

Log in to AniList in the app as usual. `--backup` fills the list from an app backup instead of the invented one, and
`--state` keeps it in a file. The top of the script says how to change it from outside the app.

## Exporting over adb

With the phone connected to a computer, these copy the library to it, with the app closed and nothing left on the
phone:

```bash
adb exec-out content read --uri content://com.marcusrosado.itadaki.export/library.tachibk > library.tachibk
adb exec-out content read --uri content://com.marcusrosado.itadaki.export/library.json > library.json
```

The first is a backup that Itadaki and Mihon can restore. The second holds the same in JSON, with each series' Hiatus,
past hiatuses, Hidden and picked status under `itadaki`, and every time you had a chapter open, with the pages you saw,
under `sittings`. That list starts with the version that brought it, leaves out incognito mode and hidden series, and
loses what you delete from History. Backups leave it out. Neither file holds tracker logins, other private settings or
source settings, where extensions keep their logins, so trackers need logging in to again after a restore. Only adb can
read them, not other apps on the phone. Debug builds answer at `com.marcusrosado.itadaki.dev.export`.

## Moving from Mihon Bandit

Mihon Bandit (`app.mihon.bandit`) is a separate app. Android installs Itadaki next to it, with an empty library. To
move:

1. In Mihon Bandit, write down the series you marked as on hiatus yourself, since its backups leave them out. Then
   create a backup in More > Data and storage, with sensitive settings included to stay logged in to trackers.
2. In Itadaki, pick the same storage folder, which keeps the downloads, and restore the backup.
3. Install or trust your extensions again.
4. Mark those series as on hiatus again. Until you do, their trackers go back to the status from before the hiatus.
5. Uninstall Mihon Bandit once your library looks right. Do it before logging in to a tracker, or the login can end up in
   the old app.

## Known limits

- Tracker logins use Mihon's redirect links, so with Mihon installed too, Android asks which app should finish the
  login. Pick Itadaki.
- Pictures saved since the app was renamed go to `Pictures/Itadaki`. Earlier ones stay in `Pictures/Mihon Bandit`.
- Release builds keep upstream's version code, since upstream's data migrations are keyed on it, and only the
  version name carries the fork's release number. Android installs an update with an equal version code.
- Outside incognito mode, a hidden series still says it's in the library when you find it in its source, counts in
  Statistics, can turn up as a duplicate when you add a similar title, and shows in the download queue and its
  notifications while one of its chapters downloads.
- Hiding an extension doesn't hide the series you added from it; hide those themselves.
- Versions of a chapter go together only when their numbers match, and their volumes and languages where both say. When
  one scanlator has a number twice and another has it once, that one goes with the nearer of the two in the source's
  list. When a new season by another scanlator starts its numbers again, its first chapter can't be told from a late
  version of the old season's first chapter, so it goes with that one: it arrives read if that one was, and without a
  notification.
- A finished series whose every chapter you had read in some version, but not in every version, before chapters were
  counted once is completed on its trackers only after you read in it again, so the update itself changes no tracker.
- AniList allows few requests a minute, and going on hold takes two, so a library with many series in Hiatus needs a few
  minutes the first time. Anything that fails is tried again when the library opens or updates.
- The heart asks only while Settings > Library > Default category is Always ask. With a default category set, it adds
  the series there without asking.
- The fork's strings live in `app/src/main/res/values/strings_bandit.xml` rather than the i18n module, and its
  changes are listed here and in release notes rather than in `CHANGELOG.md`, so imports from Mihon don't conflict
  there.

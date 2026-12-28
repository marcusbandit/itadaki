<img src="assets/itadaki.svg" alt="" width="96">

# Itadaki

A manga reader for Android, and an unofficial fork of [Mihon](https://github.com/mihonapp/mihon). It isn't affiliated
with or endorsed by the Mihon project.

<p>
  <img src="assets/screen-library.webp" alt="Library screen with reading sections and a continue card" width="31%">
  <img src="assets/screen-series.webp" alt="Series page with chapter list and tracker progress line" width="31%">
  <img src="assets/screen-updates.webp" alt="Updates screen grouped by day with read entries folded" width="31%">
</p>

## What is different

- Linked trackers sort the library into Reading, Plan to read, Completed, On hold and Dropped, with matching categories
  or read progress as fallbacks.
- Releases of the same chapter by different scanlators merge into one row and count once in badges, updates,
  notifications and trackers, and the reader stays with the same scanlator when it can.
- Series on hiatus move out of Reading into Hiatus once you're caught up and still get library updates. They return when
  a new chapter arrives or the source status changes, and you can mark a series on hiatus by hand too. With tracking
  updates on, they also go on hold on your trackers.
- Incognito mode adds a Hidden section. Outside incognito mode its series are missing from the library, search, Updates
  and History, and reading them saves progress without history or tracker updates. You can restrict extensions to
  incognito mode too.
- Adding a series asks for a reading status first, unless you have set a default category. If one result on your
  logged-in trackers has the exact title, the series is linked to it.
- Press and hold the library update button to pick which sections and categories to check, whatever the update
  restrictions say. Caught up and Hiatus are picked by default.
- Global search lists sources with matches first, marks ones still searching and puts Retry on failed ones.

See [FORK.md](../FORK.md) for the full list of changes.

## Install

Get the APK from [Releases](https://github.com/marcusbandit/itadaki/releases). It installs next to Mihon and updates
itself. It comes with no sources and hosts no content.

Report problems in [an issue here](https://github.com/marcusbandit/itadaki/issues/new), not with Mihon.

The maintainer directs the product and design, and the code is written with Claude.

## License

[Apache License 2.0](../LICENSE), the same as Mihon.

Copyright © 2015 Javier Tomás\
Copyright © 2024 Mihon Open Source Project

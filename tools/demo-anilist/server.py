#!/usr/bin/env python3
"""A stand-in for AniList that debug builds talk to, so testing never touches a real list.

    python3 tools/demo-anilist/server.py
    python3 tools/demo-anilist/server.py --backup ~/library.tachibk --state ~/demo-anilist.json

The first starts with the invented list next to this file. The second takes the AniList entries out
of an app backup, and keeps changes in the state file, which later runs go on from. Both
hold a real library, so keep them outside the repo.

Then, with a device or an emulator connected:

    adb reverse tcp:8961 tcp:8961

Log in to AniList in the app's settings as usual, or from the computer:

    adb shell am start -a android.intent.action.VIEW \\
        -n com.marcusrosado.itadaki.dev/eu.kanade.tachiyomi.ui.setting.track.TrackLoginActivity \\
        -d "'mihon://anilist-auth#access_token=demo'"

GET /list returns every series it knows, with a null status for those not on the list. POST /list merges a JSON object of the same shape into it, to stand in for
changes made on AniList itself. Every request the app makes is printed.
"""

import argparse
import gzip
import json
import struct
import threading
import zlib
from datetime import datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ANILIST = 2
STATUSES = {1: "CURRENT", 2: "COMPLETED", 3: "PAUSED", 4: "DROPPED", 5: "PLANNING", 6: "REPEATING"}
# Names the debug build, as an installed release takes mihon:// links too and would try this login on AniList
LOGIN = "intent://anilist-auth?access_token=demo#Intent;scheme=mihon;package=com.marcusrosado.itadaki.dev;end"
NO_DATE = {"year": None, "month": None, "day": None}


def protobuf_fields(data):
    position = 0

    def varint():
        nonlocal position
        result = shift = 0
        while True:
            byte = data[position]
            position += 1
            result |= (byte & 127) << shift
            shift += 7
            if byte < 128:
                return result

    while position < len(data):
        key = varint()
        field, wire_type = key >> 3, key & 7
        if wire_type == 0:
            yield field, varint()
            continue
        size = {1: 8, 5: 4}.get(wire_type) or varint()
        yield field, data[position:position + size]
        position += size


def fuzzy_date(millis):
    if not millis:
        return NO_DATE
    date = datetime.fromtimestamp(millis / 1000)
    return {"year": date.year, "month": date.month, "day": date.day}


def list_from_backup(path):
    # Field numbers are the ones in BackupManga and BackupTracking
    entries = {}
    for field, manga in protobuf_fields(gzip.open(path).read()):
        if field != 1:
            continue
        for manga_field, tracking in protobuf_fields(manga):
            if manga_field != 18:
                continue
            track = dict(protobuf_fields(tracking))
            media_id = track.get(100) or track.get(3)
            if track.get(1) != ANILIST or not media_id:
                continue
            entries[str(media_id)] = {
                "library_id": track.get(2) or media_id,
                "title": track.get(5, b"").decode(),
                "status": STATUSES.get(track.get(9), "CURRENT"),
                "progress": int(struct.unpack("<f", track[6])[0]) if 6 in track else 0,
                "chapters": track.get(7) or None,
                "score": struct.unpack("<f", track[8])[0] if 8 in track else 0,
                "private": bool(track.get(12)),
                "startedAt": fuzzy_date(track.get(10)),
                "completedAt": fuzzy_date(track.get(11)),
            }
    return entries


class DemoList:
    def __init__(self, entries, state):
        self.entries = entries
        self.state = state
        self.lock = threading.Lock()

    def save(self):
        if self.state:
            self.state.write_text(json.dumps(self.entries, indent=1, ensure_ascii=False))

    def know(self, media_id, title):
        return self.entries.setdefault(
            str(media_id),
            {"library_id": int(media_id), "title": title, "status": None, "progress": 0},
        )

    def on_list(self, library_id):
        return next((e for e in self.entries.values() if e["status"] and e["library_id"] == library_id), None)

    def media(self, media_id, entry):
        return {
            "__typename": "Media",
            "id": int(media_id),
            "staff": None,
            "title": {"userPreferred": entry["title"]},
            "coverImage": {"large": ""},
            "format": "MANGA",
            "countryOfOrigin": "JP",
            "status": "RELEASING",
            "chapters": entry.get("chapters"),
            "description": "",
            "startDate": {"year": 2020, "month": 1, "day": 1},
            "averageScore": 70,
        }

    def answer(self, operation, variables):
        return getattr(self, operation)(**variables)

    def AniListGetCurrentUser(self):
        return {"Viewer": {"id": 1, "name": "demo", "mediaListOptions": {"scoreFormat": "POINT_10"}}}

    def AniListGetLibManga(self, manga_id, user_id):
        entry = self.entries.get(str(manga_id))
        if not entry or not entry["status"]:
            return {"Page": {"mediaList": []}}
        item = {
            "id": entry["library_id"],
            "status": entry["status"],
            "scoreRaw": entry.get("score", 0),
            "progress": entry["progress"],
            "private": entry.get("private", False),
            "startedAt": entry.get("startedAt", NO_DATE),
            "completedAt": entry.get("completedAt", NO_DATE),
            "media": self.media(manga_id, entry),
        }
        return {"Page": {"mediaList": [item]}}

    def AniListGetMangaDetails(self, manga_id):
        entry = self.entries.get(str(manga_id))
        return {"Page": {"media": [self.media(manga_id, entry)] if entry else []}}

    def AniListSearchManga(self, search):
        wanted = search.strip().lower()
        found = [
            self.media(media_id, entry)
            for media_id, entry in self.entries.items()
            if wanted in entry["title"].lower()
        ]
        # Any other title exists too, so every series can be put on the list
        if not any(media["title"]["userPreferred"].lower() == wanted for media in found):
            media_id = 900_000_000 + zlib.crc32(wanted.encode()) % 100_000_000
            found.append(self.media(media_id, self.know(media_id, search.strip())))
            self.save()
        return {"Page": {"media": found}}

    def AniListAddManga(self, manga_id, progress, status, private):
        entry = self.know(manga_id, f"Series {manga_id}")
        entry.update(progress=progress, status=status, private=private)
        self.save()
        return {"SaveMediaListEntry": {"id": entry["library_id"]}}

    def AniListUpdateManga(self, library_id, progress, status, private, score, startedAt, completedAt):
        entry = self.on_list(library_id)
        if not entry:
            return None
        entry.update(
            progress=progress,
            status=status,
            private=private,
            score=score,
            startedAt={**NO_DATE, **startedAt},
            completedAt={**NO_DATE, **completedAt},
        )
        self.save()
        return {"SaveMediaListEntry": {"id": library_id}}

    def AniListDeleteManga(self, library_id):
        entry = self.on_list(library_id)
        if entry:
            entry.update(status=None, progress=0, score=0, private=False, startedAt=NO_DATE, completedAt=NO_DATE)
            self.save()
        return {"DeleteMediaListEntry": {"deleted": entry is not None}}


def handler(demo):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def reply(self, body, code=200):
            data = json.dumps(body, ensure_ascii=False).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def page(self, body):
            data = body.encode()
            self.send_response(200)
            self.send_header("Content-Type", "text/html")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self):
            if self.path.startswith("/login"):
                self.page(f'<a href="{LOGIN}" style="font: 48px sans-serif">Log in</a>')
            else:
                with demo.lock:
                    self.reply(demo.entries)

        def do_POST(self):
            request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            with demo.lock:
                if self.path == "/list":
                    for media_id, change in request.items():
                        entry = demo.know(media_id, f"Series {media_id}")
                        entry.update({"status": entry["status"] or "CURRENT", **change})
                    demo.save()
                    return self.reply(demo.entries)
                operation, variables = request["operationName"], request.get("variables") or {}
                print(operation, json.dumps(variables, ensure_ascii=False), flush=True)
                data = demo.answer(operation, variables)
            if data is None:
                self.reply({"data": None, "errors": [{"message": "Not Found.", "status": 404}]}, 404)
            else:
                self.reply({"data": data})

    return Handler


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--backup", type=Path, help="take the list from this app backup")
    parser.add_argument("--state", type=Path, help="keep the list in this file")
    parser.add_argument("--port", type=int, default=8961)
    options = parser.parse_args()

    if options.state and options.state.exists():
        entries = json.loads(options.state.read_text())
    elif options.backup:
        entries = list_from_backup(options.backup)
    else:
        entries = json.loads(Path(__file__).with_name("list.json").read_text())

    demo = DemoList(entries, options.state)
    demo.save()
    print(f"{len(entries)} series on http://localhost:{options.port}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", options.port), handler(demo)).serve_forever()


if __name__ == "__main__":
    main()

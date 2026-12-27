#!/usr/bin/env python3
"""End-to-end check of hubplus-helper against throwaway state and a fake RyoTunes."""
import contextlib
import hashlib
import http.client
import importlib.machinery
import importlib.util
import json
import os
import pathlib
import shutil
import socket
import ssl
import subprocess
import tempfile
import threading
import time
import unittest

HERE = pathlib.Path(__file__).parent
TOKEN = "t" * 43


class Stop:
    """Popen waits for its process on exit, so a failed check would otherwise hang."""
    def __init__(self, process):
        self.process = process

    def close(self):
        self.process.kill()


class HelperTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.dir = tempfile.TemporaryDirectory()
        root = cls.root = pathlib.Path(cls.dir.name)
        for path in ("mobile", "bin", "run/ryotunes", "config/ryoku/profile", "cache/ryogami/wallpaper/t",
                     "data/ryoku/card-studio/projects/abcd/assets", "data/ryoku/cards", "walls"):
            (root / path).mkdir(parents=True)
        subprocess.run(["openssl", "req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:prime256v1", "-nodes",
                        "-subj", "/CN=t", "-days", "2", "-keyout", root / "k", "-out", root / "c"],
                       check=True, capture_output=True)
        (root / "mobile/identity.pem").write_text((root / "c").read_text() + (root / "k").read_text())
        cls.share()
        # Nothing here may reach the real power commands: every one of them is replaced.
        cls.tool("ryoku-shell", f'case "$1" in lock) cat {root}/lock;; sleep-ready) exit $(cat {root}/guard);; '
                                f'*) echo "ryoku-shell $*" >> {root}/power;; esac')
        cls.tool("systemctl", f'echo "systemctl $*" >> {root}/power; case "$*" in *" stop "*) rm -f {root}/timer;; esac')
        cls.tool("systemd-run", f'echo "systemd-run $*" >> {root}/power; '
                                f"awk '{{print int(($1 + 2700) * 1000000)}}' /proc/uptime > {root}/timer")
        cls.tool("busctl", f'[ -f {root}/timer ] && echo "t $(cat {root}/timer)" || echo "t 18446744073709551615"')
        cls.tool("notify-send", "true")
        (root / "guard").write_text("0")
        for name in ("systemctl", "systemd-run", "busctl", "ryoku-shell", "notify-send"):
            assert shutil.which(name, path=f"{root}/bin") == str(root / "bin" / name)
        cls.tool("ryogami", f'printf "%s\\n" "$@" > {root}/applied; echo ok')
        (root / "lock").write_text("unlocked\n")
        cls.walls("one.webp", "two.mp4")
        (root / "config/ryoku/profile.json").write_text("{}")
        (root / "data/ryoku/card-studio/worn.json").write_text('{"project":"abcd"}')
        (root / "data/ryoku/card-studio/projects/abcd/project.json").write_text("{}")
        cls.calls = []
        cls.fake = socket.socket(socket.AF_UNIX)
        cls.fake.bind(str(root / "run/ryotunes/ryotunesd.sock"))
        cls.fake.listen()
        threading.Thread(target=cls.serve_tunes, daemon=True).start()
        cls.asked = []
        cls.getter = socket.socket(socket.AF_UNIX)
        cls.getter.bind(str(root / "run/ryoget.sock"))
        cls.getter.listen()
        threading.Thread(target=cls.serve_ryoget, daemon=True).start()
        with socket.create_server(("127.0.0.1", 0)) as probe:
            cls.port = probe.getsockname()[1]
        env = {**os.environ, "RYOKU_MOBILE_STATE_DIR": str(root / "mobile"), "XDG_CONFIG_HOME": str(root / "config"),
               "XDG_CACHE_HOME": str(root / "cache"), "XDG_DATA_HOME": str(root / "data"),
               "XDG_RUNTIME_DIR": str(root / "run"), "PATH": f"{root}/bin:{os.environ['PATH']}",
               # No public search in tests, which also covers falling back to RyoTunes.
               "https_proxy": "http://127.0.0.1:9"}
        cls.proc = subprocess.Popen([HERE / "hubplus-helper", "--port", str(cls.port)], env=env)
        time.sleep(.7)

    @classmethod
    def tearDownClass(cls):
        cls.proc.terminate()
        cls.proc.wait()
        cls.fake.close()
        cls.getter.close()
        cls.dir.cleanup()

    @classmethod
    def tool(cls, name, script):
        path = cls.root / "bin" / name
        path.write_text("#!/bin/sh\n" + script + "\n")
        path.chmod(0o755)

    @classmethod
    def share(cls, **off):
        state = {"keys": {"a" * 32: hashlib.sha256(TOKEN.encode()).hexdigest()},
                 "controls": True, "preview": True, "music": True, "binder": True, "downloads": True, **off}
        (cls.root / "mobile/state.json").write_text(json.dumps(state))

    @classmethod
    def walls(cls, *names):
        index = {}
        for name in names:
            (cls.root / "walls" / name).write_bytes(b"x")
            (cls.root / "cache/ryogami/wallpaper/t" / name).write_bytes(b"RIFF" + name.encode())
            index[name] = {"name": name, "type": "video" if name.endswith("mp4") else "static",
                           "path": str(cls.root / "walls" / name),
                           "thumb_sm": str(cls.root / "cache/ryogami/wallpaper/t" / name)}
        (cls.root / "cache/ryogami/wallpaper/index.json").write_text(json.dumps(index))
        (cls.root / "cache/ryogami/outputs.json").write_text(json.dumps({"*": {"path": str(cls.root / "walls/two.mp4")}}))

    @classmethod
    def serve_tunes(cls):
        while True:
            try:
                link, _ = cls.fake.accept()
            except OSError:
                return
            with link, link.makefile("rb") as lines:
                request = json.loads(lines.readline())
                cls.calls.append((request["method"], request["params"]))
                rows = [{"video_id": "a" * 11, "title": "Song", "artists": "Band", "duration": "1:02:03",
                         "thumbnail": "https://evil.example/x"}, {"video_id": "LOCAL:/etc/passwd", "title": "no"}]
                result = {"search_page": {"items": rows, "continuation": "tok"},
                          "get_queue": {"items": rows, "currentIndex": 0}}.get(request["method"])
                link.sendall(json.dumps({"id": 1, "result": result}).encode() + b"\n")

    FORMATS = [("9", "video", "720p60", 300), ("315", "video", "2160p60", 900), ("401", "video", "2160p60", 500),
               ("400", "video", "1440p", 0), ("140", "audio", "129 kbps", 10), ("251", "audio", "128 kbps", 9)]

    @classmethod
    def serve_ryoget(cls):
        while True:
            try:
                link, _ = cls.getter.accept()
            except OSError:
                return
            with link, link.makefile("rb") as lines:
                request = json.loads(lines.readline())
                cls.asked.append((request["method"], request["params"]))
                link.sendall(b'{"event":"stats","data":{}}\n')
                if "private" in request["params"].get("url", ""):
                    link.sendall(b'{"id":1,"error":{"code":"private","message":"This video is private."}}\n')
                    continue
                result = {"resolve": {"title": "Clip", "author": "Me", "duration": 61.5, "formats": [
                              {"id": i, "kind": k, "label": l, "size": s, "ext": "m4a"} for i, k, l, s in cls.FORMATS]},
                          "settings.get": {"videoQuality": "1440"}, "add": {"id": "job1"}}[request["method"]]
                link.sendall(json.dumps({"id": 1, "result": result}).encode() + b"\n")

    def ask(self, path, body=None, token=TOKEN, headers=None):
        link = http.client.HTTPSConnection("127.0.0.1", self.port, context=ssl._create_unverified_context(), timeout=10)
        link.request("POST" if body is not None else "GET", "/v1/" + path,
                     None if body is None else json.dumps(body), {"Authorization": "Bearer " + token, **(headers or {})})
        reply = link.getresponse()
        return reply.status, json.loads(reply.read())

    def test_access(self):
        self.assertEqual(401, self.ask("wallpapers", token="u" * 43)[0])
        self.assertEqual(401, self.ask("wallpapers", token="")[0])
        self.assertEqual(403, self.ask("wallpapers", headers={"Origin": "https://x"})[0])
        self.assertEqual(404, self.ask("../../etc/passwd")[0])
        for path, switch in (("wallpapers", "controls"), ("card", "binder"), ("music/queue", "music")):
            self.share(**{switch: False})
            self.assertEqual(403, self.ask(path)[0])
        self.share()
        (self.root / "lock").write_text("locked\n")
        self.assertEqual(403, self.ask("wallpapers")[0])
        (self.root / "lock").write_text("unlocked\n")

    def test_wallpapers(self):
        code, first = self.ask("wallpapers")
        self.assertEqual(200, code)
        live = {row["name"]: row["live"] for row in first["items"]}
        self.assertEqual({"one": False, "two": True}, live)
        ids = {row["name"]: row["id"] for row in first["items"]}
        self.assertEqual(ids["two"], first["current"])
        self.assertNotIn("items", self.ask("wallpapers?have=" + first["revision"])[1])
        thumbs = self.ask("wallpapers/thumbs?ids=" + ",".join([*ids.values(), "nope"]))[1]["items"]
        self.assertEqual(set(ids.values()), set(thumbs))
        self.assertEqual(200, self.ask("wallpapers", {"id": ids["two"]})[0])
        self.assertEqual(["wallpaper", "set", str(self.root / "walls/two.mp4")],
                         (self.root / "applied").read_text().split("\n")[:3])
        self.assertEqual(404, self.ask("wallpapers", {"id": "/etc/passwd"})[0])
        self.walls("one.webp", "two.mp4", "three.webp")
        changed = self.ask("wallpapers?have=" + first["revision"])[1]
        self.assertEqual(3, len(changed["items"]))

    def test_card_changes_only_with_its_design(self):
        before = self.ask("card")[1]
        self.assertEqual(before, self.ask("card")[1])
        (self.root / "data/ryoku/card-studio/projects/abcd/project.json").write_text('{"name":"new"}')
        after = self.ask("card")[1]
        self.assertNotEqual(before["own"], after["own"])
        (self.root / "data/ryoku/cards/0123456789abcdef.png").write_bytes(b"x")
        final = self.ask("card")[1]
        self.assertEqual(after["own"], final["own"])
        self.assertEqual(["0123456789abcdef"], list(final["cards"]))

    def member(self, pid):
        time.sleep(.6)  # Readings closer together than this are shared.
        rows = [m for g in self.ask("system")[1]["groups"] for m in g["members"] if m["pid"] == pid]
        return rows[0] if rows else None

    def test_system_reading(self):
        code, data = self.ask("system")
        self.assertEqual(200, code)
        self.assertGreater(data["memory"]["total"], data["memory"]["used"])
        self.assertTrue(0 <= data["cpu"] <= 100)
        self.assertEqual(os.cpu_count(), len(data["cores"]))
        self.assertTrue({g["kind"] for g in data["groups"]} <= {"apps", "background", "system"})
        self.share(controls=False)
        self.assertEqual(403, self.ask("system")[0])
        self.assertEqual(403, self.ask("system/end", {"processes": [[1, 1]]})[0])
        self.share()

    def test_ending_a_process(self):
        with subprocess.Popen(["sleep", "300"]) as polite, contextlib.closing(Stop(polite)):
            row = self.member(polite.pid)
            self.assertEqual(200, self.ask("system/end", {"processes": [[polite.pid, row["start"] + 1]]})[0])
            self.assertIsNone(polite.poll(), "Another start time is another process")
            self.assertEqual((200, {"left": []}), self.ask("system/end", {"processes": [[polite.pid, row["start"]]]}))
            self.assertEqual(-15, polite.wait(2))
        with subprocess.Popen(["python3", "-c", "import signal,time; signal.signal(15, signal.SIG_IGN); print(1, flush=True); time.sleep(300)"],
                              stdout=subprocess.PIPE) as stubborn, contextlib.closing(Stop(stubborn)):
            stubborn.stdout.readline()
            target = [[stubborn.pid, self.member(stubborn.pid)["start"]]]
            self.assertEqual({"left": target}, self.ask("system/end", {"processes": target})[1])
            self.assertIsNone(stubborn.poll())
            self.assertEqual({"left": []}, self.ask("system/end", {"processes": target, "force": True})[1])
            self.assertEqual(-9, stubborn.wait(2))

    def test_the_desktop_is_guarded(self):
        start = int(pathlib.Path("/proc/1/stat").read_text().rpartition(") ")[2].split()[19])
        code, reply = self.ask("system/end", {"processes": [[1, start]], "force": True})
        self.assertEqual(409, code)
        self.assertIn("system", reply["error"])
        for body in ({}, {"processes": []}, {"processes": [["1", start]]}, {"processes": [[1]]}, {"processes": "all"}):
            self.assertEqual(400, self.ask("system/end", body)[0])

    def power(self, **body):
        (self.root / "power").write_text("")
        code, reply = self.ask("power", body)
        time.sleep(1.2)
        return code, reply, (self.root / "power").read_text().splitlines()

    def test_power_actions(self):
        self.assertEqual((200, ["ryoku-shell suspend"]), self.power(action="sleep")[::2])
        self.assertEqual((200, ["systemctl reboot"]), self.power(action="restart")[::2])
        self.assertEqual((200, ["systemctl poweroff"]), self.power(action="shutdown")[::2])
        (self.root / "guard").write_text("1")
        self.assertEqual((503, []), self.power(action="sleep")[::2])
        (self.root / "guard").write_text("0")
        self.assertEqual((400, []), self.power(action="halt")[::2])
        self.share(controls=False)
        self.assertEqual((403, []), self.power(action="shutdown")[::2])
        self.share()

    def test_shutdown_timer(self):
        self.assertEqual({"left": -1}, self.ask("power")[1])
        code, reply, ran = self.power(action="timer", minutes=45)
        self.assertEqual(200, code)
        self.assertAlmostEqual(2700, reply["left"], delta=3)
        self.assertIn("--on-active=45min", ran[-1])
        self.assertTrue(ran[-1].endswith("systemctl poweroff"))
        self.assertAlmostEqual(2699, self.ask("power")[1]["left"], delta=4)
        self.assertEqual({"left": -1}, self.power(action="cancel")[1])
        for minutes in (0, -5, 721, "45", 1.5, True, None):
            self.assertEqual((400, []), self.power(action="timer", minutes=minutes)[::2])

    def test_power_while_locked(self):
        (self.root / "lock").write_text("locked\n")
        try:
            for grant in (None, "yes", False):
                self.share(devices=[{"id": "a" * 32, "lockedControls": grant}, {"id": "b" * 32, "lockedControls": True}])
                self.assertEqual((403, []), self.power(action="shutdown")[::2])
            self.share(devices=[{"id": "a" * 32, "lockedControls": True}])
            self.assertEqual((200, ["systemctl poweroff"]), self.power(action="shutdown")[::2])
            self.assertEqual(403, self.ask("system")[0], "Only power works while locked")
        finally:
            (self.root / "lock").write_text("unlocked\n")
            self.share()

    LINK = "https://1.1.1.1/watch"  # An address, so the test needs no name lookup.

    def test_reading_a_link(self):
        code, found = self.ask("downloads/read", {"url": self.LINK})
        self.assertEqual((200, "Clip", 61), (code, found["title"], found["seconds"]))
        self.assertEqual([("best", "1440p", "", -1), ("video", "2160p60", "315", 910), ("video", "1440p", "400", -1),
                          ("video", "720p60", "9", 310), ("audio", "m4a", "", 10)],
                         [(c["kind"], c["label"], c["format"], c["size"]) for c in found["choices"]])
        code, reply = self.ask("downloads/read", {"url": self.LINK + "/private"})
        self.assertEqual((502, "This video is private."), (code, reply["error"]))
        count = len(self.asked)
        for link in ("http://1.1.1.1/x", "https://127.0.0.1/", "https://192.168.1.4/x", "https://100.64.0.1/", "https://[::1]/",
                     "https://[::ffff:10.0.0.1]/", "https://u:p@1.1.1.1/", "https://1.1.1.1:8443/", "https://localhost/",
                     "https://pc.local/", "file:///etc/passwd", "https://1.1.1.1/a b", "https://1.1.1.1:x/", "", None, 5):
            for path in ("downloads/read", "downloads"):
                self.assertEqual(400, self.ask(path, {"url": link, "kind": "audio"})[0], link)
        self.assertEqual(count, len(self.asked), "Refused links never reach Ryoget")

    def test_a_chosen_quality(self):
        self.assertEqual(200, self.ask("downloads", {"url": self.LINK, "kind": "video", "format": "315", "title": "Clip"})[0])
        self.assertEqual(("add", {"url": self.LINK, "mode": "auto", "title": "Clip", "format": "315"}), self.asked[-1])
        self.assertEqual(200, self.ask("downloads", {"url": self.LINK, "kind": "audio"})[0])
        self.assertEqual("audio", self.asked[-1][1]["mode"])
        for body in ({"kind": "video"}, {"kind": "audio", "format": "9"}, {"kind": "mute"}, {"kind": "video", "format": 9}, {}):
            self.assertEqual(400, self.ask("downloads", {"url": self.LINK, **body})[0])

    def test_downloads_need_their_switch(self):
        self.share(downloads=False)
        self.assertEqual(403, self.ask("downloads/read", {"url": self.LINK})[0])
        self.assertEqual(403, self.ask("downloads", {"url": self.LINK, "kind": "audio"})[0])
        self.share()

    def test_public_search_rows(self):
        loader = importlib.machinery.SourceFileLoader("helper", str(HERE / "hubplus-helper"))
        helper = importlib.util.module_from_spec(importlib.util.spec_from_loader("helper", loader))
        loader.exec_module(helper)

        def row(video, *columns):
            return {"musicResponsiveListItemRenderer": {
                "playlistItemData": {"videoId": video},
                "thumbnail": {"thumbnails": [{"url": "https://yt3.googleusercontent.com/s"}, {"url": "https://yt3.googleusercontent.com/b"}]},
                "flexColumns": [{"musicResponsiveListItemFlexColumnRenderer": {"text": {"runs": [{"text": t} for t in c]}}}
                                for c in columns]}}
        page = helper.public_songs({"x": [
            row("J7p4bzqLvCw", ["Blinding Lights"], ["The Weeknd", " \u2022 ", "After Hours", " \u2022 ", "3:22"], ["3.7B plays"]),
            row("J7p4bzqLvCw", ["Again"]), row("bad", ["No"]), row("b" * 11, ["Bare"]),
            {"nextContinuationData": {"continuation": "tok"}}]})
        self.assertEqual([("Blinding Lights", "The Weeknd", "3:22"), ("Bare", "", "")],
                         [(r["title"], r["artists"], r["duration"]) for r in page["items"]])
        self.assertTrue(page["items"][0]["thumbnail"].endswith("/b"))
        self.assertEqual("tok", page["continuation"])

    def test_music(self):
        page = self.ask("music/search?q=some%20song")[1]
        self.assertEqual([("a" * 11, "", 3723000)], [(r["id"], r["art"], r["durationMs"]) for r in page["items"]])
        self.assertEqual("tok", page["more"])
        self.assertEqual(("search_page", {"query": "some song"}), self.calls[-1])
        item = {"id": "a" * 11, "title": "Song", "artist": "Band", "durationMs": 65000}
        for action, method in (("play", "play"), ("next", "play_next"), ("queue", "add_to_queue"), ("download", "enqueue_download")):
            self.assertEqual(200, self.ask("music", {"action": action, **item})[0])
            self.assertEqual(method, self.calls[-1][0])
        self.assertEqual("a" * 11, self.calls[-1][1]["videoId"])
        self.assertEqual("1:05", self.calls[-2][1]["items"][0]["duration"])
        count = len(self.calls)
        self.assertEqual(400, self.ask("music", {"action": "play", "id": "LOCAL:/etc/passwd"})[0])
        self.assertEqual(400, self.ask("music", {"action": "quit", "id": "a" * 11})[0])
        self.assertEqual(400, self.ask("music", {"action": "jump", "index": -1})[0])
        self.assertEqual(count, len(self.calls))


if __name__ == "__main__":
    unittest.main()

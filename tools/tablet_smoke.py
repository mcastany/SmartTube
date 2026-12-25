"""Android 15 tablet regression checks. Run against one disposable English emulator.

Install SmartTube first and dismiss Android's first-use full-screen dialog.
The home and player cases require the data described in TABLET.md.
"""
import argparse
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

APP = "app.smarttube.fdroid"
ACTIVITY = APP + "/com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity"


def adb(*args):
    return subprocess.check_output(["adb", "-e", *map(str, args)], timeout=25)


def shell(*args):
    return adb("shell", *args).decode().strip()


def tree():
    path = "/data/local/tmp/smarttube-smoke.xml"
    if "dumped" not in shell("uiautomator", "dump", path):
        raise RuntimeError("Could not read the current screen")
    return list(ET.fromstring(adb("exec-out", "cat", path)).iter("node"))


def bounds(node):
    return tuple(map(int, re.findall(r"-?\d+", node.get("bounds"))))


def matches(nodes, label):
    return [n for n in nodes if label in (n.get("text"), n.get("content-desc"),
                                          n.get("resource-id").split("/")[-1])]


def wait(label, timeout=18):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        found = matches(tree(), label)
        if found:
            return found[0]
        time.sleep(.4)
    raise AssertionError(f"Missing {label}")


def tap(node):
    x, y, right, bottom = bounds(node)
    shell("input", "tap", (x + right) // 2, (y + bottom) // 2)
    time.sleep(.6)


def screenshot(name):
    data = adb("exec-out", "screencap", "-p")
    if not data.startswith(b"\x89PNG"):
        raise RuntimeError("Screenshot failed")
    (output / (name + ".png")).write_bytes(data)


def launch():
    shell("am", "force-stop", APP)
    shell("am", "start", "-W", "-n", ACTIVITY)
    time.sleep(2)


def compact():
    size = shell("wm", "size").split("Override size: ")
    font = shell("settings", "get", "system", "font_scale")
    try:
        shell("wm", "size", "1800x1040")
        shell("settings", "put", "system", "font_scale", "1.4")
        launch()
        tap(wait("Search"))
        tap(wait("lb_search_text_editor"))
        shell("input", "text", "android%stablet")
        editor = wait("lb_search_text_editor")
        assert editor.get("text") == "android tablet"
        x, y, right, bottom = bounds(editor)
        screenshot("compact-search")
        assert editor.get("focused") == "true" and right > x
        for n in tree():
            if n.get("class") == "android.widget.EditText" or n.get("clickable") != "true":
                continue
            l, t, r, b = bounds(n)
            if t >= y - 25 and b <= bottom + 25 and l >= x and r > right:
                assert l >= right, f"Search overlaps {n.get('resource-id')}"
        shell("input", "keyevent", "KEYCODE_DEL")
        assert wait("lb_search_text_editor").get("text") == "android table"
    finally:
        shell("settings", "put", "system", "font_scale", font)
        shell("wm", "size", size[-1] if len(size) > 1 else "reset")


def offline():
    assert shell("settings", "get", "global", "airplane_mode_on") == "0"
    try:
        shell("cmd", "connectivity", "airplane-mode", "enable")
        launch()
        tap(wait("Home"))
        wait("Retry")
        screenshot("offline")
    finally:
        shell("cmd", "connectivity", "airplane-mode", "disable")
    time.sleep(6)
    tap(wait("Retry"))
    wait("Find videos")
    screenshot("reconnected")


def profile():
    before = bounds(wait(args.anchor))
    screenshot("profile-before")
    tap(wait(args.avatar))
    assert not matches(tree(), "Refresh section"), "Profile did not open"
    shell("input", "keyevent", "BACK")
    after = bounds(wait(args.anchor))
    screenshot("profile-dismissed")
    assert before == after, f"Home moved after closing profile {before} → {after}"


def home():
    for i in range(3):
        tap(wait("Refresh section"))
        wait("Continue watching")
        time.sleep(3)
        nodes = tree()
        assert sum(n.get("text") == "Continue watching" for n in matches(nodes, "row_header")) == 1, "Duplicate or missing row"
        assert matches(nodes, args.local), "Missing local resume card"
        assert not matches(nodes, args.feed), "Feed fallback duplicated the local shelf"
        screenshot(f"home-refresh-{i}")


def check_row_tap():
    # A title is a non-actionable touch target inside the vertical playback grid.
    headers = [n for n in matches(tree(), "row_header")
               if bounds(n)[1] > 0 and n.get("clickable") != "true"]
    assert headers, "No visible player row title to tap"
    header = headers[0]
    tap(header)
    after = matches(tree(), "row_header")
    assert any(n.get("text") == header.get("text") and bounds(n) == bounds(header)
               for n in after), "Touch moved the grid back to the playback controls"


def player():
    width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm", "size"))[-1])
    assert "PlaybackActivity" in shell("dumpsys", "activity", "top"), "Start a video first"
    # Start with controls hidden. Reveal them first so the keyboard selection
    # remains on the transport row during the initial touch scroll.
    shell("input", "tap", width // 2, int(height * .44))
    time.sleep(.8)
    shell("input", "swipe", width // 2, int(height * .88), width // 2, int(height * .38), 800)
    time.sleep(1)
    check_row_tap()
    for _ in range(3):
        shell("input", "swipe", width // 2, int(height * .85), width // 2, int(height * .52), 450)
        time.sleep(.4)
    time.sleep(1)
    # Deep suggestions have no headers. Touch the blank gutter next to a card.
    anchor = wait(args.anchor)
    shell("input", "tap", width // 45, sum(bounds(anchor)[1::2]) // 2)
    time.sleep(.8)
    screenshot("rows-before")
    time.sleep(args.timeout + 2)
    screenshot("rows-after")
    after = wait(args.anchor)
    assert (bounds(after), after.get("text")) == (bounds(anchor), anchor.get("text")), "Player rows closed or moved"


if __name__ == "__main__":
    cases = {f.__name__: f for f in (compact, offline, profile, home, player)}
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("case", choices=cases)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--avatar", default="Guest")
    parser.add_argument("--anchor", default="Find videos")
    parser.add_argument("--local")
    parser.add_argument("--feed")
    parser.add_argument("--timeout", type=int, default=10)
    args = parser.parse_args()
    if args.case == "home" and not (args.local and args.feed):
        parser.error("Provide --local and --feed video titles")
    if args.case == "player" and args.anchor == "Find videos":
        parser.error("Provide --anchor with the row visible after swiping")
    output = args.out
    output.mkdir(parents=True, exist_ok=True)
    cases[args.case]()
    print("PASS", args.case)

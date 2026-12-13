"""Inspect a release APK and query OSV for Maven coordinates only."""
import json
import re
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path


def require(ok, message):
    if not ok:
        sys.exit(message)


def aapt(*args):
    return subprocess.check_output(["aapt", *args], encoding="utf8", errors="replace")


apk = sys.argv[1]
manifest = aapt("dump", "xmltree", apk, "AndroidManifest.xml")
for key in ("allowBackup", "usesCleartextTraffic"):
    require(re.search(rf"android:{key}\(.*?\)=\(type 0x12\)0x0$", manifest, re.M), key)
require("android:debuggable" not in manifest and "android:networkSecurityConfig" in manifest, "release flags")
for block in re.split(r"(?m)^      E: ", manifest):
    if re.search(r"android:exported\(.*?\)=\(type 0x12\)0xffffffff", block):
        require('="com.example.live.MainActivity"' in block or
                re.search(r'android:permission\(.*?\)="android.permission.(BIND_JOB_SERVICE|DUMP)"', block),
                "unprotected component")

allowed = {"android.permission." + x for x in (
    "INTERNET", "ACCESS_NETWORK_STATE", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED",
    "WAKE_LOCK", "FOREGROUND_SERVICE")}
allowed.add("in.vizag.bits.student.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
permissions = set(re.findall(r"uses-permission[^:]*: name='([^']+)'", aapt("dump", "permissions", apk)))
require("android.permission.INTERNET" in permissions and permissions <= allowed, "unexpected permission")
bad = re.compile(rb"-----BEGIN (?:[A-Z]+ )?PRIVATE KEY-----|AIza[\w-]{35}|AKIA[A-Z0-9]{16}|gh[pousr]_\w{36}|github_pat_\w{40}|(?i:\b\d{2}NR[A-Z0-9]{6,9}\b|@gmail\.com|@outlook\.com|Bearer [\w.-]{24,})")
configs = []
with zipfile.ZipFile(apk) as archive:
    for name in archive.namelist():
        require(not name.lower().endswith((".jks", ".keystore", ".pem", ".key", ".p12", ".db", ".sqlite", ".env")), "private file")
        data = archive.read(name)
        require(not bad.search(data) and not bad.search(data.replace(b"\0", b"")), "sensitive marker")
        if name.startswith("res/") and name.endswith(".xml"):
            tree = aapt("dump", "xmltree", apk, name)
            if "E: network-security-config" in tree:
                configs.append(tree)
    print(len(archive.namelist()), "package entries inspected")
require(len(configs) == 1, "missing network policy")
config = configs[0]
require(re.findall(r'C: "(.*?)"', config) == ["115.245.45.2"] and
        re.findall(r"cleartextTrafficPermitted=.*?(0x\w+)$", config, re.M) == ["0x0", "0xffffffff"] and
        "includeSubdomains=(type 0x12)0x0" in config and "trust-anchors" not in config, "unexpected network exception")
modules = json.loads(Path("app/build/reports/release.cdx.json").read_text())["components"]
queries = [{"package": {"ecosystem": "Maven", "name": m["group"] + ":" + m["name"]},
            "version": m["version"]} for m in modules]
request = urllib.request.Request("https://api.osv.dev/v1/querybatch",
                                 json.dumps({"queries": queries}).encode(),
                                 {"Content-Type": "application/json"})
with urllib.request.urlopen(request, timeout=60) as response:
    results = json.load(response)["results"]
require(queries and len(results) == len(queries), "incomplete dependency check")
findings = [v["id"] for r in results for v in r.get("vulns", [])]
require(not findings, "Review OSV advisories " + ", ".join(findings))
print(len(results), "runtime dependencies checked")

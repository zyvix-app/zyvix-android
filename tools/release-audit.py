#!/usr/bin/env python3
"""Focused release guardrails; not a penetration test or full vulnerability audit."""
from pathlib import Path
import re, subprocess, xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
A = "{http://schemas.android.com/apk/res/android}"
checks = 0

def check(ok, label):
    global checks
    checks += 1
    if not ok:
        raise SystemExit("FAIL: " + label)
    print("OK:", label)

manifest = ET.parse(ROOT / "app/src/main/AndroidManifest.xml").getroot()
permissions = {p.get(A+"name") for p in manifest.findall("uses-permission")}
expected = {"android.permission.INTERNET","android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE","android.permission.CHANGE_WIFI_MULTICAST_STATE",
            "android.permission.ACCESS_FINE_LOCATION","android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.NEARBY_WIFI_DEVICES"}
check(permissions <= expected and "android.permission.INTERNET" in permissions, "reviewed permissions only")
app = manifest.find("application")
check(app.get(A+"usesCleartextTraffic") == "false", "cleartext disabled")
check(app.get(A+"allowBackup") == "false" and app.get(A+"fullBackupContent") == "false", "backup disabled")
exported = [c.get(A+"name") for c in app if c.tag in ("activity","activity-alias","service","receiver","provider") and c.get(A+"exported") == "true"]
check(exported == [".MainActivity"], "only launcher exported")
check(not any(c.tag in ("service","receiver","provider","activity-alias") for c in app), "no background or data-export components")
security = ET.parse(ROOT/"app/src/main/res/xml/network_security_config.xml").getroot()
check(all(x.get("src") == "system" for x in security.iter("certificates")) and bool(list(security.iter("certificates"))), "system trust only")
check(not list(security.iter("debug-overrides")), "no debug trust overrides")
check((ROOT/"LICENSE").read_bytes() == (ROOT/"app/src/main/assets/LICENSE.txt").read_bytes(), "matching bundled GPL license")
gradle = (ROOT/"app/build.gradle").read_text()
check(not re.search(r"(?m)^\s*(implementation|api|runtimeOnly|compileOnly)\s",gradle), "no declared application runtime dependencies")
version = int(re.search(r"versionCode\s+(\d+)",gradle)[1])
for lang in ("de-DE","en-US"):
    meta = ROOT/"fastlane/metadata/android"/lang
    check((meta/"changelogs"/f"{version}.txt").is_file(), f"{lang} version changelog")
    check(len((meta/"short_description.txt").read_text().strip()) < 80, f"{lang} short description length")
# Scan only tracked sources where available, not personal files outside the project.
try:
    output=subprocess.check_output(["git","-C",str(ROOT),"ls-files","-z"],stderr=subprocess.DEVNULL)
    files=[ROOT/p for p in output.decode().split("\0") if p]
except (OSError,subprocess.CalledProcessError):
    files=[p for p in ROOT.rglob("*") if p.is_file() and ".git" not in p.parts and "build" not in p.parts]
# A nested project in a different checkout may return unrelated paths; limit files to this project.
files=[p for p in files if p.is_file()]
if not files: files=[p for p in ROOT.rglob("*") if p.is_file() and ".git" not in p.parts]
secret_patterns = [r"-----BEGIN (?:RSA |EC |OPENSSH |ENCRYPTED )?PRIVATE KEY-----",
                   r"\bgh[pousr]_[A-Za-z0-9]{25,}\b",r"\bgithub_pat_[A-Za-z0-9_]{35,}\b",
                   r"\bAKIA[0-9A-Z]{16}\b",r"\bxox[baprs]-[A-Za-z0-9-]{20,}\b",
                   r"\bsk-[A-Za-z0-9_-]{32,}\b"]
secret_file = re.compile(r"(?:\.(?:jks|keystore|p12|pfx|pem|aar|jar|apk|aab)$|^\.env$|^local\.properties$)",re.I)
for p in files:
    check(not secret_file.search(p.name), f"no key or binary dependency: {p.relative_to(ROOT)}") if secret_file.search(p.name) else None
    if p.suffix.lower() not in (".java",".xml",".gradle",".properties",".md",".txt",".yml",".yaml",".py",".sh",".ps1") or p.name == Path(__file__).name:
        continue
    s=p.read_text(errors="replace")
    check(not any(re.search(pattern,s) for pattern in secret_patterns), f"no high-confidence key pattern: {p.relative_to(ROOT)}") if any(re.search(pattern,s) for pattern in secret_patterns) else None
check(True, "tracked file scan: no obvious private keys or hard-coded token patterns")
java = "\n".join(p.read_text() for p in (ROOT/"app/src/main/java").rglob("*.java"))
check(not any(s in java for s in ("android.webkit.WebView","DexClassLoader","setDefaultHostnameVerifier","setDefaultSSLSocketFactory")), "no WebView, executable loading or global TLS override")
check("getSocketFactory().createSocket()" in java and "setInstanceFollowRedirects(false)" in java, "network binding and redirect restrictions remain")
print(f"OK: {checks} release guardrails; manual review required.")

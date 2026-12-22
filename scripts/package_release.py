#!/usr/bin/env python3

from pathlib import Path
import hashlib
import os
import re
import shutil
import subprocess

# Nur mit dem Gimbo-Schlüssel signierte APKs, sonst lehnt Android die Updates ab
GIMBO_CERT = "bd97bbeb03d657184e13f5591f5e525f6c0c8f88ab5c6ed058bae315c874f31a"

root = Path(__file__).resolve().parents[1]


def apksigner():
    sdks = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT")]
    props = root / "local.properties"
    if props.is_file():
        found = re.search(r"^sdk\.dir=(.+)$", props.read_text(), re.M)
        if found:
            sdks.append(found.group(1).strip().replace("\\:", ":").replace("\\\\", "\\"))
    if os.environ.get("LOCALAPPDATA"):
        sdks.append(str(Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk"))
    name = "apksigner.bat" if os.name == "nt" else "apksigner"
    for sdk in filter(None, sdks):
        tools = [d for d in (Path(sdk) / "build-tools").glob("*") if (d / name).is_file()]
        if tools:
            # Neueste Build-Tools nach Versionsnummer, nicht nach Text
            return max(tools, key=lambda d: [int(p) if p.isdigit() else 0 for p in re.split(r"[.-]", d.name)]) / name
    raise SystemExit("apksigner nicht gefunden (ANDROID_HOME oder sdk.dir in local.properties setzen).")


version = re.search(r'versionName = "([^"]+)"', (root / "app/build.gradle.kts").read_text()).group(1)
apk = root / "app/build/outputs/apk/release/app-release.apk"
if not apk.is_file():
    raise SystemExit("Zuerst ./gradlew assembleRelease ausführen (signiert mit dem Gimbo-Schlüssel).")
release = root / "release"
release.mkdir(exist_ok=True)
output = release / f"Gimbo-Gallery-{version.replace(' ', '-')}.apk"
# Eine liegengebliebene APK eines älteren Baus darf nicht unter der neuen Versionsnummer erscheinen
signer = apksigner()
aapt2 = signer.parent / ("aapt2.exe" if os.name == "nt" else "aapt2")
badging = subprocess.run([str(aapt2), "dump", "badging", str(apk)], capture_output=True, text=True)
built = re.search(r"versionName='([^']*)'", badging.stdout)
if badging.returncode != 0 or not built or built.group(1) != version:
    raise SystemExit(f"APK hat Version {built.group(1) if built else '?'}, erwartet {version}: zuerst ./gradlew assembleRelease ausführen.\n"
                     + badging.stderr.strip())
shutil.copy2(apk, output)
check = subprocess.run([str(signer), "verify", "--print-certs", str(output)], capture_output=True, text=True)
# apksigner schreibt je nach Version "Signer #1 certificate" oder "V2 Signer: certificate"
digest = re.search(r"Signer(?: #1|:) certificate SHA-256 digest: ([0-9a-f]+)", check.stdout)
if check.returncode != 0 or not digest or digest.group(1) != GIMBO_CERT:
    output.unlink()
    raise SystemExit("APK ist nicht mit dem Gimbo-Schlüssel signiert (etwa Debug-Schlüssel, weil gimboKey fehlt); Release abgebrochen.\n"
                     + (check.stdout + check.stderr).strip())
(release / "SHA256SUMS").write_text(f"{hashlib.sha256(output.read_bytes()).hexdigest()}  {output.name}\n", newline="\n")
print(f"APK: {output.name} ({output.stat().st_size / 1024**2:.1f} MiB)")
print("Signatur: Gimbo-Schlüssel")
print("Prüfsummen: SHA256SUMS")

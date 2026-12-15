#!/usr/bin/env python3
"""Export isolated APK-upgrade builds. Does not install, clear, or uninstall any app."""
import io
import argparse
import json
import subprocess
import tarfile
import tempfile
import re
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
PACKAGE = "dev.rickd.gnotes.preview.upgradedrill"
BASELINE = "34e0c99"  # 0.2.5 / versionCode 8; notebook v1 and account-work v2.


def git(*args):
    return subprocess.check_output(["git", "-C", str(REPO), *args])


def export(ref, destination):
    with tarfile.open(fileobj=io.BytesIO(git("archive", ref, "android"))) as archive:
        for member in archive.getmembers():
            if not member.isfile():
                continue
            relative = Path(member.name).relative_to("android")
            if ".." in relative.parts:
                raise ValueError("Invalid archive path")
            target = destination / relative
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(archive.extractfile(member).read())
            target.chmod(member.mode & 0o777)
    gradle = destination / "app/build.gradle.kts"
    text = gradle.read_text()
    original = 'applicationId = "dev.rickd.gnotes.preview"'
    assert text.count(original) == 1
    gradle.write_text(text.replace(original, f'applicationId = "{PACKAGE}"'))
    manifest = destination / "app/src/main/AndroidManifest.xml"
    text = manifest.read_text()
    original = 'android:label="GNotes Preview"'
    assert text.count(original) == 1
    manifest.write_text(text.replace(original, 'android:label="GNotes Upgrade Drill"'))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minified", action="store_true", help="Test the optimized release variant with rehearsal-only debug signing")
    args = parser.parse_args()
    # Export committed app sources, never accidentally build an uncommitted production change.
    subprocess.run(["git", "-C", str(REPO), "diff", "--quiet", "HEAD", "--",
                    "android/app/src/main", "android/app/build.gradle.kts"], check=True)
    refs = {"baseline": git("rev-parse", BASELINE).decode().strip(),
            "current": git("rev-parse", "HEAD").decode().strip()}
    root = Path(tempfile.mkdtemp(prefix="gnotes-apk-upgrade-", dir="/tmp"))
    source = Path(__file__).resolve().parent
    for kind, ref in refs.items():
        destination = root / kind
        export(ref, destination)
        if kind == "current" and args.minified:
            gradle = destination / "app/build.gradle.kts"
            text = gradle.read_text()
            assert text.count("android {\n") == 1 and text.count("        release {\n") == 1
            text = text.replace("android {\n", 'android {\n    testBuildType = "release"\n', 1)
            text = text.replace("        release {\n", '        release {\n            signingConfig = signingConfigs.getByName("debug")\n            proguardFiles("build/upgrade-drill-test-api.pro")\n            testProguardFiles("upgrade-drill-test-rules.pro")\n', 1)
            text += '\napply(from = "upgrade-drill-retain-test-api.gradle")\n'
            gradle.write_text(text)
            (destination / "app/upgrade-drill-test-rules.pro").write_bytes((source / "release-test-rules.pro").read_bytes())
            (destination / "app/upgrade-drill-retain-test-api.gradle").write_bytes((source / "retain-test-api.gradle").read_bytes())
            # This one instrumentation fixture needs a service that is intentionally debug-only.
            # Excluding the fixture keeps the release app's production source set unchanged.
            (destination / "app/src/androidTest/java/dev/rickd/gnotes/sync/EditorBufferProcessTest.kt").unlink()
        tests = destination / "app/src/androidTest/java/dev/rickd/gnotes/testing"
        tests.mkdir(parents=True, exist_ok=True)
        for filename in ["UpgradeFixtures.kt", "BaselineSeedTest.kt" if kind == "baseline" else "ApkUpgradeVerificationTest.kt"]:
            (tests / filename).write_bytes((source / filename).read_bytes())
        versions = re.findall(r"^\s*versionCode = (\d+)\s*$", (destination / "app/build.gradle.kts").read_text(), re.MULTILINE)
        assert len(versions) == 1
        fixture = tests / "UpgradeFixtures.kt"
        text = fixture.read_text()
        assert text.count("const val CURRENT_VERSION_CODE = 0L") == 1
        fixture.write_text(text.replace("const val CURRENT_VERSION_CODE = 0L", f"const val CURRENT_VERSION_CODE = {versions[0]}L"))
    evidence = {"root": str(root), "package": PACKAGE,
                "current_build_type": "release" if args.minified else "debug", **refs}
    (root / "sources.json").write_text(json.dumps(evidence, indent=2) + "\n")
    print(json.dumps(evidence, indent=2))


if __name__ == "__main__":
    main()

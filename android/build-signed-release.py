#!/usr/bin/env python3
"""Build a signed candidate from a recorded Android source snapshot; never installs it."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import shutil
import subprocess
import tarfile
import tempfile

REPO = Path(__file__).resolve().parents[1]
PACKAGE = "dev.rickd.gnotes"
SIGNER_SHA256 = "b16c8ba1cd00187cf1d6aade8c15ff748df48e9acf56f91e5c81eb8aa78c2a38"


def git(*args):
    return subprocess.check_output(["git", "-C", str(REPO), *args])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--signing-directory", type=Path,
                        default=Path.home() / ".local/share/gnotes/android-signing")
    parser.add_argument("--working-tree", action="store_true",
                        help="Explicitly snapshot current tracked/untracked nonignored Android sources instead of HEAD")
    args = parser.parse_args()
    signing = args.signing_directory.resolve()
    for name in ["gnotes-release.p12", "keystore-password.txt"]:
        path = signing / name
        if not path.is_file() or path.stat().st_mode & 0o077:
            parser.error(f"Missing or insufficiently private signing file: {path}")
    sources = ["android/app", "android/build.gradle.kts", "android/settings.gradle.kts",
               "android/gradle.properties", "android/gradle", "android/gradlew", "android/gradlew.bat"]
    if not args.working_tree:
        subprocess.run(["git", "-C", str(REPO), "diff", "--quiet", "HEAD", "--", *sources], check=True)
        if git("ls-files", "--others", "--exclude-standard", "--", *sources).strip():
            parser.error("Commit Android app/build sources or explicitly use --working-tree")
    sdk = Path(os.environ.get("ANDROID_HOME", "/opt/android-sdk"))
    build_tools = sorted((sdk / "build-tools").iterdir(),
                         key=lambda path: tuple(int(part) for part in path.name.split(".")))
    tools = next(path for path in reversed(build_tools) if (path / "apksigner").is_file())
    commit = git("rev-parse", "HEAD").decode().strip()
    build = Path(tempfile.mkdtemp(prefix="gnotes-signed-release-", dir="/tmp"))
    if args.working_tree:
        for name in sorted(set(git("ls-files", "-co", "--exclude-standard", "-z", "--", "android").decode().split("\0")) - {""}):
            relative = Path(name).relative_to("android")
            source = REPO / name
            if source.is_symlink() or ".." in relative.parts:
                raise ValueError("Unsupported source path")
            if source.is_file():
                target = build / relative
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(source, target)
    else:
        with tarfile.open(fileobj=io.BytesIO(git("archive", commit, "android"))) as archive:
            for member in archive.getmembers():
                if not member.isfile():
                    continue
                relative = Path(member.name).relative_to("android")
                if ".." in relative.parts:
                    raise ValueError("Invalid source archive path")
                target = build / relative
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(archive.extractfile(member).read())
                target.chmod(member.mode & 0o777)
    gradle = build / "app/build.gradle.kts"
    text = gradle.read_text()
    original = 'applicationId = "dev.rickd.gnotes.preview"'
    assert text.count(original) == 1
    gradle.write_text(text.replace(original, f'applicationId = "{PACKAGE}"'))
    manifest = build / "app/src/main/AndroidManifest.xml"
    text = manifest.read_text()
    assert text.count('android:label="GNotes Preview"') == 1
    manifest.write_text(text.replace('android:label="GNotes Preview"', 'android:label="GNotes"'))
    source_files = {str(path.relative_to(build)): hashlib.sha256(path.read_bytes()).hexdigest()
                    for path in sorted(build.rglob("*")) if path.is_file()}
    source_archive = Path(shutil.make_archive(str(build) + "-source", "gztar", root_dir=build))
    environment = os.environ.copy()
    environment.setdefault("JAVA_HOME", "/usr/lib/jvm/java-17-openjdk")
    environment["ANDROID_HOME"] = str(sdk)
    subprocess.run(["./gradlew", ":app:assembleRelease", ":app:testReleaseUnitTest", ":app:lintRelease", "--offline"],
                   cwd=build, env=environment, check=True)
    output_parent = REPO / "android/app/build/outputs/signed-release"
    output_parent.mkdir(parents=True, exist_ok=True)
    output = Path(tempfile.mkdtemp(prefix=f"{commit[:7]}-", dir=output_parent))
    apk = output / "gnotes-release.apk"
    subprocess.run([str(tools / "apksigner"), "sign", "--ks", str(signing / "gnotes-release.p12"),
                    "--ks-type", "PKCS12", "--ks-key-alias", "gnotes-release",
                    "--ks-pass", f"file:{signing / 'keystore-password.txt'}", "--out", str(apk),
                    str(build / "app/build/outputs/apk/release/app-release-unsigned.apk")],
                   env=environment, check=True)
    verified = subprocess.check_output([str(tools / "apksigner"), "verify", "--verbose", "--print-certs", str(apk)],
                                       env=environment, text=True)
    fingerprints = {line.split("certificate SHA-256 digest: ", 1)[1].strip()
                    for line in verified.splitlines() if "certificate SHA-256 digest: " in line}
    if fingerprints != {SIGNER_SHA256} or "Number of signers: 1" not in verified.splitlines():
        raise RuntimeError("Unexpected signing identity; candidate must not be distributed")
    badging = subprocess.check_output([str(tools / "aapt2"), "dump", "badging", str(apk)], text=True)
    assert f"name='{PACKAGE}'" in badging.splitlines()[0]
    subprocess.run([str(tools / "zipalign"), "-c", "-P", "16", "4", str(apk)], check=True)
    shutil.copytree(build / "app/build/outputs/mapping/release", output / "mapping")
    shutil.copyfile(build / "app/build/reports/lint-results-release.txt", output / "lint-results.txt")
    shutil.copyfile(source_archive, output / "android-source.tar.gz")
    evidence = {"source_commit": None if args.working_tree else commit, "base_commit": commit,
                "source_mode": "working-tree" if args.working_tree else "committed",
                "source_file_sha256": source_files,
                "source_archive_sha256": hashlib.sha256(source_archive.read_bytes()).hexdigest(), "application_id": PACKAGE,
                "source_changes": ["application ID", "launcher label"],
                "test_api_retention": False, "certificate_sha256": SIGNER_SHA256,
                "apk_sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
                "badging": badging.splitlines()[0], "build_directory": str(build),
                "signature_verification": verified, "installed": False}
    (output / "release.json").write_text(json.dumps(evidence, indent=2) + "\n")
    print(f"Signed candidate: {apk}\nMetadata and matching R8 mappings: {output}\nNot installed.")


if __name__ == "__main__":
    main()

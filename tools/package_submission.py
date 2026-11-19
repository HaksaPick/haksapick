"""Build a source-only review bundle; does not submit or publish an SR."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import re
import stat
import zipfile


ROOT_FILES = {
    "README.md", "API_SPEC.md", "ENV.template.md", "TEST_RESULT.md",
    "tool-manifest.json", ".gitignore",
}
ROOT_DIRS = {"frontend", "backend", "docs", "tools"}
EXCLUDED_PARTS = {
    "node_modules", "dist", "build", ".gradle", ".git", ".checks",
    ".superpowers", "superpowers", "__pycache__", ".pytest_cache", ".venv", "venv", ".idea", ".vscode",
}
PRIVATE_SUFFIXES = {".pem", ".key", ".p12", ".pfx", ".jks", ".keystore", ".sqlite", ".sqlite3"}


def permitted(relative: Path) -> bool:
    if not relative.parts or any(part.lower() in EXCLUDED_PARTS for part in relative.parts):
        return False
    name = relative.name.lower()
    if name.startswith(".env") or ".db" in name or name.endswith(".log"):
        return False
    if name in {"yarn.lock", "pnpm-lock.yaml"} or relative.suffix.lower() in PRIVATE_SUFFIXES:
        return False
    posix = relative.as_posix()
    if posix in ROOT_FILES:
        return True
    if posix in {"backend/gradle/wrapper/gradle-wrapper.jar", "backend/gradle/wrapper/gradle-wrapper.properties"}:
        return True
    if relative.parts[0] == "frontend":
        if len(relative.parts) == 2:
            return relative.name in {"package.json", "package-lock.json", "tsconfig.json", "vite.config.ts", "eslint.config.js", "index.html", "README.md", ".gitignore"}
        return relative.parts[1] in {"src", "public"} and relative.suffix.lower() in {".ts", ".tsx", ".js", ".jsx", ".css", ".svg", ".png", ".jpg", ".jpeg", ".webp", ".woff2"}
    if relative.parts[0] == "backend":
        if len(relative.parts) == 2:
            return relative.name in {"README.md", "build.gradle", "settings.gradle", "gradlew", "gradlew.bat", ".gitignore"}
        if len(relative.parts) >= 5 and relative.parts[1] == "src" and relative.parts[2] in {"main", "test"}:
            return (relative.parts[3] == "java" and relative.suffix == ".java") or (relative.parts[3] == "resources" and relative.suffix in {".properties", ".yml", ".yaml", ".sql"})
        return False
    if relative.parts[0] == "docs":
        return len(relative.parts) == 2 and relative.name in {"README.md", "C_기능_API_명세.md", "C_요구사항_초안.md", "개발가이드_적용현황.md"}
    if relative.parts[0] == "tools":
        return len(relative.parts) == 2 and relative.name in {"package_submission.py", "test_package_submission.py"}
    return False


def build(project: Path, destination: Path) -> dict[str, object]:
    project = project.resolve(strict=True)
    destination = destination.resolve()
    required = [project / file for file in ROOT_FILES if file != ".gitignore"]
    required += [project / "frontend/package-lock.json", project / "frontend/package.json", project / "backend/build.gradle"]
    missing = [str(file.relative_to(project)) for file in required if not file.is_file()]
    if missing:
        raise ValueError(f"Missing submission files: {missing}")
    tool = json.loads((project / "tool-manifest.json").read_text(encoding="utf-8"))
    if tool["axes"] != {"frontend": True, "backend": True, "core": False}:
        raise ValueError("This bundle must describe C's frontend/backend axes only")
    files = []
    for entry in sorted(project.rglob("*")):
        relative = entry.relative_to(project)
        if entry.is_symlink():
            if permitted(relative):
                raise ValueError(f"Symlink is not allowed in submission: {relative}")
            continue
        if not entry.is_file() or not permitted(relative):
            continue
        if not entry.resolve().is_relative_to(project):
            raise ValueError(f"Source path escaped project: {relative}")
        content = entry.read_bytes()
        if re.search(rb"(?m)^-----BEGIN (?:RSA |EC |OPENSSH |ENCRYPTED )?PRIVATE KEY-----\s*$", content):
            raise ValueError(f"Private key material found: {relative}")
        files.append((relative, content))
    destination.parent.mkdir(parents=True, exist_ok=True)
    manifest = [{"path": file.as_posix(), "sha256": hashlib.sha256(content).hexdigest()} for file, content in files]
    with zipfile.ZipFile(destination, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
        for relative, content in files:
            name = "haksapick-c/" + relative.as_posix()
            info = zipfile.ZipInfo(name)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.create_system = 3
            mode = 0o755 if relative.name == "gradlew" else 0o644
            info.external_attr = (stat.S_IFREG | mode) << 16
            archive.writestr(info, content)
        archive.writestr("haksapick-c/SUBMISSION_FILES.json", json.dumps(manifest, ensure_ascii=False, indent=2))
    with zipfile.ZipFile(destination) as archive:
        if archive.testzip() is not None:
            raise ValueError("Submission ZIP integrity check failed")
        for item in manifest:
            content = archive.read("haksapick-c/" + item["path"])
            if hashlib.sha256(content).hexdigest() != item["sha256"]:
                raise ValueError(f"Archive hash mismatch: {item['path']}")
    return {"archive": str(destination), "sourceFiles": len(files), "bytes": destination.stat().st_size, "submitted": False}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("destination", type=Path, help="Output ZIP path (not an SR submission)")
    parser.add_argument("--project", type=Path, default=Path(__file__).resolve().parents[1])
    args = parser.parse_args()
    print(json.dumps(build(args.project, args.destination), ensure_ascii=True))


if __name__ == "__main__":
    main()

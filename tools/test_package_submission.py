from pathlib import Path
import importlib.util
import json
import tempfile
import unittest
import zipfile


spec = importlib.util.spec_from_file_location("package_submission", Path(__file__).with_name("package_submission.py"))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class SubmissionBundleTest(unittest.TestCase):
    def test_runtime_sidecars_credentials_archives_and_unexpected_binaries_are_never_sources(self):
        for name in ["backend/campus.sqlite-wal", "backend/campus.sqlite3-shm", "backend/runtime/signing.jwk", "frontend/.npmrc", "docs/review.zip", "backend/BUILD/output.jar", "backend/src/main/resources/signing.json"]:
            with self.subTest(name=name):
                self.assertFalse(module.permitted(Path(name)))
    def make_project(self, folder):
        root = Path(folder) / "project"
        root.mkdir()
        for name in module.ROOT_FILES - {".gitignore", "tool-manifest.json"}:
            (root / name).write_text("test documentation", encoding="utf-8")
        (root / "tool-manifest.json").write_text(json.dumps({"axes": {"frontend": True, "backend": True, "core": False}}), encoding="utf-8")
        for name in ["frontend/package-lock.json", "frontend/package.json", "backend/build.gradle", "backend/gradlew"]:
            item = root / name
            item.parent.mkdir(parents=True, exist_ok=True)
            item.write_text("{}" if name.endswith(".json") else "test source", encoding="utf-8")
        return root

    def test_source_bundle_excludes_runtime_files_and_preserves_gradlew_mode(self):
        with tempfile.TemporaryDirectory(prefix="haksapick-package-") as folder:
            root = self.make_project(folder)
            for name in ["frontend/node_modules/pkg/index.js", "frontend/dist/index.html", "backend/build/app.jar", "backend/campus-notice.db", "backend/.env", "backend/key.pem", "frontend/yarn.lock"]:
                file = root / name
                file.parent.mkdir(parents=True, exist_ok=True)
                file.write_text("must not ship", encoding="utf-8")
            archive = Path(folder) / "submission.zip"
            module.build(root, archive)
            with zipfile.ZipFile(archive) as bundle:
                names = bundle.namelist()
                self.assertIn("haksapick-c/frontend/package-lock.json", names)
                self.assertFalse(any("must not ship" in bundle.read(name).decode("utf-8", errors="ignore") for name in names))
                self.assertEqual((bundle.getinfo("haksapick-c/backend/gradlew").external_attr >> 16) & 0o777, 0o755)

    def test_packager_source_does_not_trigger_its_own_secret_scan(self):
        with tempfile.TemporaryDirectory(prefix="haksapick-package-") as folder:
            root = self.make_project(folder)
            target = root / "tools/package_submission.py"
            target.parent.mkdir()
            target.write_bytes(Path(__file__).with_name("package_submission.py").read_bytes())
            result = module.build(root, Path(folder) / "submission.zip")
            self.assertFalse(result["submitted"])

    def test_private_key_header_in_eligible_source_rejects_bundle(self):
        with tempfile.TemporaryDirectory(prefix="haksapick-package-") as folder:
            root = self.make_project(folder)
            source = root / "backend/src/main/java/Bad.java"
            source.parent.mkdir(parents=True)
            source.write_text("-----BEGIN EC PRIVATE KEY-----\nnot-a-real-key\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "Private key material"):
                module.build(root, Path(folder) / "submission.zip")


if __name__ == "__main__":
    unittest.main()

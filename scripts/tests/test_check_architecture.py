"""Tests for scripts/validation/check_architecture.py on synthetic repositories."""
from __future__ import annotations

import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "validation"))
import check_architecture as ca  # noqa: E402


def write(root: Path, rel: str, text: str) -> None:
    p = root / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text, encoding="utf-8")


class NamingTest(unittest.TestCase):
    def setUp(self):
        self._td = tempfile.TemporaryDirectory()
        self.root = Path(self._td.name)

    def tearDown(self):
        self._td.cleanup()

    def test_product_prefix_in_file_and_identifier_fails(self):
        write(self.root, "app/lib/app/theme/wallhub_theme.dart", "class X {}\n")
        write(self.root, "app/lib/app/theme/theme.dart", "class WallhubTheme {}\n")
        write(self.root, "rust/crates/wallhub_core/src/lib.rs", "pub fn a() {}\n")
        errs = ca.check_naming(self.root)
        self.assertTrue(any("wallhub_theme.dart" in e for e in errs))
        self.assertTrue(any("theme.dart:1" in e for e in errs))
        self.assertTrue(any("wallhub_core" in e for e in errs))

    def test_allowed_places_pass(self):
        write(self.root, "app/lib/app/config/product.dart", "abstract final class Product { static const name = 'WallHub'; }\n")
        write(self.root, "app/android/app/build.gradle.kts", 'val id = "io.github.bruno0416.wallhub"\n')
        write(self.root, "scripts/release/x.py", 'name = f"wallhub-{version}.apk"\nKEY = "wallhub-release.keystore"\n')
        self.assertEqual(ca.check_naming(self.root), [])

    def test_script_exception_does_not_leak_to_app_code(self):
        write(self.root, "app/lib/x.dart", "const apk = 'wallhub-1.apk';\n")
        self.assertEqual(len(ca.check_naming(self.root)), 1)


class LayersTest(unittest.TestCase):
    def setUp(self):
        self._td = tempfile.TemporaryDirectory()
        self.root = Path(self._td.name)

    def tearDown(self):
        self._td.cleanup()

    def test_domain_and_presentation_violations(self):
        write(self.root, "app/lib/features/a/domain/r.dart",
              "import 'package:flutter/widgets.dart';\nimport 'package:app/features/a/data/impl.dart';\n")
        write(self.root, "app/lib/features/a/presentation/screens/s.dart",
              "import 'package:app/features/a/data/impl.dart';\nimport 'package:app/core/bridge/generated/api/feed.dart';\n")
        errs = ca.check_flutter_layers(self.root)
        self.assertEqual(len([e for e in errs if "domain" in e.split(": ", 1)[1]]), 2)
        self.assertTrue(any("presentation depends on a data implementation" in e for e in errs))
        self.assertTrue(any("calls the bridge directly" in e for e in errs))

    def test_allowed_imports_and_cycle(self):
        write(self.root, "app/lib/features/a/domain/r.dart",
              "import 'package:app/core/bridge/generated/api/mirror.dart';\n")
        write(self.root, "app/lib/features/a/presentation/state/s.dart",
              "import 'package:app/features/b/presentation/state/t.dart';\n")
        self.assertEqual(ca.check_flutter_layers(self.root), [])
        write(self.root, "app/lib/features/b/presentation/state/t.dart",
              "import 'package:app/features/a/domain/r.dart';\n")
        errs = ca.check_flutter_layers(self.root)
        self.assertEqual(len(errs), 1)
        self.assertIn("cycle", errs[0])

    def test_rust_domain_io(self):
        write(self.root, "rust/crates/engine/src/domain/model.rs", "use reqwest::Client;\nuse crate::data::x;\n")
        write(self.root, "rust/crates/engine/Cargo.toml", "[dependencies]\nflutter_rust_bridge = \"2\"\n")
        self.assertEqual(len(ca.check_rust_layers(self.root)), 3)


if __name__ == "__main__":
    unittest.main()

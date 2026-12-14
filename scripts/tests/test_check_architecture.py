"""Tests for scripts/validation/check_architecture.py on synthetic repositories.

NamingTest and LayersTest cover product-name and Rust layer rules; the Kotlin classes cover the app layers."""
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
        write(self.root, "android/app/src/main/java/p/WallhubTheme.kt", "class X\n")
        write(self.root, "android/app/src/main/java/p/Theme.kt", "class WallhubTheme\n")
        write(self.root, "rust/crates/wallhub_core/src/lib.rs", "pub fn a() {}\n")
        errs = ca.check_naming(self.root)
        self.assertTrue(any("WallhubTheme.kt" in e for e in errs))
        self.assertTrue(any("Theme.kt:1" in e for e in errs))
        self.assertTrue(any("wallhub_core" in e for e in errs))

    def test_allowed_places_pass(self):
        write(self.root, "android/app/build.gradle.kts", 'val id = "io.github.bruno0416.wallhub"\n')
        write(self.root, "scripts/release/x.py", 'name = f"wallhub-{version}.apk"\nKEY = "wallhub-release.keystore"\n')
        self.assertEqual(ca.check_naming(self.root), [])

    def test_script_exception_does_not_leak_to_app_code(self):
        write(self.root, "android/app/src/main/java/p/X.kt", "const val APK = \"wallhub-1.apk\"\n")
        self.assertEqual(len(ca.check_naming(self.root)), 1)


KT = "android/app/src/main/java/io/github/bruno0416/app"


class KotlinNamingTest(unittest.TestCase):
    def setUp(self):
        self._td = tempfile.TemporaryDirectory()
        self.root = Path(self._td.name)

    def tearDown(self):
        self._td.cleanup()

    def test_product_name_in_kotlin_gradle_rust_and_resources_fails(self):
        write(self.root, f"{KT}/features/explore/WallHubScreen.kt", "package x\n")
        write(self.root, f"{KT}/core/Client.kt", "package io.github.bruno0416.wallhub.core\nclass WallhubClient\nfun wallHubInit() {}\n")
        write(self.root, "android/settings.gradle.kts", 'include(":wallhub-core")\n')
        write(self.root, "android/app/src/main/res/values/strings.xml", '<string name="wallhub_title">x</string>\n')
        write(self.root, "rust/crates/wallhub_jni/src/lib.rs", "pub fn a() {}\n")
        errs = ca.check_naming(self.root)
        self.assertTrue(any("WallHubScreen.kt" in e and "file or directory name" in e for e in errs))
        self.assertTrue(any("Client.kt:1" in e for e in errs))  # package name
        self.assertTrue(any("Client.kt:2" in e for e in errs))  # class name
        self.assertTrue(any("Client.kt:3" in e for e in errs))  # function name
        self.assertTrue(any("settings.gradle.kts:1" in e for e in errs))
        self.assertTrue(any("strings.xml:1" in e for e in errs))
        self.assertTrue(any("wallhub_jni" in e for e in errs))

    def test_stable_application_id_and_neutral_code_pass(self):
        write(self.root, "android/app/src/main/AndroidManifest.xml", "<manifest/>\n")
        write(self.root, f"{KT}/app/bootstrap/App.kt", "package io.github.bruno0416.app.app.bootstrap\nval id = BuildConfig.PRODUCT_NAME\n")
        write(self.root, "android/app/build.gradle.kts", 'val appId = "io.github.bruno0416.wallhub"\nresValue("string", "app_name", productName)\n')
        self.assertEqual(ca.check_naming(self.root), [])


class KotlinLayersTest(unittest.TestCase):
    def setUp(self):
        self._td = tempfile.TemporaryDirectory()
        self.root = Path(self._td.name)

    def tearDown(self):
        self._td.cleanup()

    def f(self, rel, *imports):
        write(self.root, f"{KT}/{rel}", "package p\n" + "".join(f"import {i}\n" for i in imports) + "class X\n")

    def test_domain_violations(self):
        self.f("features/a/domain/R.kt", "android.content.IntentSender", "androidx.compose.runtime.Composable",
               "io.github.bruno0416.app.core.bridge.EngineClient", "io.github.bruno0416.app.features.a.data.Impl",
               "io.github.bruno0416.app.features.a.presentation.Vm", "io.github.bruno0416.app.app.theme.ThemeMode",
               "kotlinx.coroutines.flow.Flow", "io.github.bruno0416.app.core.model.Wallpaper")
        errs = ca.check_kotlin_layers(self.root)
        self.assertEqual(len(errs), 6, errs)
        self.assertTrue(any("R.kt:2" in e and "Android framework" in e for e in errs))
        self.assertTrue(any("R.kt:3" in e and "Compose" in e for e in errs))
        self.assertTrue(any("R.kt:4" in e and "bridge" in e for e in errs))
        self.assertTrue(any("R.kt:5" in e and "data" in e for e in errs))
        self.assertTrue(any("R.kt:6" in e and "presentation" in e for e in errs))

    def test_presentation_must_not_touch_bridge_or_data_but_may_name_bridge_exception(self):
        self.f("features/a/presentation/state/Vm.kt", "io.github.bruno0416.app.core.bridge.EngineClient",
               "io.github.bruno0416.app.features.a.data.Impl", "io.github.bruno0416.app.core.bridge.BridgeException",
               "io.github.bruno0416.app.features.a.domain.Repo", "androidx.compose.runtime.Composable")
        errs = ca.check_kotlin_layers(self.root)
        self.assertEqual(len(errs), 2, errs)
        self.assertTrue(any("Vm.kt:2" in e and "bridge" in e for e in errs))
        self.assertTrue(any("Vm.kt:3" in e and "data implementation" in e for e in errs))

    def test_data_must_not_import_presentation(self):
        self.f("features/a/data/Impl.kt", "io.github.bruno0416.app.features.a.presentation.Vm",
               "io.github.bruno0416.app.core.bridge.EngineClient", "android.content.Context")
        errs = ca.check_kotlin_layers(self.root)
        self.assertEqual(len(errs), 1, errs)
        self.assertIn("data depends on presentation", errs[0])

    def test_cross_feature_imports(self):
        self.f("features/a/presentation/S.kt", "io.github.bruno0416.app.features.b.data.Impl",
               "io.github.bruno0416.app.features.b.presentation.Screen", "io.github.bruno0416.app.features.b.domain.Repo",
               "io.github.bruno0416.app.features.a.domain.Own")
        errs = ca.check_kotlin_layers(self.root)
        self.assertEqual(len(errs), 3, errs)
        self.assertTrue(any("S.kt:2" in e and "data layer" in e for e in errs))
        self.assertTrue(any("S.kt:3" in e and "presentation layer" in e for e in errs))
        self.assertTrue(any("S.kt:4" in e and "KOTLIN_CROSS_FEATURE_ALLOWED" in e for e in errs))
        ca.KOTLIN_CROSS_FEATURE_ALLOWED.add(("a", "b"))
        try:
            self.assertEqual(len(ca.check_kotlin_layers(self.root)), 2)  # only the domain import is allow-listable
        finally:
            ca.KOTLIN_CROSS_FEATURE_ALLOWED.discard(("a", "b"))

    def test_core_and_shared_never_import_features(self):
        self.f("shared/components/T.kt", "io.github.bruno0416.app.features.a.domain.Repo")
        self.f("core/bridge/E.kt", "io.github.bruno0416.app.features.a.data.Impl")
        self.assertEqual(len(ca.check_kotlin_layers(self.root)), 2)

    def test_libraries_must_not_import_the_app(self):
        write(self.root, "external/expressive-motion-compose/library/src/main/java/io/github/bruno0416/motion/M.kt",
              "package io.github.bruno0416.motion\nimport io.github.bruno0416.app.core.model.Wallpaper\nimport androidx.compose.ui.Modifier\n")
        write(self.root, "external/expressive-motion-compose/playground/src/main/java/P.kt", "import io.github.bruno0416.motion.M\nimport io.github.bruno0416.app.theme.X\n")
        errs = ca.check_kotlin_layers(self.root)
        self.assertEqual(len(errs), 2, errs)
        self.assertTrue(all("app-independent" in e for e in errs))

    def test_clean_tree_passes(self):
        self.f("features/a/domain/R.kt", "kotlinx.coroutines.flow.Flow", "io.github.bruno0416.app.core.model.Wallpaper")
        self.f("features/a/data/Impl.kt", "io.github.bruno0416.app.core.bridge.EngineClient", "io.github.bruno0416.app.features.a.domain.R")
        self.f("features/a/presentation/Vm.kt", "io.github.bruno0416.app.features.a.domain.R", "io.github.bruno0416.app.shared.components.X")
        self.assertEqual(ca.check_kotlin_layers(self.root), [])


class LayersTest(unittest.TestCase):
    def setUp(self):
        self._td = tempfile.TemporaryDirectory()
        self.root = Path(self._td.name)

    def tearDown(self):
        self._td.cleanup()

    def test_rust_domain_io(self):
        write(self.root, "rust/crates/engine/src/domain/model.rs", "use reqwest::Client;\nuse crate::data::x;\n")
        write(self.root, "rust/crates/engine/Cargo.toml", "[dependencies]\njni = \"0.22\"\n")
        self.assertEqual(len(ca.check_rust_layers(self.root)), 3)


if __name__ == "__main__":
    unittest.main()

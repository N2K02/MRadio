#!/usr/bin/env python3
"""Guard the public release contract without Android builds or credentials."""
from pathlib import Path
import re
import os
import subprocess
import unittest
import tempfile
import textwrap

ROOT = Path(__file__).resolve().parents[2]

class PublicReleaseContract(unittest.TestCase):
    def test_token_free_source(self):
        for p in (ROOT / '.github/workflows').glob('*.yml'):
            source = p.read_text()
            self.assertNotIn('secrets.ANDROID_DISTRIBUTION_TOKEN', source, str(p))
            self.assertNotIn('publish-distribution.sh', source, str(p))
        self.assertFalse((ROOT / '.github/scripts/publish-distribution.sh').exists())

    def test_runtime_uses_public_release_adapter(self):
        build = (ROOT / 'app/build.gradle.kts').read_text()
        versions = re.findall(r'\bimplementation\(\x22dev\.n2k02:updater:([^\x22]+)\x22\)', build)
        self.assertTrue(versions)
        self.assertEqual(set(versions), {'0.1.0-exp-3de2e7f2c331'})
        self.assertIn('"updater" to "0.1.0-exp-3de2e7f2c331"', build)
        self.assertIn('listOf("debugCompileClasspath", "debugRuntimeClasspath", "releaseCompileClasspath", "releaseRuntimeClasspath")', build)
        self.assertIn('dependsOn(verifyComposeMaterial3RuntimeAbi)', build)
        for p in (ROOT / 'app/src').rglob('*.kt'):
            if '/test/' not in str(p):
                self.assertNotIn('publishedSource = PublishedUpdateSource(', p.read_text(), str(p))

    def test_immutable_networkcore_and_release_native_gate(self):
        build = (ROOT / 'app/build.gradle.kts').read_text()
        self.assertRegex(build, r'val networkCoreVersion = "[0-9]+\.[0-9]+\.[0-9]+-exp-[a-f0-9]{12}"')
        self.assertRegex(build, r'val networkCoreChecksum = "[a-f0-9]{64}"')
        self.assertIn('"networkcore" to networkCoreVersion', build)
        self.assertIn('dependsOn(verifyNetworkCoreArtifact)', build)
        self.assertIn('sha == networkCoreChecksum', build)
        self.assertIn('content { includeModule("dev.n2k02", "networkcore") }',
                      (ROOT / 'settings.gradle.kts').read_text())
        smoke = (ROOT / '.github/workflows/release-smoke.yml').read_text()
        self.assertIn('verify-networkcore-apk.py', smoke)
        self.assertIn('zipalign" -c -P 16', smoke)
        runtime = (ROOT / '.github/scripts/release_smoke.py').read_text()
        self.assertIn('event=live_policy engine=RUST', runtime)
        self.assertIn('routing=system_default', runtime)

    def test_exact_experimental_updater_guard_and_immutable_aar(self):
        build = (ROOT / 'app/build.gradle.kts').read_text()
        self.assertIn('if (version == "0.1.0-exp-3de2e7f2c331") return@forEach', build)
        self.assertIn('"updater:0.1.0-exp-3de2e7f2c331" to "e43e422e92539bf870eb2dd0bd4e2c20a121e082e5e4bb79f49e06c5e6b4451f"', build)
        self.assertIn('"networkcore" to networkCoreVersion', build)
        self.assertIn('e2e1f938e16e81935f5ccb5c806e668531d63beed0df3abc8ba0ce0b1539f66a', build)
        self.assertIn('dependsOn(verifyExperimentalUpdaterArtifact)', build)
        self.assertIn('jni/$abi/libn2k02_updater_metadata.so', build)
        self.assertIn('libn2k02_updater_metadata.so', (ROOT / '.github/scripts/verify-networkcore-apk.py').read_text())
        self.assertIn('manual_update_result', (ROOT / '.github/scripts/release_smoke.py').read_text())
        self.assertIn('edges.isNotEmpty()', build)
        self.assertIn('entry == null', build)
        self.assertIn('it.name == "networkcore-updater"', build)
        self.assertIn('0.1.0-exp-bbf520932885', build)
        self.assertIn('dcb9757972cdc9c35683446157456371b9269a3ceb307e1c4f830e2b3878b812', build)
        guard = (ROOT / '.github/workflows/updater-version-guard.yml').read_text()
        code = textwrap.dedent(guard.split("python3 - <<'PY'\n", 1)[1].rsplit("\n          PY", 1)[0])
        for version, allowed in (("0.1.0-exp-3de2e7f2c331", True), ("0.1.54", True),
                                 ("0.1.0-exp-118da9bb39a9", False), ("0.1.18", False), ("0.1.+", False),
                                 ("0.1.0-exp-f5b2db900457", False), ("0.1.0-exp-80a6fbed752f", False), ("0.1.0-exp-a75ac468a5bf", False), ("0.1.0-exp-15094e780544", False), ("0.1.0-exp-000000000000", False), ("0.1.54-rc1", False)):
            with self.subTest(version=version), tempfile.TemporaryDirectory() as tmp:
                project = Path(tmp) / "app"
                project.mkdir()
                (project / "build.gradle.kts").write_text(build.replace("0.1.0-exp-3de2e7f2c331", version, 1))
                result = subprocess.run(["python3", "-c", code], cwd=tmp, capture_output=True, text=True)
                self.assertEqual(result.returncode == 0, allowed, result.stdout + result.stderr)

    def test_manual_only_manifest_removes_transitive_shizuku_declarations(self):
        import xml.etree.ElementTree as ET
        root = ET.parse(ROOT / 'app/src/main/AndroidManifest.xml').getroot()
        a = '{http://schemas.android.com/apk/res/android}'
        t = '{http://schemas.android.com/tools}'
        for path, name in (('uses-permission', 'moe.shizuku.manager.permission.API_V23'),
                           ('application/meta-data', 'moe.shizuku.client.V3_SUPPORT')):
            element = next(e for e in root.findall(path) if e.get(a + 'name') == name)
            self.assertEqual(element.get(t + 'node'), 'remove')
        self.assertNotIn('rikka.shizuku.ShizukuProvider', (ROOT / 'app/src/main/AndroidManifest.xml').read_text())
        self.assertIn('Manual-only APK unexpectedly requests Shizuku privileges', (ROOT / '.github/workflows/build.yml').read_text())

    def test_stable_has_one_automatic_trigger(self):
        build = (ROOT / '.github/workflows/build.yml').read_text()
        events = re.search(r'(?m)^on:\n((?:[ \t].*\n)+)', build).group(1)
        self.assertEqual(
            set(re.findall(r'(?m)^  (\w+):', events)),
            {'push', 'pull_request', 'workflow_dispatch'},
        )
        self.assertRegex(events, r'(?m)^  push:\n    branches: \[\s*main\s*\]$')
        self.assertRegex(
            events, r'(?m)^    types: \[opened, synchronize, reopened\]$'
        )
        self.assertNotIn('pull_request_target', build)
        self.assertIn(
            "github.event_name != 'pull_request' || "
            "github.event.pull_request.head.repo.full_name == github.repository",
            build,
        )

    def test_dependabot_cannot_enter_signing_lane(self):
        build = (ROOT / '.github/workflows/build.yml').read_text()
        self.assertRegex(build, r"(?m)^permissions:\n  contents: read$")
        self.assertRegex(build, r"(?m)^    permissions:\n      contents: write$")
        condition = re.search(r"(?m)^    if: >-\n((?:^      .*\n)+)", build)
        self.assertIsNotNone(condition)
        self.assertEqual(
            ' '.join(condition.group(1).split()),
            "github.event_name != 'pull_request' || "
            "github.event.pull_request.head.repo.full_name == github.repository && "
            "github.actor != 'dependabot[bot]' && "
            "github.event.pull_request.user.login != 'dependabot[bot]' && "
            "!startsWith(github.event.pull_request.head.ref, 'dependabot/')",
        )
        self.assertIn(
            "- name: Publish signed APK to private MRadio Releases\n"
            "        # Private releases",
            build,
        )
        validation = (ROOT / '.github/workflows/shared-updater-integration.yml').read_text()
        self.assertIn('pull_request:', validation)
        self.assertIn('contents: read', validation)
        self.assertNotIn('contents: write', validation)
        self.assertNotIn('SIGNING_PASSPHRASE', validation)
        self.assertNotIn('apksigner', validation)
        for task in ('testDebugUnitTest', 'lintDebug', 'assembleDebug'):
            self.assertIn(task, validation)

    def test_visible_pr_sequence_is_used_in_signed_apk(self):
        # Reproduce the actual .2 release on internal run 450 without credentials.
        env = {**os.environ, "APP": "MRadio", "GITHUB_EVENT_NAME": "pull_request",
               "GITHUB_RUN_NUMBER": "450", "BUILD_VARIANT": "Debug", "VERSION": "8.5",
               "VERSION_SUFFIX": "-experimental.2", "VERSION_CODE": "100499",
               "APK_NAME": "MRadio-8.5-experimental.2",
               "EXPERIMENTAL_TITLE": "MRadio 8.5-experimental.2"}
        script = ROOT / ".github/scripts/release-version-contract.sh"
        def call(*args, environment=env):
            return subprocess.run(["bash", str(script), *args], env=environment,
                                  capture_output=True, text=True)
        self.assertEqual(call("expected").stdout.strip(), "8.5-experimental.2-debug")
        good = "package: name='com.mradio.app' versionCode='100499' versionName='8.5-experimental.2-debug'"
        self.assertEqual(call("verify", good).returncode, 0)
        for wrong in (good.replace("experimental.2-debug", "experimental.450-debug"),
                      good.replace("100499", "100498"), good.replace("com.mradio.app", "com.other")):
            self.assertNotEqual(call("verify", wrong).returncode, 0)
        for overrides in ({"VERSION_SUFFIX": ""}, {"APK_NAME": "MRadio-8.5-experimental.450"},
                          {"EXPERIMENTAL_TITLE": "MRadio 8.5-experimental.450"}):
            self.assertNotEqual(call("expected", environment={**env, **overrides}).returncode, 0)
        for event in ("push", "workflow_dispatch"):
            stable = {**env, "GITHUB_EVENT_NAME": event, "BUILD_VARIANT": "Release",
                      "VERSION": "8.4", "VERSION_SUFFIX": "", "VERSION_CODE": "100497",
                      "APK_NAME": "MRadio-8.4"}
            self.assertEqual(call("expected", environment=stable).stdout.strip(), "8.4")
            self.assertEqual(call("verify", "package: name='com.mradio.app' versionCode='100497' versionName='8.4'",
                                  environment=stable).returncode, 0)
            self.assertNotEqual(call("expected", environment={**stable, "VERSION_SUFFIX": "-experimental.2"}).returncode, 0)
        build = (ROOT / ".github/workflows/build.yml").read_text()
        signing = build.split("- name: Build APK", 1)[1].split("- name: Upload signed APK", 1)[0]
        self.assertNotIn('VERSION_SUFFIX="-experimental.$GITHUB_RUN_NUMBER"', signing)
        self.assertIn('-PappVersionSuffix="$VERSION_SUFFIX"', signing)
        self.assertIn('release-version-contract.sh expected', signing)
        self.assertIn('release-version-contract.sh verify', signing)
        self.assertIn('aapt2" dump badging "$APK_NAME.apk"', signing)
        self.assertIn('tag="experimental-pr-$PR_NUMBER-run-$GITHUB_RUN_NUMBER"', build)
        self.assertIn('VERSION_CODE=$(python3 .github/scripts/version_code.py', build)

    def test_both_channels_keep_real_version_metadata(self):
        workflows = [p.read_text() for p in (ROOT / '.github/workflows').glob('*.yml')]
        publishers = [t for t in workflows if '--notes-file release-notes.md' in t or 'body_path: release-notes.md' in t]
        self.assertTrue(publishers)
        for t in publishers:
            self.assertIn('Version code:', t)
            self.assertIn('--prerelease', t)
            self.assertIn('--latest=false', t)
            self.assertRegex(t, r'(make_latest: true|--latest[)\s])')

if __name__ == '__main__':
    unittest.main()

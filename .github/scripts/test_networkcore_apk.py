import hashlib
import importlib.util
import pathlib
import struct
import tempfile
import unittest
from unittest.mock import patch
import zipfile

path = pathlib.Path(__file__).with_name("verify-networkcore-apk.py")
spec = importlib.util.spec_from_file_location("networkcore_apk", path)
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


def elf(abi, alignment=16384):
    cls, machine = module.ABIS[abi]
    data = bytearray(128)
    data[:6] = b"\x7fELF" + bytes([cls, 1])
    struct.pack_into("<H", data, 18, machine)
    if cls == 2:
        struct.pack_into("<Q", data, 32, 64)
        struct.pack_into("<HH", data, 54, 56, 1)
        struct.pack_into("<IIQQQQQQ", data, 64, 1, 5, 0, 0, 0, 0, 0, alignment)
    else:
        struct.pack_into("<I", data, 28, 64)
        struct.pack_into("<HH", data, 42, 32, 1)
        struct.pack_into("<IIIIIIII", data, 64, 1, 0, 0, 0, 0, 0, 5, alignment)
    return bytes(data)


class NetworkCoreApkTest(unittest.TestCase):
    def test_all_four_abies_and_alignment(self):
        with tempfile.TemporaryDirectory() as folder:
            apk_path = pathlib.Path(folder) / "valid.apk"
            with zipfile.ZipFile(apk_path, "w") as apk:
                for lib in module.LIBS:
                    for abi in module.ABIS:
                        apk.writestr(f"lib/{abi}/{lib}", elf(abi))
            # Synthetic ELF fixture is not production JNI. Exact production pin
            # stays fail-closed; use a fixture-only expected digest to test success.
            with self.assertRaisesRegex(ValueError, "differs from reviewed AAR"):
                module.verify_apk(apk_path)
            fixture = {abi: hashlib.sha256(elf(abi)).hexdigest() for abi in module.ABIS}
            with patch.dict(module.UPDATER_DIGESTS, fixture):
                module.verify_apk(apk_path)

    def test_reject_incomplete(self):
        with tempfile.TemporaryDirectory() as folder:
            apk_path = pathlib.Path(folder) / "missing.apk"
            with zipfile.ZipFile(apk_path, "w") as apk:
                apk.writestr(f"lib/x86_64/{module.LIBS[0]}", elf("x86_64"))
            with self.assertRaises(ValueError):
                module.verify_apk(apk_path)

    def test_updater_pair_required_independently_of_arne(self):
        with tempfile.TemporaryDirectory() as folder:
            apk_path = pathlib.Path(folder) / "partial-updater.apk"
            with zipfile.ZipFile(apk_path, "w") as apk:
                for abi in module.ABIS:
                    apk.writestr(f"lib/{abi}/{module.LIBS[0]}", elf(abi))
                    if abi != "armeabi-v7a":
                        apk.writestr(f"lib/{abi}/{module.LIBS[1]}", elf(abi))
            with self.assertRaisesRegex(ValueError, "libn2k02_updater_metadata.so"):
                module.verify_apk(apk_path)

    def test_reject_misaligned_and_truncated(self):
        for abi in module.ABIS:
            with self.subTest(abi=abi):
                with self.assertRaises(ValueError):
                    module.verify_elf(elf(abi, alignment=4096), abi)
                with self.assertRaises(ValueError):
                    module.verify_elf(elf(abi)[:65], abi)

    def test_reject_wrong_machine(self):
        with self.assertRaises(ValueError):
            module.verify_elf(elf("x86_64"), "arm64-v8a")

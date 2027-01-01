#!/usr/bin/env python3
"""Verify pinned ARNE and updater metadata JNI entry sets and 16 KB ELF alignment."""
import hashlib
import struct
import sys
import zipfile

ABIS = {"armeabi-v7a": (1, 40), "arm64-v8a": (2, 183), "x86": (1, 3), "x86_64": (2, 62)}
LIBS = ("libn2k02_network_jni.so", "libn2k02_updater_metadata.so")
# Exact staged signed-test AAR f5b2db900457 (artifact 18409442562).
UPDATER_DIGESTS = {
    "arm64-v8a": "c36f6c7b27c771ecf52e4418f913fa42b726d9462ab12c4d60e8b520d5273ae4",
    "armeabi-v7a": "da8e8b097656ed2711d6db0cdd0df410c850d4890fb869cf7359e7ee9b2b6ccf",
    "x86": "46b53aeadc29e519a34fea9666380f80de8f61c376b1ef94f486fa66e057b554",
    "x86_64": "10cdb3996e607055c446813022ac005771dfc52da4fa0f96d7038fc9de67e851",
}


def verify_elf(data, abi):
    cls, machine = ABIS[abi]
    if len(data) < 64 or data[:6] != b"\x7fELF" + bytes([cls, 1]):
        raise ValueError(f"{abi}: invalid ELF class or byte order")
    if struct.unpack_from("<H", data, 18)[0] != machine:
        raise ValueError(f"{abi}: wrong ELF machine")
    if cls == 2:
        phoff = struct.unpack_from("<Q", data, 32)[0]
        phentsize, phnum = struct.unpack_from("<HH", data, 54)
        fmt = "<IIQQQQQQ"
    else:
        phoff = struct.unpack_from("<I", data, 28)[0]
        phentsize, phnum = struct.unpack_from("<HH", data, 42)
        fmt = "<IIIIIIII"
    if (phentsize < struct.calcsize(fmt) or not phnum
            or phoff + phentsize * phnum > len(data)):
        raise ValueError(f"{abi}: invalid program headers")
    count = 0
    for index in range(phnum):
        values = struct.unpack_from(fmt, data, phoff + index * phentsize)
        if values[0] != 1:  # PT_LOAD
            continue
        count += 1
        off, va, align = (values[2], values[3], values[7]) if cls == 2 else (
            values[1], values[2], values[7])
        if align < 16384 or align & (align - 1) or off % align != va % align:
            raise ValueError(f"{abi}: PT_LOAD is not 16 KB aligned")
    if not count:
        raise ValueError(f"{abi}: no PT_LOAD segment")


def verify_apk(path):
    with zipfile.ZipFile(path) as apk:
        for lib in LIBS:
            expected = {f"lib/{abi}/{lib}" for abi in ABIS}
            entries = [n for n in apk.namelist() if n.endswith(f"/{lib}")]
            if set(entries) != expected or len(entries) != len(expected):
                raise ValueError(f"Wrong {lib} JNI entries: {entries}")
            for abi in ABIS:
                data = apk.read(f"lib/{abi}/{lib}")
                verify_elf(data, abi)
                if lib == "libn2k02_updater_metadata.so" and hashlib.sha256(data).hexdigest() != UPDATER_DIGESTS[abi]:
                    raise ValueError(f"{abi}: {lib} differs from reviewed AAR")
            print(f"{lib}: all four ABIs present and all ELFs are 16 KB aligned")


if __name__ == "__main__":
    verify_apk(sys.argv[1])

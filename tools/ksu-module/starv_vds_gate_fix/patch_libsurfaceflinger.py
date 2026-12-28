#!/usr/bin/env python3
"""Patch HyperOS 4 libsurfaceflinger.so to disable the buggy virtual-display refresh-rate gate.

Root cause (Xiaomi 25098PN5AC, Android 17 / HyperOS 4, OS4.0.10.0.XBLCNXM):
SurfaceFlinger::addOutputsToRefreshArgs() keeps ONE shared counter (SurfaceFlinger+0x78) and, for every
virtual display, does:

    divisor = (int)pacesetterFps / (int)display->getAdjustedRefreshRate();
    if (divisor != 0) counter = (counter + 1) % divisor;
    if (refreshRate <= 0 || counter == 0) { ... include display in refreshArgs.outputs ... }
    else continue;   // skipped this frame

With 120 Hz pacesetter and 60 Hz virtual displays divisor == 2. With two virtual displays the first one in
mDisplays order always gets counter==1 (skipped forever) and the second always gets counter==0 (composed
every frame) - the first window freezes while its audio / input still work.

Patch: replace  511cd8: cbz w8, 0x511d4c   (a8 03 00 34)  with  b 0x511d4c (1d 00 00 14),
so the gate always takes the "include display" path. AOSP's own per-display isVsyncInPhase() check is not
used by this vendor build at all.

Usage:
    python3 patch_libsurfaceflinger.py /path/to/original/libsurfaceflinger.so out/libsurfaceflinger.so
Original lib sha256 (from /system_ext/lib64/libsurfaceflinger.so):
    14dfd52dcf9aca821e38357f35e6ecbb0999f0bad14dec26194a5520bd1f4ea6
"""
import hashlib
import sys

PATCH_OFFSET = 0x511CD8
ORIGINAL_BYTES = bytes.fromhex("a8 03 00 34")   # cbz w8, 0x511d4c
PATCHED_BYTES = bytes.fromhex("1d 00 00 14")    # b   0x511d4c


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2
    src, dst = sys.argv[1], sys.argv[2]
    with open(src, "rb") as f:
        data = bytearray(f.read())
    print("input  sha256:", sha256(data))
    cur = bytes(data[PATCH_OFFSET:PATCH_OFFSET + 4])
    if cur == PATCHED_BYTES:
        print("already patched")
    elif cur == ORIGINAL_BYTES:
        data[PATCH_OFFSET:PATCH_OFFSET + 4] = PATCHED_BYTES
        print("patched at file offset 0x%x" % PATCH_OFFSET)
    else:
        print("unexpected bytes at 0x%x: %s - wrong libsurfaceflinger.so build?" % (PATCH_OFFSET, cur.hex(" ")))
        return 1
    with open(dst, "wb") as f:
        f.write(data)
    print("output sha256:", sha256(data))
    print("expected patched sha256: 81cee71456577ab315eec577e0170a28ce77b5f210815b68e1e58ea429d01e6b")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

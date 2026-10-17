"""Pixel sizes from image bytes (no third-party code): JPEG, PNG, WebP and KTX2. Each reader returns None when the
bytes aren't that format; none of them raises."""
import struct

PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
PNG_END = b"IEND\xaeB`\x82"
KTX2_SIGNATURE = b"\xabKTX 20\xbb\r\n\x1a\n"
_SOF_MARKERS = {0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF}


def jpeg(data):
    """(width, height, complete) of a baseline or progressive JPEG."""
    if not data.startswith(b"\xff\xd8"):
        return None
    complete = data.rstrip(b"\x00").endswith(b"\xff\xd9")
    i = 2
    while i + 4 <= len(data):
        if data[i] != 0xFF:
            i += 1
            continue
        marker = data[i + 1]
        if marker in (0xD8, 0x01) or 0xD0 <= marker <= 0xD7 or marker == 0xFF:
            i += 1 if marker == 0xFF else 2
            continue
        length = int.from_bytes(data[i + 2 : i + 4], "big")
        if marker in _SOF_MARKERS:
            if i + 9 > len(data):
                return None
            height = int.from_bytes(data[i + 5 : i + 7], "big")
            width = int.from_bytes(data[i + 7 : i + 9], "big")
            return width, height, complete
        if marker == 0xDA or length < 2:
            return None
        i += 2 + length
    return None


def png(data):
    """(width, height, complete): the IHDR size, and whether the file ends with its IEND chunk."""
    if not data.startswith(PNG_SIGNATURE) or len(data) < 24 or data[12:16] != b"IHDR":
        return None
    width, height = struct.unpack_from(">II", data, 16)
    return width, height, data.endswith(PNG_END)


def webp(data):
    """(width, height) of a lossy (VP8), lossless (VP8L) or extended (VP8X) WebP."""
    if len(data) < 30 or data[:4] != b"RIFF" or data[8:12] != b"WEBP":
        return None
    chunk = data[12:16]
    if chunk == b"VP8 " and data[23:26] == b"\x9d\x01\x2a":
        width, height = struct.unpack_from("<HH", data, 26)
        return width & 0x3FFF, height & 0x3FFF
    if chunk == b"VP8L" and data[20] == 0x2F:
        bits = int.from_bytes(data[21:25], "little")
        return (bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1
    if chunk == b"VP8X":
        return int.from_bytes(data[24:27], "little") + 1, int.from_bytes(data[27:30], "little") + 1
    return None


def ktx2(data):
    """(width, height) of a KTX2 texture (Basis Universal textures in glTF use it)."""
    if not data.startswith(KTX2_SIGNATURE) or len(data) < 28:
        return None
    return struct.unpack_from("<II", data, 20)


def size(data):
    """(mime type, width, height) for any of the four formats, or None."""
    for mime, reader in (("image/jpeg", jpeg), ("image/png", png), ("image/webp", webp), ("image/ktx2", ktx2)):
        found = reader(data)
        if found:
            return mime, found[0], found[1]
    return None

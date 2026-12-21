#!/usr/bin/env python3
"""
Generate valid minimal offline test files for DesignViewer:
  - test_samples/sample.psd  (256x256 RGBA, 2 layers + composite preview)
  - test_samples/sample.ai   (PDF-compatible .ai with 2 vector artboards + 2 OCG layers)
  - test_samples/sample.indd (InDesign binary header + XMP + embedded 320x220 JPEG preview)
  - test_samples/sample.idml (Zipped IDML package with spreads, stories, preferences, metadata)
"""

import base64
import io
import math
import struct
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "test_samples"


def _make_valid_jpeg_bytes(width: int = 320, height: int = 220) -> bytes:
    """Create a 100% valid JFIF Baseline JPEG of exact dimensions (handles non-multiple-of-8 height)."""
    try:
        from PIL import Image, ImageDraw

        img = Image.new("RGB", (width, height), (24, 30, 48))
        draw = ImageDraw.Draw(img)
        draw.rectangle([12, 12, width - 12, height - 12], outline=(99, 102, 241), width=3)
        draw.rectangle([24, 24, width - 24, 58], fill=(99, 102, 241))
        draw.rectangle([24, 72, width // 2 - 8, height - 24], fill=(45, 212, 191))
        draw.rectangle([width // 2 + 8, 72, width - 24, height - 24], fill=(244, 114, 182))
        buf = io.BytesIO()
        img.save(buf, format="JPEG", quality=90)
        return buf.getvalue()
    except ImportError:
        pass

    padded_w = ((width + 7) // 8) * 8
    padded_h = ((height + 7) // 8) * 8

    QY = [
        16, 11, 10, 16, 24, 40, 51, 61,
        12, 12, 14, 19, 26, 58, 60, 55,
        14, 13, 16, 24, 40, 57, 69, 56,
        14, 17, 22, 29, 51, 87, 80, 62,
        18, 22, 37, 56, 68, 109, 103, 77,
        24, 35, 55, 64, 81, 104, 113, 92,
        49, 64, 78, 87, 103, 121, 120, 101,
        72, 92, 95, 98, 112, 100, 103, 99,
    ]
    QC = [
        17, 18, 24, 47, 99, 99, 99, 99,
        18, 21, 26, 66, 99, 99, 99, 99,
        24, 26, 56, 99, 99, 99, 99, 99,
        47, 66, 99, 99, 99, 99, 99, 99,
        99, 99, 99, 99, 99, 99, 99, 99,
        99, 99, 99, 99, 99, 99, 99, 99,
        99, 99, 99, 99, 99, 99, 99, 99,
        99, 99, 99, 99, 99, 99, 99, 99,
    ]
    ZIGZAG = [
        0, 1, 5, 6, 14, 15, 27, 28,
        2, 4, 7, 13, 16, 26, 29, 42,
        3, 8, 12, 17, 25, 30, 41, 43,
        9, 11, 18, 24, 31, 40, 44, 53,
        10, 19, 23, 32, 39, 45, 52, 54,
        20, 22, 33, 38, 46, 51, 55, 60,
        21, 34, 37, 47, 50, 56, 59, 61,
        35, 36, 48, 49, 57, 58, 62, 63,
    ]
    INV_ZZ = [0] * 64
    for idx, z in enumerate(ZIGZAG):
        INV_ZZ[z] = idx

    DC_LUM_BITS = [0, 1, 5, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0]
    DC_LUM_VALS = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11]
    DC_CHR_BITS = [0, 3, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 0, 0, 0, 0]
    DC_CHR_VALS = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11]
    AC_LUM_BITS = [0, 2, 1, 3, 3, 2, 4, 3, 5, 5, 4, 4, 0, 0, 1, 125]
    AC_LUM_VALS = [
        0x01, 0x02, 0x03, 0x00, 0x04, 0x11, 0x05, 0x12, 0x21, 0x31, 0x41, 0x06, 0x13, 0x51, 0x61, 0x07,
        0x22, 0x71, 0x14, 0x32, 0x81, 0x91, 0xA1, 0x08, 0x23, 0x42, 0xB1, 0xC1, 0x15, 0x52, 0xD1, 0xF0,
        0x24, 0x33, 0x62, 0x72, 0x82, 0x09, 0x0A, 0x16, 0x17, 0x18, 0x19, 0x1A, 0x25, 0x26, 0x27, 0x28,
        0x29, 0x2A, 0x34, 0x35, 0x36, 0x37, 0x38, 0x39, 0x3A, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48, 0x49,
        0x4A, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5A, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68, 0x69,
        0x6A, 0x73, 0x74, 0x75, 0x76, 0x77, 0x78, 0x79, 0x7A, 0x83, 0x84, 0x85, 0x86, 0x87, 0x88, 0x89,
        0x8A, 0x92, 0x93, 0x94, 0x95, 0x96, 0x97, 0x98, 0x99, 0x9A, 0xA2, 0xA3, 0xA4, 0xA5, 0xA6, 0xA7,
        0xA8, 0xA9, 0xAA, 0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xB9, 0xBA, 0xC2, 0xC3, 0xC4, 0xC5,
        0xC6, 0xC7, 0xC8, 0xC9, 0xCA, 0xD2, 0xD3, 0xD4, 0xD5, 0xD6, 0xD7, 0xD8, 0xD9, 0xDA, 0xE1, 0xE2,
        0xE3, 0xE4, 0xE5, 0xE6, 0xE7, 0xE8, 0xE9, 0xEA, 0xF1, 0xF2, 0xF3, 0xF4, 0xF5, 0xF6, 0xF7, 0xF8,
        0xF9, 0xFA,
    ]
    AC_CHR_BITS = [0, 2, 1, 2, 4, 4, 3, 4, 7, 5, 4, 4, 0, 1, 2, 119]
    AC_CHR_VALS = [
        0x00, 0x01, 0x02, 0x03, 0x11, 0x04, 0x05, 0x21, 0x31, 0x06, 0x12, 0x41, 0x51, 0x07, 0x61, 0x71,
        0x13, 0x22, 0x32, 0x81, 0x08, 0x14, 0x42, 0x91, 0xA1, 0xB1, 0xC1, 0x09, 0x23, 0x33, 0x52, 0xF0,
        0x15, 0x62, 0x72, 0xD1, 0x0A, 0x16, 0x24, 0x34, 0xE1, 0x25, 0xF1, 0x17, 0x18, 0x19, 0x1A, 0x26,
        0x27, 0x28, 0x29, 0x2A, 0x35, 0x36, 0x37, 0x38, 0x39, 0x3A, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48,
        0x49, 0x4A, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5A, 0x63, 0x64, 0x65, 0x66, 0x67, 0x68,
        0x69, 0x6A, 0x73, 0x74, 0x75, 0x76, 0x77, 0x78, 0x79, 0x7A, 0x82, 0x83, 0x84, 0x85, 0x86, 0x87,
        0x88, 0x89, 0x8A, 0x92, 0x93, 0x94, 0x95, 0x96, 0x97, 0x98, 0x99, 0x9A, 0xA2, 0xA3, 0xA4, 0xA5,
        0xA6, 0xA7, 0xA8, 0xA9, 0xAA, 0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xB9, 0xBA, 0xC2, 0xC3,
        0xC4, 0xC5, 0xC6, 0xC7, 0xC8, 0xC9, 0xCA, 0xD2, 0xD3, 0xD4, 0xD5, 0xD6, 0xD7, 0xD8, 0xD9, 0xDA,
        0xE2, 0xE3, 0xE4, 0xE5, 0xE6, 0xE7, 0xE8, 0xE9, 0xEA, 0xF2, 0xF3, 0xF4, 0xF5, 0xF6, 0xF7, 0xF8,
        0xF9, 0xFA,
    ]

    def build_huff(bits, vals):
        table = {}
        code = 0
        idx = 0
        for length in range(1, 17):
            for _ in range(bits[length - 1]):
                table[vals[idx]] = (code, length)
                code += 1
                idx += 1
            code <<= 1
        return table

    H_DC_Y = build_huff(DC_LUM_BITS, DC_LUM_VALS)
    H_DC_C = build_huff(DC_CHR_BITS, DC_CHR_VALS)
    H_AC_Y = build_huff(AC_LUM_BITS, AC_LUM_VALS)
    H_AC_C = build_huff(AC_CHR_BITS, AC_CHR_VALS)

    cos_t = [[math.cos((2 * x + 1) * u * math.pi / 16.0) for u in range(8)] for x in range(8)]
    alpha = [1.0 / math.sqrt(2.0)] + [1.0] * 7

    def dct8x8(block):
        tmp = [[0.0] * 8 for _ in range(8)]
        for r in range(8):
            for u in range(8):
                s = 0.0
                for c in range(8):
                    s += block[r][c] * cos_t[c][u]
                tmp[r][u] = 0.5 * alpha[u] * s
        out = [0.0] * 64
        for u in range(8):
            for v in range(8):
                s = 0.0
                for r in range(8):
                    s += tmp[r][u] * cos_t[r][v]
                out[v * 8 + u] = 0.5 * alpha[v] * s
        return out

    pixels = [[(24, 30, 48) for _ in range(padded_w)] for _ in range(padded_h)]
    for y in range(height):
        for x in range(width):
            if 10 <= x < width - 10 and 10 <= y < height - 10:
                if x < 14 or x >= width - 14 or y < 14 or y >= height - 14:
                    pixels[y][x] = (99, 102, 241)
                elif 24 <= x < width - 24 and 24 <= y < 56:
                    pixels[y][x] = (99, 102, 241)
                elif 24 <= x < width // 2 - 6 and 68 <= y < height - 24:
                    pixels[y][x] = (45, 212, 191)
                elif width // 2 + 6 <= x < width - 24 and 68 <= y < height - 24:
                    pixels[y][x] = (244, 114, 182)

    bitbuf = 0
    bitcnt = 0
    scan = bytearray()

    def emit_bits(val, nbits):
        nonlocal bitbuf, bitcnt
        bitbuf = (bitbuf << nbits) | (val & ((1 << nbits) - 1))
        bitcnt += nbits
        while bitcnt >= 8:
            bitcnt -= 8
            b = (bitbuf >> bitcnt) & 0xFF
            scan.append(b)
            if b == 0xFF:
                scan.append(0x00)
        bitbuf &= (1 << bitcnt) - 1

    def encode_val(v):
        if v == 0:
            return 0, 0
        av = abs(v)
        cat = av.bit_length()
        bits = v if v > 0 else ((1 << cat) - 1 + v)
        return cat, bits

    def encode_block(block, qtab, h_dc, h_ac, prev_dc):
        coeffs = dct8x8(block)
        zz = [int(round(coeffs[INV_ZZ[i]] / qtab[INV_ZZ[i]])) for i in range(64)]
        diff = zz[0] - prev_dc
        cat, bits = encode_val(diff)
        code, clen = h_dc[cat]
        emit_bits(code, clen)
        if cat:
            emit_bits(bits, cat)
        zero_run = 0
        for i in range(1, 64):
            v = zz[i]
            if v == 0:
                zero_run += 1
            else:
                while zero_run >= 16:
                    c16, l16 = h_ac[0xF0]
                    emit_bits(c16, l16)
                    zero_run -= 16
                cat, bits = encode_val(v)
                sym = (zero_run << 4) | cat
                c, l = h_ac[sym]
                emit_bits(c, l)
                emit_bits(bits, cat)
                zero_run = 0
        if zero_run > 0:
            ceob, leob = h_ac[0x00]
            emit_bits(ceob, leob)
        return zz[0]

    prev_y = prev_cb = prev_cr = 0
    for by in range(0, padded_h, 8):
        for bx in range(0, padded_w, 8):
            by_b = [[0.0] * 8 for _ in range(8)]
            cb_b = [[0.0] * 8 for _ in range(8)]
            cr_b = [[0.0] * 8 for _ in range(8)]
            for r in range(8):
                for c in range(8):
                    R, G, B = pixels[by + r][bx + c]
                    by_b[r][c] = 0.299 * R + 0.587 * G + 0.114 * B - 128.0
                    cb_b[r][c] = -0.168736 * R - 0.331264 * G + 0.5 * B
                    cr_b[r][c] = 0.5 * R - 0.418688 * G - 0.081312 * B
            prev_y = encode_block(by_b, QY, H_DC_Y, H_AC_Y, prev_y)
            prev_cb = encode_block(cb_b, QC, H_DC_C, H_AC_C, prev_cb)
            prev_cr = encode_block(cr_b, QC, H_DC_C, H_AC_C, prev_cr)

    if bitcnt > 0:
        emit_bits((1 << (8 - bitcnt)) - 1, 8 - bitcnt)

    out = bytearray()
    out += b"\xFF\xD8"
    out += b"\xFF\xE0" + struct.pack(">H5sBBHHBB", 16, b"JFIF\x00", 1, 1, 0, 1, 1, 0, 0)
    for qid, qtab in ((0, QY), (1, QC)):
        qzz = bytes(qtab[INV_ZZ[i]] for i in range(64))
        out += b"\xFF\xDB" + struct.pack(">HB", 67, qid) + qzz
    out += b"\xFF\xC0" + struct.pack(">HBHHB", 17, 8, height, width, 3)
    out += struct.pack(">BBB", 1, 0x11, 0)
    out += struct.pack(">BBB", 2, 0x11, 1)
    out += struct.pack(">BBB", 3, 0x11, 1)
    for tc_th, bits, vals in (
        (0x00, DC_LUM_BITS, DC_LUM_VALS),
        (0x10, AC_LUM_BITS, AC_LUM_VALS),
        (0x01, DC_CHR_BITS, DC_CHR_VALS),
        (0x11, AC_CHR_BITS, AC_CHR_VALS),
    ):
        payload = bytes([tc_th]) + bytes(bits) + bytes(vals)
        out += b"\xFF\xC4" + struct.pack(">H", len(payload) + 2) + payload
    out += b"\xFF\xDA" + struct.pack(">HB", 12, 3)
    out += struct.pack(">BB", 1, 0x00)
    out += struct.pack(">BB", 2, 0x11)
    out += struct.pack(">BB", 3, 0x11)
    out += bytes([0, 63, 0])
    out += scan
    out += b"\xFF\xD9"
    return bytes(out)


def generate_sample_psd(path: Path) -> None:
    width, height = 256, 256

    # Layer 1: Background Sky (256x256)
    l1_top, l1_left, l1_bottom, l1_right = 0, 0, 256, 256
    l1_w, l1_h = 256, 256
    l1_r = bytearray(l1_w * l1_h)
    l1_g = bytearray(l1_w * l1_h)
    l1_b = bytearray(l1_w * l1_h)
    l1_a = bytearray([255] * (l1_w * l1_h))
    for y in range(l1_h):
        for x in range(l1_w):
            i = y * l1_w + x
            l1_r[i] = int(18 + 38 * (x / l1_w))
            l1_g[i] = int(32 + 78 * (y / l1_h))
            l1_b[i] = int(84 + 120 * ((x + y) / (l1_w + l1_h)))

    # Layer 2: Accent Badge (160x160 centered at 48..208)
    l2_top, l2_left, l2_bottom, l2_right = 48, 48, 208, 208
    l2_w, l2_h = 160, 160
    l2_r = bytearray(l2_w * l2_h)
    l2_g = bytearray(l2_w * l2_h)
    l2_b = bytearray(l2_w * l2_h)
    l2_a = bytearray(l2_w * l2_h)
    for y in range(l2_h):
        for x in range(l2_w):
            i = y * l2_w + x
            border = x < 8 or x >= l2_w - 8 or y < 8 or y >= l2_h - 8
            cx, cy = x - l2_w / 2.0, y - l2_h / 2.0
            in_circle = (cx * cx + cy * cy) <= 44 * 44
            if border:
                l2_r[i], l2_g[i], l2_b[i], l2_a[i] = 250, 204, 21, 255
            elif in_circle:
                l2_r[i], l2_g[i], l2_b[i], l2_a[i] = 45, 212, 191, 255
            else:
                l2_r[i], l2_g[i], l2_b[i], l2_a[i] = 236, 72, 153, 230

    def pack_layer_record(name: str, top: int, left: int, bottom: int, right: int, ch_len: int) -> bytes:
        rec = bytearray()
        rec += struct.pack(">iiii", top, left, bottom, right)
        rec += struct.pack(">H", 4)
        for ch_id in (-1, 0, 1, 2):
            rec += struct.pack(">hI", ch_id, 2 + ch_len)
        rec += b"8BIMnorm"
        rec += struct.pack(">BBBB", 255, 0, 0, 0)
        name_bytes = name.encode("latin-1")[:255]
        pascal = bytes([len(name_bytes)]) + name_bytes
        while len(pascal) % 4 != 0:
            pascal += b"\x00"
        extra = struct.pack(">II", 0, 0) + pascal
        rec += struct.pack(">I", len(extra)) + extra
        return bytes(rec)

    def pack_channel_data(*channels: bytearray) -> bytes:
        out = bytearray()
        for ch in channels:
            out += struct.pack(">H", 0) + ch
        return bytes(out)

    layer_records = (
        pack_layer_record("Background Sky", l1_top, l1_left, l1_bottom, l1_right, l1_w * l1_h)
        + pack_layer_record("Accent Badge", l2_top, l2_left, l2_bottom, l2_right, l2_w * l2_h)
    )
    channel_data = (
        pack_channel_data(l1_a, l1_r, l1_g, l1_b)
        + pack_channel_data(l2_a, l2_r, l2_g, l2_b)
    )
    layer_info = struct.pack(">h", 2) + layer_records + channel_data
    if len(layer_info) % 2 == 1:
        layer_info += b"\x00"
    layer_and_mask = struct.pack(">I", len(layer_info)) + layer_info + struct.pack(">I", 0)

    comp_r = bytearray(l1_r)
    comp_g = bytearray(l1_g)
    comp_b = bytearray(l1_b)
    comp_a = bytearray([255] * (width * height))
    for y in range(l2_h):
        for x in range(l2_w):
            si = y * l2_w + x
            di = (l2_top + y) * width + (l2_left + x)
            a = l2_a[si] / 255.0
            comp_r[di] = int(l2_r[si] * a + comp_r[di] * (1.0 - a))
            comp_g[di] = int(l2_g[si] * a + comp_g[di] * (1.0 - a))
            comp_b[di] = int(l2_b[si] * a + comp_b[di] * (1.0 - a))

    psd = bytearray()
    psd += b"8BPS"
    psd += struct.pack(">H6sHIIHH", 1, b"\x00" * 6, 4, height, width, 8, 3)
    psd += struct.pack(">I", 0)
    psd += struct.pack(">I", 0)
    psd += struct.pack(">I", len(layer_and_mask)) + layer_and_mask
    psd += struct.pack(">H", 0) + comp_r + comp_g + comp_b + comp_a
    path.write_bytes(bytes(psd))


def generate_sample_ai(path: Path) -> None:
    # Page 1: uses OCGs /OC1 (Background Layer) and /OC2 (Vector Shapes)
    page1_stream = (
        "/OC /OC1 BDC\n"
        "0.95 0.96 0.99 rg 0 0 612 792 re f\n"
        "0.22 0.25 0.65 rg 36 676 540 80 re f\n"
        "1 1 1 rg BT /F1 24 Tf 56 718 Td (DesignViewer - Artboard 1) Tj ET\n"
        "0.85 0.88 1 rg BT /F1 12 Tf 56 694 Td (Background Layer - Toggle in Layers Panel) Tj ET\n"
        "EMC\n"
        "/OC /OC2 BDC\n"
        "0.18 0.83 0.75 rg 48 420 240 210 re f\n"
        "0.95 0.45 0.71 rg 324 420 240 210 re f\n"
        "0.12 0.16 0.24 RG 3 w 48 160 516 220 re S\n"
        "0.12 0.16 0.24 rg BT /F1 16 Tf 72 330 Td (Vector Shapes Layer - Pinch Zoom & Toggle Test) Tj ET\n"
        "0.35 0.40 0.50 rg BT /F1 12 Tf 72 296 Td (Page 1 of 2 - Portrait 612 x 792 pt) Tj ET\n"
        "EMC\n"
    ).encode("ascii")

    page2_stream = (
        "/OC /OC1 BDC\n"
        "0.09 0.11 0.18 rg 0 0 792 612 re f\n"
        "0.39 0.40 0.95 rg 40 492 712 80 re f\n"
        "1 1 1 rg BT /F1 24 Tf 60 532 Td (DesignViewer - Artboard 2) Tj ET\n"
        "0.90 0.92 1 rg BT /F1 12 Tf 60 508 Td (Landscape Presentation Board - 792 x 612 pt) Tj ET\n"
        "EMC\n"
        "/OC /OC2 BDC\n"
        "0.98 0.80 0.08 rg 60 120 200 320 re f\n"
        "0.18 0.83 0.75 rg 296 120 200 320 re f\n"
        "0.95 0.45 0.71 rg 532 120 200 320 re f\n"
        "0.09 0.11 0.18 rg BT /F1 14 Tf 90 280 Td (Column A) Tj ET\n"
        "0.09 0.11 0.18 rg BT /F1 14 Tf 326 280 Td (Column B) Tj ET\n"
        "0.09 0.11 0.18 rg BT /F1 14 Tf 562 280 Td (Column C) Tj ET\n"
        "EMC\n"
    ).encode("ascii")

    objects = [
        b"<< /Type /Catalog /Pages 2 0 R /OCProperties << /OCGs [9 0 R 10 0 R] /D << /BaseState /ON /ON [9 0 R 10 0 R] /Order [9 0 R 10 0 R] >> >> >>",
        b"<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 2 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 7 0 R >> /Properties << /OC1 9 0 R /OC2 10 0 R >> >> /Contents 5 0 R >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 792 612] /Resources << /Font << /F1 7 0 R >> /Properties << /OC1 9 0 R /OC2 10 0 R >> >> /Contents 6 0 R >>",
        b"<< /Length " + str(len(page1_stream)).encode("ascii") + b" >>\nstream\n" + page1_stream + b"endstream",
        b"<< /Length " + str(len(page2_stream)).encode("ascii") + b" >>\nstream\n" + page2_stream + b"endstream",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        b"<< /Title (DesignViewer Sample Illustration) /Creator (Adobe Illustrator 28.0) /Producer (Adobe PDF library 17.00) >>",
        b"<< /Type /OCG /Name (Background Layer) >>",
        b"<< /Type /OCG /Name (Vector Shapes) >>",
    ]

    pdf = bytearray()
    pdf += b"%PDF-1.4\n%\xe2\xe3\xcf\xd3\n"
    offsets = [0]
    for i, body in enumerate(objects, start=1):
        offsets.append(len(pdf))
        pdf += f"{i} 0 obj\n".encode("ascii") + body + b"\nendobj\n"

    xref_pos = len(pdf)
    pdf += f"xref\n0 {len(objects) + 1}\n".encode("ascii")
    pdf += b"0000000000 65535 f \n"
    for off in offsets[1:]:
        pdf += f"{off:010d} 00000 n \n".encode("ascii")
    pdf += (
        f"trailer\n<< /Size {len(objects) + 1} /Root 1 0 R /Info 8 0 R >>\n"
        f"startxref\n{xref_pos}\n%%EOF\n"
    ).encode("ascii")
    path.write_bytes(bytes(pdf))


def generate_sample_indd(path: Path) -> None:
    jpeg_bytes = _make_valid_jpeg_bytes(320, 220)
    b64_jpeg = base64.b64encode(jpeg_bytes).decode("ascii")

    indd_magic = bytes([
        0x06, 0x06, 0xED, 0xF5, 0xD8, 0x1D, 0x46, 0xE5,
        0xBD, 0x31, 0xEF, 0xE7, 0xFE, 0x74, 0xB7, 0x1D,
    ])
    header = bytearray(4096)
    header[0:16] = indd_magic
    header[16:24] = b"DOCUMENT"
    header[24] = 1

    xmp_packet = f"""<?xpacket begin="\xef\xbb\xbf" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/">
  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"
           xmlns:dc="http://purl.org/dc/elements/1.1/"
           xmlns:xmp="http://ns.adobe.com/xap/1.0/"
           xmlns:xmpGImg="http://ns.adobe.com/xap/1.0/g/img/"
           xmlns:xmpTPg="http://ns.adobe.com/xap/1.0/t/pg/"
           xmlns:stDim="http://ns.adobe.com/xap/1.0/sType/Dimensions#">
    <rdf:Description rdf:about="">
      <dc:title>
        <rdf:Alt>
          <rdf:li xml:lang="x-default">DesignViewer Magazine Spread</rdf:li>
        </rdf:Alt>
      </dc:title>
      <dc:format>application/x-indesign</dc:format>
      <xmp:CreatorTool>Adobe InDesign 19.5 (Windows)</xmp:CreatorTool>
      <xmp:CreateDate>2026-12-15T09:00:00Z</xmp:CreateDate>
      <xmp:ModifyDate>2026-12-15T12:30:00Z</xmp:ModifyDate>
      <xmpTPg:NPages>4</xmpTPg:NPages>
      <xmpTPg:MaxPageSize stDim:w="210" stDim:h="297" stDim:unit="Millimeters"/>
      <xmp:Thumbnails>
        <rdf:Alt>
          <rdf:li rdf:parseType="Resource">
            <xmpGImg:width>320</xmpGImg:width>
            <xmpGImg:height>220</xmpGImg:height>
            <xmpGImg:format>JPEG</xmpGImg:format>
            <xmpGImg:image>{b64_jpeg}</xmpGImg:image>
          </rdf:li>
        </rdf:Alt>
      </xmp:Thumbnails>
    </rdf:Description>
  </rdf:RDF>
</x:xmpmeta>
<?xpacket end="w"?>""".encode("utf-8")

    data = bytes(header) + xmp_packet + (b"\x00" * 256) + b"INDDPREV" + jpeg_bytes + (b"\x00" * 128)
    path.write_bytes(data)


def generate_sample_idml(path: Path) -> None:
    designmap_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Document xmlns:idPkg="http://ns.adobe.com/AdobeInDesign/idml/1.0/packaging"
          DOMVersion="19.0"
          Self="d"
          Name="DesignViewer Editorial Issue 01"
          StoryList="u201 u202 u203">
  <idPkg:Preferences src="Resources/Preferences.xml"/>
  <idPkg:Spread src="Spreads/Spread_u101.xml"/>
  <idPkg:Spread src="Spreads/Spread_u102.xml"/>
  <idPkg:Story src="Stories/Story_u201.xml"/>
  <idPkg:Story src="Stories/Story_u202.xml"/>
  <idPkg:Story src="Stories/Story_u203.xml"/>
</Document>
"""

    preferences_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<idPkg:Preferences xmlns:idPkg="http://ns.adobe.com/AdobeInDesign/idml/1.0/packaging" DOMVersion="19.0">
  <DocumentPreference PageWidth="595.276" PageHeight="841.89" PagesPerDocument="3"/>
</idPkg:Preferences>
"""

    metadata_xml = """<?xml version="1.0" encoding="UTF-8"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/">
  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"
           xmlns:dc="http://purl.org/dc/elements/1.1/"
           xmlns:xmp="http://ns.adobe.com/xap/1.0/">
    <rdf:Description rdf:about="">
      <dc:title><rdf:Alt><rdf:li xml:lang="x-default">DesignViewer Editorial Issue 01</rdf:li></rdf:Alt></dc:title>
      <xmp:CreatorTool>Adobe InDesign 19.0</xmp:CreatorTool>
    </rdf:Description>
  </rdf:RDF>
</x:xmpmeta>
"""

    spread_1_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<idPkg:Spread xmlns:idPkg="http://ns.adobe.com/AdobeInDesign/idml/1.0/packaging" DOMVersion="19.0">
  <Spread Self="u101" PageCount="1">
    <Page Self="p101" Name="1" GeometricBounds="0 0 841.89 595.276"/>
    <TextFrame Self="tf101" ParentStory="u201" Name="Cover Headline"/>
    <TextFrame Self="tf102" ParentStory="u202" Name="Typography &amp; Layout Notes"/>
  </Spread>
</idPkg:Spread>
"""

    spread_2_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<idPkg:Spread xmlns:idPkg="http://ns.adobe.com/AdobeInDesign/idml/1.0/packaging" DOMVersion="19.0">
  <Spread Self="u102" PageCount="2">
    <Page Self="p102" Name="2" GeometricBounds="0 0 841.89 595.276"/>
    <Page Self="p103" Name="3" GeometricBounds="0 595.276 841.89 1190.552"/>
    <TextFrame Self="tf103" ParentStory="u203" Name="Colophon &amp; Production Specs"/>
  </Spread>
</idPkg:Spread>
"""

    story_1_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<idPkg:Story xmlns:idPkg="http://ns.adobe.com/AdobeInDesign/idml/1.0/packaging" DOMVersion="19.0">
  <Story Self="u201" StoryTitle="Cover Headline">
    <ParagraphStyleRange>
      <CharacterStyleRange>
        <Content>DesignViewer Editorial Issue 01</Content>
        <Br/>
        <Content>Offline Adobe Creative Viewer for Samsung Galaxy Tab S10+</Content>
      </CharacterStyleRange>
    </ParagraphStyleRange>
  </Story>
</idPkg:Story>
"""

    story_2_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<idPkg:Story xmlns:idPkg="http://ns.adobe.com/AdobeInDesign/idml/1.0/packaging" DOMVersion="19.0">
  <Story Self="u202" StoryTitle="Typography &amp; Layout Notes">
    <ParagraphStyleRange>
      <CharacterStyleRange>
        <Content>Typography &amp; Layout Notes: Review spreads, stories, and copy with one-tap clipboard export.</Content>
      </CharacterStyleRange>
    </ParagraphStyleRange>
  </Story>
</idPkg:Story>
"""

    story_3_xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<idPkg:Story xmlns:idPkg="http://ns.adobe.com/AdobeInDesign/idml/1.0/packaging" DOMVersion="19.0">
  <Story Self="u203" StoryTitle="Colophon &amp; Production Specs">
    <ParagraphStyleRange>
      <CharacterStyleRange>
        <Content>Colophon &amp; Production Specs: A4 (595.276 x 841.89 pt), PNG export to Pictures/DesignViewer.</Content>
      </CharacterStyleRange>
    </ParagraphStyleRange>
  </Story>
</idPkg:Story>
"""

    with zipfile.ZipFile(path, "w") as zf:
        zf.writestr("mimetype", "application/vnd.adobe.indesign-idml-package", compress_type=zipfile.ZIP_STORED)
        zf.writestr("designmap.xml", designmap_xml, compress_type=zipfile.ZIP_DEFLATED)
        zf.writestr("Resources/Preferences.xml", preferences_xml, compress_type=zipfile.ZIP_DEFLATED)
        zf.writestr("META-INF/metadata.xml", metadata_xml, compress_type=zipfile.ZIP_DEFLATED)
        zf.writestr("Spreads/Spread_u101.xml", spread_1_xml, compress_type=zipfile.ZIP_DEFLATED)
        zf.writestr("Spreads/Spread_u102.xml", spread_2_xml, compress_type=zipfile.ZIP_DEFLATED)
        zf.writestr("Stories/Story_u201.xml", story_1_xml, compress_type=zipfile.ZIP_DEFLATED)
        zf.writestr("Stories/Story_u202.xml", story_2_xml, compress_type=zipfile.ZIP_DEFLATED)
        zf.writestr("Stories/Story_u203.xml", story_3_xml, compress_type=zipfile.ZIP_DEFLATED)


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    generate_sample_psd(OUT_DIR / "sample.psd")
    generate_sample_ai(OUT_DIR / "sample.ai")
    generate_sample_indd(OUT_DIR / "sample.indd")
    generate_sample_idml(OUT_DIR / "sample.idml")
    for name in ("sample.psd", "sample.ai", "sample.indd", "sample.idml"):
        p = OUT_DIR / name
        print(f"Generated {p} ({p.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()

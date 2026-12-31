#!/usr/bin/env python3
"""Read the real applicationId from an APK without the Android SDK.

The catalog pipeline uses this to refuse entries whose published packageName
does not match the APK that users will actually install.
"""

from __future__ import annotations

import io
import struct
import urllib.request
import zipfile
import zlib
from typing import Callable

USER_AGENT = "forkix-catalog/1.0"

RES_STRING_POOL_TYPE = 0x0001
RES_XML_TYPE = 0x0003
RES_XML_START_ELEMENT_TYPE = 0x0102
UTF8_FLAG = 1 << 8
TYPE_STRING = 0x03


def _u16(data: bytes, offset: int) -> int:
    return struct.unpack_from("<H", data, offset)[0]


def _u32(data: bytes, offset: int) -> int:
    return struct.unpack_from("<I", data, offset)[0]


def _decode_utf16_len(data: bytes, offset: int) -> tuple[int, int]:
    first = _u16(data, offset)
    if first & 0x8000:
        second = _u16(data, offset + 2)
        return ((first & 0x7FFF) << 16) | second, offset + 4
    return first, offset + 2


def _decode_utf8_len(data: bytes, offset: int) -> tuple[int, int]:
    first = data[offset]
    if first & 0x80:
        second = data[offset + 1]
        return ((first & 0x7F) << 8) | second, offset + 2
    return first, offset + 1


def parse_string_pool(data: bytes, offset: int) -> list[str]:
    header_size = _u16(data, offset + 2)
    chunk_size = _u32(data, offset + 4)
    string_count = _u32(data, offset + 8)
    flags = _u32(data, offset + 16)
    strings_start = _u32(data, offset + 20)
    utf8 = bool(flags & UTF8_FLAG)
    offsets_base = offset + header_size
    strings_base = offset + strings_start
    end = offset + chunk_size
    strings: list[str] = []
    for index in range(string_count):
        rel = _u32(data, offsets_base + index * 4)
        cursor = strings_base + rel
        if cursor >= end:
            strings.append("")
            continue
        if utf8:
            _, cursor = _decode_utf8_len(data, cursor)
            byte_len, cursor = _decode_utf8_len(data, cursor)
            raw = data[cursor : cursor + byte_len]
            strings.append(raw.decode("utf-8", errors="replace"))
        else:
            char_len, cursor = _decode_utf16_len(data, cursor)
            raw = data[cursor : cursor + char_len * 2]
            strings.append(raw.decode("utf-16le", errors="replace"))
    return strings


def read_package_from_axml(data: bytes) -> str:
    if len(data) < 8 or _u16(data, 0) != RES_XML_TYPE:
        raise ValueError("AndroidManifest.xml is not binary XML")
    offset = _u16(data, 2)
    strings: list[str] = []
    while offset + 8 <= len(data):
        chunk_type = _u16(data, offset)
        header_size = _u16(data, offset + 2)
        chunk_size = _u32(data, offset + 4)
        if chunk_size < 8 or offset + chunk_size > len(data):
            break
        if chunk_type == RES_STRING_POOL_TYPE:
            strings = parse_string_pool(data, offset)
        elif chunk_type == RES_XML_START_ELEMENT_TYPE and strings:
            name_idx = _u32(data, offset + 20)
            element = strings[name_idx] if 0 <= name_idx < len(strings) else ""
            if element == "manifest":
                attr_start = _u16(data, offset + 24)
                attr_size = _u16(data, offset + 26) or 20
                attr_count = _u16(data, offset + 28)
                attr_base = offset + 16 + attr_start
                for index in range(attr_count):
                    attr = attr_base + index * attr_size
                    attr_name_idx = _u32(data, attr + 4)
                    raw_idx = _u32(data, attr + 8)
                    attr_name = strings[attr_name_idx] if 0 <= attr_name_idx < len(strings) else ""
                    if attr_name != "package":
                        continue
                    if 0 <= raw_idx < len(strings) and strings[raw_idx]:
                        return strings[raw_idx]
                    value_type = data[attr + 15] if attr + 16 <= len(data) else 0
                    value_data = _u32(data, attr + 16) if attr + 20 <= len(data) else 0
                    if value_type == TYPE_STRING and 0 <= value_data < len(strings):
                        return strings[value_data]
        offset += chunk_size
        if header_size <= 0:
            break
    raise ValueError("package attribute not found in AndroidManifest.xml")


def read_package_from_apk_bytes(blob: bytes) -> str:
    with zipfile.ZipFile(io.BytesIO(blob)) as archive:
        manifest = archive.read("AndroidManifest.xml")
    return read_package_from_axml(manifest)


def read_package_from_apk_path(path: str) -> str:
    with zipfile.ZipFile(path) as archive:
        manifest = archive.read("AndroidManifest.xml")
    return read_package_from_axml(manifest)


def _http_range(url: str, start: int, end: int | None, timeout: int = 30) -> bytes:
    headers = {"User-Agent": USER_AGENT, "Accept": "*/*"}
    if end is None:
        headers["Range"] = f"bytes={start}-"
    else:
        headers["Range"] = f"bytes={start}-{end}"
    request = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read()


def _http_size(url: str, timeout: int = 30) -> int:
    headers = {"User-Agent": USER_AGENT, "Accept": "*/*"}
    request = urllib.request.Request(url, headers=headers, method="HEAD")
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            length = int(response.headers.get("Content-Length") or 0)
            if length > 0:
                return length
    except Exception:
        pass
    tail = _http_range(url, 0, 0, timeout=timeout)
    # Fallback: download nothing useful; caller will fetch the whole file.
    return 0 if not tail else 0


def _find_eocd(tail: bytes) -> int:
    signature = b"PK\x05\x06"
    index = tail.rfind(signature)
    if index < 0:
        raise ValueError("ZIP end of central directory not found")
    return index


def read_package_from_apk_url(
    url: str,
    fetch_range: Callable[[str, int, int | None], bytes] | None = None,
    fetch_all: Callable[[str], bytes] | None = None,
) -> str:
    """Return the APK package name, preferring HTTP Range reads."""
    getter = fetch_range or (lambda target, start, end: _http_range(target, start, end))

    def _all() -> bytes:
        if fetch_all:
            return fetch_all(url)
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "*/*"})
        with urllib.request.urlopen(request, timeout=60) as response:
            return response.read()

    try:
        size = 0
        try:
            size = _http_size(url)
        except Exception:
            size = 0
        if size <= 0:
            return read_package_from_apk_bytes(_all())
        tail_len = min(size, 65536 + 22)
        tail = getter(url, size - tail_len, size - 1)
        eocd_at = _find_eocd(tail)
        eocd = tail[eocd_at:]
        cd_size = _u32(eocd, 12)
        cd_offset = _u32(eocd, 16)
        central = getter(url, cd_offset, cd_offset + cd_size - 1)
        cursor = 0
        local_offset = None
        compressed_size = None
        compression = None
        while cursor + 46 <= len(central):
            if central[cursor : cursor + 4] != b"PK\x01\x02":
                break
            method = _u16(central, cursor + 10)
            comp_size = _u32(central, cursor + 20)
            name_len = _u16(central, cursor + 28)
            extra_len = _u16(central, cursor + 30)
            comment_len = _u16(central, cursor + 32)
            local_header = _u32(central, cursor + 42)
            name = central[cursor + 46 : cursor + 46 + name_len].decode("utf-8", errors="replace")
            if name == "AndroidManifest.xml":
                local_offset = local_header
                compressed_size = comp_size
                compression = method
                break
            cursor += 46 + name_len + extra_len + comment_len
        if local_offset is None or compressed_size is None:
            raise ValueError("AndroidManifest.xml missing from APK")
        local = getter(url, local_offset, local_offset + 30 + 512 + compressed_size)
        if local[:4] != b"PK\x03\x04":
            raise ValueError("invalid local ZIP header")
        name_len = _u16(local, 26)
        extra_len = _u16(local, 28)
        data_start = 30 + name_len + extra_len
        payload = local[data_start : data_start + compressed_size]
        if len(payload) < compressed_size:
            payload = getter(url, local_offset + data_start, local_offset + data_start + compressed_size - 1)
        if compression == zipfile.ZIP_STORED:
            manifest = payload
        elif compression == zipfile.ZIP_DEFLATED:
            manifest = zlib.decompress(payload, -15)
        else:
            raise ValueError(f"unsupported ZIP compression {compression}")
        return read_package_from_axml(manifest)
    except Exception:
        return read_package_from_apk_bytes(_all())


def packages_match(expected: str, actual: str) -> bool:
    return bool(expected) and bool(actual) and expected.strip() == actual.strip()


def _encode_utf16_string(value: str) -> bytes:
    encoded = value.encode("utf-16le")
    length = len(value)
    if length > 0x7FFF:
        prefix = struct.pack("<HH", 0x8000 | (length >> 16), length & 0xFFFF)
    else:
        prefix = struct.pack("<H", length)
    return prefix + encoded + b"\x00\x00"


def build_minimal_axml(package_name: str) -> bytes:
    """Build a tiny binary AndroidManifest.xml used by --self-test."""
    strings = ["manifest", "package", package_name]
    encoded = [_encode_utf16_string(item) for item in strings]
    offsets = []
    cursor = 0
    blob = b""
    for item in encoded:
        offsets.append(cursor)
        blob += item
        cursor += len(item)
    while len(blob) % 4:
        blob += b"\x00"
    string_data = blob
    header_size = 28
    offsets_size = 4 * len(strings)
    strings_start = header_size + offsets_size
    chunk_size = strings_start + len(string_data)
    pool = struct.pack(
        "<HHIIIIII",
        RES_STRING_POOL_TYPE,
        header_size,
        chunk_size,
        len(strings),
        0,
        0,
        strings_start,
        0,
    )
    pool += b"".join(struct.pack("<I", off) for off in offsets)
    pool += string_data

    # Start element for <manifest package="...">
    attr = struct.pack(
        "<IIIHBBI",
        0xFFFFFFFF,  # ns
        1,  # name index: package
        2,  # raw value index
        8,  # typed value size
        0,
        TYPE_STRING,
        2,
    )
    start_header_size = 16
    attr_start = 20
    start_chunk_size = 16 + attr_start + len(attr)
    start = struct.pack("<HHI", RES_XML_START_ELEMENT_TYPE, start_header_size, start_chunk_size)
    start += struct.pack("<II", 1, 0xFFFFFFFF)  # line, comment
    start += struct.pack("<II", 0xFFFFFFFF, 0)  # ns, name=manifest
    start += struct.pack("<HHHHHH", attr_start, 20, 1, 0, 0, 0)
    start += attr

    xml_header_size = 8
    xml_size = xml_header_size + len(pool) + len(start)
    xml = struct.pack("<HHI", RES_XML_TYPE, xml_header_size, xml_size) + pool + start
    return xml


def build_minimal_apk(package_name: str) -> bytes:
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        archive.writestr("AndroidManifest.xml", build_minimal_axml(package_name))
    return buffer.getvalue()

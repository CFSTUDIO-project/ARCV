# Archive support matrix

Status words are literal: **Implemented** = code exists; nothing here is marked *tested on device*.

| Format | Browse | Extract | Selective | Test | Create | Password (open) | Password (create) | Notes |
|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|---|
| ZIP (+ jar, apk, docx, epub, cbz…) | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ AES-256 / ZipCrypto | ✔ AES-256 | zip4j. "Store" = Deflate level 0. |
| 7z | ✔ | ✔ | ✔ | ✔ | ✔ LZMA2 / Copy | ✔ AES-256 | ✘ | Commons Compress can't write encrypted 7z. |
| TAR | ✔ | ✔ | ✔ | ✔ | ✔ | – | – | Listing streams the whole file. |
| TAR.GZ / .BZ2 / .XZ / .LZ4 | ✔ | ✔ | ✔ | ✔ | ✔ | – | – | Same. LZ4 is the framed format. |
| GZ / BZ2 / XZ / LZ4 (single file) | ✔ | ✔ | – | ✔ | ✔ | – | – | One virtual entry. |
| AR / DEB, CPIO | ✔ | ✔ | ✔ | ✔ | ✘ | – | – | Read-only. |
| Split volumes `name.ext.001…` | ✔ | ✔ | ✔ | ✔ | ✔ | – | – | Raw split (7-Zip/HJSplit style); joined into the cache before opening. Native `.z01` is not handled. |
| **RAR / RAR5** | ✘ | ✘ | ✘ | ✘ | ✘ | – | – | **Not supported.** No pure-Java RAR5 reader with a clearly compatible license; planned via libarchive (NDK, BSD-2). The app detects RAR and says so. |
| ISO, CAB, zstd, Brotli | ✘ | ✘ | | | | | | Not implemented. |

**Safety applied to every format:** Zip-Slip blocking, no links/devices, entry-count cap (2,000,000), zip-bomb ratio guard, declared-size enforcement, free-space checks, atomic `*.arcvpart` writes.

**Compression levels** map to codec presets: Store/Fast/Normal/Maximum/Ultra → Deflate 0/1/5/7/9, LZMA2 copy/1/5/6/7 (capped at 7 so phones don't run out of memory), gzip 0/1/6/9/9, bzip2 1/1/6/9/9.

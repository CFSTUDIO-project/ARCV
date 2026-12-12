# Security policy

ARCV opens untrusted archives, so extraction safety is treated as a core feature.

**Built-in protections** (all covered by unit tests in `app/src/test`):
- Zip-Slip: every entry path is normalised and canonicalised; entries that would land outside the destination are blocked and reported.
- No symlinks, hard links or device nodes are ever created from an archive.
- Zip-bomb guard: entries expanding more than 2000× (and ≥ 256 MiB) stop the extraction; declared sizes are enforced while streaming.
- Free-space pre-check and periodic checks while writing; partial files are written as `*.arcvpart` and removed on failure or cancel.
- Passwords stay in memory only, are never logged and never written to disk.

**Reporting a vulnerability:** please use GitHub's *private vulnerability reporting* (Security tab → "Report a vulnerability") instead of a public issue. Include the archive or steps that trigger the problem.

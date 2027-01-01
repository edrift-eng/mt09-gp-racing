# Binary assets are stored as base64

This repository was pushed through a GitHub connector that only
accepts UTF-8 text files (max 16 MiB per commit), so the game's
binary assets — packaged music/engine/FX audio (`.ogg`), texture
atlases (`.png`/`.webp`), the Gen 4 model (`gen4_vtx.bin`), launcher
icons, the intro montage video (`.mp4`) and model renders — are committed as base64 text:

- `<path>.b64` for most files
- `<path>.b64.part001`, `.part002`, ... for large files

**After cloning, restore them before building:**

```sh
python3 decode-assets.py          # restore + verify sha256 checksums
python3 decode-assets.py --clean  # optional: also remove the .b64 files
```

`assets-manifest.json` lists every binary file with its size, sha256
and base64 part files. The decode script verifies each restored file
byte-for-byte and fails loudly on any mismatch.

Snapshot of MT-09 GP Racing **v1.9.32** (local commit `abdf4c7`).
The Gen 4 model is "2025 Yamaha MT-09 SP V4" by VTX, CC BY-NC-SA —
see README credits. Non-commercial/share-alike terms apply to it.

# QA matrix

Run `python3 scripts/check_privacy.py` on both source and merged app manifests. Confirm the installed package has no INTERNET or ACCESS_NETWORK_STATE permission.

Device checks (Android 8, 11, 13 and 14/15 recommended):
- Deny all media permissions, select a local folder, confirm only granted folder contents appear.
- On 14+, grant selected photos, then change permissions. Confirm partial access, refresh, and revocation.
- Airplane mode: cold launch, open JPG/PNG/WebP/BMP, rotate/flip/crop and export.
- Open GIF and animated WebP, toggle playback (API 28+). Check static preview on API 26.
- Add HEIC, AVIF, APNG, SVG, ICO, baseline TIFF and a RAW file with embedded JPEG; check expected results against README. Test malformed and oversized files; failures should show placeholder.
- Search and sort large libraries. Toggle favorites and hidden albums, restart and confirm persistence.
- Rename, copy, move and delete in MediaStore and SAF; refuse system confirmation and verify original unchanged. Confirm moving creates a complete copy before deletion.
- Export PNG and inspect EXIF externally; confirm original GPS tags absent. Confirm original file bytes unchanged.
- Set PIN, background, return, check lock; wrong PIN, correct PIN and biometric success/cancel. Clear app data and confirm original pictures remain.
- Choose cloud document provider, confirm app rejects the URI. Clear temporary sanitized copies.
- Turn screen off/on while locked. Verify screenshots and task snapshots stay blocked. Rotate device; verify layout and crash-free operation.

Automated device tests cover native PNG/JPEG/WebP round trip, ICO, TIFF, malformed inputs and editing transforms. JVM tests cover extension recognition and rejection. Actual compatibility depends on Android device and codec version.

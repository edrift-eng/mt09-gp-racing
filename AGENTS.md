# MT-09 GP Racing — agent notes

- Standing instruction from Justin (2027-01-01): "Push new builds
  automatically". After delivering each new build, push it to
  https://github.com/edrift-eng/mt09-gp-racing (main) without asking,
  using the base64-chunked-assets snapshot workaround (binary assets as
  .b64 text + assets-manifest.json + decode-assets.py; see ASSETS.md).
  Justin (2027-01-01): "Always grant you permission to upload to
  github" — standing permission, do not ask again. (System approval
  cards may still appear; that is runtime, not a question to re-ask.)
- Staging snapshot: ~/workspace/mt09-gp-racing-github-staging with sync
  record ~/workspace/mt09-gp-racing-github-staging.muse-github-snapshot-sync.json
  (sync record is never pushed).

# Course Hub Android — Project Rules

## Release & Push Workflow (Permanent Rule)
1. **Before every push**, bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. **After `git push`**, run `gh run watch --exit-status`.
   - If any build fails, read `gh run view --log-failed`, fix the code, and push again until it passes (max 5 retries).
3. **Once `main` passes**, push tag `v<versionName>`:
   ```bash
   git tag -f v<versionName> && git push -f origin v<versionName>
   ```
4. **Include `VERSION_NAME` and `VERSION_CODE` in the GitHub release notes** (e.g., `VERSION_NAME: <versionName>` and `VERSION_CODE: <versionCode>` so `AppUpdater` can parse them).

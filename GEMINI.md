# Course Hub Android — Project Rules

## Release & Push Workflow (Permanent Rule)
1. **Before every push**, bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. **After `git push`**, run `gh run watch --exit-status`.
   - If any build fails, read `gh run view --log-failed`, fix the code, and push again until it passes (max 5 retries).
3. **Once `main` passes**, push tag `v<versionName>`:
   ```bash
   git tag -f v<versionName> && git push -f origin v<versionName>
   ```
4. **Include `VERSION_NAME` and `VERSION_CODE` in the GitHub release notes** (e.g., `VERSION_NAME: <versionName>` and `VERSION_CODE: <versionCode>` so `AppUpdater` can parse them; if missing, run `gh release edit v<versionName>`).
5. **Post-push & status-check auto-release verification**:
   - After every push—or whenever checking repo status—verify:
     - Latest `main` workflow run: `gh run list --branch main --limit 1 --json status,conclusion,headSha`
     - Version in `app/build.gradle.kts`: `versionName` and `versionCode`
     - Release state: `gh release view v<versionName> --json tagName,targetCommitish,assets`
   - If the latest `main` run is green (`success`) and either the release does not exist, points to an older commit, or lacks an `.apk` asset, immediately create and push the tag (`git tag -f v<versionName> && git push -f origin v<versionName>`), watch `gh run watch --exit-status` until the APK release workflow finishes, and ensure `VERSION_NAME: <versionName>` and `VERSION_CODE: <versionCode>` are in the release body (`gh release edit v<versionName>`).

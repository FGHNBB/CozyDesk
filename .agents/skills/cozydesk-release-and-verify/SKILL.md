---
name: cozydesk-release-and-verify
description: >-
  Use when building, linting, unit-testing, verifying APK signatures, syncing
  GitHub tags/releases, or troubleshooting Windows Gradle/Lint issues in the
  CozyDesk Android repository.
---

# CozyDesk Verification & Release Runbook

## 1. Local Verification Gate (JDK 17 / Gradle 8.11.1)

Run all checks before committing or releasing:

- **macOS / Linux**:
  ```bash
  ./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
  ```
- **Windows PowerShell 5.1** (use `;`, never `&&`; note sandbox may block `C:\Users\<user>\.gradle\gradle.properties` with Access Denied):
  ```powershell
  .\gradlew.bat testDebugUnitTest; .\gradlew.bat lintDebug; .\gradlew.bat assembleDebug
  ```
- If `lintDebug` fails with `NumberFormatException: For input string: "37.2"`, confirm `android.experimental.lint.version=8.13.0` is present in `gradle.properties`.

## 2. Signing Architecture (Never Commit Secrets)

- **CI Release Signing (Primary)**: Pushing a `v*` tag (or running `workflow_dispatch`) triggers `.github/workflows/release.yml`, which reads:
  - `SIGNING_KEY_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`
- **Local Fallback Signing**: `app/build.gradle.kts` checks `KEYSTORE_FILE`/`SIGNING_*` env vars first, then gitignored `keystore.properties` (pointing to gitignored `keystore/cozydesk-release.jks`), and otherwise outputs an unsigned APK.
- Always verify tracked files contain no secrets before pushing:
  ```powershell
  git ls-files | Select-String -Pattern 'keystore|\.jks|base64'
  ```

## 3. APK Signature Verification

```powershell
$apksigner = 'C:\Android\Sdk\build-tools\35.0.0\apksigner.bat'
& $apksigner verify --verbose --print-certs 'app\build\outputs\apk\release\app-release.apk'
```

Confirm APK Signature Scheme v2 is `true`.

## 4. Windows GitHub CLI Gotchas

- Always run `gh` via the plugin wrapper (`gh.cmd`), never combine `gh` and `git` on the same command line.
- Avoid escaped `\n` inside `--jq` single-quoted strings in PowerShell 5.1; project simple arrays/fields instead.
- Check `git fetch origin --tags --force` before syncing when remote history has been rewritten (e.g., commit author normalization with `.gitattributes` `eol=lf`).

## 5. AOCI Index Check

- `.gitattributes` enforces `eol=lf` so AOCI raw-byte hashes match across OSes.
- Compare `git log` against `aoci.code.txt` before relying on cached metadata (e.g., `versionCode`, new UI components).

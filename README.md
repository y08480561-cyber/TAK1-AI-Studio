# TAK1 AI Studio

Offline-capable native Android project studio built with Kotlin, Jetpack Compose, Material 3, Room, and DataStore.

## License & Attribution

Licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
Based on the open-source **VibeApp (意造)** Android studio architecture and rebranded/extended as **TAK1 AI Studio** with an offline **Paste & Build** workflow and Persian (RTL) localization.

## What Works On-Device vs. On a Desktop Host

| Capability | Runs On-Device? | Notes |
| --- | --- | --- |
| **Multi-file Paste & Build Import** | Yes (Offline) | Supports `### path/to/file` blocks and JSON manifests `{"files":[{"path":"...","content":"..."}]}`. No API key or network required. |
| **Path & Payload Safety Checks** | Yes (Offline) | Rejects absolute paths, `..` traversal, backslashes, control characters, drive letters, duplicate paths, symlinks, >100 files, >512 KB/file, or >1 MB total. Never executes shell commands from pasted files. |
| **Transactional Apply, Snapshot & Undo** | Yes (Offline) | Creates a pre-apply workspace snapshot, rolls back completely on write failure, and supports one-tap Undo. |
| **Project Validation** | Yes (Offline) | Parses XML resources via `XmlPullParser`, indexes `R.*` symbols, checks `@string`/`@color`/`R.*` references, validates Java brace/paren/class structure, and detects Android Gradle files. |
| **Source ZIP Export** | Yes (Offline) | Packages the workspace and generated `R.java` symbol stub into a shareable ZIP archive with a SHA-256 checksum (checksum only, not APK signing). |
| **Actual APK Compilation, Signing & Install** | **No** (Host required) | Compiling DEX bytecode, running host Gradle, signing APKs, running emulators, or installing APKs requires **Android Studio** or a host **Gradle + JDK + Android SDK** machine. `REQUEST_INSTALL_PACKAGES` is omitted for Google Play Creator Program compliance. |

## Paste & Build Formats

### 1. Path-Delimited Format
```text
### src/main/res/values/strings.xml
<resources>
    <string name="app_name">My App</string>
</resources>

### src/main/java/com/vibe/generated/myapp/MainActivity.java
package com.vibe.generated.myapp;
...
```

### 2. JSON Manifest Format
```json
{
  "files": [
    {
      "path": "src/main/res/values/strings.xml",
      "content": "<resources><string name=\"app_name\">My App</string></resources>"
    }
  ]
}
```

## Optional AI Features

AI provider integrations (OpenAI, Anthropic, Google Gemini, Qwen, Ollama/OpenAI-compatible endpoints) are strictly optional. **Paste & Build**, project management, code editing, validation, snapshots/undo, and ZIP export all work completely offline with zero API keys.

## Running Unit Tests

```bash
./gradlew :app:testDebugUnitTest
```

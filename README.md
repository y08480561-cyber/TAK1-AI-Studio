# VibeApp (Android Studio Edition)

Native Kotlin + Jetpack Compose Android app studio for creating, editing, snapshotting, and validating Java + XML Android projects directly on device.

## Key Features

- **Multi-Provider AI Agent Loop**: Real OkHttp tool-calling clients for OpenAI, Anthropic, Google Gemini, Qwen, and Ollama/OpenAI-compatible endpoints, with live step visibility, collapsible reasoning blocks, and connection testing.
- **Real Project Workspaces**: Create projects from starter templates (`Empty Activity`, `Interactive Counter`, `Quick Notes`, `Habit Dashboard`), browse/edit/create/delete Java & XML files in a monospace editor, insert UI pattern blocks, and preview layouts with a live XML wireframe renderer.
- **Snapshots & Project Memo**: Automatic pre-turn workspace checkpoints for one-tap Undo / Restore, plus editable `.vibe/intent.md` project memos.
- **5-Stage Validation & Export Pipeline**: Real `RESOURCE -> COMPILE -> DEX -> PACKAGE -> SIGN` pipeline using `XmlPullParser`, R-symbol cross-checking, Java syntax validation, exportable ZIP packaging via `FileProvider`, and SHA-256 checksums.
- **Adaptive Material 3 UI**: Edge-to-edge layout switching between `NavigationBar` and `NavigationRail`, local Google Fonts (`Space Grotesk`, `Inter`, `JetBrains Mono`), light/dark/system themes, and dynamic color support.

## Compliance Notes

- Direct APK sideloading (`REQUEST_INSTALL_PACKAGES`) is omitted for Google Play Creator Program compliance; validated project bundles can be exported and shared as ZIP archives.

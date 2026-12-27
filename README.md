# Kira UI Kit (`kira-bots/kira-ui-kit`)

Design system foundation and BiDi/RTL-safe Markdown engine for **Kira Bot**, built with Compose Multiplatform for Android, Desktop JVM, and iOS.

---

## 1. Role in the 9-Repository Ecosystem

| Module (Maven Coordinate) | Targets | Responsibility |
| :--- | :--- | :--- |
| `dev.kira.ui:kira-ui-kit` | Android, Desktop JVM, iOS | Design tokens (`KiraColors`, `KiraTypography`, `KiraSpacing`, `KiraRadius`, `KiraMotion`), `KiraTheme`, `ReducedMotion`, `LocalAppLocale`, `KiraSheetSizing`, `KiraKeyboardDismiss` (`Modifier.kiraDismissKeyboardOnEmptyTap`), `KiraWindowSemantics`, `TextFieldSync`, `FileSaver`, `KiraSectionActionHeader` |
| `dev.kira.ui:kira-markdown` | Android, Desktop JVM, iOS | Pure KMP block & inline Markdown parser (`MarkdownParser`, `InlineMarkdown`), syntax highlighter, and Arabic/English BiDi direction detection (`BidiText`, `isFirstStrongRtl`) |

Sibling repos: `kirabot`, `kira-daemon`, `kira-cdp`, `kira-browser-kit`, `kira-llm-kit`, `kira-security-kit`, `kira-mcp-kit`, `kira-agent-core`.

---

## 2. Core Contracts & UI Invariants

1. **Contrast & Token Discipline (`KiraTokens.kt`, `KiraContrastTest.kt`):**
   - Dark and Light palettes are unit-tested for WCAG contrast compliance across surface, elevated surface, primary/accent pills, warning, and danger tones.
2. **Non-Intrusive Empty-Space Keyboard Dismiss (`KiraKeyboardDismiss.kt`):**
   - `Modifier.kiraDismissKeyboardOnEmptyTap(dismissOnScrollDown = true)` uses `PointerEventPass.Final` + touch-slop filtering so child buttons, text fields, switches, scrolling, and sheet drag-to-dismiss gestures consume input first, while tapping empty background space reliably clears focus and calls `dismissPlatformKeyboard()` (including iOS `UISheetPresentationController` modal sheets).
3. **Sheet Surface Sizing (`KiraSheetSizing.kt`):**
   - Handles UIKit page sheets (`sheetFillsPresentationSurface = true` on iOS) vs Material wrap-height sheets on Android/Desktop so iOS sheets paint cleanly edge-to-edge without white gaps or double IME insets.
4. **Arabic RTL & BiDi Markdown (`kira-markdown`):**
   - Detects per-block first-strong RTL characters (`isFirstStrongRtl`) so mixed Arabic/English messages, headings, bullets, tables, and inline code spans render with proper visual alignment and punctuation ordering without reversing code blocks.
5. **Accessibility & Reduced Motion:**
   - Exposes `LocalKiraReducedMotion` so animated surfaces (such as voice visualizers) degrade gracefully to static frames when OS reduced motion is active or when idle.

---

## 3. Zero-macOS Linux CI & Publishing

- Built, tested (`KiraContrastTest`, `TextFieldSyncTest`, `KiraMarkdownTest`), and iOS-klib cross-compiled exclusively on **`ubuntu-24.04`** (`.github/workflows/ci.yml`).
- Tagging `vX.Y.Z` publishes `kira-ui-kit` and `kira-markdown` to GitHub Packages (`https://maven.pkg.github.com/kira-bots/kira-ui-kit`).
- Consumed by `kirabot` via `kira-ui-kit = "0.1.1"` in `gradle/libs.versions.toml`.

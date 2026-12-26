# kira-ui-kit

Standalone Compose Multiplatform UI kit & Markdown/BiDi engine extracted from `kira-bots/kirabot` (`Android`, `Desktop JVM`, `iOS`).

## Modules (`dev.kira.ui`)

- `kira-markdown`: Pure-Kotlin Markdown block parser (headings, tables, fenced code, quotes, nested lists, HR, citation wire stripping), Unicode BiDi/RTL paragraph & inline-code isolation (`LRI`/`PDI`), inline Markdown formatting, and syntax highlighting.
- `kira-ui-kit`: Design tokens (`KiraColors`, `KiraTypography`, `KiraSpacing`, `KiraRadius`, `KiraMotion`), `KiraTheme`, `ReducedMotion`, `LocalAppLocale`, `KiraMobileScaffold`, `KiraSheetSizing`, `KiraWindowSemantics`, `TextFieldSync`, `FileSaver`, `KiraSectionActionHeader`, and `KiraAuraOrb`.

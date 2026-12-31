# ScrcpyDroid Agent & Developer Guide

## UI Design & Code Quality Contract

This project strictly follows the shared specification in `my-designs`:
- Design System: `../my-designs/android.md` (`/home/zax4r0/github/my-designs/android.md`)
- Code Quality & Architecture: `../my-designs/code-quality.md` (`/home/zax4r0/github/my-designs/code-quality.md`)

### Mandatory Rules (Do Not Violate)
1. **Material 3 Expressive Native:** Use `MaterialExpressiveTheme`, `MotionScheme.expressive()`, `MaterialShapes`, `Icons.Rounded.*` / `Icons.AutoMirrored.Rounded.*`, downloadable `Roboto Flex` + `Roboto Mono`.
2. **Tonal Separation — Zero Boxy Borders:** Never add `1.dp` `outlineVariant` borders to `ConnectedGroup` rows, Hero cards, or normal status pills. Use `surfaceContainerLow` + `3.dp` gaps + `24.dp` outer / `6.dp` inner corners.
3. **Exact Spacing Tokens:** Use `AppSpacing` (`16.dp` screen gutter, `24.dp` section gap, `20.dp` below hero/tabs, `16×14.dp` row padding, `40.dp` icon well, `48.dp` min touch target, `56.dp` primary action). No arbitrary dp literals.
4. **TopAppBar & Hero Discipline:** Max 1 borderless status pill in TopAppBar. Hero detail pill must stay 1 short line (`48.dp` bottom reserve above floating tabs). Derive hero badge color from theme (`tertiaryContainer` / `status.warningContainer`), never hardcoded `#FFE096`. Floating tab capsule uses `surfaceContainerHigh` + `4.dp` shadow in dark mode.
5. **Restrained Status Badges:** Do not put green `SAFE` pills on every normal toggle row. Show compact badges only for `Caution`, `High Risk`, or non-default states.
6. **File-Size Limit:** Target `120–260` lines/file. Soft ceiling `350` lines. **Hard max `400` lines** — split screens into `ui/<feature>/{Screen,Sections,Dialogs,DeviceCards}.kt` (or `ui/screens/<feature>/...`) and services into engine/receiver/notification helpers.
7. **Canonical `ui/theme/` & `ui/components/`:** Keep `Color.kt`, `Fonts.kt`, `Motion.kt`, `Shapes.kt`, `Spacing.kt`, `Type.kt`, `Theme.kt` separate and identical in structure across all apps.
8. **Compose & Comments:** Use `@Immutable` state, `collectAsStateWithLifecycle()`, `key` + `contentType` in lazy lists, `LocalReducedMotion`, and `WindowInsets.safeDrawing` once at root `Scaffold`. Add concise KDoc on public components/states/workarounds; inline comments explain *why*, never *what*.
9. **Adaptive Icons:** Always ship 3-layer `VectorDrawable` icons (`background`, `foreground`, API 33+ `evenOdd` `monochrome`) — never raster PNG mipmaps.
10. **Verify Before Done:** Run `./gradlew testDebugUnitTest assembleDebug` and visually check Light, Dark, AMOLED, `200%` font scale, RTL, and bottom-scroll clearance.

### Project Guardrails
- Do **not** alter scrcpy protocol, video decoder, ADB transport, or OTA installation behavior during UI-only refactors.

package dev.scrcpydroid.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Canonical 4dp/8dp spacing ladder for all screens and shared components.
 * Never hardcode odd values (e.g., 11.dp, 13.dp, 17.dp) in screens.
 */
object AppSpacing {
    // Screen & pane layout
    val ScreenHorizontal = 16.dp       // Outer gutter on phones (< 600dp)
    val ScreenHorizontalWide = 24.dp   // Outer gutter on tablets (>= 600dp)
    val ScreenTop = 8.dp               // Space between TopAppBar and first hero/content
    val ScreenBottom = 24.dp           // Minimum scroll clearance above nav bar / safe area
    val SinglePaneMaxWidth = 680.dp    // Centered reading column cap on tablets/foldables
    val TwoPaneBreakpoint = 720.dp     // Switch NavigationBar -> NavigationRail / two-pane
    val TwoPaneMaxWidth = 1200.dp

    // Vertical rhythm
    val SectionGap = 24.dp             // Between major titled sections
    val HeroToContent = 20.dp          // Below Hero (or floating tabs capsule) to next item
    val ItemGap = 12.dp                // Between standalone cards or action blocks
    val ConnectedGap = 3.dp            // Tight gap between rows inside a ConnectedGroup
    val LabelToValue = 4.dp            // Kicker -> title or title -> subtitle
    val InlineGap = 8.dp               // Between sibling buttons, chips, or icon + text

    // Internal container padding
    val CardPadding = 16.dp            // Feature / bento / dialog cards
    val HeroPaddingHorizontal = 24.dp  // Hero card side padding
    val HeroPaddingTop = 24.dp
    val HeroPaddingBottomNoTabs = 24.dp
    val HeroPaddingBottomWithTabs = 48.dp // Guarantees clearance above hills + floating tabs
    val RowPaddingHorizontal = 16.dp   // Connected list / toggle row horizontal padding
    val RowPaddingVertical = 14.dp     // Connected list / toggle row vertical padding
    val RowMinHeight = 68.dp           // Comfortable single-row M3 list height
    val SectionHeaderPaddingStart = 4.dp  // Aligns header optically with 24dp card curves
    val SectionHeaderPaddingBottom = 8.dp

    // Component sizing
    val TouchTargetMin = 48.dp         // Mandatory minimum interactive target
    val PrimaryActionHeight = 56.dp    // Full-width pill CTA + icon square button
    val IconWellSize = 40.dp           // Leading icon container in list/toggle rows
    val IconWellGlyph = 22.dp          // Icon glyph inside IconWellSize
    val IconWellCornerInactive = 14.dp // Rounded square when inactive
    val HeroBadgeSize = 72.dp          // Scalloped decorative polygon inside Hero
    val HeroBadgeGlyph = 32.dp
    val FloatingTabOverlap = 28.dp     // Capsule overlap over lower Hero edge
    val FloatingTabInset = 5.dp        // Padding inside floating tab capsule
}

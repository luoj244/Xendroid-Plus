package xendroid.compose.ui.x360

/*
 * How the player floats on the social page when selected: how high, how it swells, and what the shadow on
 * the floor does meanwhile. Pure numbers, so they are tested without a screen.
 */

/** How high a selected figure hovers, as a fraction of its own height. */
internal const val X360_FLOAT = 0.05f

/** How far it swells above that, at the top of the slow bob. */
internal const val X360_BOB = 0.012f

/**
 * How far above the floor a figure is, as a fraction of its height: [rise] is 0 on the floor and 1
 * hovering (a spring, so it may overshoot a little either way, and a figure never sinks below the
 * floor), [bob] the slow swell from 0 to 1 while it hovers.
 */
internal fun x360Hover(rise: Float, bob: Float): Float = rise.coerceAtLeast(0f) * (X360_FLOAT + bob.coerceIn(0f, 1f) * X360_BOB)

/** How wide the shadow on the floor stays while the figure is [lift] off it: 1 standing, tighter higher up. */
internal fun x360ShadowSpread(lift: Float): Float = 1f - 0.3f * (lift / X360_FLOAT).coerceIn(0f, 1.3f)

/** How dark that shadow is next to the standing figure's (1): fading as it hovers. */
internal fun x360ShadowStrength(lift: Float): Float = 1f - 0.5f * (lift / X360_FLOAT).coerceIn(0f, 1.3f)

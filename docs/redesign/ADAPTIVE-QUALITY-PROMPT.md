# The owner's adaptive visual quality prompt (2026-12-20)

Sent with the buttons prompt (N-340) in session `01U8AQVctq`, for the **next** session: "Do the buttons in this
session, we'll implement effect control option in next session, send me the apk file then." Copied word for word
below. The buttons it refers to are drawn in `app/src/main/java/dev/nostafobic/qefto/design/ButtonGlass.kt`. The
owner's lead-in: "This button effects will consume high gpu and will be heavy on android, so add this option in
"You" Section:"

---

PRISM — Adaptive Visual Quality System

Objective

Implement an automatic, performance-aware visual rendering system that dynamically adjusts expensive visual effects based on device capabilities and actual runtime performance.

The immediate use case is optimizing frosted-glass buttons, backdrop blur, transparency, shadows and related rendering effects.

The system must preserve PRISM's visual identity across all devices while preventing unnecessary GPU, CPU, memory and battery consumption.

1. Architecture

Create a centralized Adaptive Visual Quality Engine.

It should expose a reusable rendering-quality profile to UI components rather than allowing individual components to perform their own device detection.

Support three quality profiles:

- HIGH: Full supported visual effects.
- BALANCED: Reduced-cost visual effects.
- BASIC: Minimal-cost rendering with visual fallbacks.

The quality engine must be independent of the theme system.

2. Initial Device Assessment

Evaluate available signals:

- Android API level and supported rendering capabilities.
- Hardware acceleration.
- Available graphics capabilities where reliably detectable.
- Memory class and current memory pressure.
- Device performance classification.
- Thermal status.
- Other relevant platform capabilities.

Do not classify devices using RAM capacity alone.

Do not assume that every newer device has equally capable GPU performance.

Do not perform expensive benchmarks during startup.

3. Runtime Performance Adaptation

Monitor actual rendering performance using lightweight platform-supported mechanisms.

Consider:

- Sustained slow frames.
- Frame deadline misses.
- Repeated rendering delays.
- Memory pressure.
- Thermal throttling.

Use appropriate thresholds, hysteresis and cooldown periods.

Do not downgrade quality based on a single dropped frame.

Do not continuously switch between profiles.

Restore quality gradually after sustained recovery.

Respect Android lifecycle events and avoid unnecessary background monitoring.

4. Effect Mapping

HIGH

- Supported backdrop blur.
- Full frosted-glass translucency.
- Subtle edge highlights.
- Normal elevation and shadows.
- Smooth state transitions.

BALANCED

- Reduced blur radius or simplified blur implementation.
- Optimized translucent surfaces.
- Reduced shadow complexity.
- Simplified decorative transitions.
- Preserve interaction feedback.

BASIC

- Disable expensive real-time backdrop blur.
- Use theme-aware translucent or solid surface fallbacks.
- Remove unnecessary decorative highlights.
- Minimize shadow rendering.
- Retain essential ripple and interaction feedback.

The fallback must still look intentional and premium, not like a broken or unfinished version of the interface.

5. Scope

Initially apply the system to expensive visual effects associated with buttons:

- Backdrop blur.
- Glass transparency.
- Decorative highlights.
- Shadows and elevation.
- Nonessential animations.

Do not disable essential UI functionality, accessibility, typography, navigation or interaction feedback.

Keep the architecture extensible for future visual effects, but do not automatically redesign or modify unrelated components in this task.

6. Theme Compatibility

- Preserve every existing theme.
- Derive fallback surfaces from active theme tokens.
- Maintain appropriate text and icon contrast.
- Never hardcode colours.
- Ensure all three quality profiles work with every theme.

Changing rendering quality must never change the selected theme.

7. Technical Requirements

- Use a centralized quality manager or equivalent architecture.
- Expose observable quality-profile state to relevant UI components.
- Avoid repeated hardware detection.
- Avoid unnecessary allocations and background tasks.
- Respect application lifecycle.
- Avoid expensive per-frame calculations.
- Avoid additional dependencies unless genuinely necessary.
- Ensure graceful fallback when platform capabilities are unavailable.

8. User Control and Debugging

The system should operate automatically without requiring ordinary users to configure it.

However, provide an internal developer/debug override to test HIGH, BALANCED and BASIC profiles independently.

Do not expose an unnecessary hidden user-facing settings menu.

The automatic system must never override a profile explicitly selected through the developer/debug override.

9. Verification

Test:

- All three rendering profiles.
- Multiple existing themes.
- Devices with different hardware capabilities.
- Unsupported blur implementations.
- Thermal throttling.
- Memory pressure.
- Runtime quality transitions.
- Application backgrounding and resuming.

Verify that performance adaptation does not introduce flickering, excessive recomposition, memory leaks or visual inconsistencies.

Do not claim performance improvements without measurements.

Final Objective

Deliver one centralized adaptive rendering system that preserves PRISM's premium visual identity while intelligently reducing rendering complexity when necessary.

Prioritize actual rendering performance over arbitrary hardware specifications.

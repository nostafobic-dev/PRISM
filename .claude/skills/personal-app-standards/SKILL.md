---
name: personal-app-standards
description: Owner's personal app development standards - design language (colour roles, type, icons), UI/UX patterns, motion and loading-state rules, accessibility, engineering and workflow conventions. Use when building, redesigning, reviewing or polishing any app screen, component, navigation, form, dashboard, financial or data-dense screen or landing page; when choosing colours, fonts, icons, animations or loading, error and success states; or when planning app structure. Keeps output distinctive instead of generic AI-looking UI. Not for backend-only or non-UI scripting unless architecture or workflow is involved.
---

# Personal App Standards (v1.2, 2026-12-05)

How the owner wants apps to look, behave and be built. Extracted from the owner's written brief, 14 saved reference videos, 3 app screenshots and published design and engineering material on 9 well-known apps, not dictated rule by rule, so every rule carries an evidence tag. Do not treat a reference's styling as a mandate or copy any app: only the tagged rules below are standards.

## 0. How to apply this skill

| Tag | Meaning | Obligation |
|---|---|---|
| [E] | Owner's own written statement | MUST |
| [O] | Objective requirement (accessibility, security, reliability) | MUST, never traded for style |
| [R] | Same principle in 2+ independent references | SHOULD, deviate only with a stated reason |
| [S] | Strongly implied by several examples, never stated | PREFER |
| [U] | Single source, tutorial or unverified | MAY, optional, confirm before relying |

Source IDs after a tag point to the owner's project evidence log; you do not need them to follow a rule. V01-V14 are videos, IMG1-IMG3 are screenshots (Coinbase, Binance, Spotify), A1-A9 are app studies (Coinbase, Binance, Spotify, Notion, Linear, Arc Search, Duolingo, Revolut, Airbnb) from the companies' own published material unless noted.

**Precedence:** (1) the owner's instruction in the current request; (2) [O] rules; (3) the target project's existing design system, tokens, stack and conventions; (4) this skill by tag strength; (5) the decision procedure in section 10. If existing code violates an [O] rule, fix it within the task's scope and report the rest. Do not silently rewrite working code.

**Before building anything:** read the project (manifest, existing components, tokens, DESIGN.md or CLAUDE.md, tests). Never assume the stack. If the project already has a design system, section 3 and 5 values yield to it.

## 1. Philosophy

1. **Usability first** [E]. Intuitive, consistent, efficient, easy to understand. Fewer elements, fewer steps, fewer interaction layers. No clutter.
2. **Distinct over default** [R: V03, V06, V14, V01, V02, V13]. The generic model output (purple-blue gradient, one font everywhere, emoji icons or an unexamined stock icon set, centred hero with three feature chips) is the baseline to move away from, not to polish.
3. **Subtract, then add one flourish** [E, S: V06]. Cut copy, borders, containers and effects until each remaining element earns its place.
4. **Motion explains; speed is felt** [E, R: V04, V09, V10, V12]. Animation exists for feedback, continuity, spatial origin or state meaning. Perceived performance is a deliverable, not a bonus.
5. **Calm base, one loud accent** [R: V01, V02, V13].
6. **Respect what exists** [E]. Inspect first; preserve working behaviour; no unneeded dependencies, abstractions or rewrites.
7. **Look at it before calling it done** [E, R: V03]. Run it and check it in a real browser or device.
8. **Never sacrifice performance, reliability, accessibility or security to imitate a visual** [E].
9. **Manage complexity; do not delete it** [E: owner's stated lesson, 2026-12-05]. Make complex information feel simple and keep every capability reachable: the common task and the key value come first, advanced controls sit one deliberate step away (section 4), nothing is removed or buried just to look clean.
10. **Cohesion from a few decisions repeated everywhere** [E: owner's stated lesson; R: A3, A9, V14]. A recognisable product comes from one accent, one icon family, one radius scale, one type pair and one motion set applied consistently, not from extra decoration.

## 2. Visual design principles

- PREFER hierarchy from size, weight, tone and the single accent rather than from boxes and borders [S: V06, V11].
- PREFER separating surfaces by tonal step (background, surface, surface-variant) and tile contrast; use a hairline border only when tone alone fails [S: V06, V11, V12, IMG3].
- PREFER soft rounded geometry: large radii on cards, fully rounded pills for primary actions and active indicators. One radius scale per app [S: V05, V08, V11, V12]. No radius numbers were measurable; take them from the project, else choose one scale and keep it.
- Gradients, glow, blur and translucency are quiet atmosphere only (soft ambient glow behind the accent, blurred backdrop for glass panels) [S: V01, V02, V06, V11]. MUST NOT be the app's identity. MUST NOT sit behind text without verified contrast [O]. Translucent surfaces SHOULD fall back to an opaque tonal surface when the platform's reduce-transparency or increase-contrast setting is on; skip refraction and heavy blur in dense UI [U: A5].
- Typography: SHOULD pair a distinctive display face with a neutral text face; do not use one default face for everything on brand-forward screens [R: V03, V01, V02, V13, A7]. Dense product UI and forms MAY stay on one neutral sans; the owner's "clean" OTP redesign does [S: V06].
- Brand-forward headings: heavy weight, tight tracking. An italic serif accent word inside a bold sans headline MAY be used on marketing heroes only [R, stylistic: V02, V13].
- Tabular (fixed-width) figures wherever digits update or align (money, metrics, OTP, rolling numbers) so widths never jitter [U: derived from V12's rolling number; no reference states it].
- Choose density per surface deliberately: dashboards dense and structured [V11]; onboarding, OTP and marketing airy [V06, V01].
- Spacing: one shared spacing scale applied by component, no ad-hoc pixel values; align icons, labels and controls to the same edges and baselines, and audit for visual noise before adding anything [R: A2, A4, A5]. Spacing signals grouping: tighter inside a group, looser between groups, and paragraph spacing kept separate from line height [U: A4]. Scale values are not specified anywhere; take them from the project, else choose one scale and keep it.
- Imagery: colour-matched to the palette, one strong subject [U: V01, V02]. No stock-photo grids.

## 3. Colour system and tokens

**Fixed token roles** (use these names or the project's equivalents): background, surface, surface-variant, on-background, on-surface, outline, primary, on-primary, secondary, accent, on-accent, success, warning, error (each with its on-colour). Define them once as tokens (CSS variables, theme object or platform equivalent); never hard-code hex in components. A theme change (light, dark, high-contrast, rebrand) MUST be a token change, never component edits [E, R: A1, A5]. When theming is new, consider generating surface, outline and on-colour tokens from a few inputs (base colour, accent, contrast) in a perceptually uniform colour space (LCH or OKLCH) instead of hand-maintaining dozens of unrelated values; a contrast input can yield the high-contrast variant [U: A5].

**60/30/10 rule** [R: V13 states it outright; all 9 palettes across V01, V02, V13 follow it as main + second + one added accent]:
- ~60% main: background and large surfaces.
- ~30% second: surface-variant, secondary blocks, supporting text.
- ~10% loud accent: primary action, key highlight, badge, active indicator. PREFER one primary CTA per view [S].
- Three hues plus neutrals per palette. The accent is the most saturated colour and contrasts the dominant hue in temperature or value (clay vs acid green, forest vs hot pink, black vs orange).
- Pale or neon accents (lime, lemon, acid green, pale pink) take dark `on-accent` ink; never put them as text on light surfaces [O; IMG3 shows a pale-pink pill with dark text on a dark screen].

**Contrast** [O]: body text at least 4.5:1, large text and UI components at least 3:1, in every state and theme. State the ratio for the accent label colour (the reference code documents its own: 14.7:1 [V08]). Colour never carries state alone; pair it with an icon, text or shape [O].

**When the project has no palette:** do not invent one. Pick one row from the table, derive tints and shades for surface-variant and outline, verify contrast, and tell the owner which palette you used. Success, warning and error hues are not specified by any reference: derive harmonised defaults and label them as defaults. Observed in the OTP reference [V06]: error = soft red tint fill + red outline + short dark-red message; success = green confirmation text and a drawn check.

**Reference palettes** (hex read from on-screen labels, so exact; they are examples, not the owner's brand; the same named blue differs by video, so none is a fixed token):

| # | Context (as labelled) | Main | Second | Loud accent |
|---|---|---|---|---|
| 1 | Running club | Clay Red #C15334 | Bone White #F2E8DC | Acid Green #B6FF2E |
| 2 | Fintech card | Midnight Navy #060D20 | Ice Blue #DCEBFF | Hot Coral #FF5C7A |
| 3 | Ice cream | Bubblegum Pink #FB86B6 | Cherry Red #B0122B | Lemon Yellow #FFF04D |
| 4 | Coffee roaster | Butter Yellow #FDE152 | Espresso Brown #2B1A12 | Cobalt Blue #2340FF |
| 5 | Club night | Ink Black #0A0910 | Soft Lilac #C9B6FF | Lava Orange #FF5B1F |
| 6 | Interiors studio | Warm Cream #F5EFE3 | Charcoal #222222 | Electric Blue #2346FF |
| 7 | Sparkling tea | Butter Cream #F4EAD5 | Forest Green #1E3B2F | Hot Pink #FF3EA5 |
| 8 | Festival | Cobalt Blue #2A3BF5 | Snow White #F6F4EE | Acid Lime #D6FF3D |
| 9 | Notes app | Midnight Black #090A10 | Electric Blue #2F6BFF | Sunset Orange #FF7A1A |

Rows 1-6 are from V01/V02, rows 7-9 from V13. Palettes 2, 5, 9 are dark-based, the rest light or saturated-based.

**Light vs dark** is undetermined [U]. Several references show dark UI (near-black navy, sampled about #02050E with raised cards about #10182C, approximate) with one vivid accent, and IMG3 is dark while IMG1 is light, but that is the creators' styling, not a stated owner choice. Follow the project; if theming is new, build both from tokens.

## 4. UI/UX standards

**Navigation**
- Mobile primary navigation SHOULD be a bottom tab bar of 4-5 destinations; the active indicator slides between items so the eye follows (continuity) [R: V05, V08, V10, V11; IMG1-IMG3 are all five-tab bars].
- Tab visuals PREFER: outline icons, active item in a filled accent circle or pill with its label in the accent, inactive icons muted [S: V05, V08, V11, IMG1; IMG3 marks the active tab by brighter icon and label alone, so a filled container is common, not universal].
- Icon-only inactive tabs MUST have accessible names, and a visible label on every tab if the icons are not universally understood [O; IMG1's icon-only bar leaves some destinations ambiguous, IMG3 labels all five]. Icons beside a visible label are decorative: hide them from assistive tech [O].
- Avoid stacking a scrolling content-tab row on top of a bottom tab bar unless both are needed; one navigation system per level [U: IMG2, judged against the owner's no-clutter principle]. Screen titles and tab labels SHOULD NOT end in an ellipsis that hides their meaning (IMG3's title does); test at a narrow width and with longer translated strings. A scrolling strip that clips its last item with a fade to signal more is fine [U: IMG3; IMG2 for the fade].
- Desktop dashboards MAY use a collapsible left rail (full labels to icon-only), breadcrumb header, global search with a keyboard shortcut, one accent primary action, underline tabs, status pills [U: V11, single reference].
- Use semantic structure: `nav` with a label, `role=tablist`/`tab`, `aria-selected` on web; platform-equivalent semantics natively [O: V08].

**Complex and data-dense screens** (the owner's lesson: simple to read, nothing lost)
- Layer, do not strip. Default view = the common task and the key value; advanced controls stay one deliberate step away. For large feature sets a reversible simple/advanced mode MAY be offered, switched in one tap and clearly labelled, with newcomers defaulting to the simple view [E: lesson; mechanism U: A2 Lite/Pro].
- Minimal chrome SHOULD keep a visible path to every feature (menu, search, command palette); avoid leaving a capability reachable only by an undiscoverable gesture [S: A6, A2, V11].
- Value hierarchy: small label, then one large primary value, then a smaller muted secondary or converted value, then the change; the main action sits next to the value, as one filled primary with secondary actions tonal [U: IMG2; IMG1 for the filled-plus-tonal pair].
- Promotions, banners and onboarding cards: PREFER one promotional surface at a time on a home screen, dismissible, and none that pushes the key value or primary action off the first screen [S: IMG1 shows three stacked cards, IMG2 two promos, against A2's stated goal of less noise and the owner's no-clutter principle; IMG1's referral card is dismissible]. A progress card ("2 of 4") MAY lead a new account's home until completed [U: IMG1].
- Money and quantities: store and compute with integer minor units or a decimal type, never binary floating point [O]; format with the platform's locale-aware number and currency API, not string concatenation [O]. Display precision fits the unit; round or floor tiny values ("<0.01") instead of showing noise such as -$0.00000073 [S: IMG2 weakness, derived].
- Gain and loss: sign or arrow plus colour, never colour alone [O; IMG2 pairs a green triangle with a percentage and a minus sign with red].
- Live-updating values SHOULD NOT shift layout (tabular figures, reserved width); this extends the layout-shift rule [R: V04, V09] and the tabular-figures note in section 2 to live data, which no reference demonstrates. Chart styling, update cadence and trust or security messaging have no usable evidence yet (section 10).
- A button that leaves the app says so (external glyph or one line of text) [U: IMG3].

**Loading** (the owner's strongest cluster: V04, V09)
- SHOULD show skeletons, not spinners, for content-shaped loads. Skeleton shapes mirror the real content: short bar for a name, circle for an avatar, long lines for text, block for media [R: V04, V09].
- Skeleton and final content occupy the same slot: layout shift 0 px [R: V04, V09].
- Shimmer sweeps left to right only (reversed reads as broken) and stops when content arrives [U: V04].
- A small inline loading state on a button or action that is in flight is fine and expected; submit buttons SHOULD show one [U: V03]. The ban is on spinners standing in for content.
- Images MAY load progressively: reserved dimensions plus a tiny blurred preview, then the full image [U: V09]. Reserved dimensions are required either way (layout shift 0 px).

**Optimistic UI and perceived speed**
- SHOULD update instantly for low-risk, reversible, idempotent actions (like, toggle, reorder, mark done); confirm with the server in the background; on failure revert visibly with a short message [R: V04, V09].
- MUST NOT be optimistic for payments, transfers, irreversible deletes or auth. Show confirmed state only after the server confirms [O]. This matters for fintech and loan screens like the ones in the references.
- Early work (start uploading or prefetching while the user is still typing) MAY be used [U: V09]. Anything sent early MUST be cancellable and deleted if the user discards it [O].
- Progress: prefer real progress. A pacing curve (slow start, steady middle, fast finish) MAY shape how a real bar is drawn [U: V09], but it MUST NOT report completion early, stall indefinitely at the end, or imply progress for work that may fail [O].
- "Show the work" while waiting (live counters or steps) MAY be used only when the displayed work is real [U: V09].

**Forms and OTP** [S, single source V06 for style; the mechanics are standard]
- Auto-submit when the last digit is entered; support SMS autofill and paste (`autocomplete="one-time-code"` and numeric input on web; the platform one-time-code mechanism natively).
- Auto-submit MUST NOT bypass attempt limits, expiry or single-use rules [O]; the user can always edit digits.
- Minimal copy: one heading, one line of context, no instructions that restate the obvious. No border around everything; tiles separated by contrast.
- Every state gets visual feedback: typing (each digit animates in, focus moves), error (tint, shake, short message), checking, success (drawn check).

**Feedback and gestures**
- Error: tint plus a short message [S: V06, V10]; a brief horizontal shake makes "no" readable before the message is read [U: V10]. Announce to assistive tech [O].
- Success: a drawn check (circle, then tick) [S: V06, V12].
- Empty state: one demo composition seen, icon + short heading + one line of helper copy + one primary action [U: V14, single demo, not a stated preference].
- Delete or remove a row: neighbours close the gap smoothly; nothing jumps [S: V10, V12].
- Pull-to-refresh uses resistance: the list moves less than the finger [U: V12].
- Touch targets: at least 24x24 CSS px absolute minimum [O: WCAG 2.2 AA, V03]; primary touch targets at least 44x44 pt (iOS) or 48x48 dp (Android) [O].
- MUST NOT disable pinch zoom (`user-scalable=no`, `maximum-scale=1`) [O: V03].

**Accessibility** [E, O]: visible focus, full keyboard operation, accessible names for icon-only controls, live-region announcements for async results, reduced-motion support (section 5), contrast (section 3).

## 5. Iconography and motion

**Icons**
- ONE icon family per app. Sibling icons in one list or bar share family, style and stroke weight; V14's "mixed sets" demo (solid next to outline, three libraries in one menu) is the failure case [R: V14 states "one set per product"; V05, V08, V11 show it].
- Outline icons, rounded caps and joins, identical optical box size [S: V05, V08, V11].
- Stroke: choose it on purpose; do not ship the library's stock value unexamined (V14 labels the common 2 px default the "seen it before" look). Starting value 1.5 px on a 24 px grid, kept optically in step with adjacent text weight (V14 pairs 1.5 with font-weight 500) [U: V14; V05, V08, V11 were only estimated at 1.5-2 px, unmeasured].
- SVG strokes scale with icon size by default. If icons render at sizes other than their design grid, set stroke per size or use a non-scaling stroke so weight stays consistent [U: derived from the one-stroke rule; scaling default confirmed in Lucide's docs].
- Choosing a family [U: V14]. The popular library is not the problem, the unexamined default is: V14 itself ends on Lucide at stroke 1.5. Fit by need: Phosphor for a weight system (thin to bold, duotone), Heroicons for a small Tailwind-aligned set, Tabler for very large or niche coverage, Iconoir when stroke is to be tuned (V14 shows stroke 3 as clunky, 1.5 as refined), Lucide for a clean general outline set with configurable stroke. If the project already has an icon set, use it. Check the licence before adding one (the five in V14 are permissive, ISC or MIT, checked 2026-12-05); never quote icon counts from memory.
- MUST NOT use emoji as icons, as tiles above headings, or inside button labels (no sparkle emoji on CTAs) [R: V03, V06]. Use a real icon set, or a real icon asset.
- Active state: icon moves into a filled accent container; label appears in the accent; inactive stays neutral [S].
- Do not copy proprietary icons, logos or illustrations. Re-create the characteristics, original [E].

**Motion principles** [E, R: V09, V10, V12]
- Every animation must answer one of: feedback (it registered), continuity (where did it go), spatial origin (where did it come from), meaning (yes or no). If none, remove it.
- Never linear for movement [R: V12, V10]. Ease-out for entrances and expansions; spring for press and toggle [R: V12, V10]; ease-in-out for persistent elements changing position [S: V11, V12]. Linear is fine for shimmer and determinate progress.
- Reference single-transition durations fall between about 100 ms and 550 ms; keep to that band.
- UI stays responsive while animating: no blocked input, no queued animations; a new input retargets the running one [E: smooth interaction].

**Starting defaults** (creator-stated values from the motion references; tune to platform and project, do not copy as dogma):

| Interaction | Default | Source |
|---|---|---|
| Button press | Sink to ~95% scale, then spring back with slight overshoot | V12 |
| Toggle | Thumb stretches, overshoots, settles (spring), not a plain slide | V10 |
| Like / confirm tap | Pop plus a short burst | V10 |
| Menu / popover | Grows from the trigger's position, not screen centre | V10 |
| Card expand | Fast start, slow settle: ease-out about 350 ms | V12 |
| Tab indicator | Slides between tabs; leading edge faster than trailing edge (stretch). Code in reference: lead 0.36 s ease-out, trail 0.55 s ease-in-out | V10, V11 [U] |
| Tab accent tint | Colour cross-fades about 380 ms | V05 [U] |
| Rolling number | Digits roll, about 100 ms stagger | V12 |
| Drag reorder | Lifted item scales ~105%, neighbours slide ~200 ms | V12 |
| Pull to refresh | List travels ~35% of finger distance (rubber band) | V12 |
| Success | Circle then tick draw, about 470 ms | V12, V06 |

**Implementation**
- Define durations, easings and spring parameters as named constants in one module or token set; no magic numbers inline [S: V05, V11].
- Animate transform and opacity by default; avoid animating layout properties. Per-frame JS driving clip-path (as in V11's pill) is acceptable for one small indicator, not for lists. Test on a mid-range device [E: smooth interaction].
- Prefer native or CSS motion and the project's existing animation library; add a new animation dependency only if the requirement cannot be met otherwise [E].
- MUST honour reduced motion (`prefers-reduced-motion` or the platform setting): replace travel and bounce with a fade or an instant state change, keep colour, icon and check feedback [O].
- No looping decorative animation beyond loading states.

## 6. Coding and architecture standards

The evidence here is thin; the project's own conventions rule.
- MUST inspect the existing codebase before significant architectural decisions; match its language, framework, structure, naming and dependencies [E].
- Keep UI components presentational. Put reusable business logic in the appropriate layer, avoid duplicated state, and introduce an abstraction only with a clear maintenance or reuse benefit [E].
- Avoid new dependencies unless the requirement cannot be met by the platform or existing dependencies; state why for each one added [E].
- Centralise design tokens and motion constants (section 3, 5) [S].
- Reuse before inventing: build new UI from the project's shared components and tokens first. When a one-off need appears, extend the shared component through its public props or variants instead of forking it or overriding its styles locally; if you must bypass the system, say so in the report [R: A3, A8, A9]. A9 documents the failure: under deadline pressure, engineers wrote private components and the system fragmented.
- Accessibility belongs in shared components (names, focus, contrast, keyboard support), so every screen inherits it [R: A1, A9; O].
- If the project already keeps a component catalogue or demo screen, add each new shared component and its states to it. Do not add Storybook or a similar tool as a new dependency unprompted [R: A1, A8; E for the dependency rule].
- Comments explain why (geometry, trade-offs, constraints), not what [U: V08].
- Per-instance accent via a custom property or token (`--acc`) rather than duplicated styles [S: V05, V08]. Typed animatable custom properties (CSS `@property`) MAY be used with a fallback [U: V05].

## 7. Engineering quality expectations

- Layout shift on content swap: 0 px [R: V04, V09].
- Visible acknowledgement of every input (pressed state or optimistic update) on the next frame where possible, never later than about 100 ms; never block the main thread with work the user is waiting on [E, R: V09, V12].
- Target 60 fps for animations on a mid-range device; no jank in scrolling or transitions [E].
- Every optimistic or async action has a failure path: rollback, message, retry [R: V04, V09].
- Accessibility checks: automated scan plus keyboard and screen-reader smoke test; reduced-motion pass; zoom and 200% text pass [O].
- Security and privacy [O]: validate on the server; no secrets in client code; rate-limit and expire one-time codes; do not send user data early without cancel and deletion.
- Third-party skills, plugins or install commands (including `npx` lines copied from a post) MUST be read before running and pinned where possible [O].
- Definition of done for UI work: builds and passes the project's lint, types and tests; each changed screen verified in all states (loading, empty, error, success, offline where relevant) at a narrow mobile width and a desktop width, with reduced motion on once; screenshots or an explicit note of what could not be verified [E, R: V03].

## 8. Development workflow

1. Restate the requirement in one or two lines; list assumptions that are cheap to reverse.
2. Inspect the project (stack, tokens, components, tests, conventions, any DESIGN.md).
3. If no design direction exists, write a short design read before coding: palette (three hues, from section 3), type pair, icon family and stroke, density (dashboard dense or marketing airy), motion level. Proceed without waiting unless the choice is expensive to reverse.
4. Break the work into small increments; reuse existing components; no rewrites of working code.
5. Build a vertical slice including every state, not only the happy path.
6. Verify visually (real browser or device; use a browser-automation tool such as Playwright if present); run the avoid checklist in section 9.
7. Review the diff: remove dead code, unrequested dependencies, speculative abstractions. Update docs touched by the change.
8. Report: what changed, what was verified (screens x states x viewports), what was not, assumptions made, and any deviation from this skill.

Optional design-review aids [U: V03]: an audit pass (find issues) then a polish pass (final cleanup); three explicit design dials (variance, motion intensity, density) written in the design read. Use only if the owner already has the tooling or asks.

## 9. Things to avoid

- Default purple-blue gradient as brand; gradient text headlines [R: V03, V06].
- Emoji as icons or icon tiles above headings; sparkle emoji in CTAs [R: V03, V06].
- Mixing icon families, styles or stroke weights in one UI [R: V14, V05, V08, V11]; taking a library's stock stroke without choosing it [U: V14].
- One font for everything on brand-forward screens [R: V03, V01, V02, V13].
- Template hero plus three buzzword chips ("Lightning Fast", "Seamless Integration", "Secure by Default") [U: V03].
- Filler helper copy and borders on every element [E, S: V06].
- Spinners in place of content shape; reversed or janky shimmer; layout jumps [R: V04, V09].
- Fake progress that lies; fake "busy" displays; optimistic success on irreversible or financial actions [O].
- Disabled zoom, tiny hit targets, colour-only state, contrast failures [O].
- Decorative motion with no feedback, continuity, origin or meaning [E].
- Inventing a palette or radius scale without saying so; presenting estimates as measured [E].
- Copying proprietary icons, logos, illustrations or brand assets [E].
- New dependencies, abstractions or rewrites nobody asked for [E].
- Declaring UI work done without having looked at it [E].
- Removing or burying capability to look simple, or minimal chrome with no discoverable path to features [E, S: A6].
- Several stacked promos and widgets competing with the key value; meaningless numeric precision; money in floating point [S, U: IMG1, IMG2; O].
- Titles or tab labels cut off by an ellipsis [U: IMG3]; icon-only tab bars with ambiguous glyphs [O; IMG1].
- Bypassing shared components or tokens with local overrides to hit a deadline [R: A3, A9].

## 10. When these standards do not cover the situation

Decision procedure, in order:
1. Does the project already do this somewhere? Match it.
2. Does a rule here cover the same principle in another context? Apply the principle.
3. Choose the option that has fewer elements, stays consistent with existing screens, keeps accessibility intact and is cheapest to maintain.
4. If the choice is cheap to reverse, decide, proceed and record the assumption in the report. If it is expensive or irreversible (data model, auth, payments, new dependency, large rewrite), ask first.

Tests: a visual element must tell the user something or be removed; an animation must satisfy a section 5 purpose or be removed; a dependency must pass the "platform or existing code cannot do it" test.

**Coverage gaps.** The references gave no usable evidence on these; follow the project, else ask or choose the most conventional option and say so: empty and error states beyond the demo shapes above, settings pages, forms beyond OTP, onboarding flow beyond the progress card, detail pages, complete user journeys, chart and data-visualisation styling, real-time update behaviour, trust and security messaging, gestures beyond drag and pull, tablet and responsive breakpoints, spacing scale values, radius and shadow values, light vs dark preference, state management, folder structure, naming conventions, testing strategy, language and locale of the target users.

**Researched, deliberately not adopted** [U]: local-first sync with a local data replica (A5; high architectural cost), mascot or character animation driven by a state machine (A7; product-specific), AI-generated summary pages (A6; product bet), and a bespoke or paid typeface because a brand uses one (A7's Feather is not available to others anyway). Do not introduce these because an app does; propose them only if the owner's requirements call for them.

**Provisional, single source [U: V07]:** the owner's reference promotes starting on free tiers (static hosting, serverless functions, transactional email, hosted Postgres, a free-tier LLM API) before paying, contrasting it with a stack of four paid plans. If the owner has not chosen hosting, MAY suggest free-tier options, but read the provider's current limits first (they change; one free-tier allowance was reported halved recently), state them with the date checked, and flag sleeping or pausing databases, rate limits and lock-in. Never quote limits from memory or from this file.

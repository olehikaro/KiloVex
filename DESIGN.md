# KiloVex Design Rules (Anti-AI-Slop Mobile Athletic UI)

Principles distilled from `ui-ux-pro-max` & mobile anti-slop design standards:

1. **Surface Hierarchy over Heavy Borders:**
   - Pure AMOLED black (`#000000`) canvas, matte tonal cards (`#12151E`), elevated surface (`#1A1F2B`).
   - Use whisper-thin hairlines (`rgba(255,255,255,0.08)`), never chunky opaque gray boxes around every item.
   - Group related rows inside a single card separated by hairlines instead of repeating 3+ identical bordered cards.

2. **Restrained Accent Palette:**
   - One purposeful primary accent (Crimson `#FF3B5C`) for active training focus and primary intent.
   - Secondary/selected chips use sleek graphite (`#232836`) + crisp white text — never muddy brown/orange tints.
   - High-contrast white primary action button (`#FFFFFF` bg / `#000000` text) inside hero cards for calm, flagship focus.

3. **Intentional Typography & Rhythm:**
   - Screen titles: `28sp`, Bold, tight tracking (`-0.5sp`).
   - Section eyebrows: `11sp`, SemiBold, uppercase, loose tracking (`+1.0sp`), muted slate.
   - Keep metadata concise (`5 упр. · 17 подх. · ~50 мин`) — no verbose filler slogans or emojis as UI chrome.

4. **Ergonomics & Native Craft:**
   - Minimum touch target `48dp` for primary actions, clean circular icon buttons (`40dp+`).
   - Destructive actions (delete routine) live in a subtle overflow menu (`⋮`), not loud trash icons on every row.
   - Hide technical jargon (raw LLM model IDs) from end users — handle model selection and fallback automatically.

5. **Sculpted Vector Graphics:**
   - Anatomical silhouettes and muscle groups use smooth cubic Bezier curves (`cubicTo`/`quadTo`) — never blocky straight-line polygons.
   - Always verify rendered screenshots on a real device after layout changes.

# SequoVendor interface guidance

- Use the shared Compose tokens and components in `shared/src/commonMain/kotlin/dev/orestegabo/sequo/design/SequoDesignSystem.kt`. Keep the warm neutral canvas, white cards with subtle borders, forest-green primary actions, and muted secondary text. Use theme colors for dark mode.
- Keep headers compact, group related controls in cards, and keep the bottom navigation in the app shell. Place the primary action close to the work it completes. On long screens, keep a persistent action above navigation when it improves access and leaves the form scrollable.
- Pair status colors with readable labels or clear icons. Preserve the underlying availability, validation, and confirmation states, and use the actual saved product photos and values.
- Check compact screens and larger text. Keep controls accessible with sufficient touch targets and let labels wrap without clipping. Reuse English and French resources for screen copy.

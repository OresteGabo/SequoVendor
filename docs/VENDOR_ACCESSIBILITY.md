# Vendor accessibility audit

This pass follows the merchant path from sign-in and shop access through catalog editing, paid order handling, returns, and settings. It uses French and English resources and keeps availability, deadlines, payments, and progress tied to server state.

| Surface | Accessibility changes |
| --- | --- |
| Sign-in, shop selection, and onboarding | Named provider and language controls, wrapping identities, headings, inline authentication feedback, and focus on the first invalid application field. |
| Catalog, options, gallery, and camera | Field-linked validation, keyboard navigation, wrapping price and option layouts, photo-specific gallery actions, and a device-settings action after camera permission denial. |
| Incoming orders and order detail | Response controls before the item list, headings, reference-specific actions, and spoken quantities, units, and CFA. The order detail preserves each paid option and instruction. |
| Packing, handoff, and cancellation | Labels identify the required package count and reason. Status messages give the current step in text, including when handoff is waiting or a cancellation needs review. |
| Returns and settings | Search supports the keyboard Search action. Return details announce their expansion state and reference. Language and appearance choices wrap, and each notification switch has a label and state on one control. |
| Shared presentation | Long labels and read-only values stack on compact or scaled layouts. Dates use the shop time zone and selected language. Money keeps the API’s whole CFA amount and gives the screen reader a currency phrase. |

## Verification

All 245 Android host tests passed, and the Android fixture APK built. The real `iosApp` Xcode scheme built as an unsigned local iOS simulator app. The linker reported an ICU object built for simulator 18.5 while the project target was 18.2.

The shared light and dark palette checks covered text on status and selection colors and chip outlines against their surfaces. The lowest tested text ratios were 6.55:1 in light mode and 6.88:1 in dark mode. Host coverage includes the two languages, date conversion, large-text layout breakpoints, first-field validation, camera-denial copy, and a long paid line with 12 extras.

Android Layoutlib previews used a 320 × 640 dp viewport with 1.8× text. Both incoming alert renders showed the response countdown and all four actions before scrolling. The long paid-line trees included scroll support, all 12 extras, and localized spoken quantities and units. [Preview verification and screenshots](/private/tmp/sequo-vendor-a11y-preview.RDpsUz/verification.md)

ADB detected zero physical Android targets, and Xcode reported the paired iPhone disconnected. The TalkBack and VoiceOver walkthroughs, physical camera permission dialog, and native keyboard and sheet behavior remain unverified. VoiceOver requires a physical iOS device. [Apple accessibility testing](https://developer.apple.com/documentation/accessibility/performing-accessibility-testing-for-your-app)

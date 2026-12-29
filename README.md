# QuickDash Assistant — Android v0.1.0

A local-first, assisted data-entry companion for QuickDash Store. **Development prototype, not an APK and not yet tested on an Android device.** It does not modify QuickDash, access its API, submit forms or bypass authentication. Only use it with authorized vendor accounts.

## Build

Requirements: JDK 17, Android SDK platform 35, Gradle 8.9, Android Gradle plugin 8.7.3. Minimum phone Android 10 (API 29); target API 34. Java 17/native Android Views, no external runtime libraries. This deliberately uses a small dependency-free native UI rather than the earlier Kotlin/Compose proposal.

1. Extract the source archive and open the `QuickDashAssistant` folder in Android Studio.
2. Let Android Studio sync Gradle and install SDK 35. A Gradle wrapper JAR is **not** bundled; if the IDE asks for a distribution use a local Gradle 8.9 installation. Alternatively use a terminal with Gradle 8.9 and Java 17 installed, then run `gradle :app:assembleDebug`.
3. APK: `app/build/outputs/apk/debug/app-debug.apk`. Install it on the test device using Android Studio Run or `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
4. Alternatively push the extracted project to a **private** GitHub repository, enable Actions and run `Build Android APK`. The included workflow checks out the code, installs the SDK and Gradle and uploads a debug APK artifact if the build succeeds. No repository has been created or workflow executed for you.

## First run (do this with test data, not a live restaurant)

1. Open Assistant > Setup > Open Android accessibility settings. Enable QuickDash Assistant after reviewing its permission. On Android 13+ sideloaded apps may require allowing restricted settings; only enable for a trusted build. No root, internet permission, notification listener or broad storage permission is requested.
2. Return to Assistant > Setup > Discover / bind QuickDash. Switch to the genuine QuickDash Store app, open its Home, Add Item or Vendor Registration screen, and confirm the package displayed in the floating panel by tapping Bind. Never bind an unrelated app. The package is not hard-coded because screenshots do not reveal its exact identifier.
3. Import `QuickDash_Demo_Package.zip` from Home. The examples are fictional: do not publish them. They demonstrate default hours and a per-item override. Open Menu, inspect/edit the sample items and configure Defaults.
4. In QuickDash, open the correct vendor and a blank Add Item screen. In Assistant choose Prepare next pending item or Prepare form. Confirm the vendor and the displayed currency (QuickDash screenshot uses SLL, so verify the app actually expects new leones, NLe, before entering any price).
5. Switch back to QuickDash and tap Run in the panel. It attempts semantic field actions only. If a control is ambiguous or unsupported, use the values shown and complete it manually. Tap Done after completing a manual step, Skip for optional fields only, or Run to retry. Stop cancels the run. Switching to another app pauses automation.
6. When review appears, check the actual form. For real authorized entries only, tap Submit in QuickDash. After QuickDash confirms success, tap Saved in the panel. The local queue records your confirmation, not server verification. Return to Assistant and prepare the next pending item. The demo must not be submitted.
7. Vendor registration follows the same workflow from Home > Prepare vendor registration. Registration page transitions, map location, passwords, payment credentials and final submission are manual. Use real verified business information; do not invent a TIN or postal code.

## Implemented versus pending

| Feature | State |
|---|---|
| JSON / ZIP import, image format/size checks, path traversal rejection, profile switching | Implemented in source |
| Per-restaurant default times and quantity, per-item overrides, field policies | Implemented in source |
| Menu editing, adding/removing items and variation groups/options, split one required single-choice group into separate entries | Implemented in source |
| Local queue and manually confirmed saved status | Implemented in source |
| Text setting and read-back, exact-label dropdown selection, bounded scrolling | Implemented as accessibility attempts, live behavior unverified |
| Time picker text-entry attempt when exposed, AM/PM and review | Experimental; manual fallback; clock gestures not implemented |
| Subcategory selection if exact supplied label/option is exposed; otherwise manual or skip | Experimental; no complete subcategory catalog or learning engine |
| Variations, addons, tags, translations, nutrition/allergen lists | Data and editing supported; entry guided/manual in v0.1 |
| Images | Export selected images into Android media gallery with unique names; choose files manually in QuickDash; no picker automation |
| Vendor registration | Text and dropdown attempts; sensitive details and complex widgets manual |
| Auto-submit, unattended batch, server duplicate checking, retry after process death, auto-launch QuickDash | Not implemented; explicit user review and next-item preparation |
| Global reusable presets, image crop/replace UI, source-image downloads, automated category memory | Not implemented in Android prototype; ChatGPT prepares approved images outside the app |

`Auto` and `Default` both use the item value when supplied and otherwise inherit the restaurant's default in this version. `Manual` pauses, `Disabled` skips optional fields while preserving data. Required fields are not silently discarded. The app cannot know whether all QuickDash fields are required until tested. Item-level policies override restaurant policies. Disabled variations remain stored. The split function is deliberately limited to one required single-choice group, retains the original disabled, and removes the inherited discount policy from generated variants pending review. Repeated splitting can create duplicate local items; review before using. Editing a previously saved item does not update the remote item.

## Inspector / device calibration

Use Setup > Inspect target screen, switch to QuickDash, then Inspect. Back in Assistant, View / copy latest inspection. The report includes recognized label names, node classes, clickable/editable/scrollable flags, bounds, and the bound package. It omits editable field values, passwords and unrecognized labels. Review before sharing. The most useful screens are Add Item top, category list, selected category + subcategory list, time picker (clock and keyboard views), expanded variation options, add-on list, image picker, and vendor registration. The system picker is a different app; this version does not inspect or control it. Send screenshots and redacted reports together for calibration.

## Privacy and operational limitations

- Keep customer/owner details on an authorized device. ZIPs and app storage are not independently encrypted; Android sandboxing and device lock provide baseline protection. Do not package credentials, OTPs, bank account/routing numbers or mobile money account numbers. No data is uploaded by Assistant itself. Exported images remain in the media gallery until removed.
- No automatic submission; use the correct vendor account, verify currency, price, images, hours, allergens and required fields. Stock/representative imagery requires owner approval and suitable license. Never present it as an actual photo of the restaurant's food.
- Importing a package with the same `job_id` replaces the local profile and keeps its saved-item flags. Preserve stable item IDs across revisions; reset only when intentionally re-entering. There is no server-side duplicate detection. Use a new job ID for an unrelated menu.
- A stop or process restart discards the current unsaved run; previously manually confirmed items remain saved locally.

## Package contract

See `PACKAGE_FORMAT.md` and `examples/manifest.json`. This build uses **one root manifest.json** plus optional images rather than the earlier multi-JSON package proposal. The manifest holds vendor, defaults, policies, items, source metadata and review notes. It is a standard ZIP. A standalone manifest with no image references can also be imported.

## Verification performed in the build environment

- JDK compiler parser: all four Java sources parsed without syntax errors. This is not Android type checking or compilation.
- All Android XML documents parsed successfully.
- Desktop QDP preflight: example JSON and ZIP pass; see `tools/validate_qdp.py`. Negative tests reject invalid IDs, paths, credentials and prices.
- Android SDK/Gradle unavailable in the authoring environment; Google SDK download unavailable. No APK, emulator run, real QuickDash accessibility test or end-to-end upload was produced. Build workflow included but not executed.

## 0.2.0 update

The workspace now includes a compact dashboard, menu search and status filters, image previews, and native time selection for defaults. Category list automation is scoped to the QuickDash popup. Unknown subcategories remain manual unless an exact accessible option can be identified. See [stable APK signing](SIGNING.md) for installation/update conflicts. APK artifacts include SHA-256 and signing certificate details.


## 0.2.3 photo handoff

The screenshot confirms QuickDash uses Android Photo Picker. Assistant exports approved menu images into Pictures/QuickDashAssistant/<job_id>, with unique thumbnail/gallery filenames. For automatic image fields, it opens the named QuickDash upload control when accessible, pauses, and shows the expected filename and album. The user explicitly selects the image in the Android picker and checks the preview after returning. No broad media-read permission or automation of the system picker is used. Unlabeled upload controls remain manual. Time, variation and category mappings require device verification.


## 0.2.4 text and workflow reliability

Text entry now checks the same accessibility node after the hint disappears, retries with input focus, compares formatted numeric values, and records a value-free run report (Settings > Diagnostics). The runner prioritizes vertical form scrolling over horizontal language tabs. Empty optional manual fields are omitted and other optional manual steps follow automatic fields. No automatic Submit or external photo picker selection. Device verification remains required.


## 0.2.5 — experimental real-editor text input

The device operator reported no visible successful entries despite the earlier accessibility report. This build stops calling accessibility readback a confirmed success. Optional QuickDash Text Input uses Android’s editor connection for explicitly initiated menu automation, restricted to the confirmed QuickDash package and non-password menu fields. Enable and select it manually in Settings > Text input; switch back to the regular keyboard when finished. If the editor cannot be confirmed, the runner pauses without repeating uncertain writes. Category and picker diagnostic reasons are more detailed. Requires device testing; not a proven fix.

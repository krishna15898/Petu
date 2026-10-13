# Local functional testing

## Scope

Before pushing app changes, run the current APK in a local Android emulator and
exercise the affected flow. Run the whole-app smoke matrix for dependency/runtime,
shared UI, persistence or navigation changes, and when requested by the owner.
Documentation/tooling-only changes without app impact are exempt. This remains
local; it must not add every-push Actions jobs. Use [TESTING](../../TESTING.md) for
automated checks and [cloud setup](CLOUD-UI-TESTING.md) for constrained environments.

## Prepare

Use an isolated test installation and synthetic records, never personal data or
production credentials. Record APK commit/hash, API/ABI, screen size/density, theme,
font scale and network/provider configuration. Build the final source, including
any fixes found during testing; an older APK does not verify a newer change.

```bash
./gradlew :app:assembleDebug
adb devices
adb shell getprop sys.boot_completed
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.srikrishna.petu/com.example.petu.MainActivity
```

Select the intended device with `adb -s <serial>` if several are connected. Preserve
test data across before/after installs to check upgrade behavior. Backup replacement
and data clearing belong only on this isolated installation. Keep secrets out of
screenshots, XML hierarchy, logs and committed evidence.

## Observe, act, verify

Inspect the actual screen before tapping; derive coordinates from the current UI
hierarchy rather than reusing another device's coordinates. ADB supports this loop
without Appium or a browser:

```bash
adb shell uiautomator dump /sdcard/current.xml
adb exec-out cat /sdcard/current.xml > current.xml
adb shell input tap X Y
adb shell input text 'Synthetic%stext'
adb shell input keyevent 4
adb shell input swipe X1 Y1 X2 Y2 400
adb exec-out screencap -p > screen.png
adb logcat -d -t 500 AndroidRuntime:E '*:S'
```

Use fresh capture names and check command completion/files before inspecting them.
Wait for visible state changes, not an arbitrary long sleep. Cold software-emulator
launch is slow; inspect current activity and logs before diagnosing a timeout as a
crash. Open the PNG and verify alignment and content, not just hierarchy text.

Scroll the whole page/sheet and inner scroll regions before judging missing content.
Below-the-fold content is ordinary scrolling, not clipping. Verify keyboard focus,
Back dismissing the IME, cancel without writes, save followed by reopening, and
navigation back to the intended page. Test each distinct behavior once, at its owner.

## Whole-app smoke matrix

| Area | Minimum functional checks |
| --- | --- |
| Home / shell | Launch; open each shipped mini-app; Home/feature/Settings navigation and Back; retained records survive an APK update and app restart. |
| Spends | Add a synthetic spend; amount/title focus, selection and keyboard; save/reopen; recent date; all-transactions search and category/account filters independently and together; clear filters; cancel deletion. |
| Analysis Rules | Open/create a reusable rule; view/edit format and prompt; Enabled and Save; Back while typing stays in editor, then returns to rules; no swipe dismissal or version controls; reopen saved changes. Matching AI behavior needs an available provider. |
| Nutrition | Today/Yesterday/past-date selection; meal entry and cancellation; saved meal/nutrient editing and totals when fixtures exist; incomplete/failed analysis shows explicit icon Retry and deletion confirmation. |
| Period | Log/reopen/edit a period; month paging and day actions; symptom draft Cancel/Save/history; shared date selectors; scroll calendar/legend. |
| Settings | Feature settings destinations; theme controls; provider/model choices and capabilities; local Download/Delete/Cancel controls; photo gate for text-only selection; backup password gate and export/import on isolated fixture data. |

For UI changes inspect normal and 130% font scale on a narrow viewport. Check full
scroll extent and affected dialogs/menus/keyboard, including shared date selection.
Use `adb shell settings put system font_scale 1.3`, then restore `1.0`. Do not add
redundant checks of the same shared control on every screen unless its wrapper differs.

## Integrations and failures

Exercise live AI, model downloads, notifications, Fitbit or nearby sharing only with
the required network, permitted credentials and supported device(s). Report blocked
checks by name and requirement. No offline fixture callback proves a real provider
request or downloaded native model. Native inference requires a supported runtime;
an emulator's capability label alone is not a successful image-analysis test.

For affected failure paths verify one attempt, useful error, retained input and
explicit user Retry. Startup, connectivity and reopening must not retry failed work.
Notification taps must read saved status: incomplete/failed meals open today's
Nutrition; successful meals show saved nutrients. Confirm cancellation/deletion does
not allow a stale job result to revive an item. Use [TESTING](../../TESTING.md) for
deterministic generation/race assertions that UI smoke cannot establish.

## Evidence and completion

Record each flow as passed, failed or blocked with a short observation. Fix real
findings and rerun the changed flow on the rebuilt APK. Inspect focused crash logs.
Keep a compact result table in the PR and Notion acceptance chapter.

UI PRs embed actual before/after screenshots with identical synthetic data, window,
theme and font scale. Match scroll positions and name relevant scrolled states.
Never commit screenshots to the repository. Upload them directly in GitHub's PR
editor and embed them in the description; do not upload routine PR pictures to
Notion or substitute external gallery links. Report an unavailable direct-upload
capability rather than picking another host. Avoid expiring signed image URLs. Verify PNG decoding and
inspect them directly if a client preview pane fails. Do not use generated mockups.
Stop the emulator when done. Hosted verification remains pending until the latest
ready head passes; local emulator success is not permission to merge.

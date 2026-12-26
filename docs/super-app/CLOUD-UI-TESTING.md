# Android interaction in cloud environments

## Required acceptance

Use [the local emulator check](../../TESTING.md#local-emulator-prerequisite)
after each app change. Production-screen fixtures can provide earlier visual
feedback. Keep captures outside Git and attach matched emulator images directly
to the PR description.

## Environment setup

Read the environment's cloud runtime skill. Check SDK/images, ADB devices, Docker
and `/dev/kvm`. Prefer accelerated headless emulation. Software CPU/graphics can
provide UI feedback without KVM, but is slow and has runtime limitations. Verify
installation, current activity, screenshots and logcat after timeouts rather than
repeatedly installing. On memory-constrained hosts, finish the build and stop idle
build daemons before booting a software emulator. Use the session network policy
and CA trust for setup.
An offline guest verifies local UI/data behavior, not integrations.

In containers, clear stale Docker host/context/TLS selectors before using the
intended endpoint. Gradle may replace an APK output directory after bind mounting;
copy the current APK into the container or refresh the mount. Verify its checksum.

## Create a disposable AVD

Use an installed compatible image, or install one at the app's minimum API:

```bash
sdkmanager 'emulator' 'platform-tools' 'system-images;android-29;default;x86_64'
avdmanager create avd --name petu-ui --package 'system-images;android-29;default;x86_64'
emulator -avd petu-ui -no-window -no-audio -no-boot-anim -no-snapshot
```

Keep SDK/AVD/cache directories writable and isolated. Read the emulator's help for
software graphics flags supported by its version. When KVM is absent, the verified
fallback adds `-accel off -gpu swiftshader -feature -Vulkan` and sets
`ANDROID_I_WANT_MY_TCG=yes`; software translation is slow/unsupported and does not
establish physical-device performance. In constrained hosts, run this in an isolated
Docker container with the SDK and scratch directories mounted and bounded resources.
Wait for `sys.boot_completed=1`, then install and launch once. Stop the AVD when idle.

### When ADB connects but the package service keeps restarting

If Android logs show system timeouts or the package service dies during install,
try a disposable API 29 x86_64 AVD with a 360 × 800 display at 160 dpi configured
before boot. In an isolated container, run ADB and the emulator together. On
software-only hosts the following settings give Android more time to finish
startup. Keep the QEMU arguments last.

```bash
export ANDROID_I_WANT_MY_TCG=yes
emulator -avd petu-ui -no-window -no-audio -no-boot-anim -no-snapshot \
  -accel off -gpu swiftshader -feature -Vulkan -memory 3072 -cores 1 \
  -qemu -icount shift=0,align=off,sleep=on -rtc clock=vm
```

Allow several minutes each for startup, installation and the first app frame.
Confirm `sys.boot_completed` is 1 and `adb shell pm path android` responds.
Use `adb push` followed by `adb shell pm install -r -t` on the staged APK.
Verify the installed base APK checksum, focused activity and screen even if
`am start -W` times out. ADB's `emu screenrecord screenshot` command can save a
PNG to a directory on the emulator host when guest-side PNG encoding is slow.
Open the image before relying on it. Check `pm list features` for actual radio
capabilities. Virtual time makes this setup unsuitable for timing measurements.

## Observe, act, verify

ADB can install, launch, tap, type, swipe, dump hierarchies and capture PNGs. A
browser/Appium is optional. Locate controls from the hierarchy, act once, wait for
visible state, then inspect screenshots and saved values. The functional guide
owns reusable commands and the smoke matrix. Never use production data in fixtures.

With the emulator booted and the debug APK built, select its serial from
`adb devices -l`, install the APK, and open Petu.

```bash
device=emulator-5554
evidence_dir="$(mktemp -d)"
adb -s "$device" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$device" shell am start -n com.mrperfectlyfine.petu/.MainActivity
```

After exercising the affected flow, capture the current screen with
`adb -s "$device" exec-out screencap -p > "$evidence_dir/affected-screen.png"`.
If that times out, use `adb -s "$device" emu screenrecord screenshot "$evidence_dir"`.
Open the PNG and inspect the affected state and relevant adjacent states before
recording a pass. Keep the evidence directory outside Git.

For SDK emulator gRPC text input, set `KeyboardEvent.eventType` to `keypress`
explicitly; its default `keydown` can acknowledge text without entering it. A
visually empty Compose field can appear as a single space in a hierarchy. Inspect
the screen and require the complete exact typed value before blurring or saving.
Keep input-transport failures separate from app failures; correct the current
unsaved draft without replaying Save, Send or another durable action.

For process-death checks, record a changed PID as well as restored UI state.
Android may protect its previous foreground process from `am kill`; an unchanged
PID is not recreation. Background the app, verify its stopped/saved Activity, and
use a neutral system Activity to move that previous-process priority slot before
an eligible `am kill`. Do not use force-stop to prove restoration of the same task,
or treat a refused signal/ignored kill as a product failure.

Trace the production storage factory before injecting a fault. Preferences DataStore
uses OkioStorage, which deletes an existing `.tmp` before writing; restricting that
scratch file does not deny the write. On an isolated synthetic fixture, permission
faults need the app owner, directory inode and original mode recorded, with bounded
restoration on completion, timeout and host disconnect. Verify that the write
actually failed and compare records/settings after cleanup before an explicit
retry. Compare logical rows and schema definitions for SQLite trigger faults:
CREATE/DROP can change database counters and WAL bytes without changing user data.

## Optional production-screen fixtures

Robolectric native graphics and Roborazzi render real Compose content on Linux.
Inject synthetic flows/state, use the production theme and a plain Application,
and prevent jobs/network calls. Inspect images as well as assertions: click tests
do not prove spacing. Keep fixtures opt-in/local, outside routine hosted units.
Hilt-dependent screens need injectable seams; do not recreate them in HTML.
AGP 9 external Kotlin tests belong in `sourceSets.test.kotlin`; read-only homes
need writable Robolectric/Maven caches.

## Limits

Native inference remains a physical-device check because Petu guards emulator
SIGILL failures. Live AI, downloads and Fitbit require allowed hosts and authorized
credentials. Mark unavailable checks blocked, not passed. Measurements and demo
captures belong directly in PR descriptions; durable acceptance status belongs in Notion. Stop idle emulators.

References: [Android emulator CLI](https://developer.android.com/studio/run/emulator-commandline),
[Roborazzi](https://github.com/takahirom/roborazzi#how-to-use).

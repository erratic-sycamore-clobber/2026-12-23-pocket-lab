# Pocket Lab 0.1.6 (QA source preview)

Native Android instrument toolkit. Android 8 / API 26 minimum, API 35 target;
no requested permissions, no runtime libraries, no persistence, no Internet.
Original implementation, first developed on 2026-12-22 UTC.

## What it does
Choose one tool, press Start. Stop freezes only derived summaries in session
memory. Clear, tool switch, focus loss, screen lock, pause, stop, destruction or
rotation discard the session. No automatic resuming. No raw trace recording,
background collection or service. Screen lock stops the session; it is not an
all-day pedometer. Only existing sensors are used.

- Movement: experimental accelerometer-derived steps, cadence, estimated
  distance (adjustable step length), movement bouts, measured/moving/stationary
  time, estimated acceleration RMS/peak.
- Orientation: tilt, magnetic heading, magnetic field, angular speed on
  devices with the applicable sensor(s). Last accepted continuous values are
  hidden after two seconds without updates. Accuracy status cannot retroactively revalidate a magnetic sample; recovery needs a fresh admitted reading.
- Environment: illuminance, ambient temp/humidity, pressure and relative
  elevation, near/far proximity on supported sensors. On-change sensors can
  produce a single reading; displays are not guaranteed continuously updated.
- Battery: charge percentage, battery temperature, voltage and current if
  reported, measured at battery, not power supply.

All estimates depend on device hardware. Step estimates are **experimental**,
not native pedometer data and not valid for arbitrary phone motion or actual
displacement. Vehicles/hand shaking may fool them. Relative elevation assumes
standard atmosphere; pressure can change for reasons other than altitude.
Magnetic heading is along device's top edge, not true north; low-accuracy and
near-vertical readings are withheld. No medical, safety, precise engineering
or absolute-displacement claims. Actual device calibration not yet performed.
Keep app focused and visible; switching apps or opening panels clears results.

## Build and test
Requires the verified local Google API35/platform and build-tools
35.0.0, OpenJDK 21, Python standard library. No package manager/network fetch.
Set ANDROID_PLATFORM and ANDROID_TOOLS to verified SDK paths; BUILD_OUT must
be a nonexistent output directory. Run tools/build.sh.
Run tools/test_host.sh, python3 -B tools/test_lifecycle.py, python3 -B tools/test_orientation_stop.py,
python3 -B tools/test_source.py, and python3 -B tools/check_apk.py APK --tools "$ANDROID_TOOLS".
Build twice from independent clean source extraction and compare unsigned
payload. Current QA artifacts are unsigned; production signing requires an owner-controlled key. Do not treat this as a production release.

## Privacy boundary and evidence
Explicit foreground session only; one tool's sensors; requested maximum
50 Hz motion/orientation and 5 Hz environment, accepted at most 100 Hz, no
batching. 4 Hz view refresh or 1 Hz power query. SensorEvent values validated
for shape/range/finiteness and current-session identity/time; callbacks from
revoked sessions ignored before touching data. Motion streams bounded accumulators,
no raw trace. A timestamp discontinuity excludes unobserved time and resets
detector warm-up. Stop removes scheduled polls, revokes listener ownership
before unregister, drops mutable raw inputs (even on release exception).
Uncaught platform unregister faults are fail-closed, not falsely reported
successful; actual OS cleanup behavior needs device testing.

The sole exported launcher ignores external extras. No other components,
files, backups, analytics, network, clipboard, microphone, location, broadcast
submission, telemetry, user accounts or identifiers. Battery snapshot uses
null receiver on the system sticky battery broadcast (no receiver registered).
No saved instance state of measurements; view parent saving disabled. FLAG_SECURE
requests OS screenshot/recents and current content-capture protection; ordinary
autofill/content capture descendants excluded; authorized accessibility/OS/root
may still read the displayed values. Android security behavior (including OEM
variations) is **not** proven by static inspection. No real user data in cloud.

## Current candidate

Stale rotation readings now yield to a fresh calibrated fallback heading, including Stop. Returning valid rotation readings regain preference. Polite session-status announcements exclude periodic sensor refreshes. Control borders and focus indicators meet measured source-palette contrast targets. If the preferred gravity sensor refuses registration, use the available accelerometer without registering both. Orientation freshness and final summary use the actual registered source. 348 local host/source checks passed; exact private QA source rebuilt byte-identically. Physical calibration, TalkBack and Android runtime remain unverified.

## Release gate
This is not a production release. Synthetic host tests and artifact integrity
only. Physical Android sensor accuracy, real sensor availability, lifecycle and
screen lock, on-device offline checks, no-retention tests, physical UI,
TalkBack, font scaling, RTL, release signing/update compatibility,
independent security audit and owner sign-off all remain required.

## Source status
Public QA source preview. No production APK or software licence is granted here; the project owner has not selected a public redistribution licence. The public notice is redacted for privacy, so prior private QA APK hashes do not identify builds of this public snapshot.

## Repository layout
Source and resources are separate from executable host/device tests and build tooling. Keep essential build, security/privacy, version and provenance documentation visible; use GitHub Releases rather than bloating the source tree with binaries. Structure inspiration, not code: [Google Android architecture samples](https://github.com/android/architecture-samples), [Now in Android testing strategy](https://github.com/android/nowinandroid/wiki/Testing-strategy-and-how-to-test), [GitHub repository best practices](https://docs.github.com/en/repositories/creating-and-managing-repositories/best-practices-for-repositories). Reviewed 2026-12-22 UTC. Framework, dependencies, Gradle structure and upstream implementations were not copied into these small native apps.

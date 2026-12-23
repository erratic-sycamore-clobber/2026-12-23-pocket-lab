# Changelog

## 0.1.6 — QA, 2026-12-23 UTC
- Do not revalidate a stale magnetic sample using an accuracy notification alone.
- 363 local checks passed; physical calibration remains unverified.

## 0.1.5 — QA, 2026-12-23 UTC
- Fall back to accelerometer when gravity registration is explicitly refused; no duplicate acquisition.
- Use actual registered tilt source for freshness, calibrated heading and Stop; 348 host/source checks passed. Physical testing pending.

## 0.1.4 — QA, 2026-12-23
- Polite session status, no periodic sensor announcements; clearer control and focus contrast.
- 336 local host/source checks; physical accessibility and calibration pending.

## 0.1.3 — QA, 2026-12-23
- Fresh calibrated heading fallback when preferred rotation expires.

## 0.1.2 — QA, 2026-12-23
- Expire stale movement cadence and peaks.

## 0.1.1 — QA, 2026-12-23
- Prevent stale orientation readings resurfacing after Stop.

## 0.1.0 — QA source preview, 2026-12-23
- Movement: experimental steps, cadence, estimated distance and movement statistics.
- Orientation: tilt, magnetic heading, field and angular speed where supported.
- Environment: light, pressure, relative elevation, proximity, humidity and temperature on supported hardware.
- Battery readings, explicit foreground sessions and zero requested permissions.
- Host calculation, admission, lifecycle and palette tests. Physical Android validation and production signing remain open; not a production release.

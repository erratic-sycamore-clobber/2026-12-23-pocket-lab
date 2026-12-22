# Pocket Lab — living backlog seed — 2026-12-22 UTC

| ID | Item | Status |
|---|---|---|
| PL01 | Zero permission foreground sensor toolkit; motion, orientation, environment, battery | accepted; source implemented, device unverified |
| PL02 | Explicit acquisition lifecycle and no retained inputs after leave/focus loss | source implemented, host seam verified, device unverified |
| PL03 | Experimental step count and estimated distance; calibrate on real phone against manual steps | host synthetic verified; physical BLOCKED |
| PL04 | Unit labels, unsupported sensor omission, dark/light, TalkBack, 200% text, RTL | implemented source, physical NOT RUN |
| PL05 | Exact physical sensor accuracy, per-OEM variability, pressure/weather, magnetometer calibration | BLOCKED |
| PL06 | Actual denied-egress/lifecycle/screenshot/backup behavior, independent review, production owner signing | BLOCKED |
| PL07 | Built-in step counter (requires activity recognition on API 29+) | deferred; permission change needs owner |
| PL08 | GPS distance/speed, acoustic meter | deferred; separate consent/permissions |
| PL09 | Longitudinal or background recording, exports | declined default (retention/access contrary to zero data) |

Do not add a feature without a real enabling use case, privacy analysis and a
test. No false claims of absolute displacement from accelerometer.

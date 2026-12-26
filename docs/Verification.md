# Technical audit • 26 December 2026

Based on [0de7c20](https://github.com/Jeevankumardhamodharan/ResQnova/commit/0de7c20f741d8714efbb7d7d04b354a42b75d966). The changes in this archive are local. The public server and original repository were not updated.

## Public deployment
The Render landing page, login, simulator and health endpoint returned HTTP 200. The health response indicated demo mode. The original compiled JavaScript matched the deployed file byte-for-byte. Public checks were read-only. The browser used an environment proxy with certificate checks relaxed after a local trust error. Independent HTTPS requests for the public page, JavaScript and health endpoint succeeded with normal certificate checks. Public uptime was not measured.

## Reproduced locally
Linux, Python 3.12, Node 24, Chromium, SQLite, no real patients, phones or emergency services. Commands appear in the README.

- Original software passed 8 backend and 3 frontend tests. The revised version passed 12 backend tests and 3 frontend tests. TypeScript and Vite production build succeeded. Warnings concern bundle size and a deprecated test client dependency.
- Retraining on a separate copy reproduced the selected MLP's 0.9687 macro F1. Replaying all 492 held-out examples through the shipped inference service reproduced the saved confusion matrix. Both false alarms were classified as potential minor crashes. One was a phone drop, one a pothole. Sensor examples are generated from scenario-specific distributions. Real-world accuracy is unknown.
- With external map requests blocked, the original map could throw a Leaflet animation error. With animation disabled the local dashboard and fallback opened without that exception.
- In Emergency Relay, disabling all three transports originally lost the queued result on refresh. The revised page kept the same test ID through refresh and successfully submitted it via the default four-hop simulated path on manual retry. This tests session storage, not an encrypted Android queue.
- The standalone relay endpoint used to accept duplicate IDs unlinked to incidents and could label a missing or truncated route delivered. The updated API checks prior delivery events and rejects incomplete explicit routes. Sequential repeat submissions are covered. Concurrent packet races, expiry enforcement and actual device-to-device transport remain unverified.
- In Rider Mobile Sim, cancellation displayed the safe state. Manual SOS and the unattended timer each generated a test incident with HTTP 201.
- The 4x demo created an incident, assigned an ambulance, recommended hospitals, submitted and accepted a pre-alert, then resolved the incident. A simulated HTTP 409 at assignment stopped the revised walkthrough at step 14 rather than reporting success. A stopped run can leave the created incident open for review. A fresh run is a new scenario.

## Boundaries for the pitch
Slides 2 and 5 describe the intended field design. The web demo needs a reachable API. No live Nearby Connections transfer, phone-resident neural network, real hospital data or emergency dispatch has been demonstrated. Slide 6 simplifies ranking to ETA. Eligibility comes first, followed by a composite score including ETA, available resources and data freshness. Slide 8 uses illustrative screens. Record the actual local web app for the video. Pilot costs and delivery targets are estimates. No road tests, clinical validation or measured survival benefits are claimed.

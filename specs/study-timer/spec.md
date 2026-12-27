# Study Timer 0.2 · Android and loopback service

Implementation baseline ST-20261227, before code. Follow the [sourced proposal](../../wiki/study-timer.md) and [product choices](../../wiki/01-product/companion.md). IDs refer to [source lines 1–9](../../raw/brief.md). Decisions that the brief leaves open are assumptions for this sample.

## AC-01 · Identity and upgrade

Rename the GitHub repository to `kez-lab/study-timer`. Keep application ID, preferences file, guest notebook key and the two Afsm machines. Existing records, paused/running sessions, preferences and unsent work survive an upgrade. Keep the timer usable without a network or sign-in.

## AC-02 and AC-03 · Calendar and day

The history tab opens on today. Navigate adjacent months and return to today. Mark dates with any completed focus, including ten-second sessions, independently of selection and sync state. Show a readable selected-day total, count and chronological focus/rest segments with local start and end times. An empty selected day explains how records appear. Retry remains reachable even on an empty date.

Use half-open active intervals in milliseconds. Split at real local midnight in the viewer's time zone, including short and long days. Exclude pause gaps, reset and unfinished sessions. One completed focus with several segments counts once per day it touches. Keep completed breaks local, visible on the timeline and out of the focus totals, sync queue and points. Legacy entries lack gaps and use end minus duration. Sub-second fragments may be rounded only for display. When two devices report overlapping focus, count each millisecond once for totals, points and comparisons.

## AC-04 to AC-07 · Accounts and friends

- Register a unique login ID, password and required public nickname. Support subsequent login, profile editing, session restoration and logout. Store each account's notebook separately. Guest records stay with the guest. An expired credential exits the signed-in view. A delayed callback must never act for another owner.
- An eight-digit personal code starts a request. Reject self and unknown codes. Handle pending, accept, decline, cancel and unfriend. Only the recipient can accept. Private schedules, login IDs, codes and credentials never appear in rankings. No global directory.
- Compare completed, synced focus for today and this week (Monday start) in the viewer's time zone. Include self, sort longest first and give ties the same rank. Synchronize only the owner's focus intervals. Retrying an identical session is safe, conflicting reuse fails. The original guest fixture remains separate.
- Publish study/rest only while the corresponding timer is running. Pause, reset and finish become idle. Refresh while visible, signal logout and expire a missing heartbeat within 30 seconds or at the scheduled end, whichever comes first. Stale remote state must be identified or hidden. Network failures do not interrupt the timer.
- Local sample only. Use a password hash with per-account salt, expiring opaque sessions, owner checks on every authenticated route and protected device storage. Provide a local sign-out path if unreachable. Do not claim internet readiness or tamper-proof study measurement.

## AC-08 · Shop

One point per accumulated 60 completed focus seconds. Sub-minute remainders carry forward. No points for rest, resets, pauses, retries or elapsed wall time alone. In accounts, only synced focus counts. The server chooses prices and validates ownership, balance and repeated/concurrent purchases in a transaction. Persist guest progress locally. Sign-in shows a separate inventory. Preview, confirm purchase, equip, change back and hide the timer portrait. Default is free, other costs are 5, 25 and 60 points. Show current balance, remaining cost, equipped and owned states. No payments.

## AC-09 · Scope and delivery

The following deferral applied to 0.2. [ST-MCP-20261227](../inapp-mcp/spec.md) now scopes the exclusion to ordinary debug and release artifacts and adds a separate test application.

Retain existing anonymous retry demonstration. Verify offline completion, lost replies, stale events and no duplicate reward. Keep InApp MCP out of this change. Record tests and sanitized emulator evidence before branch publication. Use a pull request, then merge after verification.

### AC-05 transport addendum

The default build uses the included service at device loopback. A developer may supply an HTTPS origin at build time for account routes. Reject cleartext custom origins, embedded credentials, paths, query strings and fragments. Never forward credentials across redirects. Switching origins must not reuse an identity, signed-in notebook or wallet belonging to another service. The anonymous guest fixture stays on loopback in both builds. Verify origin rejection, compile the opt-in build and test separate route selection without connecting to a third party.

### AC-03, AC-05, AC-07 and AC-09 verification refinements

- A pause and immediate resume at the same millisecond cannot erase an earlier pause gap. Preserve every disjoint active interval.
- Automated login examples use obvious numeric placeholders satisfying the eight-character minimum. Only disposable accounts and synthetic data may appear in device evidence. Exclude input values, tokens and private device data from reports.
- For multiple devices on one account, fresh running study or rest takes priority over idle. Use the most recently seen active timer. Logout or expiry removes only the corresponding device's activity.
- Compare the acceptance objects in the sourced proposal against observed values from passing tests and the Android build configuration. Fail and discard the previous report on mismatches. Keep emulator observations separate from the automated result.

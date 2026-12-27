# ST-MCP-20261227 · Android observations

[Aggregate samples](observations.json) from disposable Android 16 emulators on one Mac. The ordinary APK was taken from the verified 0.2.0 distribution. The first measurements used the integration working tree, with the same core, clock and upload policy as the final build. The second shop run, the final two-client held-response run, the device smoke test and the clean build were verified against the final app code at `4e8b013`. A release artifact is unsigned. The report digest covers the project checker output.

All timings use the host monotonic clock. Build, install, port forwarding, idle-app warmup and evidence captures after the endpoint were outside the timing windows. The ordinary timer was allowed to run for 300 real seconds. The second MCP shop observation overlapped a separate build.

- Shop fields are cumulative from an empty guest on the timer screen, except `restore_s` which times the restore RPC only. `connected` includes initialize, the initialized notification and server information. `snapshotted` includes discovery, initial status and a checkpoint. `seeded` includes inserting one fixed local record. `shop_visible` ends at the first Android layout showing the 5 P balance.
- Retry uses an already configured 10 s focus and a running service. `arm` measures stopping and restarting the loopback service with `--fault fail-once`, or a single `api_set_mock` on an established connection. `to_offline` and `total` include arming. `action_to_retry` excludes it. End at the timer layout after the retry, with the pending banner gone and one additional row verified in SQLite. Three MCP runs preceded the three ordinary runs. These timings describe the workflow on this machine.
- For the two-device check, start the untargeted guest first. Both use the same SQLite service. Release the other device's held request with a 503 and retry once. Local restoration leaves the two backend rows intact.

[Reviewed device captures](../../../wiki/05-qa/inapp-mcp.md) show only guest examples. Stored images are scaled Android CLI screen captures. All accounts and disposable databases used for verification were discarded.

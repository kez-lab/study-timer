# Study Timer

Sources [ST-20261227](../raw/brief.md) and [ST-MCP-20261227](../raw/inapp-mcp.md). The 0.2 integration deferral ended with [ST-MCP-20261227](inapp-mcp.md). AC-09 now evaluates the ordinary debug and release APKs. The separate test package has its own contract. The Android acceptance cases are a working proposal. They carry no human signature or iOS verdict.

```mobile-sdd
{
  "version": 1,
  "feature": "study-timer",
  "scope": "Android Study Timer and loopback reference server. Times are elapsed, displayed days use local civil boundaries.",
  "requiredSources": [
    "brief",
    "experiment"
  ],
  "claims": [
    {"id":"W-1","status":"supported","text":"Present Study Timer as an Android app and a home for multiple library examples.","citations":[{"role":"brief","path":"raw/brief.md","lines":[1,1],"quote":"Present Study Timer as an Android app and a home for multiple library examples."}]},
    {"id":"W-2","status":"supported","text":"Show days with completed study directly on the calendar.","citations":[{"role":"brief","path":"raw/brief.md","lines":[2,2],"quote":"Show days with completed study directly on the calendar."}]},
    {"id":"W-3","status":"supported","text":"Show a day timeline.","citations":[{"role":"brief","path":"raw/brief.md","lines":[3,3],"quote":"Show a day timeline."}]},
    {"id":"W-4","status":"supported","text":"Add friends by mutual consent.","citations":[{"role":"brief","path":"raw/brief.md","lines":[4,4],"quote":"Add friends by mutual consent."}]},
    {"id":"W-5","status":"supported","text":"Support sign-up with nickname, login and logout.","citations":[{"role":"brief","path":"raw/brief.md","lines":[5,5],"quote":"Support sign-up with nickname, login and logout."}]},
    {"id":"W-6","status":"supported","text":"Compare study effort among friends.","citations":[{"role":"brief","path":"raw/brief.md","lines":[6,6],"quote":"Compare study effort among friends."}]},
    {"id":"W-7","status":"supported","text":"Let friends see studying and rest status.","citations":[{"role":"brief","path":"raw/brief.md","lines":[7,7],"quote":"Let friends see studying and rest status."}]},
    {"id":"W-8","status":"supported","text":"Earn and buy characters by studying. Give them a role during study.","citations":[{"role":"brief","path":"raw/brief.md","lines":[8,8],"quote":"Earn and buy characters by studying. Give them a role during study."}]},
    {"id":"W-9","status":"supported","text":"Use specification-driven development and leave InApp MCP integration for a later decision.","citations":[{"role":"brief","path":"raw/brief.md","lines":[9,9],"quote":"Use specification-driven development and leave InApp MCP integration for a later decision."}]},
    {"id":"W-10","status":"supported","text":"Evaluate whether adding InApp MCP to Study Timer makes testing easier.","citations":[{"role":"experiment","path":"raw/inapp-mcp.md","lines":[1,1],"quote":"Evaluate whether adding InApp MCP to Study Timer makes testing easier."}]}
  ],
  "rules": [
    {"id":"R-1","text":"Keep the application ID and existing guest notebook across the repository rename.","claims":["W-1"],"exceptions":[]},
    {"id":"R-2","text":"Mark every local date with positive focus overlap, including both sides of midnight.","claims":["W-2"],"exceptions":[]},
    {"id":"R-3","text":"List completed activity in order, clip to the selected day and omit paused time.","claims":["W-3"],"exceptions":[]},
    {"id":"R-4","text":"Keep private summaries hidden until the recipient accepts. Removing a friend hides them again.","claims":["W-4"],"exceptions":[]},
    {"id":"R-5","text":"Switch notebooks with the authenticated identity and revoke a signed-out session.","claims":["W-5"],"exceptions":[]},
    {"id":"R-6","text":"Order the viewer and accepted friends by today's or this week's completed focus in the viewer's time zone.","claims":["W-6"],"exceptions":[]},
    {"id":"R-7","text":"Reflect running focus, running rest and idle transitions. Expire stale presence.","claims":["W-7"],"exceptions":[]},
    {"id":"R-8","text":"Spend one point per unit of price from completed focus minutes. A companion reads or rests with the timer.","claims":["W-8"],"exceptions":[]},
    {"id":"R-9","text":"Keep ordinary debug and release APKs free of InApp MCP. Preserve offline focus, retry and exactly-once recording.","claims":["W-9","W-10"],"exceptions":[]},
    {"id":"R-10","text":"Use a separate MCP application for guest checkpoints and per-process failures. Compare to an ordinary device run.","claims":["W-10"],"exceptions":[]}
  ],
  "acceptance": [
    {"id":"AC-01","rule":"R-1","equals":{"applicationId":"io.github.kezlab.studytimer","guestPreserved":true},"evidence":["state"]},
    {"id":"AC-02","rule":"R-2","equals":{"markedDays":2,"focusSeconds":600},"evidence":["state"]},
    {"id":"AC-03","rule":"R-3","equals":{"focusSeconds":600,"restSeconds":60,"segments":3},"evidence":["state"]},
    {"id":"AC-04","rule":"R-4","equals":{"visibleBefore":false,"visibleAfter":true,"visibleAfterRemoval":false},"evidence":["state"]},
    {"id":"AC-05","rule":"R-5","equals":{"oldTokenStatus":401,"otherUsersEntries":0},"evidence":["state"]},
    {"id":"AC-06","rule":"R-6","equals":{"leadingSeconds":1500,"otherSeconds":600,"visibleRows":2},"evidence":["state"]},
    {"id":"AC-07","rule":"R-7","equals":{"focus":"studying","rest":"resting","expired":"offline"},"evidence":["state"]},
    {"id":"AC-08","rule":"R-8","equals":{"spent":5,"duplicateCharge":0,"pose":"reading"},"evidence":["state"]},
    {"id":"AC-09","rule":"R-9","equals":{"savedRecords":1,"inAppMcp":false},"evidence":["state"]},
    {"id":"AC-10","rule":"R-10","equals":{"applicationId":"io.github.kezlab.studytimer.mcp","debuggable":true,"inAppMcp":true,"fixtureUploads":0,"restoredPoints":0,"mockedStatus":503,"retryStatus":201},"evidence":["state"]}
  ],
  "scenarios": [
    {"id":"SC-01","given":{"legacyEntries":1},"steps":[{"id":"exercise","act":"upgradeFromExistingTimer"},{"id":"result","check":"AC-01"}]},
    {"id":"SC-02","given":{"start":"23:55","durationMinutes":10},"steps":[{"id":"exercise","act":"completeAcrossMidnight"},{"id":"result","check":"AC-02"}]},
    {"id":"SC-03","given":{"plannedSeconds":600,"pausedSeconds":90},"steps":[{"id":"exercise","act":"resumeFinishAndRest"},{"id":"result","check":"AC-03"}]},
    {"id":"SC-04","given":{"accounts":2},"steps":[{"id":"exercise","act":"requestAcceptAndRemove"},{"id":"result","check":"AC-04"}]},
    {"id":"SC-05","given":{"accounts":2},"steps":[{"id":"exercise","act":"signOutAndSwitch"},{"id":"result","check":"AC-05"}]},
    {"id":"SC-06","given":{"friends":1,"unacceptedRequests":1},"steps":[{"id":"exercise","act":"viewDailyRanking"},{"id":"result","check":"AC-06"}]},
    {"id":"SC-07","given":{"accepted":true},"steps":[{"id":"exercise","act":"startRestAndDisconnect"},{"id":"result","check":"AC-07"}]},
    {"id":"SC-08","given":{"focusMinutes":5},"steps":[{"id":"exercise","act":"purchaseEquipAndFocus"},{"id":"result","check":"AC-08"}]},
    {"id":"SC-09","given":{"connectedInitially":true},"steps":[{"id":"exercise","act":"loseResponseAndRetry"},{"id":"result","check":"AC-09"}]},
    {"id":"SC-10","given":{"isolatedGuest":true},"steps":[{"id":"setup","act":"seedPurchaseAndRestore"},{"id":"fault","act":"failOneUploadThenRetry"},{"id":"result","check":"AC-10"}]}
  ]
}
```

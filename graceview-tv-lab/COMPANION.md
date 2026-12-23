# Stream Deck control of the 2.0 TVs (plan)

Status: **plan only, nothing built.** Written 2026-12-04 for the Signage page of the Stream Deck XL (Bitfocus Companion 5.1.3 on the vMix PC, `http://127.0.0.1:8000`).

## What the buttons do

One button per screen: **Lobby, Front Office, Coffee Spot, Green Room**, plus **Event Screen** (shown dim until it's paired). Pressing a screen opens its choices:

| Button | Meaning in 2.0 | Offered on |
|---|---|---|
| Church, School, Salem, Special Event | Mode **Signage** with that theme (theme names as in the Themes tab: Church, School, Salem, Special Events) | every screen |
| Full Announcement | Mode **Fullscreen**, keeping the theme the screen shows now | every screen |
| GRN RM DASH | Mode **Dashboard** | Green Room only (other TVs treat Dashboard as Launcher) |
| Default | Ends the Stream Deck choice: the screen goes back to its schedule | every screen |

A choice is a **manual choice for that one screen**. It lasts until the screen's schedule next changes (a Weekly or Special Dates row starts or ends), or until Default, whichever comes first. See open question 1 for a cap.

The theme button that matches what the screen shows now is lit (theme color), the screen button shows its current theme as text, and a screen with a Stream Deck choice in force gets a small "SD" marker so people know it isn't the schedule.

## Why not reuse the dashboard's Override

The dashboard's red **Override** is one row for the whole church (Override tab, row 2: one Devices list, one Mode, one Theme). Writing a Stream Deck press there would replace whatever override is running, including an emergency Message on every TV, and two screens couldn't have different themes. So:

- **New tab `Screen Choices`:** Device ID, Mode, Theme, Until (`yyyy-MM-dd HH:mm`), Set By, Set At. At most one row per screen. Added to `SHEET_LAYOUT`; on the live Sheet run `setupSheet` once from the editor (it only adds missing tabs).
- **Precedence becomes:** Override → **Screen Choice** → Special Dates → Weekly → default. An emergency Override still beats everything. `resolve_` gets the new step (source `Stream Deck`, label "Stream Deck: Church, until 12:00"), so the dashboard's Now page, previews and Devices page show it without extra work. Now showing gets an **End** link for it.
- **No TV app change.** `tvState_` already builds each TV's reply separately. `toProductionBatch_` gets the device: if the global Override is active and targets it, the Override Now block is sent as today; otherwise, if the screen has a choice in force, the block is sent as an active override for just that screen (`Devices` = its name, its Mode and Theme). The TV's scheduler already treats Override Now as top priority.
- **Until** is worked out when the button is pressed: the first schedule boundary after now (starts and ends of enabled Weekly and Special Dates rows for this screen, midnight), found by resolving the schedule without choices at each boundary and taking the first where it differs.
- **Housekeeping:** renaming a TV needs nothing (rows use Device ID); `removeDevice` deletes its row; `deleteTheme` clears choices that use the theme; expired rows are ignored and tidied on the next write.

## How Companion calls in

Companion's **Generic HTTP** module, pointed at the existing web app (`.../exec`, the same deployment; always a new version of it).

**Use GET for both reading and changing.** Two Apps Script facts drive this:
- Apps Script answers `/exec` with a 302 redirect to `script.googleusercontent.com`. GETs follow it fine; whether Companion's POST follows it correctly (it has to switch to GET) needs testing. GET avoids the question.
- Apps Script can't read request headers, so the key can't go in an `Authorization` header. It goes in the query string (HTTPS, so it's encrypted on the wire).

```
GET .../exec?sd=state&key=KEY
GET .../exec?sd=set&key=KEY&screen=lobby&choice=church
GET .../exec?sd=set&key=KEY&screen=greenroom&choice=dashboard
GET .../exec?sd=set&key=KEY&screen=lobby&choice=default
```

- `doGet` checks `p.sd` **first**, before `requireAllScopes`, setup and HtmlService, and returns JSON (`ContentService`).
- `screen` is a short slug made from the Name (`lobby`, `frontoffice`, `coffeespot`, `greenroom`, `eventscreen`), so a rename on the dashboard would need the button URL updated (open question 4). `choice` is one of `church school salem specialevents fullscreen dashboard default`, mapped on the server to a fixed list. Nothing else is accepted: no Message text, no Live, no Off, no free theme names.
- `set` replies with the same JSON as `state`, so the button can update at once.

**State JSON** (small, flat, built for Companion's `jsonpath()` expressions):

```json
{ "ok": true, "at": "2026-12-06 10:42",
  "screens": {
    "lobby":      { "name": "Lobby", "mode": "Signage", "theme": "Church", "choice": "", "until": "", "online": true, "pending": false },
    "greenroom":  { "name": "Green Room", "mode": "Dashboard", "theme": "Church", "choice": "dashboard", "until": "12:00", "online": true, "pending": true }
  } }
```

- `choice` is the button to light (`church`, `fullscreen`, `dashboard`…, or blank when the schedule is in charge; with a blank choice the button for the scheduled theme lights instead, using `theme`).
- `pending` is true from a press until that TV's next check-in has fetched it (the server notes the choice's Set At against the TV's last `state` call in the script cache). Companion can show pending buttons amber, then the theme color once the TV has it.
- `online` uses the existing "checked in within 3 minutes" rule.
- Cached for 5 seconds in the script cache so polling costs almost nothing.

**Feedback in Companion:** a Companion **trigger** "every 10 seconds" runs a Generic HTTP GET of `sd=state` and saves the reply to a custom variable `$(custom:signage)`. Each button uses an internal **"Check expression"** feedback, for example `jsonpath($(custom:signage), '$.screens.lobby.choice') == 'church'`, and the screen buttons show `$(custom:...)` text the same way. If the installed Generic HTTP version has its own polled JSON feedback, that works too; the trigger approach doesn't depend on it.

## The key

- A random 32-character key, made on the dashboard: **Settings › Church › Stream Deck** (Owner and Admin): **Make a key** shows it once to copy into Companion; **New key** replaces it (the old one stops at once); **Turn off** disables Stream Deck control. A small editor function can do the same for the first test.
- Kept only in the script's private storage (`PropertiesService`, `sd:key`) and in Companion's config on the vMix PC. Never in git, the Sheet, the Activity log or `getState`.
- Compared in constant time. After 10 wrong keys in 15 minutes, `sd=` calls are refused for 15 minutes (counted in the script cache), like the dashboard's sign-in lockout.
- Every change is logged in Activity as "Stream Deck" with the screen and choice.

**What someone with the key could do:** switch any paired screen between the existing themes, Fullscreen and (Green Room) Dashboard, or send it back to its schedule, and read which theme each screen shows. **They couldn't:** show text (no Message), play or stop Live, turn TVs off, change the schedule, themes or slides, see people or the Planning Center login, or sign in. Worst case is prank theme changes until someone turns it off or makes a new key, and the Activity log shows when.

The key's weak spot is the vMix PC: Companion's own web page holds it in plain text. Make sure Companion's admin page listens only on 127.0.0.1 (or has its admin password set) so nobody else on the church network can open it.

## Speed

- **Press to saved:** 1 to 3 seconds normally. A cold start (script idle for a while) adds a few seconds; the 10-second state poll keeps the script warm, which also helps the slow-first-sign-in open item. That's a side effect, not a new trigger, and costs nothing.
- **Saved to TV:** the TV asks every 15 seconds and its scheduler checks every 5, so usually 5 to 20 seconds.
- **The TV's own prompt still applies:** a TV that's busy (home screen open, the Green Room dashboard open, or a remote press in the last 10 minutes) shows "Switching to … in 60 seconds. Press OK to stay", and OK keeps what's on screen. Pressing GRN RM DASH → Church while the dashboard is open hits this. See open question 3.
- **A sleeping TV:** the dashboard's Override has the same question today: whether the app wakes a TV that's asleep in Off when an override arrives, or waits for its next alarm. Test it with the existing Override before building; if it doesn't wake, a Stream Deck press during Off hours won't either until the app is changed.

## Tests (`graceview-tv-lab/tests/sdtest.js`, added to `run-tests.js`)

Server suite against `Code.gs`, same stand-ins as the others:

- No key, a wrong key, or Stream Deck turned off: refused, nothing written, nothing logged; 10 wrong keys lock out, and the right key is also refused during the lockout.
- The key never appears in `getState`, the Sheet stand-in or the Activity rows.
- `set lobby church` writes one Screen Choices row; a second press replaces it; `default` removes it.
- `resolve_` order: an active global Override beats a choice; a choice beats Weekly and Special Dates; an expired choice is ignored.
- Until: the next Weekly start, the next Weekly end, a Special Date boundary, midnight when nothing else, and the open-question cap.
- `dashboard` is refused on every screen but the Green Room; unknown screens, unknown choices, `message`, `live`, `off` and any theme not in the list are refused.
- `toProductionBatch_` per device: the chosen screen gets an active Override Now block for itself only; other screens don't see it; the global Override is passed through untouched when it targets the screen.
- `state` JSON: shape, the lit `choice`, `theme` when the schedule is in charge, `online`, `pending` clearing after that TV's next `state` call.
- `removeDevice` and `deleteTheme` clean up choices; a renamed device keeps its choice.
- `doGet` with `sd=` returns JSON and never runs setup or builds a page.
- A page test (`nowpage`) for the "Stream Deck: … until …" label and its End link.

## Companion setup (after the server part is deployed and tested)

**One Signage page, screens on top, choices below** (recommended over a sub-page per screen: one press fewer, and every screen's state is visible at once):

- Top row: Lobby, Front Office, Coffee Spot, Green Room, Event Screen. Each shows its name and current theme; pressing one makes it the selected screen (a custom variable `$(custom:sd_screen)`) and lights it.
- Rows below: Church, School, Salem, Special Event, Full Announcement, GRN RM DASH, Default. Each sends `sd=set&screen=$(custom:sd_screen)&choice=…` and saves the reply to `$(custom:signage)`. They light for the selected screen's current choice; GRN RM DASH is dim unless the Green Room is selected.
- Plus the clock and a back button, as on the other pages.
- The key goes in one place: a custom variable used by every URL, or the Generic HTTP connection's base URL `.../exec?key=…&` so the buttons only add the rest. Check that Companion's export/backup files are treated as private, since they'll contain it.

## Cost and 1.0

- **No cost.** Apps Script web app calls are free on the church's Google account. Extra load is one state call every 10 seconds (about 8,600 a day) next to the TVs' four calls every 15 seconds (about 23,000 a day), well inside Apps Script's limits (30 calls at the same time). Companion and its Generic HTTP module are free.
- **1.0 is untouched:** nothing here reads or writes the 1.0 Sheet, repo, updater or app. The Event Screen web version and desktop app are 1.0-side and aren't affected; the 2.0 "Event Screen" here is the dashboard's screen of that name.
- **TV app:** no change and no reinstall for the first version.

## Order of work

1. Test whether the existing dashboard Override wakes a sleeping 2.0 TV (decides how Off-hours presses behave).
2. Server: Screen Choices tab, `resolve_` step, per-device batch, `sd=` endpoint, key storage and lockout, Activity entries; `sdtest.js`.
3. Dashboard: the Stream Deck key settings, the label and End link on Now showing.
4. Deploy as a new version of the same deployment; run `setupSheet` once in the editor; make the key.
5. Companion page and trigger, then try each button on each TV.
6. Update `SETUP.md` (a "Stream Deck" section) and `CLAUDE.md`.

## Open questions for Barrett

1. **How long does a press last?** Proposed: until the schedule next changes, but never past midnight. Without the cap, a press after the Lobby's evening Off keeps it on until morning.
2. **Full Announcement's theme:** keep the theme on screen now (proposed), or the screen's default theme?
3. **The 60-second "Press OK to stay" prompt:** keep it for Stream Deck presses (no app change), or have Stream Deck presses apply at once (needs a small TV app change and a reinstall on each stick)?
4. **Screen ids in the button URLs:** slugs from the names (proposed; a rename on the dashboard means editing the buttons), or the fixed Device IDs (never change, but unreadable in Companion)?
5. **Event Screen and Room 101:** include Event Screen now as a dim button until it's paired? Room 101 too?
6. **Off and Live buttons:** left out on purpose (Off isn't reversible from the deck if the TV can't be woken; Live is on the Service page). Want either?
7. **Who can make the key:** Owner and Admin (proposed), or Owner only?

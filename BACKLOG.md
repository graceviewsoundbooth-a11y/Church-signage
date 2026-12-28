# Church Signage: feature backlog

Ideas saved for later, to add as features for other churches. Not scheduled yet.

## Classroom extras (proposed 2026-11-16)

Hiding tiles per room is already done: each room's layout on the Launchers page decides which tiles show.

1. **Parent paging.** Check-in or a nursery volunteer types a child's number ("#142"), and a banner shows on chosen TVs (sanctuary, lobby): "Parent of #142, please come to the Nursery." Clears after a few minutes or with one click. A role-limited page, so volunteers need no other access. The TV app can already draw over other apps. Later: pull numbers from Planning Center Check-Ins. *Question for each church: numbered tags or names?*
2. **Clean-up time.** Per layout, a time (for example Sunday 12:30 PM or nightly 9 PM) when the TV closes whatever app is open and returns to its home screen.
3. **Nightly sleep for classrooms.** Optional "sleep at 9 PM, wake on remote" per layout, using the signage TVs' existing sleep code.
4. **Video and playlist tiles.** Like website tiles, but open a specific YouTube video or playlist ("Kids Worship", "This Week's Lesson").
5. **"Need help" tile.** A teacher presses it and the dashboard shows "Room 104 needs tech help" on Now and in Activity. Email or text alerts would need the app to send mail, so start with the dashboard only.
6. **Room info line.** Under the room name: "3rd–5th Grade · Ms. Smith" or "Next: Youth Group 6:30 PM" (from a room calendar).
7. **Class timer.** A tile that shows a large 5, 10 or 15 minute countdown, then returns home.

Suggested order when picked up: paging; then clean-up time and nightly sleep; then video tiles.

## Green Room: NOW follows ProPresenter more often (approved 2026-12-24; built 2026-12-28, see SETUP.md › Green Room)

ProPresenter's Planning Center playlist shows ProPresenter's own file names, not the plan's item titles, so NOW falls back to the clock when they differ. On Christmas Eve 2026: "Countdown Slides/Video" vs "Christmas Eve Countdown-1", "O Come All Ye Faithful/Sing to the King" vs "Oh Come, All Ye Faithful-Sing to the King - [ Graceview ]", "Message" vs "Sermon - Christmas Eve 2026". Matching names ("Hark Hallelujah" vs "Hark Hallelujah - [ Graceview ]") already work.

1. **Position first.** `/v1/playlist/active` gives the live item's index, and the linked playlist lists Planning Center's items in the plan's order, headers included (as `header` items). Use the plan item at the same index, but only when the active playlist is this plan's (its name ends with the plan's date, e.g. "December 24, 2026") and its Planning Center items (`is_pco: true`, read once per playlist change from `/v1/playlist/{uuid}`, GET only) number the same as the plan's items. Items ProPresenter added itself (`is_pco: false`, e.g. "Slides GoodBye") don't count.
2. **Then looser names.** Drop the "- [ arrangement ]" tag and anything in brackets or parentheses, apostrophes and underscores ("You_ve" = "You've"), other punctuation, and a leading "Slides"/"Slide"; treat "Oh" as "O". A match when most words agree. A few built-in pairs: Message = Sermon, Offering = Giving, Goodbye = Dismissal.
3. **Then the clock,** as now.
4. Tests in `OrderOfServiceTest` from the Christmas Eve 2026 names above. Install on the Green Room only, not during a service (no Sun 7:30 AM–12:30 PM or Thu 6–9 PM).

Seen the same day: the December 27 ProPresenter playlist was older than its Planning Center plan (no Baby Dedication, Lord's Supper or Recognition of Rob; still "Sermon - Better Together" from November), which also breaks position matching until the playlist is refreshed in ProPresenter. That's why position needs the count check.

## Other open items

- **Website tiles need a browser app on the TV.** Stock Google TV has none. Add a browser to stick setup, or have the dashboard warn when a TV hasn't reported one.
- **Green Room setup in the dashboard:** Planning Center service type, ProPresenter and Avantis addresses, and the mic map, connected to the native app's existing dashboard.
- **Text slides** were dropped on purpose (2026-11-16): slides are uploaded files only.

## Dashboard address

- Browsers signed into several Google accounts open the Apps Script link as `/u/N/` and get Google Drive's "Sorry, unable to open the file" page (seen 2026-11-18 on a phone). Workaround: a private tab. Fix: give the dashboard its own address on a small free host, so it doesn't go through Google's account picker. Do it with the public link for other churches.

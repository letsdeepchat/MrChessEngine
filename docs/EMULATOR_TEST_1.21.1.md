# Mr. Chess 1.21.1: emulator test

Android 11, screens 360 × 780 and 360 × 640, normal and 130% font. The emulator ran the same code with the engine and voice programs built for its own processor, because the phone (ARM) versions are too slow there.

## Fixed

**Important**
1. The downloaded coach voices never played. The app asked Android for an impossible sound buffer (an odd number of bytes) and fell back to the phone's voice. This has been so since 1.20.0.
2. A running Play Bot or Two Player game was lost when Android closed the app in the background. Both now come back, with the chess clocks.
3. A guest got a new "player1234" name at every start.
4. Typing a PGN hid the Analyze and Review PGN buttons.
5. With the free reviews used up, Live coach switched on and stayed silent. It now shows the unlock sheet.
6. On its side a phone showed a tiny board without the mode tabs. Phones now stay upright; tablets still turn.

**Layout and wording**
7. Small phones: the welcome screen fits without scrolling.
8. Small phones: the board is 35% wider.
9. The coach card and the Engine Review window are no longer see-through.
10. The coach card no longer covers the mode tabs, and hides when it has nothing to say.
11. Tapping the words "Live coach" works, not only the switch.
12. New game: White, Black and Random in one row.
13. Engine Review: player names are no longer cut to "Engine 15…".
14. Live: no red LIVE badge while the connection is lost.
15. Clean green for a solved lesson or puzzle.
16. Menu descriptions are no longer cut off.
17. "1 saved game" instead of "1 saved games".
18. The profile picture shows the first letter of the name, not "@".
19. Help: the move badges are a list, not one block of text.
20. Board sounds: the last choices were below the screen edge.
21. Board theme: "Tournament Slate" no longer breaks in the middle of a word.
22. Move style: compact cards, all six visible at once.
23. PGN screen: more room for the text.
24. Screen readers can tell the ⋮ button from the More tab.

## Tested
First start, walkthrough, Play Bot with both colours, Two Player with clocks, Learn, puzzles, review with Auto, a live Lichess game, import from Lichess, Chess.com and PGN, all settings, Hindi, dark theme, unlock code, profile, help, plans page, closing the app during a game, 1,800 random taps (no crash). 126 app tests: 125 pass, 1 skipped; core tests pass; lint has no errors.

Checked by code or automated test only, not again on the emulator: 3, 5, 6, 13, 14, 18, 19, 23, 24.

## Not covered by an emulator
- The final APK file itself on a real phone. Its voice program was run separately with real ARM Android 8 libraries and made speech.
- Real speed, sound quality and volume.
- Google sign-in, Google Play purchases and ads (Google Play services were off).
- A real online match and the leaderboard: they would have written test players into your live Firebase.
- Tablets, and Android versions other than 11.

## Please check on your phone
- [ ] Settings → Coach's voice: download one, open a game, tap Best move, then the speaker
- [ ] Play a few moves, open other apps for a while, come back: the game is still there
- [ ] Google sign-in, then one online game between two phones, then the leaderboard

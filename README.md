# Mr. Chess

An offline Android chess trainer. You play Stockfish at any strength from beginner up to full
strength (3200+), and you can ask for the best move together with a plain-language reason. It
also does post-game review and can import a position from FEN, PGN, or a screenshot.

The engine, the neural networks, and the screenshot recogniser all run on the device. The only
network use is Live TV (Lichess's public API), game import from Chess.com and Lichess, voice downloads, Google Play Billing, ads on
the free plan and, in the cloud build, sign-in, backup, online play and the leaderboard.

Keys, product ids and ad ids to set before publishing: [docs/SETUP.md](docs/SETUP.md).

## Download

**[⬇ MrChessTrainer.apk](https://github.com/letsdeepchat/MrChessEngine/releases/latest/download/MrChessTrainer.apk)** for 64-bit Android phones (Android 8+). Open it on your phone and allow installing from this source. Every push to `main` rebuilds it.

## Features

| | |
|---|---|
| **Five tabs** | **Play**, **Learn**, **Puzzles**, **Live** (live Lichess games) and **More**. Play is a hub with three tabs at the top: **Play Bot**, **Two Player** and **Play Online**; all three share one shell and switching modes crossfades. **More** holds Premium, Profile, Leaderboard, Import (Chess.com, Lichess, PGN / FEN or screenshot), Review (your saved games), Settings and Help & FAQ. |
| **Settings and ⋮** | Both are built from the same rows (`SharedMenus.kt`, `Menu.kt`), so a change in one shows in the other at once: move timer, hints, live coach, accuracy, board and app colours, seating, sound, voice, language, account, support and app version, in cards with 1 dp dividers. App colours are Light Pink (default), Violet, Ocean, Emerald and Rose. Language is English or हिन्दी; Hindi covers menus, tabs and buttons, while coaching text stays in English. |
| **Plans and Premium** | Sold only through Google Play Billing (`premium/PlayBilling.kt` behind the `EntitlementRepository` interface). Free: 3 game reviews a day with ads. Monthly 5, Quarterly 10, Half-Yearly 15, Annual 20, Lifetime unlimited, all ad-free. The limits sit in one map (`Plans.kt`), the count restarts at local midnight, and the same game never counts twice. When they are used up the live insights, summary and review lock; playing and puzzles go on. A paid plan also opens every Learn section. Prices on the buttons are Google Play's own `formattedPrice`. Purchases are acknowledged, restored silently at launch and by **Restore Purchases**. |
| **Game import** | More → Import → Chess.com or Lichess: enter a public username, pick how many games, search and filter by result and time control, then **Review Game**. No password or key. Games are cached in Room for offline use and never stored twice; requests go one at a time and wait after a 429. Mr. Chess is not affiliated with Chess.com or Lichess. |
| **Ads** | Free plan only (`ads/AdsManager.kt`), after Google's consent form (UMP). Small banners only at the bottom of More, the imported games and the Live games list. A full-screen ad only after leaving Game Summary, at least 4 minutes apart and after 2 finished games; never at launch, in a game or in a puzzle. Debug builds always use Google's test ads, and a release without ad ids shows none. |
| **Buttons** | Every text button is a `GradientButton` (`ui/theme/GradientButton.kt`): Primary, Secondary or Destructive, with pressed, disabled and loading states. |
| **Learn** | **Fundamentals**, **Openings** and **Endgames** are vertical journeys: sections of connected nodes with progress rings, stars and check marks, and a soft glow on the next step. Section 1 of Fundamentals, Endgames and each opening side is free; later sections carry a lock and open the unlock sheet (`LearnAccess`, `UnlockSheet.kt`). A lesson only counts as Completed when the player solved every exercise without Show Solution; ⋮ → **Reset Learn progress** starts again. Fundamentals: board basics → piece mechanics → tactics → checkmate patterns → opening principles → strategy. Endgames: basic checkmates → pawns → rooks → minor pieces and queens → advanced (zugzwang, fortress). Openings has a **White / Black** toggle with a journey for each, and **My Custom Openings** with **+ Add Custom Opening**: name, variation, ECO, notes, moves from a mini-board or pasted SAN / PGN / UCI with legality checks. One action bar everywhere: Hint, Show Solution, Previous, Reset / Retry, Next. Progress is stored per account (`ProgressStore`) and synced to `users/{uid}/data/learn`. |
| **Move timer** | In Play Bot and Two Player a think-first countdown runs for each human move **from move 6** (moves 1–5 are the opening phase and never wait), counted by each player's own move number. ⋮ → **Timer Preset**, right under the **Move timer** switch, picks the profile (both saved): **Fast / Blitz** 6–10: 3 s, 11–15: 5 s, 16–20: 10 s, 21+: 15 s; **Standard Escalating** 5 / 10 / 15 / 30 s; **Deep Thinking** 10 / 20 / 30 s, 21–25: 50 s, 26+: 60 s (`TimerPreset`). The badge sits in its own row above the board, under the W/B accuracy row, so they never overlap. It turns red in the last seconds (no pulsing); at 0 it shows "Time's up" and plays one alert sound. Until it reaches 0 the player's pieces are locked (tap, drag and the coach's Play button; the badge shows a lock, and trying to move reads "Wait 7s"), then they move by hand. It never plays or forfeits a move. The clock pauses while the board is off screen or the app is in the background, and switching the timer off and on gives the move its full time again. Play Online keeps its own match clocks. |
| **Accuracy and predictions** | Every move keeps its classification badge, and White's and Black's accuracy % are shown above the board, in Game Summary, history and the Profile. There are no points: 1.17 removed them from the whole app (old database columns stay, so no saved game is touched). Before moving, tap **Good**, **Best**, **Great** or **Brilliant** to predict the verdict; the summary counts how many matched (⋮ → Move predictions switches it off). |
| **Bot move pacing** | The bot runs through `BotMoveController` (`IDLE → INITIALIZING → READY ⇄ THINKING`, `ERROR`, `STOPPED`). Its first move of a standard game comes from a short main-line book and **never waits for Stockfish**, even on a cold start (since 1.15: in 1.14 the book move was queued behind the engine's non-cancellable start-up, which froze move 1 on slow phones). Waiting for start-up is a cancellable await bounded at 6 s, after which a legal fallback move is played while the engine keeps starting; a failed start is retried with backoff instead of staying in `ERROR` for the rest of the game. Every request carries a session id so restarts, side changes and leaving the screen never deliver a stale move; opening searches are capped at 0.5 s with a 0.4 s natural beat; every search has a hard 4–8 s limit with one retry on an engine error. Diagnostics: `adb logcat -s MrChessBot MrChessEngine`. |
| **Show Move Accuracy** | Live W/B accuracy chips stay on screen for the whole game, both sides' newest move badges stay on the board, and the newest moves are classified before any coach hint so neither side's score goes stale. ⋮ → **Show Move Accuracy** hides or shows the chips, board badges and per-move scores (saved); the game summary is unaffected. |
| **Opening tracking** | Every board session names its opening in the background (`OpeningTracker`: the deepest book position of the line so far, from 3,866 ECO lines). The name sits at the top of Play Bot, Two Player, Import and Review, heads the Engine Review summary, and puzzles show the opening and phase of the game they come from (Lichess `OpeningTags`). |
| **Screen stays on** | `FLAG_KEEP_SCREEN_ON` is set on the window in every chessboard session: Play (bot and online), 2 Player, an open Import or Review analysis, Puzzles and Live TV, so the display never dims during long thinks, engine analysis or spectating. The game list and the paste screen behave normally. |
| **Live TV** | The **Live** tab. Same header, tabs and board position as Play, with Bullet, Blitz, Rapid and Classical tabs and the top games list under the board (pull it up to read it; the board stays where it is). Each shows the channel's featured game from `lichess.org/api/tv/{channel}/feed` (it moves on to the next featured game by itself) and the channel's best ongoing games from `/api/tv/{channel}` (top players, titles and ratings, refreshed every 45 s). Tap one to watch it move by move through `/api/stream/game/{id}`, with live clocks, move sounds and flip. A horizontal evaluation bar sits directly above the board (the feed's own evaluation if it sends one, else the phone's engine, one debounced search per position), and the moves run in a strip below it that follows the game. No account or key needed; streams run only while the tab is on screen. |
| **Back navigation** | System and predictive Back step back one level: the coach card or a sheet first, then a sub-step (a lesson, an imported board, a TV game), then the screen you came from (Review returns to Play, Import, the games list or the Profile it was opened from). Other tabs go back to Play; only Play leaves the app, and it asks first. |
| **App tour** | A walkthrough on the real screens (`AppTour.kt`): nine short steps, each opening its screen and lighting up what it explains. Shown once after the welcome screen, can be skipped, works offline; More → Settings → **App tour** plays it again. |
| **One board position** | Every board screen (Play, Two Player, Online, Live, Puzzles, lessons, drills, Import, Review) uses `BoardScaffold`, which places the board from the window size and font size alone, so it has the same coordinates everywhere and never moves. Header, tabs and move strip sit above it; navigation and game buttons below. Longer content is a panel under the board that can be pulled up over it. `StructureTest` checks the coordinates on 18 screens at four sizes. |
| **Move navigation** | `|<` `<` `>` `>|` plus a move strip you can tap to jump to any move. If you go back and play a different move, the later moves are dropped and the game continues from your new move (Stockfish replies in Play). |
| **Best move + why / Live coach** | A floating card you can close with × or by swiping. It shows the best move as an arrow, the eval, tactic/position tags, 2–3 reasons, the expected continuation and the 2nd-best move. Live coach keeps analysing while the card is hidden, and the "Show coach" pill brings it back. |
| **Read aloud** | The speaker button reads the coach's text, with chess notation spoken naturally ("Bxf7+" is read as "Bishop takes f7, check"). Settings → **Coach's voice** lists four natural Piper voices (John and Norman, Kristin and Cori, all from public-domain recordings): a short preview is in the app, the voice itself (about 21 MB) is downloaded from the sherpa-onnx releases on GitHub when the player asks, with progress, cancel, retry and delete, checked against its SHA-256 and used offline from then on (`VoiceCatalog`, `VoiceStore`). Speech runs in a separate program (`native/coachvoice`, built by `scripts/build_coach_voice_android.sh`), like Stockfish. Without a downloaded voice the phone's own text-to-speech speaks. It only speaks when you tap it. |
| **Board sounds** | Five procedural packs plus Muted, synthesised by `scripts/make_sound_packs.py` as 44.1 kHz 16-bit WAVs: **Standard** (low-passed 180→90 Hz thud, 260 Hz + noise capture snap, 587 + 880 Hz check chime, major-chord game end), **Wood** (140 Hz body + 290 Hz formant knock), **Futuristic** (440→660 Hz FM pluck), **Soft / Classic** (120 Hz felt tap), **Arcade** (8-bit square blips). Tapping a pack in ⋮ → Board sounds plays a preview. |
| **Move quality** | Ten Chess.com-style badges: Brilliant `!!`, Great `!`, Best `★`, Excellent `👍`, Good `✓`, Book `📖`, Inaccuracy `?!`, Mistake `?`, Miss `❌`, Blunder `??`, each on its fixed Chess.com-style colour (Brilliant teal, Great blue, Best green, Excellent light green, Good muted green, Book tan, Inaccuracy amber, Mistake orange, Miss coral, Blunder red) with a white symbol, on the board badge, move strip, coach card, Engine Review and Profile. The colours never follow the app accent (locked by `MoveQualityStyleTest`). Win% = 50 + 50·(2/(1+e^(−0.00368208·cp)) − 1) with cp clamped to ±1500. Best ≤ 1 % loss, Excellent ≤ 4 %, Good ≤ 8 %, Inaccuracy ≤ 15 % (or 70–130 cp), Mistake ≤ 25 % (or 130–240 cp), Blunder above that or into a forced mate. Miss = you were winning (≥ 68 %) or the opponent had just blundered (≥ 18 %), and you gave back ≥ 15 % without losing the position. Brilliant = sound sacrifice of 2+ pawns (≤ 2 % loss, ≥ 48 % after); Great = the only move (2nd best ≥ 15 % worse). Centipawn rules are skipped once the game is decided (above +6 after the move or below −6 before it). Book = built-in opening book (3,866 ECO lines from lichess-org/chess-openings, CC0) or the first 6 plies within 25 cp. |
| **Engine Review** | Header with players, result and opening, then the ten move classifications from Brilliant to Blunder (tap one to jump to that move), then **Game Rating** with accuracy per side (opponent's rating + (accuracy − 75) × 32, rounded to 50, 400–3200), Opening / Middlegame / Endgame accuracy with an icon (moves 1–10, 11–25, 26+ or ≤ 6 pieces), Tactics (sharp positions, misses and blunders) and Strategy (quiet positions), plus Share, New Game and Start Review. Move accuracy uses 103.1668·e^(−0.04354·loss) − 3.1669, capped at 65 / 35 / 10 for inaccuracies, mistakes and misses, and blunders (0 past 35 % loss); game accuracy is the mean of the weighted and harmonic averages, with book moves at half weight. |
| **Move hints** | ⋮ → **Show Move Hints** (on by default, saved) hides the legal-move dots and capture discs in Play Bot and Two Player. The picked-up piece stays highlighted and illegal moves are still refused. |
| **Two Player** | New Game asks which colour Player 1 (bottom edge) plays: White, Black or Random. Three seating modes under ⋮ → Board orientation. **Opposite Players (Piece Flip)** (default): the board grid stays fixed with Player 1's ranks at the bottom, and every piece icon turns 180° (animated) on Player 2's turn so the player opposite sees the pieces upright. **Tabletop Split**: Player 1's pieces upright, Player 2's upside down. **Solo Pass & Play (Board Flip)**: the whole board turns to the side to move. The turn badge ("♔ P1 to move · P2 Nf3") has its own slot at the left of the bar under the game buttons, so it never covers the timer, the move arrows or a button; in the tabletop seatings it turns 180° in place on Player 2's turn. **Clocks**: Blitz 3+2 and 5+0, Rapid 10+0 (default) and 15+10, Classical 30+0 or Untimed (`GameClock`), with pause and loss on time. **Move badges** under the board are part of Premium. |
| **Board themes** | Classic Green, Brown Wood, Ice Blue, Dark Purple and Tournament Slate. Pick one from ⋮ → Board theme. The choice applies to every tab and is saved with DataStore. |
| **Move styles** | How the move just played looks, in every mode: Classic (both squares light up, the piece glides), Arrow, Trail, Hop, Frame and Instant. Pick one from ⋮ → Move style, where a small board shows it (`MoveStyle.kt`, drawn in `ChessBoard.kt`). Movement is off when the system's "Remove animations" is on. |
| **App theme** | Light pink with white cards; the other colours (Violet, Ocean, Emerald, Rose) are dark. Text and icons keep at least 4.5:1 in every theme (`ThemeContrastTest`). All colours live in `ui/theme/MrChessTheme.kt` (`MrTokens`). Board themes and move-classification colours are independent of it. Pieces glide 180 ms and settle with a short shake (off when the system's "Remove animations" is on). Every bar is measured at its real height and the board takes what is left, so nothing overlaps or leaves the screen. |
| **Puzzles by skill tier** | Lichess puzzle database (CC0): ~1,575 puzzles rated 400–2499 (`puzzles_tiers.csv`, 75 per 100-point band) plus 451 rated 2500–2988, all checked to be solvable by the unit tests. Tabs at the top: **For you** (near your rating, any tier), **Beginner** (< 1000), **Intermediate** (1000–1400), **Expert** (1400–2000), **Master / IM** (2000–2400) and **Grandmaster** (2400+); the choice is saved. Each puzzle is picked **at random** (`candidates.random()`) from the unsolved ones in the tier rated within ±150 of your puzzle Elo clamped into the tier (±300 if fewer than 10 qualify, else the 20 closest), so reopening the tab never replays the same sequence and solved puzzles never return. A missed puzzle comes back only after 5 other attempts. Elo starts at 1500, K = 32 for the first 10 puzzles, then 16. Only the first try counts; a hint or the solution counts as a miss. Every puzzle keeps a record (`SOLVED` / `FAILED` / `UNSEEN`, attempts, last attempt, solved at, rating, themes, time taken). Solved puzzles never repeat; **Retry failed** serves only missed ones. When a tier runs out a completion card offers the next tier or a reset of that tier. **History** lists solved / failed with streak, accuracy and replay. Records are stored per account and synced to `users/{uid}/data/puzzles` (a solve always wins a merge unless the tier was reset later). |
| **Play Online** | Pick a time control (1 min Bullet, 3 min Blitz, 3\|2 Blitz, 10 min Rapid, Classical / Total 45+30) and an opponent range (±100, ±200, ±400 or any) around your online rating (starts at 1000). Matchmaking first looks for the same time control with ratings that fit both ways; if nobody is there it proposes the closest player waiting, and the game starts only when both press **Accept**. Tickets are claimed in Firestore transactions and colours are random. Signing in, searching, no match and failures each have their own message and a retry. Live board with both clocks, resign, draw offers, abort before move 2, flag on time, Elo update (K = 32) and Game Review afterwards. Guests play through Firebase anonymous sign-in. |
| **Game Review** | White / Black accuracy card with a rating estimate, the board with a side eval bar, classification badge, green best-move and orange played-move arrows, and a coach card (evaluation shift, reason, **Show Best Line**, **Retry Move**). Below: a tappable win-probability graph and the classification grid. The playback bar (start, back, **Auto**, next, end, flip, summary) stays docked. Back returns to the screen Review was opened from. |
| **Profile** | ⋮ → Profile / Account or **View full profile** in More → Review. Hero header with avatar, display name, `@username`, country flag, age (optional), join date and bio, plus **Edit Profile** and **Invite**. **Edit Profile**: photo from the system Photo Picker (no storage permission; centre-cropped, ≤ 512 px WebP under 150 KB, cached on the phone and synced to `users/{uid}/data/avatar`), preset chess avatars or initials, `@username` with a live availability check, display name, bio (160), country picker, date of birth with the computed age and a "Show age" switch (the date itself stays private). Then the rating pills. Filters for 7 d / 30 d / 90 d / 1 y / All and All / Rapid / Blitz / Bullet / Classical / Play Bot / Two Player / Puzzles. Stats: W/L/D bar, win streak, best win, Avg White and Avg Black Accuracy rings, games played, puzzles solved, best streak and a rating or accuracy sparkline. Move-classification chips (tap **Brilliant** to list those games and jump to the move), skill cards (Tactics, Strategy, Openings, Middlegame, Endgame) and a paginated game history that opens Review. **Friends & challenges**: invite through the share sheet or a picked contact (system picker, no contacts permission) with a referral code; challenge by `@username`, from friends or with a link / 6-letter room code, choosing time control, colour and rated / casual; incoming challenges with Accept / Decline; Friends, Recent Opponents and a Challenge & Share history with statuses and Rematch. `mrchess://challenge` links open the app and join the room. |
| **Leaderboard** | More → Leaderboard: the 100 best rated players of Play Online and the player's own place, from the public `usernames` documents. Players are listed only after they sign in, finish a rated game and tap **Join leaderboard** (it writes `boardRating`, which the query sorts by; leaving removes it). Loaded at most every 5 minutes, and the last list can be read offline. Ratings are written by the phones, so a modified app could send a false one; a Cloud Function would be needed to rule that out. |
| **Premium and unlock code** | Every lock opens the same sheet with the plans and a code field (`UnlockSheet.kt`, `UnlockCode.kt`). The code is for testing: remove it before publishing, see [docs/SETUP.md](docs/SETUP.md). |
| **Review history** | Finished and reviewed games are stored in a local Room database with accuracy and badges, and stay until you delete them or clear the app's storage. |
| **Welcome screen and cloud backup** | First launch shows Continue with Google, Continue with Email and Play as Guest. Guests can use the whole app; signing in only backs up review history to Firestore (`users/{uid}/games`). Sign in later from ⋮ or More → Profile. Google sign-in (`GoogleAuthHelper`) tries Credential Manager, then the Play services account picker, then Firebase's hosted Google page in a Custom Tab. All three need the APK's SHA-1 (and SHA-256 for the browser route) in Firebase; e-mail sign-in needs the Email/Password provider enabled. Since 1.15 a cancellation that Google raises by itself (Credential Manager's "[16] Account reauth failed", typical of a missing SHA-1) is treated as a setup error and the next route is tried, instead of showing "Sign-in cancelled"; every failure is logged under `adb logcat -s MrChessAuth` with its exception type and status code. |
| **Performance** | The board is one canvas: squares, pieces (glyph layouts measured once per size), highlights and arrows are drawn in a single pass, and piece turning, the 160 ms move slide and the 260 ms landing shake only redraw it. Every piece has a soft drop shadow (larger while dragged). Tap-tap or drag-to-move, with selection on touch-down. Engine, coach, move-quality and opening-book work runs on background threads; the game result, position and summary are cached per timeline instead of replaying the game on every frame. Stockfish's threads and 64 MB hash are set once (not on every switch between bot and coach), and both the engine and the opening book warm up at launch. Bots answer in 0.15–1 s depending on strength. |
| **Offline first** | No analytics; paid plans load no ad code at all. Nothing waits for the network: games save to the phone at once, cloud backup runs in the background, is skipped offline and catches up when a connection returns. Sign-in reports exactly which Firebase setting is missing. |
| **Elo 800 to 3200** | Stockfish `UCI_Elo` covers 1320–3190, `Skill Level` is used below that, and the far right of the slider plays at full strength. New Game has *Set as default Elo level and colour* (stored as `default_bot_elo` / `default_bot_color`), which the app starts with next time. |

### How explanations work (`chesscore/.../explain/MoveExplainer.kt`)
Stockfish picks the move, and a rule layer explains it by looking at the board before and after
the move and along the PV:

* **Mate**: forced mate in N, with the line.
* **Material**: captures (free piece, or winning the exchange) and material gained along the first 4 plies of the PV.
* **Tactics**: forks, absolute and relative pins, skewers, discovered attacks and checks, promotions.
* **Defence**: escaping check, saving an attacked piece, and parrying the opponent's biggest threat (found with a null move: "what would they do if you passed?").
* **"Only strong move"** when the MultiPV-2 alternative is more than 150 cp worse. When the two are about equal, it says so.
* **Positional** (only when nothing tactical applies): development, centre control, open/half-open files, passed pawns, king activity in the endgame, mobility.

## Project layout

```
chesscore/      Pure Kotlin/JVM, no Android deps. Unit-tested on desktop against real Stockfish.
  rules/        Board, legal move gen (perft-verified), FEN, SAN, PGN
  engine/       UciEngine (coroutines, cancel-safe), EngineStrength, Score/MultiPV parsing
  explain/      MoveExplainer
  review/       GameReviewer (win%, accuracy, classifications)
  Coach.kt      Facade the app uses: opponentMove / hint / review
app/            Android: Compose UI, EngineProvider, GameStore, vision/ImageToFen (OpenCV + TFLite)
ml_training/    train_piece_classifier.py (synthetic tiles -> INT8 TFLite), image_to_fen.py (desktop reference + eval)
scripts/        build_stockfish_android.sh (NDK build -> jniLibs/arm64-v8a/libstockfish.so)
                build_coach_voice_android.sh (the coach's voice -> libcoachvoice.so and its data in assets/voice, no voice)
```

The engine runs as a separate UCI process. It is packaged as `libstockfish.so` so Android
installs it executable in `nativeLibraryDir`, and the manifest sets `extractNativeLibs=true` with
legacy JNI packaging. Stockfish's own Makefile (`COMP=ndk`) builds it and embeds the official
NNUE nets.

I did not use chesslib: it is only published on JitPack, which is a fragile dependency for an
offline-first app. The rules engine lives in `chesscore/rules` and passes the standard perft
suites instead.

## Build

Requirements: JDK 17, Android SDK 35, Android NDK r26 or newer, `make`, `curl`.

```bash
# 1. Engine (downloads Stockfish 17.1 source + NNUE nets, builds for arm64)
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/27.2.12479018
scripts/build_coach_voice_android.sh          # the coach's voice, about 5 minutes
scripts/build_stockfish_android.sh            # SF_ARCH=armv8-dotprod for ~15% more speed on 2018+ phones

# 2. APK
./gradlew :app:assembleRelease                 # app/build/outputs/apk/release/app-release.apk
```

The GitHub Actions workflow (`.github/workflows/android.yml`) runs the same steps and uploads the
APK as an artifact. Push the repo and you get an installable APK without a local Android setup.
The release build is signed with the committed sideload key (see *Signing*).

**APK size.** The budget is under 100 MB. The Stockfish 17.1 binary with both embedded nets is
the bulk of it, OpenCV adds about 20 MB for arm64 and TFLite about 3 MB. If you need it smaller,
`SF_VERSION=sf_16.1` uses smaller nets.

### Core tests (no Android SDK needed)
```bash
sudo apt install stockfish   # or set STOCKFISH_PATH
./gradlew :chesscore:test -PcoreOnly=true
```
There are 20 tests. They cover perft on 5 reference positions, FEN/SAN/PGN round-trips,
mate/fork/pin/skewer/free-capture/saving-a-piece explanations against real Stockfish,
limited-strength play, search cancellation safety, and a review that flags the scholar's-mate
blunder with its refutation.

## Cloud backup setup (optional)

1. In the [Firebase console](https://console.firebase.google.com), create a project and stay on the free Spark plan.
2. Add an Android app with package `com.mrchess.app` and both fingerprints of the signing key
   (Project settings → Your apps → Add fingerprint):
   SHA-1 `D4:36:F4:E5:35:57:2E:7C:80:B3:D3:02:3A:32:A1:CD:55:A6:82:0D`
   SHA-256 `A3:C0:89:B8:57:A2:3E:13:DF:15:19:9E:52:62:85:D7:CE:AB:62:B2:0D:D3:F4:2F:53:C5:68:DE:10:84:15:12`
3. Open **Authentication** and press **Get started** (until you do, Firebase answers every sign-in
   with `CONFIGURATION_NOT_FOUND`). Then under **Sign-in method** enable **Email/Password** and
   **Google** (pick a support e-mail).
4. Open **Firestore Database → Create database**, then publish the rules in
   [`firestore.rules`](firestore.rules) (profile, game backup and the `users/{uid}/data/*`
   progress documents for the owner only, the matchmaking queue, live games readable and writable
   only by their two players, the public `usernames/{name}` lookup, and `challenges/{id}` visible to
   its two players). No composite indexes are needed: every query uses single-field indexes.
   For **Play Online** as a guest, also enable **Anonymous** under Authentication → Sign-in method.
5. Download `google-services.json` again (after enabling Google sign-in) and commit it as `app/google-services.json`.
   The next build includes the `:cloudsync` module and the INTERNET permission, and the welcome
   screen, More → Profile and the Review list offer sign-in.

## Signing

`app/mrchess-sideload.keystore` is committed so every CI build is signed with the same key and
installs as an update over the previous one. Because the repo is public, anyone could sign an APK
with this key. That is fine for personal sideloading. For a Play Store release, set
`MRCHESS_KEYSTORE`, `MRCHESS_KEYSTORE_PASSWORD`, `MRCHESS_KEY_ALIAS` and `MRCHESS_KEY_PASSWORD` to
your own private key.

## Screenshot recognition model

`app/src/main/assets/piece_classifier_int8.tflite` is already trained, using synthetic data only.
To retrain it or adapt it to the board/piece themes you actually use:

```bash
cd ml_training && pip install -r requirements.txt
python train_piece_classifier.py --samples-per-class 6000 --epochs 15 \
    --piece-sets ./piece_sets      # optional: folders of wK.png … bP.png piece sets
    --real-dir ./real_tiles        # optional: hand-labelled tiles, <dir>/w_K/*.png etc.
python image_to_fen.py --synthetic 100        # tile accuracy on rendered random boards
python image_to_fen.py my_screenshot.png      # FEN for a real image
```
The tiles are 64×64 RGB, the input is quantised to int8 (scale about 1/255, zero point -128),
and the output is int8 softmax over `empty P N B R Q K p n b r q k`. Adding the PNG piece sets of
the apps you take screenshots from is the single biggest accuracy gain on real images.

## Fair play

This is a training tool. It deliberately has no overlay over other apps, no screen capture, and
no background recognition. Using engine help during rated online games breaks every site's
rules. Use it on your own games after they finish, and for practice against the built-in engine.

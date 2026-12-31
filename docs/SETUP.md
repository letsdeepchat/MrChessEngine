# Integration setup checklist

Everything the app needs from Firebase, Google Play Console and AdMob. No secret belongs in this repository.

## 1. Play Online (Firebase project `mrchessx`)

1. **Project settings → Your apps → `com.mrchess.app` → Add fingerprint.** Google sign-in only works in a build
   whose signing certificate is listed here. Add the SHA-1 and SHA-256 of:
   * the **app signing key** and, if shown, the hybrid keys (Play Console → App integrity → App signing), for installs from Play;
   * the **sideload key**, for APKs built here:
     SHA-1 `D4:36:F4:E5:35:57:2E:7C:80:B3:D3:02:3A:32:A1:CD:55:A6:82:0D`,
     SHA-256 `A3:C0:89:B8:57:A2:3E:13:DF:15:19:9E:52:62:85:D7:CE:AB:62:B2:0D:D3:F4:2F:53:C5:68:DE:10:84:15:12`.
2. **Authentication → Sign-in method:** enable **Anonymous** (guests need it to play online), **Google** and **Email/Password**.
3. **Firestore Database → Rules:** paste [`firestore.rules`](../firestore.rules) and publish. 1.18 adds the
   `match_proposals` collection and changes the queue; with the old rules a search ends in an error.
   Update every phone you test with to 1.18, because older versions don't know proposals.
4. The leaderboard (1.21) needs no new rules and no index. It fills up as players join it.
   Declare it under Play Console → Data safety: username and rating are shown to other players who open it.
5. Download `google-services.json` again and replace `app/google-services.json`. It holds identifiers, not secrets.

**Test:** two phones, two accounts, same time control: they pair within seconds. Then use different time controls:
both get the proposal card, and the game starts only after both press Accept.

## 2. Google Play Billing

Play Console → **Monetize with Play → Products**. The ids must match exactly (`Plans.kt`).

| Plan | Product id | Type | Base plan | Price |
|---|---|---|---|---|
| Monthly | `mrchess_monthly` | Subscription | auto-renewing, 1 month | ₹49 |
| Quarterly | `mrchess_quarterly` | Subscription | auto-renewing, 3 months | ₹99 |
| Half-Yearly | `mrchess_half_yearly` | Subscription | auto-renewing, 6 months | ₹199 |
| Annual | `mrchess_annual` | Subscription | auto-renewing, 1 year | ₹399 |
| Lifetime | `mrchess_lifetime` | One-time product | – | ₹999 |

One base plan per subscription, any base plan id, and **Activate** each one. The app reads the price from Play.

**Test without paying**

1. Upload the AAB to **Internal testing** and add your Google account as a tester. Billing needs the app to be known to Play.
2. Play Console → **Settings → License testing**: add the same account.
3. Install from the internal testing link and buy a plan: the sheet shows "Test card, always approves". Test
   subscriptions renew every few minutes and end by themselves.
4. Check: the badge shows the new limit and ads disappear; reinstall, and **Restore Purchases** brings the plan back;
   the "slow test card" stays pending and unlocks nothing until it is approved; cancel, and after expiry the plan is Free.

**Test the limits without Play:** the debug APK has Settings → **Test plan**, which pretends to own any plan and can
reset today's count. Release builds do not contain it.

## 3. AdMob

Create the Android app in AdMob with one **Banner** and one **Interstitial** unit, then put the ids in `local.properties`
(ignored by git), or pass them as environment variables or `-P` properties of the same name:

```properties
MRCHESS_ADMOB_APP_ID=ca-app-pub-xxxxxxxxxxxxxxxx~xxxxxxxxxx
MRCHESS_ADMOB_BANNER_ID=ca-app-pub-xxxxxxxxxxxxxxxx/xxxxxxxxxx
MRCHESS_ADMOB_INTERSTITIAL_ID=ca-app-pub-xxxxxxxxxxxxxxxx/xxxxxxxxxx
# optional: e-mail or page sent in the User-Agent of Chess.com and Lichess imports (default: the Play Store page)
MRCHESS_API_CONTACT=
```

* A release built without the ids shows **no ads**. Debug builds always use Google's test ids.
* AdMob → **Privacy & messaging**: create and publish the European regulations message, or no ads are served there.
* Play Console → **App content**: declare that the app contains ads and uses the advertising ID, update Data safety
  (advertising ID, purchase history, ad interactions), and link a privacy policy that names AdMob.

## 4. Signing

Sign Play uploads with a private keystore that is not in this repository: build with `MRCHESS_KEYSTORE`,
`MRCHESS_KEYSTORE_PASSWORD`, `MRCHESS_KEY_ALIAS` and `MRCHESS_KEY_PASSWORD`. The committed keystore is for sideloading only.

## Before publishing: the unlock code

`UnlockCode.kt` holds a test code that opens everything in Premium, marked with a TODO. It works in release builds
too and this repository is public, so remove it (or allow it only when `BuildConfig.DEBUG` is true) before the
production release, together with "Relock Premium (QA)". The store listing text is in [PLAY_STORE_LISTING.md](PLAY_STORE_LISTING.md).

## The coach's voices

Players download voices in the app (Settings → Coach's voice) from the sherpa-onnx releases on GitHub. The addresses
and checksums are in `VoiceCatalog.kt`; copy the files to your own storage and change them there if you prefer.
`scripts/build_coach_voice_android.sh` builds the speech program and its data; run it once before
building the app (the GitHub workflow does it by itself). Without them the app still builds and uses the phone's
voice. The program contains espeak-ng, which is under the GPL v3 like Stockfish: keep its source (this repository)
public, or offer it on request, as long as you distribute the app. Both run as separate programs and are not linked
into the app.

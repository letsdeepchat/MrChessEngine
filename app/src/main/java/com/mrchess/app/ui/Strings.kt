package com.mrchess.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * More → Settings → Language. Buttons, tabs, menus and settings go through [tr]; lessons, engine
 * explanations and the voice coach are written in English and stay so.
 */
enum class AppLanguage(val id: String, val label: String, val note: String) {
    ENGLISH("en", "English", "The whole app"),
    HINDI("hi", "हिन्दी", "Menus, tabs and buttons. Lessons and the coach stay in English");

    companion object {
        /** Read by [tr] while composing, so a change shows at once. */
        var current by mutableStateOf(ENGLISH)
        fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: ENGLISH
    }
}

/** [en] in the chosen language; text without a translation stays English. */
fun tr(en: String): String = if (AppLanguage.current == AppLanguage.HINDI) HINDI[en] ?: en else en

private val HINDI = mapOf(
    // navigation and tabs
    "Play" to "खेलें", "Learn" to "सीखें", "Puzzles" to "पहेलियाँ", "Live" to "लाइव", "More" to "और",
    "Play Bot" to "बॉट", "Two Player" to "दो खिलाड़ी", "Play Online" to "ऑनलाइन",
    "Bullet" to "बुलेट", "Blitz" to "ब्लिट्ज़", "Rapid" to "रैपिड", "Classical" to "क्लासिकल",
    "Fundamentals" to "बुनियाद", "Openings" to "ओपनिंग", "Endgames" to "एंडगेम",
    "White" to "सफ़ेद", "Black" to "काला",
    // board buttons
    "New Game" to "नया खेल", "Resign" to "हार मानें", "Undo" to "वापस लें", "Review" to "समीक्षा", "Restart" to "फिर से",
    "Summary" to "सारांश", "Flip" to "पलटें", "New import" to "नया इम्पोर्ट", "Practice" to "अभ्यास", "Start" to "शुरू",
    "Best move" to "सही चाल", "Hint" to "संकेत", "Start Match" to "मैच शुरू करें",
    "Start Review" to "समीक्षा शुरू करें", "Show Best Line" to "सही चालें देखें", "Retry Move" to "फिर कोशिश", "Show answer" to "उत्तर देखें",
    "Back to game" to "खेल पर वापस", "Auto" to "ऑटो", "Stop" to "रोकें", "Back" to "पीछे", "Next" to "आगे", "End" to "अंत",
    "Solution" to "हल", "Show Solution" to "हल देखें", "Retry" to "फिर से", "Reset" to "रीसेट", "Previous" to "पिछला", "Finish" to "पूरा",
    "Next puzzle" to "अगली पहेली", "Skip to another puzzle" to "दूसरी पहेली", "Show" to "दिखाएँ",
    "Find Match" to "मैच खोजें", "Join" to "जुड़ें", "Accept draw" to "ड्रॉ मानें", "Decline" to "मना करें",
    "Accept" to "मानें", "Abort" to "रद्द करें", "Offer draw" to "ड्रॉ का प्रस्ताव", "Draw offered" to "ड्रॉ प्रस्तावित", "Engine Review" to "इंजन समीक्षा",
    "New match" to "नया मैच", "Lobby" to "लॉबी", "Back to featured game" to "मुख्य खेल पर वापस",
    // common buttons
    "OK" to "ठीक है", "Cancel" to "रद्द करें", "Close" to "बंद करें", "Delete" to "हटाएँ", "Clear" to "साफ़ करें", "Clear history" to "इतिहास हटाएँ",
    "Share" to "शेयर करें", "Save" to "सेव करें", "Edit" to "बदलें", "Sign in" to "साइन इन", "Sign Out" to "साइन आउट", "Sync now" to "अभी सिंक करें",
    "Analyze" to "विश्लेषण", "Review PGN" to "PGN समीक्षा", "Choose image…" to "चित्र चुनें…", "Play from here" to "यहाँ से खेलें", "Edit FEN" to "FEN बदलें",
    "Coming soon" to "जल्द आ रहा है", "Challenge" to "चुनौती", "Invite" to "आमंत्रण", "Report a problem" to "समस्या बताएँ", "Manage subscriptions" to "सदस्यता प्रबंधन",
    // menu groups
    "Match utilities" to "मैच", "Display & coaching" to "डिस्प्ले और कोच", "Board & audio" to "बोर्ड और आवाज़", "App & account" to "ऐप और खाता",
    "Featured" to "ख़ास", "Account & tools" to "खाता और टूल", "Preferences & info" to "सेटिंग और जानकारी",
    "Appearance & display" to "रूप और डिस्प्ले", "Gameplay & match" to "खेल और मैच", "Account, billing & support" to "खाता, भुगतान और सहायता",
    "General & feedback" to "सामान्य और सुझाव",
    // menu rows
    "Game Summary" to "खेल का सारांश", "Move timer" to "चाल का टाइमर", "Show Move Hints" to "चालों के संकेत", "Show Move Accuracy" to "चाल की सटीकता",
    "Move predictions" to "चाल का अनुमान", "Live coach" to "लाइव कोच", "Board theme" to "बोर्ड का रंग", "Board sounds" to "बोर्ड की आवाज़",
    "Profile" to "प्रोफ़ाइल", "Settings" to "सेटिंग", "Import" to "इम्पोर्ट",
    "About & licenses" to "ऐप के बारे में", "Upgrade to Premium" to "प्रीमियम लें", "Theme Color" to "थीम का रंग", "Language" to "भाषा",
    "Support & Payment" to "सहायता और भुगतान", "Help & FAQ" to "मदद और सवाल", "Rate Your App" to "ऐप को रेट करें", "App tour" to "ऐप की सैर", "App version" to "ऐप वर्शन",
    "Sign in to back up" to "बैकअप के लिए साइन इन", "Best move in this position" to "इस स्थिति की सही चाल", "Share review" to "समीक्षा शेयर करें",
    "Reset Learn progress" to "सीखने की प्रगति रीसेट करें",
    // unlock sheet, exit question, walkthrough
    "Premium" to "प्रीमियम", "See Premium plans" to "प्रीमियम प्लान देखें", "Unlock code" to "अनलॉक कोड", "Unlock with code" to "कोड से खोलें",
    "Unlock the next sections" to "अगले भाग खोलें", "That code isn't valid. Nothing was unlocked." to "यह कोड सही नहीं है। कुछ नहीं खुला।",
    "Exit Mr. Chess?" to "Mr. Chess बंद करें?", "Do you really want to close the app?" to "क्या आप सच में ऐप बंद करना चाहते हैं?",
    "Exit" to "बंद करें", "Stay" to "रुकें", "Skip" to "छोड़ें", "Start playing" to "खेलना शुरू करें",
    "Welcome to Mr. Chess" to "Mr. Chess में स्वागत है",
    "Three ways to play" to "खेलने के तीन तरीके", "Every move gets a verdict" to "हर चाल पर राय", "Stuck? Ask for the best move" to "अटक गए? सही चाल पूछें",
    "Make it yours" to "अपने हिसाब से बनाएँ", "Learn step by step" to "एक-एक कदम सीखें", "Train your tactics" to "टैक्टिक्स का अभ्यास करें",
    "Watch strong players" to "मज़बूत खिलाड़ियों को देखें", "Import, review and settings" to "इम्पोर्ट, समीक्षा और सेटिंग",
    TourStep.WELCOME.text to "एक छोटी सैर: कौन-सी चीज़ क्या करती है और कहाँ मिलती है। एक मिनट से भी कम।",
    TourStep.MODES.text to "अपने स्तर के बॉट से खेलें, एक ही फ़ोन पर दोस्त के साथ खेलें, या ऑनलाइन प्रतिद्वंद्वी खोजें।",
    TourStep.SCORE.text to "इंजन हर चाल पर शानदार से भारी गलती तक का बैज लगाता है, और सफ़ेद व काले की सटीकता यहाँ दिखाता है।",
    TourStep.HINT.text to "यह बोर्ड पर सबसे मज़बूत चाल दिखाता है और समझाता है कि वह क्यों सही है।",
    TourStep.MENU.text to "चाल का टाइमर, चालों के संकेत, लाइव कोच, बोर्ड के रंग और आवाज़ें इसी मेन्यू में हैं।",
    TourStep.LEARN.text to "बुनियाद, ओपनिंग और एंडगेम, सीधे बोर्ड पर। हर विषय का पहला भाग मुफ़्त है।",
    TourStep.PUZZLES.text to "आपकी रेटिंग के आसपास की पहेलियाँ, बिना इंटरनेट भी। चाहें तो स्तर ख़ुद चुनें।",
    TourStep.LIVE.text to "बड़े खिलाड़ियों के चल रहे खेल, साथ में इंजन की राय। इसके लिए इंटरनेट चाहिए।",
    TourStep.MORE.text to "Chess.com या Lichess से खेल लाएँ, इंजन के साथ देखें, और थीम या भाषा बदलें। यह सैर सेटिंग में भी है।",
    "Reset puzzle rating" to "पहेली रेटिंग रीसेट करें",
    // 1.18: plans, imports, matchmaking and the dropdowns
    "Skip Puzzle" to "पहेली छोड़ें", "Import Games" to "खेल इम्पोर्ट करें", "Review Game" to "खेल की समीक्षा", "Games" to "खेल",
    "Your plan" to "आपका प्लान", "Restore Purchases" to "ख़रीदारी वापस लाएँ", "Restoring…" to "वापस ला रहे हैं…", "Manage plan" to "प्लान बदलें",
    "Ad privacy choices" to "विज्ञापन गोपनीयता", "Search again" to "फिर खोजें", "Decline / Keep Waiting" to "मना करें / इंतज़ार करें",
    "Opponent rating" to "विरोधी की रेटिंग", "Time control" to "समय", "Level" to "स्तर", "Seating" to "बैठने का तरीका",
    "Analysis mode" to "विश्लेषण मोड",
    // 1.21
    "Move style" to "चाल का स्टाइल", "Classic" to "क्लासिक", "Arrow" to "तीर", "Trail" to "निशान", "Hop" to "छलांग", "Frame" to "फ़्रेम", "Instant" to "तुरंत",
    "Leaderboard" to "लीडरबोर्ड", "Leave leaderboard" to "लीडरबोर्ड छोड़ें", "Join leaderboard" to "लीडरबोर्ड में शामिल हों",
    "Move badges" to "चाल के बैज", "Coach's voice" to "कोच की आवाज़", "Phone voice" to "फ़ोन की आवाज़",
    "Male voices" to "पुरुष आवाज़ें", "Female voices" to "महिला आवाज़ें", "In use" to "चालू", "Use" to "चुनें", "Try again" to "फिर कोशिश", "Installing…" to "इंस्टॉल हो रहा है…",
    "Phone settings" to "फ़ोन सेटिंग", "Relock Premium (QA)" to "प्रीमियम फिर लॉक करें (QA)", "Start Walkthrough" to "ऐप की सैर शुरू करें", "Open Google Play" to "Google Play खोलें",
    "Moves and accuracy" to "चालें और सटीकता", "Playing" to "खेलना", "Review and import" to "समीक्षा और इम्पोर्ट",
)

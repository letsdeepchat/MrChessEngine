package com.mrchess.core.social

import com.mrchess.core.profile.ProfileDetails

import com.mrchess.core.online.TimeControl
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.random.Random

/** A friend or recent opponent, found by @username, from an online game, or invited from a contact. */
data class Friend(
    val username: String,
    val uid: String? = null,
    /** "search", "opponent", "invite" or "link". */
    val source: String = "search",
    val addedAt: Long = 0,
    val lastPlayedAt: Long = 0,
) {
    val key: String get() = username.lowercase()
}

enum class ShareKind(val id: String, val label: String) {
    INVITE("invite", "Invite"), CHALLENGE("challenge", "Challenge"), GAME("game", "Shared game");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: INVITE }
}

enum class ShareStatus(val id: String, val label: String) {
    PENDING("pending", "Pending"), ACCEPTED("accepted", "Accepted"), COMPLETED("completed", "Completed"),
    EXPIRED("expired", "Expired"), DECLINED("declined", "Declined");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: PENDING }
}

/**
 * One entry of the Challenge & Share history: an invite or challenge the player sent (through the
 * share sheet, a picked contact or in-app to a @username) or one they received.
 */
data class ShareRecord(
    val id: String,
    val kind: ShareKind,
    val outgoing: Boolean,
    /** "@alice", a contact's display name, or "Share sheet". */
    val counterpart: String,
    val timeControl: String? = null,
    /** Challenger's colour: "white", "black" or "random". */
    val color: String? = null,
    val rated: Boolean = false,
    val code: String? = null,
    val status: ShareStatus = ShareStatus.PENDING,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** "share", "contact", "in-app". */
    val channel: String = "share",
) {
    /** Pending challenges expire after a day. */
    fun effectiveStatus(now: Long): ShareStatus =
        if (status == ShareStatus.PENDING && kind == ShareKind.CHALLENGE && now - createdAt > SocialState.EXPIRY_MS) ShareStatus.EXPIRED else status
}

/** Friends list plus Challenge & Share history; merge-safe for cloud sync. */
data class SocialState(
    val friends: Map<String, Friend> = emptyMap(),
    val history: Map<String, ShareRecord> = emptyMap(),
    /** The player's referral code (stable per account). */
    val referralCode: String = "",
    val updatedAt: Long = 0,
    /** Editable profile fields (display name, bio, country, date of birth, avatar). */
    val details: ProfileDetails = ProfileDetails(),
    val joinedAt: Long = 0,
) {
    val bio: String get() = details.bio
    val country: String get() = details.country

    val friendList: List<Friend> get() = friends.values.sortedByDescending { maxOf(it.lastPlayedAt, it.addedAt) }
    val historyList: List<ShareRecord> get() = history.values.sortedByDescending { it.createdAt }

    fun addFriend(f: Friend, now: Long): SocialState {
        val cur = friends[f.key]
        val merged = if (cur == null) f.copy(addedAt = f.addedAt.takeIf { it > 0 } ?: now)
            else cur.copy(uid = f.uid ?: cur.uid, lastPlayedAt = maxOf(cur.lastPlayedAt, f.lastPlayedAt))
        return copy(friends = friends + (f.key to merged), updatedAt = now)
    }

    fun removeFriend(username: String, now: Long) = copy(friends = friends - username.lowercase(), updatedAt = now)

    fun log(r: ShareRecord, now: Long) = copy(history = history + (r.id to r.copy(updatedAt = now)), updatedAt = now)

    fun setStatus(id: String, s: ShareStatus, now: Long): SocialState {
        val r = history[id] ?: return this
        return copy(history = history + (id to r.copy(status = s, updatedAt = now)), updatedAt = now)
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "v" to 1,
        "referralCode" to referralCode,
        "updatedAt" to updatedAt,
        "bio" to details.bio,
        "country" to details.country,
        "displayName" to details.displayName,
        "birthDate" to details.birthDate,
        "showAge" to details.showAge,
        "avatar" to details.avatar,
        "profileUpdatedAt" to details.updatedAt,
        "joinedAt" to joinedAt,
        "friends" to friends.mapValues { (_, f) ->
            mapOf("username" to f.username, "uid" to f.uid, "source" to f.source, "addedAt" to f.addedAt, "lastPlayedAt" to f.lastPlayedAt)
        },
        // Only the newest 200 entries are kept in the cloud document.
        "history" to historyList.take(MAX_HISTORY).associate { r ->
            r.id to mapOf(
                "kind" to r.kind.id, "out" to r.outgoing, "who" to r.counterpart, "tc" to r.timeControl, "color" to r.color,
                "rated" to r.rated, "code" to r.code, "status" to r.status.id, "createdAt" to r.createdAt, "updatedAt" to r.updatedAt,
                "channel" to r.channel,
            )
        },
    )

    companion object {
        const val EXPIRY_MS = 24 * 60 * 60 * 1000L
        const val MAX_HISTORY = 200

        private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
        @Suppress("UNCHECKED_CAST")
        private fun Any?.map(): Map<String, Any?> = (this as? Map<String, Any?>).orEmpty()

        fun fromMap(m: Map<String, Any?>?): SocialState {
            if (m == null) return SocialState()
            return SocialState(
                friends = m["friends"].map().mapNotNull { (k, v) ->
                    val e = v.map(); val name = e["username"] as? String ?: return@mapNotNull null
                    k to Friend(name, e["uid"] as? String, e["source"] as? String ?: "search", e["addedAt"].long(), e["lastPlayedAt"].long())
                }.toMap(),
                history = m["history"].map().mapNotNull { (id, v) ->
                    val e = v.map()
                    id to ShareRecord(
                        id, ShareKind.byId(e["kind"] as? String), e["out"] != false, e["who"] as? String ?: "?",
                        e["tc"] as? String, e["color"] as? String, e["rated"] == true, e["code"] as? String,
                        ShareStatus.byId(e["status"] as? String), e["createdAt"].long(), e["updatedAt"].long(), e["channel"] as? String ?: "share",
                    )
                }.toMap(),
                referralCode = m["referralCode"] as? String ?: "",
                updatedAt = m["updatedAt"].long(),
                details = ProfileDetails(
                    displayName = m["displayName"] as? String ?: "",
                    bio = m["bio"] as? String ?: "",
                    country = m["country"] as? String ?: "",
                    birthDate = m["birthDate"] as? String ?: "",
                    showAge = m["showAge"] == true,
                    avatar = m["avatar"] as? String ?: "",
                    updatedAt = m["profileUpdatedAt"].long(),
                ),
                joinedAt = m["joinedAt"].long(),
            )
        }

        /** The newer profile edit wins as a whole; before 1.13 (no edit times) a blank field takes the other's. */
        private fun mergeDetails(a: SocialState, b: SocialState): ProfileDetails {
            val x = a.details; val y = b.details
            if (x.updatedAt != y.updatedAt) return if (x.updatedAt > y.updatedAt) x else y
            val (n, o) = if (a.updatedAt >= b.updatedAt) x to y else y to x
            return n.copy(bio = n.bio.ifBlank { o.bio }, country = n.country.ifBlank { o.country }, displayName = n.displayName.ifBlank { o.displayName })
        }

        /** Union of friends and history; the newer edit of each entry wins. */
        fun merge(a: SocialState, b: SocialState): SocialState = SocialState(
            friends = (a.friends.keys + b.friends.keys).associateWith { k ->
                val x = a.friends[k]; val y = b.friends[k]
                if (x != null && y != null) x.copy(uid = x.uid ?: y.uid, addedAt = minOf(x.addedAt, y.addedAt), lastPlayedAt = maxOf(x.lastPlayedAt, y.lastPlayedAt)) else x ?: y!!
            },
            history = (a.history.keys + b.history.keys).associateWith { k ->
                listOfNotNull(a.history[k], b.history[k]).maxBy { it.updatedAt }
            },
            referralCode = a.referralCode.ifBlank { b.referralCode },
            updatedAt = maxOf(a.updatedAt, b.updatedAt),
            details = mergeDetails(a, b),
            joinedAt = listOf(a.joinedAt, b.joinedAt).filter { it > 0 }.minOrNull() ?: 0,
        )
    }
}

/**
 * Challenge / invite links. The app opens `mrchess://challenge?...` links (deep link), and the
 * shared message also carries the download link and the room code, so a friend without the app
 * can install it and type the code.
 */
object ChallengeLink {
    const val SCHEME = "mrchess"
    const val DOWNLOAD_URL = "https://github.com/letsdeepchat/MrChessEngine/releases/latest/download/MrChessTrainer.apk"
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** Six characters without look-alikes (no 0/O, 1/I). */
    fun newCode(random: Random = Random.Default): String = (1..6).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    fun normalizeCode(raw: String): String? = raw.trim().uppercase().filter { it.isLetterOrDigit() }.takeIf { c -> c.length == 6 && c.all { it in ALPHABET } }

    data class Challenge(val code: String, val from: String, val timeControl: TimeControl, val color: String, val rated: Boolean)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun build(c: Challenge): String =
        "$SCHEME://challenge?code=${c.code}&from=${enc(c.from)}&tc=${enc(c.timeControl.id)}&color=${c.color}&rated=${if (c.rated) 1 else 0}"

    fun invite(username: String, referral: String): String = "$SCHEME://invite?from=${enc(username)}&ref=${enc(referral)}"

    /** Parses a challenge link; null for anything else. */
    fun parse(uri: String): Challenge? {
        if (!uri.startsWith("$SCHEME://challenge")) return null
        val q = uri.substringAfter('?', "").split('&').mapNotNull { kv ->
            val i = kv.indexOf('='); if (i <= 0) null else kv.substring(0, i) to URLDecoder.decode(kv.substring(i + 1), "UTF-8")
        }.toMap()
        val code = normalizeCode(q["code"] ?: return null) ?: return null
        val color = q["color"]?.takeIf { it in setOf("white", "black", "random") } ?: "random"
        return Challenge(code, q["from"] ?: "a friend", TimeControl.byId(q["tc"]), color, q["rated"] == "1")
    }

    /** The colour the person accepting the challenge gets. */
    fun acceptorColor(challengerColor: String): String? = when (challengerColor) {
        "white" -> "black"
        "black" -> "white"
        else -> null
    }

    fun challengeMessage(c: Challenge): String = buildString {
        append("♟ @${c.from} challenges you to a ${c.timeControl.label} game")
        append(if (c.rated) " (rated)" else " (casual)")
        append(" on Mr. Chess!\n\n")
        append("Open the challenge: ${build(c)}\n")
        append("Or open Play → Play Online → Join with code and type ${c.code}.\n\n")
        append("No app yet? Install it: $DOWNLOAD_URL")
    }

    fun inviteMessage(username: String, referral: String): String =
        "Play chess with me on Mr. Chess! Add me as @$username (code $referral).\n\n" +
            "Install: $DOWNLOAD_URL\nThen open: ${invite(username, referral)}"
}

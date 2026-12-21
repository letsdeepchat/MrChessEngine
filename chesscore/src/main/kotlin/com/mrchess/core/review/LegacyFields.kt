package com.mrchess.core.review

/**
 * Fields written by older versions for the retired move-points system (1.11–1.13: per-move
 * points, totals and pre-move prediction bonuses). Nothing reads their values any more; they are
 * listed here only so that old saved games, Room rows and cloud documents that still carry them
 * load without errors and the fields are dropped when a record is written again.
 */
object LegacyFields {
    /** PGN tag that stored pre-move predictions ("3:BEST,4:GOOD"). */
    const val PREDICTIONS_TAG = "MrPredictions"
    val PGN_TAGS: Set<String> = setOf(PREDICTIONS_TAG)

    /** Cloud (Firestore) and Room fields of the points system; ignored on read, never written. */
    val RECORD_FIELDS: Set<String> = setOf("whitePoints", "blackPoints", "whiteBonus", "blackBonus", "predictions")
}

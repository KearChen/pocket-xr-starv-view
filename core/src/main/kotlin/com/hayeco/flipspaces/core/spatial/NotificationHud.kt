package com.hayeco.flipspaces.core.spatial

/**
 * Spatial notification HUD (StarV View fork): a new phone notification pops a short, head-locked
 * banner at the top of the view for [NotificationHud.DURATION_MS]. The banner is a flat panel in
 * the head's own frame; [NotificationHudLayout.panel] is both what the renderer draws and what the
 * pointer presses hit, so the two can never drift apart.
 */
object NotificationHudLayout {
    /** Centred horizontally, a little above the middle of the view. */
    const val YAW_DEG = 0f
    const val PITCH_DEG = 11.5f
    const val DISTANCE_M = 1.4f

    /** Angular size, matching the 1280 x 360 painted card's 32:9 shape. */
    const val WIDTH_DEG = 32f
    const val HEIGHT_DEG = 9f

    /** Last [CLOSE_U] of the card is the dismiss strip with the cross; the rest opens the app. */
    const val CLOSE_U = 0.86f

    /** The one panel used for drawing and hit testing (head-local: the renderer adds the head's pose). */
    fun panel(): SpacePanel = SpacePanel(
        id = -1001,
        label = "Notifications HUD",
        packageName = "",
        activityName = "",
        yawDeg = YAW_DEG,
        pitchDeg = PITCH_DEG,
        distanceM = DISTANCE_M,
        widthDeg = WIDTH_DEG,
        heightDeg = HEIGHT_DEG,
    )
}

/**
 * Compares consecutive full snapshots from the notification listener and says which rows are new.
 * The first snapshot only primes the tracker (the notifications already on the phone when the Space
 * starts stay quiet). A row already in the previous snapshot is an in-place update and stays quiet;
 * a notification removed and posted again with a new [NoteRow.postedMs] is new again, while the
 * same active notification resurfacing after a listener reconnect is not. [reset] is for when the
 * listener goes away: the next snapshot (which may hold every notification already on the phone,
 * including ones that arrived while it was away) primes afresh instead of all popping at once.
 */
class NotificationAlertTracker {
    private var primed = false
    private var prevKeys: Set<String> = emptySet()
    private val seenPosted = HashMap<String, Long>()

    @Synchronized
    fun newlyPosted(rows: List<NoteRow>): List<NoteRow> {
        if (!primed) {
            primed = true
            prevKeys = rows.mapTo(HashSet()) { it.key }
            for (r in rows) seenPosted[r.key] = r.postedMs
            return emptyList()
        }
        val prev = prevKeys
        val fresh = ArrayList<NoteRow>()
        for (r in rows) {
            if (r.key in prev) continue
            if (seenPosted[r.key] == r.postedMs) continue
            seenPosted[r.key] = r.postedMs
            fresh += r
        }
        prevKeys = rows.mapTo(HashSet()) { it.key }
        // Keep the remembered posts bounded: drop ones no longer active once the table grows.
        if (seenPosted.size > SEEN_LIMIT) {
            val active = prevKeys
            val it = seenPosted.keys.iterator()
            while (it.hasNext() && seenPosted.size > SEEN_KEEP) {
                val key = it.next()
                if (key !in active) it.remove()
            }
        }
        return fresh
    }

    /** Listener went away: the next snapshot only primes, so nothing already on the phone pops as new. */
    @Synchronized
    fun reset() {
        primed = false
        prevKeys = emptySet()
        seenPosted.clear()
    }

    private companion object {
        const val SEEN_LIMIT = 512
        const val SEEN_KEEP = 384
    }
}

/**
 * The notification HUD queue and its timing (pure, synchronized; fed on a binder thread and read on
 * the GL thread). At most one note shows at a time; arrivals wait in a small bounded queue.
 */
class NotificationHud(
    val durationMs: Long = DURATION_MS,
    val enterMs: Long = ENTER_MS,
    val exitMs: Long = EXIT_MS,
    val maxQueued: Int = MAX_QUEUED,
) {
    data class Frame(
        val note: NoteRow,
        /** Combined fade in/out, 0..1. */
        val alpha: Float,
        /** Entry progress, 0..1 (the renderer lifts the card in as it appears). */
        val appear: Float,
        val elapsedMs: Long,
        val remainingMs: Long,
        /** How many more notes are waiting behind this one. */
        val queued: Int,
    )

    private val queue = ArrayList<NoteRow>()
    private var current: NoteRow? = null
    private var startedMs = 0L
    private var endsMs = 0L

    /** A newly posted notification: wait in line, or refresh the one showing / queued under the same key. */
    @Synchronized
    fun offer(note: NoteRow) {
        if (current?.key == note.key) {
            current = note
            return
        }
        val at = queue.indexOfFirst { it.key == note.key }
        if (at >= 0) {
            queue[at] = note
            return
        }
        if (queue.size >= maxQueued) return
        queue.add(note)
    }

    /** Keep a showing or waiting note's text current when the listener sends an in-place update. */
    @Synchronized
    fun refresh(note: NoteRow) {
        if (current?.key == note.key) current = note
        val at = queue.indexOfFirst { it.key == note.key }
        if (at >= 0) queue[at] = note
    }

    /** Advances the queue to [nowMs] (SystemClock.uptimeMillis) and returns what to draw now, or null. */
    @Synchronized
    fun update(nowMs: Long): Frame? {
        val showing = current
        if (showing != null && nowMs >= endsMs) current = null
        if (current == null) {
            if (queue.isEmpty()) return null
            val next = queue.removeAt(0)
            current = next
            startedMs = nowMs
            endsMs = nowMs + durationMs
        }
        val note = current ?: return null
        if (nowMs < startedMs) startedMs = nowMs
        val elapsed = (nowMs - startedMs).coerceAtLeast(0L)
        val remaining = (endsMs - nowMs).coerceAtLeast(0L)
        val appear = ease(elapsed.toFloat() / enterMs.coerceAtLeast(1L))
        val leave = ease(remaining.toFloat() / exitMs.coerceAtLeast(1L))
        return Frame(note, alpha = minOf(appear, leave), appear = appear, elapsedMs = elapsed, remainingMs = remaining, queued = queue.size)
    }

    /** The banner was tapped (open app) or its cross pressed: hide it now; the next waiting note comes on the next frame. */
    @Synchronized
    fun dismissCurrent() {
        current = null
        startedMs = 0L
        endsMs = 0L
    }

    /** A notification was removed or cleared on the phone / in the Control Center: drop its banner if it is showing or waiting. */
    @Synchronized
    fun withdraw(key: String) {
        if (current?.key == key) {
            current = null
            startedMs = 0L
            endsMs = 0L
        }
        queue.removeAll { it.key == key }
    }

    @Synchronized
    fun clear() {
        queue.clear()
        current = null
        startedMs = 0L
        endsMs = 0L
    }

    @Synchronized
    fun pendingCount(): Int = queue.size + if (current != null) 1 else 0

    @Synchronized
    fun currentOrNull(): NoteRow? = current

    private fun ease(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    companion object {
        const val DURATION_MS = 4_200L
        const val ENTER_MS = 240L
        const val EXIT_MS = 360L
        const val MAX_QUEUED = 4
    }
}
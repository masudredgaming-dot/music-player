package com.masud.musicplayer

import android.app.Activity
import android.content.ClipData
import android.os.Bundle
import android.view.DragEvent
import android.view.View
import android.widget.Button
import android.widget.ListView
import android.widget.TextView

/**
 * Live playback queue: tap to jump, long-press and drag to reorder.
 * The playing song stays in place. "Clear upcoming" removes every other row.
 */
class QueueActivity : Activity() {

    private val rows = mutableListOf<Row>()
    private lateinit var adapter: RowAdapter
    private lateinit var emptyView: TextView
    private var dragFrom = -1
    private val listener: () -> Unit = { reload() }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyActivityTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_queue)
        ThemeManager.apply(this)
        emptyView = findViewById(R.id.queue_empty)
        adapter = RowAdapter(this, rows)
        adapter.onRowClick = click@{ row ->
            val rowIndex = rows.indexOfFirst { it.key == row.key }
            val song = row.songId ?: return@click
            val queueIndex = Player.queueSnapshot().indexOfFirst { it.id == song }
            if (queueIndex >= 0) {
                Player.jumpTo(queueIndex)
            } else if (rowIndex >= 0) {
                reload()
            }
        }
        // Long-press starts a drag; moving the finger reorders the queue live.
        adapter.onRowLongClick = longClick@{ row, view ->
            if (row.songId == null) return@longClick false
            dragFrom = rows.indexOfFirst { it.key == row.key }
            if (dragFrom < 0) return@longClick false
            try {
                val data = ClipData.newPlainText("queue", dragFrom.toString())
                @Suppress("DEPRECATION")
                view.startDragAndDrop(data, View.DragShadowBuilder(view), null, 0)
                view.alpha = 0.35f
                true
            } catch (t: Throwable) {
                CrashLog.handled(this, t, "queue drag start")
                dragFrom = -1
                false
            }
        }
        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        list.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_LOCATION -> {
                    if (dragFrom >= 0) {
                        val target = list.pointToPosition(event.x.toInt(), event.y.toInt())
                        if (target >= 0 && target != dragFrom && target < rows.size) {
                            try {
                                Player.moveInQueue(dragFrom, target)
                                dragFrom = target
                                reload()
                            } catch (t: Throwable) {
                                CrashLog.handled(this, t, "queue drag move")
                            }
                        }
                    }
                    true
                }
                DragEvent.ACTION_DROP, DragEvent.ACTION_DRAG_ENDED -> {
                    dragFrom = -1
                    reload()
                    true
                }
                DragEvent.ACTION_DRAG_STARTED, DragEvent.ACTION_DRAG_ENTERED, DragEvent.ACTION_DRAG_EXITED -> true
                else -> true
            }
        }
        findViewById<Button>(R.id.btn_clear_queue).setOnClickListener { clearUpcoming() }
        val hint = findViewById<TextView>(R.id.queue_empty)
        hint.text = "Queue is empty.\nPlay a song and the next ones appear here."
        ClayMotion.install(window.decorView)
    }

    override fun onStart() {
        super.onStart()
        Player.addListener(listener)
        reload()
    }

    override fun onStop() {
        Player.removeListener(listener)
        super.onStop()
    }

    private fun reload() {
        val queue = Player.queueSnapshot()
        val cur = Player.currentQueueIndex()
        rows.clear()
        queue.forEachIndexed { i, s ->
            rows.add(
                Row(
                    key = "q:$i",
                    title = (if (i == cur) "▶ " else "") + s.uiTitle,
                    subtitle = s.uiArtist + (if (UserData.isUnfav(this, s.id)) " • Unfav" else ""),
                    trailing = formatTime(s.durationMs),
                    art = s.artworkUri,
                    songId = s.id
                )
            )
        }
        adapter.notifyDataSetChanged()
        ClayMotion.setVisible(emptyView, queue.isEmpty())
    }

    private fun clearUpcoming() {
        try {
            while (true) {
                val cur = Player.currentQueueIndex()
                val idx = Player.queueSnapshot().indices.firstOrNull { it != cur } ?: break
                if (!Player.removeFromQueue(idx)) break
            }
        } catch (t: Throwable) {
            CrashLog.handled(this, t, "queue clear")
        }
        reload()
    }
}

package com.alzadash.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One note or task (4.19). A task has a tick box; a note doesn't. */
data class Note(val id: Long, val text: String, val task: Boolean = true, val done: Boolean = false)

/** Notes and tasks for the road: written on the phone, read and ticked on the car screen. */
object Notes {
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("alzadash", Context.MODE_PRIVATE)

    fun all(c: Context): List<Note> = try {
        val a = JSONArray(sp(c).getString("notes", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Note(o.optLong("id"), o.optString("text"), o.optBoolean("task", true), o.optBoolean("done"))
        }
    } catch (_: Exception) { emptyList() }

    private fun save(c: Context, list: List<Note>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("text", it.text).put("task", it.task).put("done", it.done)) }
        sp(c).edit().putString("notes", a.toString()).apply()
    }

    fun add(c: Context, text: String, task: Boolean = true) {
        if (text.isBlank()) return
        save(c, all(c) + Note(System.currentTimeMillis(), text.trim(), task))
    }

    fun toggle(c: Context, id: Long) = save(c, all(c).map { if (it.id == id) it.copy(done = !it.done) else it })
    fun remove(c: Context, id: Long) = save(c, all(c).filter { it.id != id })
    fun clearDone(c: Context) = save(c, all(c).filter { !it.done })

    /** Open tasks first, then notes, then ticked tasks. */
    fun sorted(c: Context): List<Note> = all(c).sortedWith(compareBy({ it.done }, { !it.task }))
}

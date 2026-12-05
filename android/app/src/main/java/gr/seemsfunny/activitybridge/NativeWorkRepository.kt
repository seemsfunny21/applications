package gr.seemsfunny.activitybridge

import android.content.Context
import org.json.JSONObject

data class WorkStaff(
    val id: String,
    val name: String,
    val role: String,
    val active: Boolean
)

data class WorkLeave(
    val id: String,
    val staffId: String,
    val startDate: String,
    val endDate: String,
    val daysCount: Int
)

data class WorkDirectorySnapshot(
    val staff: List<WorkStaff>,
    val leaves: List<WorkLeave>,
    val serverDate: String,
    val isAdmin: Boolean,
    val syncPending: Boolean
)

object NativeWorkRepository {
    private const val PREFS = "native-work-directory-v1"
    private const val CACHE = "snapshot"

    fun load(context: Context): WorkDirectorySnapshot {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CACHE, null)
            ?: return WorkDirectorySnapshot(emptyList(), emptyList(), java.time.LocalDate.now().toString(), false, true)
        return runCatching { parse(JSONObject(raw)) }.getOrDefault(
            WorkDirectorySnapshot(emptyList(), emptyList(), java.time.LocalDate.now().toString(), false, true)
        )
    }

    fun refresh(context: Context): WorkDirectorySnapshot {
        val result = NativeAuthRepository.workDirectory(context, "list")
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CACHE, result.toString()).apply()
        return parse(result)
    }

    fun saveStaff(context: Context, id: String?, name: String, role: String, active: Boolean) {
        NativeAuthRepository.workDirectory(
            context, "save_staff",
            JSONObject().put("id", id ?: JSONObject.NULL).put("name", name).put("role", role).put("active", active)
        )
    }

    fun addLeave(context: Context, staffId: String, kind: String) {
        NativeAuthRepository.workDirectory(
            context, "add_leave",
            JSONObject().put("staff_id", staffId).put("kind", kind)
        )
    }

    fun deleteLeave(context: Context, id: String) {
        NativeAuthRepository.workDirectory(context, "delete_leave", JSONObject().put("id", id))
    }

    fun photos(context: Context): Map<String, String> {
        val response = NativeAuthRepository.predictionsAction(context, "work_photos")
        val rows = response.optJSONArray("photos") ?: return emptyMap()
        return buildMap {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val id = row.optString("staff_id")
                val avatar = row.optString("avatar")
                if (id.isNotBlank() && avatar.startsWith("data:image/") && avatar.length <= 100_000) put(id, avatar)
            }
        }
    }

    private fun parse(o: JSONObject): WorkDirectorySnapshot {
        val staffRows = o.optJSONArray("staff") ?: org.json.JSONArray()
        val leaveRows = o.optJSONArray("leaves") ?: org.json.JSONArray()
        val staff = buildList {
            for (i in 0 until staffRows.length()) {
                val row = staffRows.optJSONObject(i) ?: continue
                val id = row.optString("id")
                val name = row.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                add(WorkStaff(id, name, row.optString("role", "other"), row.optBoolean("active", true)))
            }
        }
        val leaves = buildList {
            for (i in 0 until leaveRows.length()) {
                val row = leaveRows.optJSONObject(i) ?: continue
                val id = row.optString("id")
                val staffId = row.optString("staff_id")
                if (id.isBlank() || staffId.isBlank()) continue
                add(
                    WorkLeave(
                        id, staffId, row.optString("start_date"), row.optString("end_date"),
                        row.optInt("days_count", 1)
                    )
                )
            }
        }
        return WorkDirectorySnapshot(
            staff, leaves, o.optString("serverDate", java.time.LocalDate.now().toString()),
            o.optBoolean("is_admin"), o.optBoolean("sync_pending")
        )
    }
}


package com.example.album115.domain

import com.example.album115.data.model.PhotoItem
import java.util.Calendar
import java.util.Locale

/**
 * 按不同维度对照片分组，供四种视图使用。
 * 所有分组默认按拍摄时间倒序（新->旧）。
 */
object PhotoGrouper {

    /** 单张照片所属的"年-月"文件夹 label（与 byMonthFolder 完全一致） */
    fun monthLabelOf(p: PhotoItem): String {
        val t = if (p.captureTime > 0) p.captureTime else p.file.updatedAt
        val cal = Calendar.getInstance()
        cal.timeInMillis = if (t > 0) t else System.currentTimeMillis()
        return "${'$'}{cal.get(Calendar.YEAR)}年${'$'}{cal.get(Calendar.MONTH) + 1}月"
    }

    /** 标准视图：按"年-月"归成文件夹 */
    data class MonthFolder(
        val year: Int,
        val month: Int,      // 1-12
        val label: String,   // 如 "2026年5月"
        val photos: List<PhotoItem>
    )

    fun byMonthFolder(photos: List<PhotoItem>): List<MonthFolder> {
        return groupByKey(photos) { y, m, _ -> "$y-$m" }
            .map { (key, list) ->
                val (y, m) = key.split("-").let { it[0].toInt() to it[1].toInt() }
                MonthFolder(y, m, "${y}年${m}月", list)
            }
            .sortedWith(compareByDescending<MonthFolder> { it.year }.thenByDescending { it.month })
    }

    /** 年视图：按年分组 */
    data class YearGroup(val year: Int, val label: String, val photos: List<PhotoItem>)

    fun byYear(photos: List<PhotoItem>): List<YearGroup> {
        return groupByKey(photos) { y, _, _ -> "$y" }
            .map { (key, list) -> YearGroup(key.toInt(), "${key}年", list) }
            .sortedByDescending { it.year }
    }

    /** 月视图：按年-月分组 */
    data class MonthGroup(val year: Int, val month: Int, val label: String, val photos: List<PhotoItem>)

    fun byMonth(photos: List<PhotoItem>): List<MonthGroup> {
        return groupByKey(photos) { y, m, _ -> "$y-$m" }
            .map { (key, list) ->
                val (y, m) = key.split("-").let { it[0].toInt() to it[1].toInt() }
                MonthGroup(y, m, "${y}年${m}月", list)
            }
            .sortedWith(compareByDescending<MonthGroup> { it.year }.thenByDescending { it.month })
    }

    /** 日视图：按年-月-日分组 */
    data class DayGroup(val year: Int, val month: Int, val day: Int, val label: String, val photos: List<PhotoItem>)

    fun byDay(photos: List<PhotoItem>): List<DayGroup> {
        return groupByKey(photos) { y, m, d -> "$y-$m-$d" }
            .map { (key, list) ->
                val parts = key.split("-").map { it.toInt() }
                DayGroup(parts[0], parts[1], parts[2], "${parts[0]}年${parts[1]}月${parts[2]}日", list)
            }
            .sortedWith(
                compareByDescending<DayGroup> { it.year }
                    .thenByDescending { it.month }
                    .thenByDescending { it.day }
            )
    }

    private fun groupByKey(
        photos: List<PhotoItem>,
        keyOf: (year: Int, month: Int, day: Int) -> String
    ): Map<String, List<PhotoItem>> {
        val sorted = photos.sortedByDescending { it.captureTime }
        val map = LinkedHashMap<String, MutableList<PhotoItem>>()
        val cal = Calendar.getInstance()
        for (p in sorted) {
            val t = if (p.captureTime > 0) p.captureTime else p.file.updatedAt
            cal.timeInMillis = if (t > 0) t else System.currentTimeMillis()
            val y = cal.get(Calendar.YEAR)
            val m = cal.get(Calendar.MONTH) + 1
            val d = cal.get(Calendar.DAY_OF_MONTH)
            val key = keyOf(y, m, d)
            map.getOrPut(key) { mutableListOf() }.add(p)
        }
        return map
    }
}

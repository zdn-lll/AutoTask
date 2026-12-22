/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TreeSet

/**
 * Statutory workday data for China.
 *
 * The 2024-2027 schedules are embedded. Starting with 2027 November, the next year's schedule is
 * prefetched; an uncovered year is fetched when first evaluated and stored in SharedPreferences.
 */
object WorkdayDataStore {

    private const val TAG = "WorkdayData"
    private const val PREFS = "statutory_workday_cache"
    private const val RETRY_MILLIS = 6L * 60L * 60L * 1000L

    private const val TIMOR_URL = "https://timor.tech/api/holiday/year/"
    private const val HOLIDAY_JSON_CDN =
        "https://cdn.jsdelivr.net/gh/lanceliao/china-holiday-calender@master/holidayAPI.json"
    private const val HOLIDAY_JSON_RAW =
        "https://raw.githubusercontent.com/lanceliao/china-holiday-calender/master/holidayAPI.json"

    data class WorkdayYear(val holidays: IntArray, val makeups: IntArray)

    private val builtin = mapOf(
        2024 to WorkdayYear(
            intArrayOf(
                20240101, 20240210, 20240211, 20240212, 20240213, 20240214, 20240215,
                20240216, 20240217, 20240404, 20240405, 20240406, 20240501, 20240502,
                20240503, 20240504, 20240505, 20240610, 20240915, 20240916, 20240917,
                20241001, 20241002, 20241003, 20241004, 20241005, 20241006, 20241007
            ),
            intArrayOf(
                20240204, 20240218, 20240407, 20240428, 20240511, 20240914, 20240929,
                20241012
            )
        ),
        2025 to WorkdayYear(
            intArrayOf(
                20250101, 20250128, 20250129, 20250130, 20250131, 20250201, 20250202,
                20250203, 20250204, 20250404, 20250405, 20250406, 20250501, 20250502,
                20250503, 20250504, 20250505, 20250531, 20250601, 20250602, 20251001,
                20251002, 20251003, 20251004, 20251005, 20251006, 20251007, 20251008
            ),
            intArrayOf(20250126, 20250208, 20250427, 20250928, 20251011)
        ),
        2026 to WorkdayYear(
            intArrayOf(
                20260101, 20260102, 20260103, 20260215, 20260216, 20260217, 20260218,
                20260219, 20260220, 20260221, 20260222, 20260223, 20260404, 20260405,
                20260406, 20260501, 20260502, 20260503, 20260504, 20260505, 20260619,
                20260620, 20260621, 20260925, 20260926, 20260927, 20261001, 20261002,
                20261003, 20261004, 20261005, 20261006, 20261007
            ),
            intArrayOf(
                20260104, 20260214, 20260228, 20260509, 20260920, 20261010
            )
        ),
        2027 to WorkdayYear(
            intArrayOf(
                20270101, 20270102, 20270103, 20270205, 20270206, 20270207, 20270208,
                20270209, 20270210, 20270211, 20270212, 20270213, 20270403, 20270404,
                20270405, 20270501, 20270502, 20270503, 20270504, 20270505, 20270609,
                20270915, 20271001, 20271002, 20271003, 20271004, 20271005, 20271006,
                20271007
            ),
            intArrayOf(
                20270131, 20270214, 20270508, 20270926, 20271009
            )
        )
    )

    private val cache = HashMap<Int, WorkdayYear>()
    private val prefChecked = HashSet<Int>()
    private val loading = HashSet<Int>()
    private val lastAttempt = HashMap<Int, Long>()

    private fun contains(values: IntArray, key: Int): Boolean = values.contains(key)

    fun isStatutoryWorkday(context: Context?, calendar: Calendar): Boolean {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val key = year * 10000 + month * 100 + day

        var next: WorkdayYear? = null
        if (year >= 2027 && month >= 11) {
            next = getYearData(context, year + 1)
        }

        var data = builtin[year]
        if (data == null) {
            data = getYearData(context, year)
        }
        if (data != null) {
            if (contains(data.makeups, key)) return true
            if (contains(data.holidays, key)) return false
        }

        if (month == 12 && next != null) {
            if (contains(next.makeups, key)) return true
            if (contains(next.holidays, key)) return false
        }

        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        return dayOfWeek != Calendar.SUNDAY && dayOfWeek != Calendar.SATURDAY
    }

    fun getYearData(context: Context?, year: Int): WorkdayYear? {
        synchronized(cache) { cache[year] }?.let { return it }
        if (context != null) {
            val firstCheck = synchronized(prefChecked) { prefChecked.add(year) }
            if (firstCheck) {
                loadFromPrefs(context, year)?.let {
                    synchronized(cache) { cache[year] = it }
                    return it
                }
            }
        }
        maybeFetch(context, year)
        return null
    }

    private fun maybeFetch(context: Context?, year: Int) {
        synchronized(loading) {
            if (loading.contains(year)) return
            val last = lastAttempt[year]
            val now = System.currentTimeMillis()
            if (last != null && now - last < RETRY_MILLIS) return
            lastAttempt[year] = now
            loading.add(year)
        }
        Thread({ fetchAndStore(context, year) }, "WorkdayData-$year").apply {
            isDaemon = true
            start()
        }
    }

    private fun fetchAndStore(context: Context?, year: Int) {
        try {
            val data = fetchYear(year)
            if (data != null) {
                synchronized(cache) { cache[year] = data }
                if (context != null) saveToPrefs(context, year, data)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to fetch workday data for $year", t)
        } finally {
            synchronized(loading) { loading.remove(year) }
        }
    }

    private fun fetchYear(year: Int): WorkdayYear? {
        try {
            parseTimor(httpGet(TIMOR_URL + year), year)?.let { return it }
        } catch (_: Throwable) {
        }
        try {
            parseHolidayApi(httpGet(HOLIDAY_JSON_CDN), year)?.let { return it }
        } catch (_: Throwable) {
        }
        return try {
            parseHolidayApi(httpGet(HOLIDAY_JSON_RAW), year)
        } catch (_: Throwable) {
            null
        }
    }

    private fun httpGet(urlStr: String): String? {
        var connection: HttpURLConnection? = null
        var reader: BufferedReader? = null
        try {
            val url = URL(urlStr)
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 10000
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "AutoTask-WorkdayData/1.0")
            }
            if (connection.responseCode != 200) return null
            reader = BufferedReader(InputStreamReader(connection.inputStream, "UTF-8"))
            val builder = StringBuilder(1024)
            while (true) {
                val line = reader.readLine() ?: break
                builder.append(line)
            }
            return builder.toString()
        } finally {
            runCatching { reader?.close() }
            connection?.disconnect()
        }
    }

    private fun parseTimor(json: String?, year: Int): WorkdayYear? {
        if (json == null) return null
        return try {
            val root = JSONObject(json)
            if (root.optInt("code", -1) != 0) return null
            val items = root.optJSONObject("holiday") ?: return null
            val holidays = ArrayList<Int>()
            val makeups = ArrayList<Int>()
            val keys = items.keys()
            while (keys.hasNext()) {
                val monthDay = keys.next()
                val item = items.optJSONObject(monthDay) ?: continue
                var key = parseDate(item.optString("date", ""))
                if (key == 0) {
                    val parts = monthDay.split("-")
                    if (parts.size == 2) {
                        runCatching {
                            val month = parts[0].toInt()
                            val day = parts[1].toInt()
                            if (month in 1..12 && day in 1..31) {
                                key = year * 10000 + month * 100 + day
                            }
                        }
                    }
                }
                if (key == 0) continue
                if (item.optBoolean("holiday", false)) holidays.add(key) else makeups.add(key)
            }
            if (holidays.size < 3) return null
            WorkdayYear(holidays.toIntArray(), makeups.toIntArray())
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseHolidayApi(json: String?, year: Int): WorkdayYear? {
        if (json == null) return null
        return try {
            val root = JSONObject(json)
            val years = root.optJSONObject("Years") ?: return null
            val periods = years.optJSONArray(year.toString()) ?: return null
            if (periods.length() == 0) return null
            val holidays = TreeSet<Int>()
            val makeups = TreeSet<Int>()
            for (i in 0 until periods.length()) {
                val period = periods.optJSONObject(i) ?: continue
                addDateRange(
                    holidays,
                    period.optString("StartDate", ""),
                    period.optString("EndDate", "")
                )
                val compDays = period.optJSONArray("CompDays")
                if (compDays != null) {
                    for (j in 0 until compDays.length()) {
                        val key = parseDate(compDays.optString(j, ""))
                        if (key != 0) makeups.add(key)
                    }
                }
            }
            if (holidays.size < 3) return null
            WorkdayYear(holidays.toIntArray(), makeups.toIntArray())
        } catch (_: Throwable) {
            null
        }
    }

    private fun addDateRange(out: MutableSet<Int>, start: String, end: String) {
        val startKey = parseDate(start)
        val endKey = parseDate(end)
        if (startKey == 0 || endKey == 0 || startKey > endKey) return
        val calendar = Calendar.getInstance().apply {
            clear()
            set(startKey / 10000, (startKey / 100) % 100 - 1, startKey % 100, 12, 0, 0)
        }
        while (true) {
            val key = calendar.get(Calendar.YEAR) * 10000 +
                (calendar.get(Calendar.MONTH) + 1) * 100 + calendar.get(Calendar.DAY_OF_MONTH)
            if (key > endKey) break
            out.add(key)
            if (key == endKey) break
            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }
    }

    private fun parseDate(date: String?): Int {
        if (date == null || date.length < 10) return 0
        return try {
            val year = date.substring(0, 4).toInt()
            val month = date.substring(5, 7).toInt()
            val day = date.substring(8, 10).toInt()
            if (year < 1900 || month !in 1..12 || day !in 1..31) return 0
            year * 10000 + month * 100 + day
        } catch (_: Throwable) {
            0
        }
    }

    private fun prefs(context: Context): SharedPreferences {
        val app = context.applicationContext ?: context
        return app.getSharedPreferences(PREFS, 0)
    }

    private fun saveToPrefs(context: Context, year: Int, data: WorkdayYear) {
        runCatching {
            prefs(context).edit()
                .putStringSet("h_$year", data.holidays.map { it.toString() }.toSet())
                .putStringSet("m_$year", data.makeups.map { it.toString() }.toSet())
                .commit()
        }.onFailure { Log.w(TAG, "Unable to cache workday data", it) }
    }

    private fun loadFromPrefs(context: Context, year: Int): WorkdayYear? {
        return runCatching {
            val preferences = prefs(context)
            val holidays = preferences.getStringSet("h_$year", null)
            if (holidays.isNullOrEmpty()) return null
            val makeups = preferences.getStringSet("m_$year", null) ?: emptySet()
            WorkdayYear(holidays.mapNotNull { it.toIntOrNull() }.toIntArray(),
                makeups.mapNotNull { it.toIntOrNull() }.toIntArray())
        }.getOrNull()
    }
}

package dev.nostafobic.qefto.design

import android.content.Context
import android.text.format.DateUtils
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * 2.1.1 part 3 (N-387): times, days, how long ago and languages' names in the chosen language. In English they stay as the
 * phone writes them; Android has no way to ask its own words for another language than the phone's, so Bangla has its own.
 */

private val BANGLADESH = Locale.forLanguageTag("bn-BD")
private val bangla get() = QeftoLang.current == Lang.Bangla
private fun written(pattern: String, at: Long) = SimpleDateFormat(pattern, BANGLADESH).format(Date(at))

/** "2:35 AM". */
fun timeText(at: Long): String = (if (bangla) DateFormat.getTimeInstance(DateFormat.SHORT, BANGLADESH) else DateFormat.getTimeInstance(DateFormat.SHORT)).format(Date(at))

/** A day of the next few by its name: "Wed". */
fun weekdayText(at: Long): String = if (bangla) written("EEEE", at) else SimpleDateFormat("EEE", Locale.getDefault()).format(Date(at))

/** "12/24/26, 3:00 AM"; "২৪ ডিসেম্বর, ৩:০০ AM". */
fun momentText(at: Long): String = if (bangla) written("d MMMM", at) + ", " + timeText(at)
    else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(at))

/** "December 24, 2026, 3:00 AM"; "২৪ ডিসেম্বর ২০২৬, ৩:০০ AM". */
fun dateTimeText(context: Context, at: Long): String = if (bangla) written("d MMMM yyyy", at) + ", " + timeText(at)
    else DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME)

/** A day: "Dec 4, 2026"; "৪ ডিসেম্বর ২০২৬". */
fun dayText(at: Long): String = if (bangla) written("d MMMM yyyy", at) else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at))

/** A day by its name, with its year if [year]: "Thu, Dec 4"; "বৃহস্পতি, ৪ ডিসেম্বর". */
fun namedDayText(at: Long, year: Boolean): String =
    if (bangla) written(if (year) "EEE, d MMMM yyyy" else "EEE, d MMMM", at)
    else SimpleDateFormat(if (year) "EEE, MMM d, yyyy" else "EEE, MMM d", Locale.getDefault()).format(Date(at))

/** How long ago [at] was, a week back at most, then its date: "5 minutes ago", "Yesterday", "Dec 12". */
fun agoText(at: Long, now: Long = System.currentTimeMillis()): String {
    if (!bangla) return DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
    val gone = now - at
    fun day(time: Long) = (time + java.util.TimeZone.getDefault().getOffset(time)).floorDiv(DateUtils.DAY_IN_MILLIS)
    val days = (day(now) - day(at)).toInt()
    return when {
        gone < DateUtils.MINUTE_IN_MILLIS -> tr("Just now")
        gone < DateUtils.HOUR_IN_MILLIS -> tr("{} min ago", gone / DateUtils.MINUTE_IN_MILLIS)
        gone < DateUtils.DAY_IN_MILLIS -> tr("{} hours ago", gone / DateUtils.HOUR_IN_MILLIS)
        days <= 1 -> tr("Yesterday")
        days < 7 -> tr("{} days ago", days)
        else -> written(if (written("yyyy", at) == written("yyyy", now)) "d MMMM" else "d MMMM yyyy", at)
    }
}

/** The name of the language [tag] ("pt-BR"); [given] is what a site calls it, kept where it says more than that. */
fun languageName(tag: String, given: String = ""): String {
    val language = Locale.forLanguageTag(tag)
    if (given.isNotBlank() && !(bangla && given == language.getDisplayName(Locale.ENGLISH))) return given
    return (if (bangla) language.getDisplayName(BANGLADESH) else language.displayName).ifBlank { tag }
}

/** The language [tag]'s name alone, without its country: "Portuguese". */
fun spokenLanguage(tag: String): String = Locale.forLanguageTag(tag).let { if (bangla) it.getDisplayLanguage(BANGLADESH) else it.displayLanguage }

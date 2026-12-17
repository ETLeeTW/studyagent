package com.example.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CalendarProviderDataSource(private val context: Context) {

  fun hasCalendarPermissions(): Boolean {
    val readGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED
    val writeGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED
    return readGranted && writeGranted
  }

  suspend fun getWritableCalendars(): List<DeviceCalendarInfo> =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext emptyList()

      val projection =
        arrayOf(
          CalendarContract.Calendars._ID,
          CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
          CalendarContract.Calendars.ACCOUNT_NAME,
          CalendarContract.Calendars.ACCOUNT_TYPE,
          CalendarContract.Calendars.CALENDAR_COLOR,
          CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )

      val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
      val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

      val result = mutableListOf<DeviceCalendarInfo>()
      context.contentResolver
        .query(
          CalendarContract.Calendars.CONTENT_URI,
          projection,
          selection,
          selectionArgs,
          "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
        )
        ?.use { cursor ->
          val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
          val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
          val accountNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
          val accountTypeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
          val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)

          while (cursor.moveToNext()) {
            result.add(
              DeviceCalendarInfo(
                id = cursor.getLong(idIdx),
                displayName = cursor.getString(nameIdx).orEmpty().ifBlank { "本機日曆" },
                accountName = cursor.getString(accountNameIdx).orEmpty(),
                accountType = cursor.getString(accountTypeIdx).orEmpty(),
                color = cursor.getInt(colorIdx),
              )
            )
          }
        }
      result
    }

  suspend fun getEventsForCalendar(
    calendarId: Long,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext emptyList()

      val projection =
        arrayOf(
          CalendarContract.Events._ID,
          CalendarContract.Events.CALENDAR_ID,
          CalendarContract.Events.TITLE,
          CalendarContract.Events.DESCRIPTION,
          CalendarContract.Events.EVENT_LOCATION,
          CalendarContract.Events.DTSTART,
          CalendarContract.Events.DTEND,
          CalendarContract.Events.DIRTY,
        )

      val selection =
        "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0 AND ${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?"
      val selectionArgs =
        arrayOf(calendarId.toString(), windowStartMillis.toString(), windowEndMillis.toString())

      val events = mutableListOf<LocalCalendarEvent>()
      context.contentResolver
        .query(
          CalendarContract.Events.CONTENT_URI,
          projection,
          selection,
          selectionArgs,
          "${CalendarContract.Events.DTSTART} ASC",
        )
        ?.use { cursor ->
          val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
          val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.CALENDAR_ID)
          val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
          val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION)
          val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
          val startIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
          val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
          val dirtyIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DIRTY)

          while (cursor.moveToNext()) {
            val start = cursor.getLong(startIdx)
            val rawEnd = if (cursor.isNull(endIdx)) start + 60 * 60 * 1000L else cursor.getLong(endIdx)
            val safeEnd = if (rawEnd > start) rawEnd else start + 60 * 60 * 1000L
            events.add(
              LocalCalendarEvent(
                id = cursor.getLong(idIdx),
                calendarId = cursor.getLong(calIdIdx),
                title = cursor.getString(titleIdx).orEmpty().ifBlank { "未命名事件" },
                description = cursor.getString(descIdx).orEmpty(),
                location = cursor.getString(locIdx).orEmpty(),
                startTimeMillis = start,
                endTimeMillis = safeEnd,
                dirty = !cursor.isNull(dirtyIdx) && cursor.getInt(dirtyIdx) == 1,
              )
            )
          }
        }
      events
    }

  suspend fun insertEvent(
    calendarId: Long,
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
  ): Long? =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext null
      val safeEnd =
        if (endTimeMillis > startTimeMillis) endTimeMillis else startTimeMillis + 60 * 60 * 1000L
      val values =
        ContentValues().apply {
          put(CalendarContract.Events.CALENDAR_ID, calendarId)
          put(CalendarContract.Events.TITLE, title)
          put(CalendarContract.Events.DESCRIPTION, description)
          put(CalendarContract.Events.EVENT_LOCATION, location)
          put(CalendarContract.Events.DTSTART, startTimeMillis)
          put(CalendarContract.Events.DTEND, safeEnd)
          put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
      val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
      uri?.let { ContentUris.parseId(it) }
    }

  suspend fun updateEvent(
    eventId: Long,
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
  ): Boolean =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext false
      val safeEnd =
        if (endTimeMillis > startTimeMillis) endTimeMillis else startTimeMillis + 60 * 60 * 1000L
      val values =
        ContentValues().apply {
          put(CalendarContract.Events.TITLE, title)
          put(CalendarContract.Events.DESCRIPTION, description)
          put(CalendarContract.Events.EVENT_LOCATION, location)
          put(CalendarContract.Events.DTSTART, startTimeMillis)
          put(CalendarContract.Events.DTEND, safeEnd)
          put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
      val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
      context.contentResolver.update(updateUri, values, null, null) > 0
    }

  suspend fun deleteEvent(eventId: Long): Boolean =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext false
      val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
      context.contentResolver.delete(deleteUri, null, null) > 0
    }
}

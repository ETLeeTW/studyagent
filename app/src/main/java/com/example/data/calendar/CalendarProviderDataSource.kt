package com.example.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CalendarProviderDataSource(private val context: Context) {

  companion object {
    const val DEDICATED_ACCOUNT_NAME = "StudyPlanner"
    const val DEDICATED_CALENDAR_DISPLAY_NAME = "學程規劃（新增排程）"
    private const val DEDICATED_CALENDAR_COLOR = 0xFF1B4965.toInt()
  }

  fun hasCalendarPermissions(): Boolean {
    val readGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED
    val writeGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED
    return readGranted && writeGranted
  }

  fun hasReadCalendarPermission(): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
      PackageManager.PERMISSION_GRANTED
  }

  suspend fun getAllCalendars(): List<DeviceCalendarInfo> =
    withContext(Dispatchers.IO) {
      if (!hasReadCalendarPermission()) return@withContext emptyList()

      runCatching {
          val projection =
            arrayOf(
              CalendarContract.Calendars._ID,
              CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
              CalendarContract.Calendars.ACCOUNT_NAME,
              CalendarContract.Calendars.ACCOUNT_TYPE,
              CalendarContract.Calendars.CALENDAR_COLOR,
              CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            )

          val result = mutableListOf<DeviceCalendarInfo>()
          context.contentResolver
            .query(
              CalendarContract.Calendars.CONTENT_URI,
              projection,
              null,
              null,
              "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
            )
            ?.use { cursor ->
              val idIdx = cursor.getColumnIndex(CalendarContract.Calendars._ID)
              val nameIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
              val accountNameIdx = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
              val accountTypeIdx = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
              val colorIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_COLOR)
              val accessIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)

              if (idIdx < 0) return@use

              while (cursor.moveToNext()) {
                val accountName = cursor.safeString(accountNameIdx)
                val accountType = cursor.safeString(accountTypeIdx)
                val accessLevel =
                  if (accessIdx >= 0 && !cursor.isNull(accessIdx)) cursor.getInt(accessIdx)
                  else CalendarContract.Calendars.CAL_ACCESS_READ
                val isDedicated =
                  accountType == CalendarContract.ACCOUNT_TYPE_LOCAL &&
                    accountName == DEDICATED_ACCOUNT_NAME

                result.add(
                  DeviceCalendarInfo(
                    id = cursor.getLong(idIdx),
                    displayName =
                      cursor.safeString(nameIdx).ifBlank {
                        if (isDedicated) DEDICATED_CALENDAR_DISPLAY_NAME else "本機日曆"
                      },
                    accountName = accountName,
                    accountType = accountType,
                    color =
                      if (colorIdx >= 0 && !cursor.isNull(colorIdx)) cursor.getInt(colorIdx)
                      else DEDICATED_CALENDAR_COLOR,
                    isWritable = accessLevel >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                    isDedicatedAppCalendar = isDedicated,
                  )
                )
              }
            }
          result.sortedByDescending { it.isDedicatedAppCalendar }
        }
        .getOrDefault(emptyList())
    }

  suspend fun getWritableCalendars(): List<DeviceCalendarInfo> =
    getAllCalendars().filter { it.isWritable }

  suspend fun ensureDedicatedAppCalendar(): DeviceCalendarInfo? =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext null

      val existing = getAllCalendars().firstOrNull { it.isDedicatedAppCalendar }
      if (existing != null) return@withContext existing

      runCatching {
          val syncAdapterUri =
            CalendarContract.Calendars.CONTENT_URI
              .buildUpon()
              .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
              .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, DEDICATED_ACCOUNT_NAME)
              .appendQueryParameter(
                CalendarContract.Calendars.ACCOUNT_TYPE,
                CalendarContract.ACCOUNT_TYPE_LOCAL,
              )
              .build()

          val values =
            ContentValues().apply {
              put(CalendarContract.Calendars.ACCOUNT_NAME, DEDICATED_ACCOUNT_NAME)
              put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
              put(CalendarContract.Calendars.NAME, DEDICATED_ACCOUNT_NAME)
              put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, DEDICATED_CALENDAR_DISPLAY_NAME)
              put(CalendarContract.Calendars.CALENDAR_COLOR, DEDICATED_CALENDAR_COLOR)
              put(
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                CalendarContract.Calendars.CAL_ACCESS_OWNER,
              )
              put(CalendarContract.Calendars.OWNER_ACCOUNT, DEDICATED_ACCOUNT_NAME)
              put(CalendarContract.Calendars.VISIBLE, 1)
              put(CalendarContract.Calendars.SYNC_EVENTS, 1)
              put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, TimeZone.getDefault().id)
            }

          val insertedUri = context.contentResolver.insert(syncAdapterUri, values)
          val insertedId = insertedUri?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }
          getAllCalendars().firstOrNull {
            it.isDedicatedAppCalendar || (insertedId != null && it.id == insertedId)
          }
            ?: insertedId?.let { id ->
              DeviceCalendarInfo(
                id = id,
                displayName = DEDICATED_CALENDAR_DISPLAY_NAME,
                accountName = DEDICATED_ACCOUNT_NAME,
                accountType = CalendarContract.ACCOUNT_TYPE_LOCAL,
                color = DEDICATED_CALENDAR_COLOR,
                isWritable = true,
                isDedicatedAppCalendar = true,
              )
            }
        }
        .getOrNull()
    }

  suspend fun getEventsForCalendar(
    calendarId: Long,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> =
    withContext(Dispatchers.IO) {
      if (!hasReadCalendarPermission()) return@withContext emptyList()

      runCatching {
          val projection =
            arrayOf(
              CalendarContract.Events._ID,
              CalendarContract.Events.CALENDAR_ID,
              CalendarContract.Events.TITLE,
              CalendarContract.Events.DESCRIPTION,
              CalendarContract.Events.EVENT_LOCATION,
              CalendarContract.Events.DTSTART,
              CalendarContract.Events.DTEND,
              CalendarContract.Events.ALL_DAY,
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
              val idIdx = cursor.getColumnIndex(CalendarContract.Events._ID)
              val calIdIdx = cursor.getColumnIndex(CalendarContract.Events.CALENDAR_ID)
              val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
              val descIdx = cursor.getColumnIndex(CalendarContract.Events.DESCRIPTION)
              val locIdx = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
              val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
              val endIdx = cursor.getColumnIndex(CalendarContract.Events.DTEND)
              val allDayIdx = cursor.getColumnIndex(CalendarContract.Events.ALL_DAY)
              val dirtyIdx = cursor.getColumnIndex(CalendarContract.Events.DIRTY)

              if (idIdx < 0 || startIdx < 0) return@use

              while (cursor.moveToNext()) {
                val start = cursor.getLong(startIdx)
                val rawEnd =
                  if (endIdx >= 0 && !cursor.isNull(endIdx)) cursor.getLong(endIdx)
                  else start + 60 * 60 * 1000L
                val safeEnd = if (rawEnd > start) rawEnd else start + 60 * 60 * 1000L
                events.add(
                  LocalCalendarEvent(
                    id = cursor.getLong(idIdx),
                    calendarId =
                      if (calIdIdx >= 0 && !cursor.isNull(calIdIdx)) cursor.getLong(calIdIdx)
                      else calendarId,
                    title = cursor.safeString(titleIdx).ifBlank { "未命名事件" },
                    description = cursor.safeString(descIdx),
                    location = cursor.safeString(locIdx),
                    startTimeMillis = start,
                    endTimeMillis = safeEnd,
                    dirty = dirtyIdx >= 0 && !cursor.isNull(dirtyIdx) && cursor.getInt(dirtyIdx) == 1,
                    allDay =
                      allDayIdx >= 0 && !cursor.isNull(allDayIdx) && cursor.getInt(allDayIdx) == 1,
                  )
                )
              }
            }
          events
        }
        .getOrDefault(emptyList())
    }

  suspend fun getCalendarInstances(
    visibleCalendarIds: Set<Long>,
    calendarsById: Map<Long, DeviceCalendarInfo>,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> =
    withContext(Dispatchers.IO) {
      if (!hasReadCalendarPermission() || visibleCalendarIds.isEmpty()) {
        return@withContext emptyList()
      }

      val instancesResult =
        runCatching {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, windowStartMillis)
            ContentUris.appendId(builder, windowEndMillis)

            val projection =
              arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.DESCRIPTION,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
              )

            val events = mutableListOf<LocalCalendarEvent>()
            context.contentResolver
              .query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
              )
              ?.use { cursor ->
                val eventIdIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val calIdIdx = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val descIdx = cursor.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
                val locIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                if (eventIdIdx < 0 || calIdIdx < 0 || beginIdx < 0) return@use

                while (cursor.moveToNext()) {
                  val calId = cursor.getLong(calIdIdx)
                  if (calId !in visibleCalendarIds) continue
                  val start = cursor.getLong(beginIdx)
                  val rawEnd =
                    if (endIdx >= 0 && !cursor.isNull(endIdx)) cursor.getLong(endIdx)
                    else start + 60 * 60 * 1000L
                  val safeEnd = if (rawEnd > start) rawEnd else start + 60 * 60 * 1000L
                  val calInfo = calendarsById[calId]
                  events.add(
                    LocalCalendarEvent(
                      id = cursor.getLong(eventIdIdx),
                      calendarId = calId,
                      title = cursor.safeString(titleIdx).ifBlank { "未命名事件" },
                      description = cursor.safeString(descIdx),
                      location = cursor.safeString(locIdx),
                      startTimeMillis = start,
                      endTimeMillis = safeEnd,
                      dirty = false,
                      allDay =
                        allDayIdx >= 0 && !cursor.isNull(allDayIdx) && cursor.getInt(allDayIdx) == 1,
                      calendarDisplayName = calInfo?.displayName ?: "本機日曆",
                      calendarColor = calInfo?.color ?: DEDICATED_CALENDAR_COLOR,
                    )
                  )
                }
              }
            events
          }
          .getOrNull()

      if (instancesResult != null) return@withContext instancesResult

      // Fallback to CalendarContract.Events if Instances query fails on a minimal provider
      val combined = mutableListOf<LocalCalendarEvent>()
      for (calId in visibleCalendarIds) {
        val calInfo = calendarsById[calId]
        val list = getEventsForCalendar(calId, windowStartMillis, windowEndMillis)
        combined.addAll(
          list.map {
            it.copy(
              calendarDisplayName = calInfo?.displayName ?: "本機日曆",
              calendarColor = calInfo?.color ?: DEDICATED_CALENDAR_COLOR,
            )
          }
        )
      }
      combined.sortedBy { it.startTimeMillis }
    }

  suspend fun insertEvent(
    calendarId: Long,
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
    rrule: String? = null,
  ): Long? =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext null
      runCatching {
          val safeEnd =
            if (endTimeMillis > startTimeMillis) endTimeMillis
            else startTimeMillis + 60 * 60 * 1000L
          val values =
            ContentValues().apply {
              put(CalendarContract.Events.CALENDAR_ID, calendarId)
              put(CalendarContract.Events.TITLE, title)
              put(CalendarContract.Events.DESCRIPTION, description)
              put(CalendarContract.Events.EVENT_LOCATION, location)
              put(CalendarContract.Events.DTSTART, startTimeMillis)
              put(CalendarContract.Events.DTEND, safeEnd)
              put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
              if (!rrule.isNullOrBlank()) {
                put(CalendarContract.Events.RRULE, rrule)
              }
            }
          val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
          uri?.let { ContentUris.parseId(it) }
        }
        .getOrNull()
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
      runCatching {
          val safeEnd =
            if (endTimeMillis > startTimeMillis) endTimeMillis
            else startTimeMillis + 60 * 60 * 1000L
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
        .getOrDefault(false)
    }

  suspend fun getAllEventsForCalendar(calendarId: Long): List<LocalCalendarEvent> =
    withContext(Dispatchers.IO) {
      if (!hasReadCalendarPermission()) return@withContext emptyList()
      runCatching {
        val projection =
          arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.CALENDAR_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.DIRTY,
          )
        val selection =
          "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0"
        val selectionArgs = arrayOf(calendarId.toString())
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
            val idIdx = cursor.getColumnIndex(CalendarContract.Events._ID)
            val calIdIdx = cursor.getColumnIndex(CalendarContract.Events.CALENDAR_ID)
            val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
            val descIdx = cursor.getColumnIndex(CalendarContract.Events.DESCRIPTION)
            val locIdx = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
            val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
            val endIdx = cursor.getColumnIndex(CalendarContract.Events.DTEND)
            val allDayIdx = cursor.getColumnIndex(CalendarContract.Events.ALL_DAY)
            val dirtyIdx = cursor.getColumnIndex(CalendarContract.Events.DIRTY)
            if (idIdx < 0 || startIdx < 0) return@use
            while (cursor.moveToNext()) {
              val start = cursor.getLong(startIdx)
              val rawEnd =
                if (endIdx >= 0 && !cursor.isNull(endIdx)) cursor.getLong(endIdx)
                else start + 60 * 60 * 1000L
              val safeEnd = if (rawEnd > start) rawEnd else start + 60 * 60 * 1000L
              events.add(
                LocalCalendarEvent(
                  id = cursor.getLong(idIdx),
                  calendarId =
                    if (calIdIdx >= 0 && !cursor.isNull(calIdIdx)) cursor.getLong(calIdIdx)
                    else calendarId,
                  title = cursor.safeString(titleIdx).ifBlank { "未命名事件" },
                  description = cursor.safeString(descIdx),
                  location = cursor.safeString(locIdx),
                  startTimeMillis = start,
                  endTimeMillis = safeEnd,
                  dirty = dirtyIdx >= 0 && !cursor.isNull(dirtyIdx) && cursor.getInt(dirtyIdx) == 1,
                  allDay =
                    allDayIdx >= 0 && !cursor.isNull(allDayIdx) && cursor.getInt(allDayIdx) == 1,
                )
              )
            }
          }
        events
      }.getOrDefault(emptyList())
    }

  data class CalendarDedupResult(
    val deletedIds: List<Long>,
    val blockedCount: Int,
  )

  /**
   * Attempts to delete exact duplicate events inside every specified calendar (including local or
   * synced calendars flagged read-only by the provider). If Android's CalendarProvider refuses a
   * deletion due to OS-level ownership rules, it is safely caught and counted in [blockedCount].
   */
  suspend fun deduplicateCalendarEventsDetailed(
    calendarIds: Set<Long>,
    linkedEventIds: Set<Long> = emptySet(),
  ): CalendarDedupResult =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions() || calendarIds.isEmpty()) {
        return@withContext CalendarDedupResult(emptyList(), 0)
      }
      val existingIds =
        getAllCalendars()
          .filter { it.id in calendarIds }
          .map { it.id }
          .toSet()
      val deletedIds = mutableListOf<Long>()
      var blockedCount = 0
      existingIds.forEach { calId ->
        val events = getAllEventsForCalendar(calId)
        val duplicates =
          com.example.domain.TaskConflictDetector.findExactDuplicateCalendarEvents(
            events = events,
            linkedEventIds = linkedEventIds,
          )
        duplicates.forEach { dup ->
          if (deleteEvent(dup.id)) {
            deletedIds.add(dup.id)
          } else {
            blockedCount++
          }
        }
      }
      CalendarDedupResult(deletedIds = deletedIds, blockedCount = blockedCount)
    }

  suspend fun deduplicateCalendarEvents(
    calendarIds: Set<Long>,
    linkedEventIds: Set<Long> = emptySet(),
  ): List<Long> = deduplicateCalendarEventsDetailed(calendarIds, linkedEventIds).deletedIds

  /**
   * Deletes exact duplicate events strictly inside the app's own dedicated local calendar
   * ([DEDICATED_ACCOUNT_NAME]), leaving one keeper per identical group.
   */
  suspend fun deduplicateDedicatedCalendarEvents(
    linkedEventIds: Set<Long> = emptySet(),
  ): List<Long> =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext emptyList()
      val dedicated = getAllCalendars().firstOrNull { it.isDedicatedAppCalendar }
        ?: return@withContext emptyList()
      deduplicateCalendarEvents(setOf(dedicated.id), linkedEventIds)
    }

  suspend fun deleteEvent(eventId: Long): Boolean =
    withContext(Dispatchers.IO) {
      if (!hasCalendarPermissions()) return@withContext false
      runCatching {
          val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
          context.contentResolver.delete(deleteUri, null, null) > 0
        }
        .getOrDefault(false)
    }

  private fun Cursor.safeString(index: Int): String {
    if (index < 0 || isNull(index)) return ""
    return runCatching { getString(index) }.getOrNull().orEmpty()
  }
}

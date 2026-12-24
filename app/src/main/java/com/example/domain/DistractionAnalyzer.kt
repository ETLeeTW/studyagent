package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.DistractionLogEntity
import com.example.data.model.DistractionReason

@Immutable
data class DistractionReasonStat(
  val reason: DistractionReason,
  val count: Int,
  val sharePercent: Int,
)

@Immutable
data class DistractionHourBucket(
  val startHour: Int,
  val label: String,
  val count: Int,
)

@Immutable
data class DistractionInsightSummary(
  val totalCount: Int = 0,
  val reasonStats: List<DistractionReasonStat> = emptyList(),
  val topReason: DistractionReason? = null,
  val peakBucketLabel: String = "",
  val peakBucketCount: Int = 0,
  val hourBuckets: List<DistractionHourBucket> = emptyList(),
)

object DistractionAnalyzer {

  fun summarize(logs: List<DistractionLogEntity>): DistractionInsightSummary {
    if (logs.isEmpty()) return DistractionInsightSummary()
    val total = logs.size

    val byReason = logs.groupingBy { it.reason }.eachCount()
    val reasonStats =
      DistractionReason.entries
        .map { reason ->
          val count = byReason[reason] ?: 0
          val pct = if (total > 0) ((count * 100f) / total).toInt() else 0
          DistractionReasonStat(reason = reason, count = count, sharePercent = pct)
        }
        .filter { it.count > 0 }
        .sortedByDescending { it.count }

    // Group into 6 four-hour buckets matching heatmap aesthetics (00-04, 04-08, 08-12, 12-16, 16-20, 20-24)
    val bucketCounts = IntArray(6)
    logs.forEach { log ->
      val idx = (log.hourOfDay.coerceIn(0, 23) / 4).coerceIn(0, 5)
      bucketCounts[idx]++
    }
    val hourBuckets =
      (0..5).map { idx ->
        val start = idx * 4
        val end = start + 4
        DistractionHourBucket(
          startHour = start,
          label = String.format("%02d:00–%02d:00", start, end),
          count = bucketCounts[idx],
        )
      }
    val peak = hourBuckets.maxByOrNull { it.count }

    return DistractionInsightSummary(
      totalCount = total,
      reasonStats = reasonStats,
      topReason = reasonStats.firstOrNull()?.reason,
      peakBucketLabel = peak?.takeIf { it.count > 0 }?.label.orEmpty(),
      peakBucketCount = peak?.count ?: 0,
      hourBuckets = hourBuckets,
    )
  }
}

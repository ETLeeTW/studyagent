package com.example.domain

import androidx.compose.runtime.Immutable

@Immutable
data class ChecklistItem(
  val id: String,
  val text: String,
  val isChecked: Boolean,
)

@Immutable
data class ParsedNotesContent(
  val checklist: List<ChecklistItem>,
  val plainNotes: String,
) {
  val completedCount: Int
    get() = checklist.count { it.isChecked }

  val totalCount: Int
    get() = checklist.size

  val completionFraction: Float
    get() = if (checklist.isEmpty()) 0f else completedCount.toFloat() / checklist.size.toFloat()
}

object NotesChecklistCodec {
  private val CHECKBOX_LINE_REGEX = Regex("""^\s*(?:[-*•]\s*)?\[([xX\s✓✔]?)]\s*(.+)$""")
  private val UNICODE_UNCHECKED_REGEX = Regex("""^\s*(?:[-*•]\s*)?[☐□]\s*(.+)$""")
  private val UNICODE_CHECKED_REGEX = Regex("""^\s*(?:[-*•]\s*)?[☑✅✔]\s*(.+)$""")

  fun parse(rawNotes: String): ParsedNotesContent {
    if (rawNotes.isBlank()) {
      return ParsedNotesContent(checklist = emptyList(), plainNotes = "")
    }

    val checklist = mutableListOf<ChecklistItem>()
    val plainLines = mutableListOf<String>()

    rawNotes.lines().forEachIndexed { lineIdx, line ->
      val trimmed = line.trim()
      if (trimmed.isEmpty()) {
        if (plainLines.isNotEmpty()) {
          plainLines.add("")
        }
        return@forEachIndexed
      }

      val bracketMatch = CHECKBOX_LINE_REGEX.matchEntire(line)
      if (bracketMatch != null) {
        val marker = bracketMatch.groupValues[1].trim()
        val text = bracketMatch.groupValues[2].trim()
        if (text.isNotEmpty()) {
          val checked = marker.equals("x", ignoreCase = true) || marker == "✓" || marker == "✔"
          checklist.add(ChecklistItem(id = "chk_${lineIdx}_${checklist.size}", text = text, isChecked = checked))
        }
        return@forEachIndexed
      }

      val uncheckedMatch = UNICODE_UNCHECKED_REGEX.matchEntire(line)
      if (uncheckedMatch != null) {
        val text = uncheckedMatch.groupValues[1].trim()
        if (text.isNotEmpty()) {
          checklist.add(ChecklistItem(id = "chk_${lineIdx}_${checklist.size}", text = text, isChecked = false))
        }
        return@forEachIndexed
      }

      val checkedMatch = UNICODE_CHECKED_REGEX.matchEntire(line)
      if (checkedMatch != null) {
        val text = checkedMatch.groupValues[1].trim()
        if (text.isNotEmpty()) {
          checklist.add(ChecklistItem(id = "chk_${lineIdx}_${checklist.size}", text = text, isChecked = true))
        }
        return@forEachIndexed
      }

      plainLines.add(line.trimEnd())
    }

    val cleanPlain = plainLines.joinToString("\n").trim()
    return ParsedNotesContent(checklist = checklist, plainNotes = cleanPlain)
  }

  fun encode(checklist: List<ChecklistItem>, plainNotes: String): String {
    val cleanItems =
      checklist
        .map { it.copy(text = it.text.trim()) }
        .filter { it.text.isNotEmpty() }

    val checklistBlock =
      cleanItems.joinToString("\n") { item ->
        val mark = if (item.isChecked) "x" else " "
        "- [$mark] ${item.text}"
      }

    val cleanNotes = plainNotes.trim()
    return when {
      checklistBlock.isNotEmpty() && cleanNotes.isNotEmpty() -> "$checklistBlock\n\n$cleanNotes"
      checklistBlock.isNotEmpty() -> checklistBlock
      else -> cleanNotes
    }
  }

  fun toggleItemAt(rawNotes: String, index: Int): String {
    val parsed = parse(rawNotes)
    if (index !in parsed.checklist.indices) return rawNotes
    val updatedList =
      parsed.checklist.mapIndexed { idx, item ->
        if (idx == index) item.copy(isChecked = !item.isChecked) else item
      }
    return encode(updatedList, parsed.plainNotes)
  }
}

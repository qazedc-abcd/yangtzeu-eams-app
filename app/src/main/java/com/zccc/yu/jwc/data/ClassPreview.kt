package com.zccc.yu.jwc.data

internal data class ClassPreview(val block: CourseBlock, val start: String, val inProgress: Boolean)

/** Input is today's resolved schedule, including local adjustments and holiday overrides. */
internal fun ScheduleConfig.classAtOrAfter(blocks: List<CourseBlock>, minute: Int): ClassPreview? =
    blocks.mapNotNull { block ->
        val (start, end) = resolveBlockClock(block) ?: return@mapNotNull null
        val from = ScheduleConfig.parseMinutes(start) ?: return@mapNotNull null
        val until = ScheduleConfig.parseMinutes(end) ?: return@mapNotNull null
        if (until <= from || minute >= until) null
        else from to ClassPreview(block, start, minute >= from)
    }.minByOrNull { it.first }?.second

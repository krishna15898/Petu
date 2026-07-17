package com.example.petu.feature.todo.domain.reminder

import java.time.Instant

data class UpcomingReminder(val taskId: Long, val at: Instant)

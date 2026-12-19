package com.example.finalproject.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.repository.TaskRepository
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

object PomodoroTimerManager {

    enum class TimerState {
        IDLE,
        RUNNING,
        PAUSED,
        WORK_FINISHED_PROMPT
    }

    enum class PomodoroPhase {
        WORK,
        BREAK
    }

    private const val PREFS_NAME = "flowcatch_pomodoro_prefs"
    private const val KEY_WORK_MINUTES = "work_minutes"
    private const val KEY_BREAK_MINUTES = "break_minutes"
    private const val KEY_RINGTONE_ENABLED = "ringtone_enabled"
    private const val KEY_VIBRATION_ENABLED = "vibration_enabled"

    const val DEFAULT_WORK_MINUTES = 25
    const val DEFAULT_BREAK_MINUTES = 5
    const val EXTEND_WORK_MINUTES = 5
    const val EXTEND_WORK_SECONDS = EXTEND_WORK_MINUTES * 60L

    @Volatile
    var workMinutes: Int = DEFAULT_WORK_MINUTES
        private set

    @Volatile
    var breakMinutes: Int = DEFAULT_BREAK_MINUTES
        private set

    @Volatile
    var ringtoneEnabled: Boolean = true
        private set

    @Volatile
    var vibrationEnabled: Boolean = true
        private set

    val defaultWorkSeconds: Long
        get() = workMinutes * 60L

    val defaultBreakSeconds: Long
        get() = breakMinutes * 60L

    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    var activeTaskId: String? = null
        private set

    @Volatile
    var timerState: TimerState = TimerState.IDLE
        private set

    @Volatile
    var currentPhase: PomodoroPhase = PomodoroPhase.WORK
        private set

    @Volatile
    var currentRemainingSeconds: Long = DEFAULT_WORK_MINUTES * 60L
        private set

    // Incremented every time a work phase completes so UI shows the choice dialog once per prompt
    @Volatile
    var promptEventToken: Long = 0L
        private set

    private var appContext: Context? = null
    private var tickRunnable: Runnable? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedWork = prefs.getInt(KEY_WORK_MINUTES, DEFAULT_WORK_MINUTES)
        val savedBreak = prefs.getInt(KEY_BREAK_MINUTES, DEFAULT_BREAK_MINUTES)
        if (validateSettings(savedWork, savedBreak) == null) {
            workMinutes = savedWork
            breakMinutes = savedBreak
        }
        ringtoneEnabled = prefs.getBoolean(KEY_RINGTONE_ENABLED, true)
        vibrationEnabled = prefs.getBoolean(KEY_VIBRATION_ENABLED, true)
    }

    /**
     * Validates work & break minutes.
     * Returns null if valid, or a localized error message if invalid.
     */
    fun validateSettings(newWorkMinutes: Int, newBreakMinutes: Int): String? {
        if (newWorkMinutes <= 0 || newBreakMinutes <= 0) {
            return "工作時間與休息時間皆須大於 0 分鐘"
        }
        if (newWorkMinutes > 180 || newBreakMinutes > 180) {
            return "單次設定請勿超過 180 分鐘"
        }
        if (newWorkMinutes < newBreakMinutes) {
            return "工作時間不可小於休息時間"
        }
        return null
    }

    fun updateSettings(context: Context, newWorkMinutes: Int, newBreakMinutes: Int): String? {
        val error = validateSettings(newWorkMinutes, newBreakMinutes)
        if (error != null) return error

        workMinutes = newWorkMinutes
        breakMinutes = newBreakMinutes
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putInt(KEY_WORK_MINUTES, newWorkMinutes)
            putInt(KEY_BREAK_MINUTES, newBreakMinutes)
        }

        for (task in TaskRepository.getTasks()) {
            if (task.id != activeTaskId) {
                task.pomodoroRemainingSeconds = defaultWorkSeconds
            }
        }
        notifyListeners()
        return null
    }

    fun updateAlertSettings(context: Context, ringtone: Boolean, vibration: Boolean) {
        ringtoneEnabled = ringtone
        vibrationEnabled = vibration
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_RINGTONE_ENABLED, ringtone)
            putBoolean(KEY_VIBRATION_ENABLED, vibration)
        }
        notifyListeners()
    }

    fun registerListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun unregisterListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        mainHandler.post {
            for (listener in listeners) {
                listener.invoke()
            }
        }
    }

    fun getActiveTask(): TaskEvent? = activeTaskId?.let { TaskRepository.getTaskById(it) }

    fun getTaskState(taskId: String): TimerState {
        return if (activeTaskId == taskId) timerState else TimerState.IDLE
    }

    /**
     * Step 1: Start (or Resume) Pomodoro timer and show live status-bar notification.
     */
    fun start(context: Context, taskId: String) {
        val task = TaskRepository.getTaskById(taskId) ?: return
        if (task.isCompleted) return

        val isResumingSameTask = (activeTaskId == taskId && timerState == TimerState.PAUSED)

        if (activeTaskId != null && activeTaskId != taskId) {
            stopTickerInternal()
            TaskRepository.getTaskById(activeTaskId!!)?.let { prev ->
                prev.pomodoroRemainingSeconds = defaultWorkSeconds
            }
        }

        stopTickerInternal()
        appContext = context.applicationContext
        NotificationHelper.cancelPomodoroPhaseAlert(appContext!!)
        activeTaskId = taskId
        timerState = TimerState.RUNNING

        if (!isResumingSameTask || currentRemainingSeconds <= 0L) {
            currentPhase = PomodoroPhase.WORK
            currentRemainingSeconds = defaultWorkSeconds
            task.pomodoroRemainingSeconds = currentRemainingSeconds
        }

        startTickLoop(task)
    }

    /**
     * User chose "開始休息" when work phase finished.
     */
    fun startBreak(context: Context) {
        appContext = context.applicationContext
        val currentId = activeTaskId ?: return
        val task = TaskRepository.getTaskById(currentId) ?: run {
            stop(context)
            return
        }

        stopTickerInternal()
        NotificationHelper.cancelPomodoroPhaseAlert(appContext!!)
        currentPhase = PomodoroPhase.BREAK
        currentRemainingSeconds = defaultBreakSeconds
        task.pomodoroRemainingSeconds = currentRemainingSeconds
        timerState = TimerState.RUNNING

        startTickLoop(task)
    }

    /**
     * User chose "再五分鐘" when work phase finished -> extends work by 5 minutes.
     */
    fun extendWorkFiveMinutes(context: Context) {
        appContext = context.applicationContext
        val currentId = activeTaskId ?: return
        val task = TaskRepository.getTaskById(currentId) ?: run {
            stop(context)
            return
        }

        stopTickerInternal()
        NotificationHelper.cancelPomodoroPhaseAlert(appContext!!)
        currentPhase = PomodoroPhase.WORK
        currentRemainingSeconds = EXTEND_WORK_SECONDS
        task.pomodoroRemainingSeconds = currentRemainingSeconds
        timerState = TimerState.RUNNING

        startTickLoop(task)
    }

    private fun startTickLoop(task: TaskEvent) {
        updateStatusNotification(task, isPaused = false)
        notifyListeners()

        val runnable = object : Runnable {
            override fun run() {
                if (timerState != TimerState.RUNNING) return
                val currentId = activeTaskId ?: return
                val currentTask = TaskRepository.getTaskById(currentId)
                if (currentTask == null || currentTask.isCompleted) {
                    stop(appContext)
                    return
                }

                // Accumulate work seconds ONLY during WORK phase
                if (currentPhase == PomodoroPhase.WORK) {
                    currentTask.accumulatedWorkSeconds += 1L
                }

                currentRemainingSeconds = (currentRemainingSeconds - 1L).coerceAtLeast(0L)
                currentTask.pomodoroRemainingSeconds = currentRemainingSeconds

                if (currentRemainingSeconds == 0L) {
                    if (currentPhase == PomodoroPhase.WORK) {
                        // Work session finished -> ring & vibrate + prompt user: 開始休息 or 再五分鐘
                        stopTickerInternal()
                        timerState = TimerState.WORK_FINISHED_PROMPT
                        promptEventToken += 1L
                        TaskRepository.saveTasks()

                        appContext?.let { ctx ->
                            PomodoroAlertHelper.triggerPhaseAlert(
                                context = ctx,
                                enableRingtone = ringtoneEnabled,
                                enableVibration = vibrationEnabled
                            )
                            NotificationHelper.showWorkFinishedPromptNotification(
                                context = ctx,
                                task = currentTask,
                                breakMinutes = breakMinutes,
                                accumulatedText = formatDuration(currentTask.accumulatedWorkSeconds)
                            )
                        }
                        notifyListeners()
                        return
                    } else {
                        // Break session finished -> ring & vibrate + finish cycle & dismiss status notification
                        currentPhase = PomodoroPhase.WORK
                        currentRemainingSeconds = defaultWorkSeconds
                        currentTask.pomodoroRemainingSeconds = defaultWorkSeconds
                        stopTickerInternal()
                        activeTaskId = null
                        timerState = TimerState.IDLE
                        TaskRepository.saveTasks()

                        appContext?.let { ctx ->
                            PomodoroAlertHelper.triggerPhaseAlert(
                                context = ctx,
                                enableRingtone = ringtoneEnabled,
                                enableVibration = vibrationEnabled
                            )
                            NotificationHelper.cancelPomodoroNotification(ctx)
                            NotificationHelper.showBreakFinishedNotification(
                                context = ctx,
                                task = currentTask,
                                accumulatedText = formatDuration(currentTask.accumulatedWorkSeconds)
                            )
                        }
                        notifyListeners()
                        return
                    }
                }

                updateStatusNotification(currentTask, isPaused = false)
                notifyListeners()
                mainHandler.postDelayed(this, 1000L)
            }
        }

        tickRunnable = runnable
        mainHandler.postDelayed(runnable, 1000L)
    }

    /**
     * Resume the currently paused task.
     */
    fun resume(context: Context) {
        val currentId = activeTaskId ?: return
        if (timerState == TimerState.PAUSED) {
            start(context, currentId)
        }
    }

    /**
     * Step 2: Pause — stops ticking, KEEPS status-bar notification visible showing "已暫停".
     */
    fun pause(context: Context? = null) {
        val currentId = activeTaskId ?: return
        val task = TaskRepository.getTaskById(currentId) ?: run {
            stop(context)
            return
        }

        stopTickerInternal()
        timerState = TimerState.PAUSED
        TaskRepository.saveTasks()
        if (context != null) {
            appContext = context.applicationContext
        }

        updateStatusNotification(task, isPaused = true)
        notifyListeners()
    }

    /**
     * Step 3: Stop / End — resets current Pomodoro cycle, keeps accumulated work time,
     * and dismisses the system notifications.
     */
    fun stop(context: Context? = null) {
        stopTickerInternal()
        activeTaskId?.let { id ->
            TaskRepository.getTaskById(id)?.let { task ->
                task.pomodoroRemainingSeconds = defaultWorkSeconds
            }
        }
        TaskRepository.saveTasks()
        activeTaskId = null
        timerState = TimerState.IDLE
        currentPhase = PomodoroPhase.WORK
        currentRemainingSeconds = defaultWorkSeconds
        (context ?: appContext)?.let { ctx ->
            NotificationHelper.cancelPomodoroNotification(ctx)
            NotificationHelper.cancelPomodoroPhaseAlert(ctx)
        }
        notifyListeners()
    }

    fun stopIfActive(context: Context? = null, taskId: String) {
        if (activeTaskId == taskId) {
            stop(context)
        }
    }

    private fun stopTickerInternal() {
        tickRunnable?.let { mainHandler.removeCallbacks(it) }
        tickRunnable = null
    }

    private fun updateStatusNotification(task: TaskEvent, isPaused: Boolean) {
        appContext?.let { ctx ->
            NotificationHelper.showOrUpdatePomodoroNotification(
                context = ctx,
                task = task,
                remainingSeconds = currentRemainingSeconds,
                remainingText = formatDuration(currentRemainingSeconds),
                accumulatedText = formatDuration(task.accumulatedWorkSeconds),
                phase = currentPhase,
                isPaused = isPaused
            )
        }
    }

    fun formatDuration(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}

package com.ravenxud.allegro

import android.app.Application
import android.os.Build
import android.util.Log
import com.ravenxud.allegro.di.ServiceLocator
import com.ravenxud.allegro.util.DiagLog
import com.ravenxud.allegro.util.PerfTrace

class SimpleBrowserApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // 崩溃兜底必须最先装：后面的 DiagLog.init / ServiceLocator.init 任何一步抛异常，
        // 都要能写进 logcat + 尽力写文件，否则"点图标就闪退"连线索都没有
        installCrashLogger()
        PerfTrace.markProcessStart()
        DiagLog.init(this)
        com.ravenxud.allegro.js.JsAssets.init(this)
        ServiceLocator.init(this)
        PerfTrace.onAppCreated()
    }

    /**
     * 把未捕获异常写进诊断日志，再交回系统默认处理。
     *
     * 为什么必须有：崩溃时进程直接重启，用户只能看到"闪退"，而 `DiagLog` 里
     * 只有业务事件、没有堆栈 —— 这次冒烟页闪退就吃了这个亏。
     */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // 崩溃时进程马上要死：先打 logcat（用户可用 adb/日志工具抓），再尽力写文件。
            // 即使 DiagLog 还没 init（Application 早期崩），logcat 也一定有。
            Log.e("AllegroCrash", "FATAL on ${thread.name}", error)
            runCatching {
                DiagLog.logSync(
                    "crash",
                    "thread=${thread.name} device=${Build.MANUFACTURER} ${Build.MODEL} sdk=${Build.VERSION.SDK_INT}\n" +
                        Log.getStackTraceString(error),
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }
}

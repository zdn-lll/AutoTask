/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.api

import android.os.Build
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.xjunz.tasker.BuildConfig

/**
 * 1.4.7 `o9.q` (online task part only): a small ktor client for the public task repository.
 *
 * - `o9.l`: GET `metadata.json` -> JSON array of 1.4.7 `ba.x` ([top.xjunz.tasker.engine.task.XTask.Metadata])
 * - `o9.j`: GET `<internalName>/latest.xtsk` -> a regular XTaskDTO wire format task file
 *
 * Both requests carry the app's `User-Agent` (`o9.i`) and a `signature` header that is the
 * app version name (1.4.7 sends "1.4.7r56", 1.4.5 sends "1.4.5c47").
 */
class RemoteTaskClient {

    private val userAgent: String by lazy {
        "AutoTask/${BuildConfig.VERSION_NAME}(${Build.MANUFACTURER} ${Build.MODEL}; Android ${Build.VERSION.RELEASE})"
    }

    private val httpClient: HttpClient = HttpClient(CIO) {
        expectSuccess = false
        engine {
            requestTimeout = REQUEST_TIMEOUT_MS
        }
    }

    /**
     * 1.4.7 `o9.l`: fetches the list of online tasks. The body is a JSON array of
     * [top.xjunz.tasker.engine.task.XTask.Metadata]; callers parse it with [top.xjunz.tasker.engine.dto.XTaskJson].
     */
    suspend fun getTaskList(): HttpResponse {
        return withContext(Dispatchers.IO) {
            httpClient.get("$host/metadata.json") {
                header("User-Agent", userAgent)
                header("signature", BuildConfig.VERSION_NAME)
            }
        }
    }

    /**
     * 1.4.7 `o9.j`: downloads the latest task file of [internalName].
     */
    suspend fun downloadTask(internalName: String): HttpResponse {
        return withContext(Dispatchers.IO) {
            httpClient.get("$host/$internalName/latest.xtsk") {
                header("User-Agent", userAgent)
                header("signature", BuildConfig.VERSION_NAME)
            }
        }
    }

    fun close() {
        httpClient.close()
    }

    companion object {
        const val HOST = "https://xjunz-tasker.appserves.com"

        const val REQUEST_TIMEOUT_MS = 5000L

        /**
         * 1.4.7 hard-codes the host. The override only exists so that the online task flow can
         * be exercised against a local fixture (debug builds set it through the debug receiver).
         */
        @Volatile
        var host: String = HOST
    }
}

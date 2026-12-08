package com.ios27.island.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.ios27.island.ai.OgLocalEngine
import com.ios27.island.ai.OgModelDownloadWorker
import com.ios27.island.ai.OgModelProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OgAiManagerCard(context: Context) {
    var profile by remember { mutableStateOf(OgModelProfile.BALANCED_GEMMA_1B) }
    val modelFile = remember(profile) { profile.fileIn(context.filesDir) }
    val downloadWorkName = remember(profile) { "$DOWNLOAD_WORK_NAME-${profile.name}" }
    val workManager = remember { WorkManager.getInstance(context) }
    val engine = remember(profile) { OgLocalEngine() }
    val scope = rememberCoroutineScope()
    var acceptedTermsFor by remember { mutableStateOf<String?>(null) }
    var installed by remember(profile) { mutableStateOf(modelFile.isFile && modelFile.length() == profile.expectedBytes) }
    var workInfo by remember(profile) { mutableStateOf<WorkInfo?>(null) }
    var loading by remember { mutableStateOf(false) }
    var generating by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var generationJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(workManager, downloadWorkName) {
        val liveData = workManager.getWorkInfosForUniqueWorkLiveData(downloadWorkName)
        val observer = androidx.lifecycle.Observer<List<WorkInfo>> { infos ->
            workInfo = infos.firstOrNull()
            installed = modelFile.isFile && modelFile.length() == profile.expectedBytes
        }
        liveData.observeForever(observer)
        onDispose { liveData.removeObserver(observer) }
    }

    LaunchedEffect(installed) {
        if (installed && !engine.isLoaded) {
            loading = true
            error = null
            try {
                engine.load(modelFile)
            } catch (failure: Throwable) {
                error = failure.message ?: "OG could not load this model on this device."
            } finally {
                loading = false
            }
        }
    }

    DisposableEffect(engine) {
        onDispose {
            engine.cancelGeneration()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { runCatching { engine.close() } }
        }
    }

    GlassCard(title = "OG Local AI", icon = Icons.Rounded.AutoAwesome, accent = Color(0xFF70C8B5)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OgModelProfile.entries.forEach { option ->
                FilterChip(selected = profile == option, onClick = { profile = option }, label = { Text(option.displayName, fontSize = 11.sp) })
            }
        }
        val mib = profile.expectedBytes / (1024L * 1024L)
        Text("On-device download · ${mib} MiB", color = Color(0xFFB3BAC4), fontSize = 12.sp)
        Text("Runs on this phone after installation. Model weights are not included in the APK.",
            color = Color(0xFFA7AFBA), fontSize = 12.sp)
        Text(profile.licenseNotice, color = Color(0xFFA7AFBA), fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = acceptedTermsFor == profile.name, onCheckedChange = { acceptedTermsFor = if (it) profile.name else null })
            Text("I agree to the model terms of use", color = Color(0xFFC4CAD2), fontSize = 12.sp)
        }

        if (installed) {
            Text(if (engine.isLoaded) "OG AI Ready · On-device" else if (loading) "Loading local model…" else "Model installed",
                color = Color(0xFF70C8B5), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(onClick = {
                scope.launch {
                    engine.close()
                    modelFile.delete()
                    modelFile.resolveSibling("${profile.fileName}.part").delete()
                    installed = false
                    answer = ""
                }
            }) { Text("Uninstall · Free storage") }
            if (engine.isLoaded) {
                OutlinedTextField(value = prompt, onValueChange = { prompt = it },
                    label = { Text("Ask OG") }, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp), minLines = 1, maxLines = 3)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = prompt.isNotBlank() && !generating, onClick = {
                        val question = prompt.trim()
                        prompt = ""
                        answer = ""
                        error = null
                        generating = true
                        generationJob = scope.launch {
                            try {
                                engine.sendMessage(question).collect { chunk -> answer += chunk }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Throwable) {
                                error = failure.message ?: "OG response failed."
                            } finally {
                                generating = false
                            }
                        }
                    }) { Text("Ask") }
                    if (generating) Button(onClick = { engine.cancelGeneration(); generationJob?.cancel() }) { Text("Stop") }
                }
                if (answer.isNotBlank()) Text(answer, color = Color(0xFFE6EAF0), fontSize = 13.sp)
            }
        } else {
            val progress = workInfo?.progress?.getInt(OgModelDownloadWorker.KEY_PERCENT, 0) ?: 0
            val state = workInfo?.state
            if (state == WorkInfo.State.RUNNING) {
                LinearProgressIndicator(progress / 100f, Modifier.fillMaxWidth())
                Text("${progress}% downloaded", color = Color(0xFFC4CAD2), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { workManager.cancelUniqueWork(downloadWorkName) }) { Text("Pause") }
                    Button(onClick = {
workManager.cancelUniqueWork(downloadWorkName)
                        modelFile.resolveSibling("${profile.fileName}.part").delete()
                    }) { Text("Cancel") }
                }
            } else {
                Button(enabled = acceptedTermsFor == profile.name && state != WorkInfo.State.ENQUEUED && state != WorkInfo.State.BLOCKED,
                    onClick = { enqueueModelDownload(workManager, profile, downloadWorkName) }) {
                    Text(if (state == WorkInfo.State.CANCELLED && modelFile.resolveSibling("${profile.fileName}.part").length() > 0) "Resume OG AI download" else "Install OG AI")
                }
                Text("Downloads only on an unmetered connection; SHA-256 is checked before activation.",
                    color = Color(0xFFA7AFBA), fontSize = 11.sp)
            }
        }
        error?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
        Spacer(Modifier.height(2.dp))
    }
}

private fun enqueueModelDownload(workManager: WorkManager, profile: OgModelProfile, workName: String) {
    val request = OneTimeWorkRequestBuilder<OgModelDownloadWorker>()
        .setInputData(workDataOf(OgModelDownloadWorker.KEY_PROFILE to profile.name))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
        .addTag(workName)
        .build()
    workManager.enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, request)
}

private const val DOWNLOAD_WORK_NAME = "og-balanced-model-download"

package com.ios27.island.ai

import java.io.File

/** Model weights stay in app-private storage and are never packaged in the APK. */
enum class OgModelProfile(
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedBytes: Long,
    val sha256: String,
    val licenseNotice: String
) {
    COMPACT_QWEN_06B(
        displayName = "Compact · Qwen3 0.6B",
        fileName = "qwen3-0.6b.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/8414150f2e9dcc82449bcc9c5abc404b399a4d06/Qwen3-0.6B.litertlm",
        expectedBytes = 614_236_160L,
        sha256 = "555579ff2f4fd13379abe69c1c3ab5200f7338bc92471557f1d6614a6e5ab0b4",
        licenseNotice = "Qwen3 is provided under the Apache-2.0 license."
    ),
    BALANCED_GEMMA_1B(
        displayName = "Balanced · Gemma 3 1B INT4",
        fileName = "gemma3-1b-it-int4.litertlm",
        downloadUrl = "https://huggingface.co/cuesetac/gemma-3-1b-it-litertlm/resolve/main/Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm",
        expectedBytes = 584_417_280L,
        sha256 = "1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be",
        licenseNotice = "Gemma 3 is subject to Google’s Gemma Terms of Use and Prohibited Use Policy."
    );

    fun fileIn(directory: File): File = File(directory, fileName)
}

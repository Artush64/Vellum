package com.designviewer.app

import java.io.File

object TestSampleLoader {
    fun resolveSampleFile(fileName: String): File {
        val candidates = listOf(
            File("../test_samples/$fileName"),
            File("test_samples/$fileName"),
            File("../../test_samples/$fileName")
        )
        return candidates.firstOrNull { it.exists() && it.isFile }
            ?: error("Could not locate test sample '$fileName' from working dir '${File(".").absolutePath}'")
    }

    fun loadSampleBytes(fileName: String): ByteArray {
        return resolveSampleFile(fileName).readBytes()
    }
}

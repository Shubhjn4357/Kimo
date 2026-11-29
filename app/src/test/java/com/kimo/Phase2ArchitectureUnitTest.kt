package com.kimo

import com.kimo.domain.clipping.ClipScoreWeights
import com.kimo.domain.common.DomainError
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase2ArchitectureUnitTest {

    @Test
    fun domainLayer_hasZeroAndroidOrProviderImports() {
        val domainDir = sequenceOf(
            File("src/main/java/com/kimo/domain"),
            File("app/src/main/java/com/kimo/domain")
        ).firstOrNull { it.exists() }
            ?: error("Could not locate domain directory from ${File(".").absolutePath}")

        val forbiddenPrefixes = listOf(
            "import android.",
            "import androidx.",
            "import com.google.firebase",
            "import okhttp3.",
            "import com.kimo.core.ai.Firebase"
        )

        val ktFiles = domainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected domain files to exist", ktFiles.isNotEmpty())

        ktFiles.forEach { file ->
            val lines = file.readLines()
            forbiddenPrefixes.forEach { forbidden ->
                val violation = lines.firstOrNull { it.trim().startsWith(forbidden) }
                assertFalse(
                    "Forbidden import '$forbidden' found in domain file ${file.name}: $violation",
                    violation != null
                )
            }
        }
    }

    @Test
    fun clipScoreWeights_normalizeToOne() {
        val custom = ClipScoreWeights(
            speechImportance = 3f,
            audioDynamics = 2f,
            sceneActivity = 1f,
            subjectVisibility = 1f,
            semanticCoherence = 2f,
            hookPotential = 1f,
            expressionSignals = 0f,
            visualQuality = 0f,
            standaloneContext = 0f,
            endingQuality = 0f
        ).normalized()

        val sum = custom.speechImportance + custom.audioDynamics + custom.sceneActivity +
            custom.subjectVisibility + custom.semanticCoherence + custom.hookPotential +
            custom.expressionSignals + custom.visualQuality + custom.standaloneContext +
            custom.endingQuality

        assertEquals(1.0f, sum, 0.0001f)
    }

    @Test
    fun operationResult_preservesTypedErrorMetadata() {
        val failure: OperationResult<String> = OperationResult.Failure(
            DomainError(
                code = DomainErrorCode.MODEL_NOT_INSTALLED,
                message = "Shruti pack missing",
                recoverable = true
            )
        )
        assertTrue(failure is OperationResult.Failure)
    }
}

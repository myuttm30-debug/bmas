package com.example

import com.example.data.LoadingStageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadingStageStateUnitTest {

    @Test
    fun defaultLoadingStageHasFullSocietyNameAndValidProgress() {
        val state = LoadingStageState()
        assertEquals(0, state.stepIndex)
        assertTrue(state.titleBn.contains("বন্ধু মহল আস্থা সমিতি"))
        assertTrue(state.subtitleEn.contains("Bondhu Mohol Astha Somiti"))
        assertTrue(state.progress in 0f..1f)
    }

    @Test
    fun loadingStagesProgressMonotonicallyFromStartToReady() {
        val stages = listOf(
            LoadingStageState(
                stepIndex = 0,
                titleBn = "বন্ধু মহল আস্থা সমিতিতে স্বাগতম",
                subtitleEn = "Welcome to Bondhu Mohol Astha Somiti",
                progress = 0.22f
            ),
            LoadingStageState(
                stepIndex = 1,
                titleBn = "আপনার অ্যাকাউন্ট লোড হচ্ছে...",
                subtitleEn = "Loading Your Account...",
                progress = 0.45f
            ),
            LoadingStageState(
                stepIndex = 2,
                titleBn = "সমিতির ডেটা সিঙ্ক হচ্ছে...",
                subtitleEn = "Synchronizing Data...",
                progress = 0.72f
            ),
            LoadingStageState(
                stepIndex = 3,
                titleBn = "আপনার ড্যাশবোর্ড প্রস্তুত হচ্ছে...",
                subtitleEn = "Preparing Your Dashboard...",
                progress = 0.90f
            ),
            LoadingStageState(
                stepIndex = 4,
                titleBn = "প্রায় প্রস্তুত...",
                subtitleEn = "Almost Ready...",
                progress = 1.0f
            )
        )

        for (i in 1 until stages.size) {
            assertTrue("Step index must increase", stages[i].stepIndex > stages[i - 1].stepIndex)
            assertTrue("Progress must increase honestly", stages[i].progress > stages[i - 1].progress)
            assertTrue("Progress must stay in 0..1", stages[i].progress in 0f..1f)
            assertTrue("Bengali title must not be blank", stages[i].titleBn.isNotBlank())
            assertTrue("English subtitle must not be blank", stages[i].subtitleEn.isNotBlank())
        }
        assertEquals(1.0f, stages.last().progress, 0.0001f)
    }
}

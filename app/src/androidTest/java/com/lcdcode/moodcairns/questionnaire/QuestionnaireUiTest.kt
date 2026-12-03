package com.lcdcode.moodcairns.questionnaire

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lcdcode.moodcairns.MainActivity
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.notifications.PromptAlarmReceiver
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestionnaireUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun preservesDraftAcrossRecreationAndHidesQuestionnaireBehindLock() {
        try {
            exerciseQuestionnaire()
        } catch (failure: Throwable) {
            Log.e("AssessmentUiTest", "Questionnaire check failed", failure)
            throw failure
        }
    }

    private fun exerciseQuestionnaire() {
        val pin = "827361"
        waitFor(R.string.set_pin_title)
        ui.onNode(hasText("PIN (", substring = true) and hasSetTextAction()).performTextInput(pin)
        ui.onNode(hasText(str(R.string.set_pin_confirm_label)) and hasSetTextAction()).performTextInput(pin)
        ui.activityRule.scenario.onActivity { activity ->
            activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        ui.onNodeWithText(str(R.string.set_pin_save)).performClick()
        waitFor(R.string.assessment_start)
        Log.i("AssessmentUiTest", "Opened Today after PIN setup")
        verifyAbcJournal()
        ui.onAllNodesWithText(str(R.string.assessment_start)).onLast().performClick()
        waitFor(R.string.assessment_enable)
        ui.onNodeWithText(str(R.string.assessment_enable)).performScrollTo().performClick()
        waitFor(R.string.assessment_start)
        verifyScheduleDeletion()
        ui.onNodeWithText(str(R.string.assessment_start)).performClick()
        waitFor(R.string.assessment_library)
        waitFor(R.string.assessment_start)
        ui.onAllNodesWithText(str(R.string.assessment_start)).onLast().performScrollTo().performClick()
        ui.waitUntil(20_000) { ui.onAllNodesWithText("Today my mood is changeable.").fetchSemanticsNodes().isNotEmpty() }

        val zero = hasText("0 · Not at all / Rarely") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        ui.onNode(zero).performScrollTo().assertIsNotSelected().performClick()
        ui.waitUntil(20_000) {
            ui.onAllNodes(zero and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        Log.i("AssessmentUiTest", "Selected and saved the first response")
        ui.activityRule.scenario.recreate()
        ui.onNode(zero).performScrollTo().assertIsSelected()
        Log.i("AssessmentUiTest", "Restored the response after activity recreation")
        ui.onNodeWithText(str(R.string.assessment_next)).performScrollTo().performClick()
        ui.onNodeWithText("Today I feel irritable.").assertExists()

        ui.activityRule.scenario.onActivity { activity -> activity.lockManager.lockNow() }
        waitFor(R.string.lock_title)
        Log.i("AssessmentUiTest", "Locked the running assessment")
        ui.activityRule.scenario.onActivity { activity ->
            val tap = Intent(activity, MainActivity::class.java).apply {
                action = PromptAlarmReceiver.ACTION_OPEN_ASSESSMENT
                data = Uri.fromParts("assessment", "c0ef5052-6277-4e31-b22f-20a9c8b3cb2e", null)
            }
            val launchIntent = activity.intent
            try {
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, tap)
            } finally {
                // ActivityScenario matches lifecycle callbacks against the original launch intent.
                // The tap is already queued by MainActivity when onNewIntent returns.
                activity.intent = launchIntent
            }
        }
        ui.onNodeWithText(str(R.string.lock_title)).assertExists()
        ui.onNodeWithText("Today I feel irritable.").assertDoesNotExist()
        ui.onNodeWithText("Activation").assertDoesNotExist()
        Log.i("AssessmentUiTest", "Confirmed the deep link stays private while locked")
    }

    private fun verifyAbcJournal() {
        ui.onNodeWithText(str(R.string.abc_title)).performClick()
        ui.onNodeWithText(str(R.string.abc_new)).performClick()
        waitFor(R.string.abc_situation)
        val situation = "A meeting started late"
        val thought = "They forgot about me"
        entryField(R.string.abc_situation, situation)
        entryField(R.string.abc_thought, thought)
        val fear = str(R.string.abc_emotion_fear)
        val relief = str(R.string.abc_emotion_relief)
        ui.onNodeWithText(fear).performScrollTo().performClick()
        ui.onNodeWithText(relief).performScrollTo().performClick()
        val link = hasText(str(R.string.abc_link_preview, thought, "Relief and Fear"))
        ui.onNode(link).performScrollTo().assertIsDisplayed()
        entryField(R.string.abc_evidence_against, "The invitation was still active")
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText(fear).performScrollTo().assertIsSelected()
        ui.onNodeWithText(relief).performScrollTo().assertIsSelected()
        ui.onNodeWithText(str(R.string.common_save)).performClick()
        ui.waitUntil(20_000) {
            ui.onAllNodesWithText(situation).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText(situation).performClick()
        ui.onNodeWithText("The invitation was still active").assertExists()
        entryField(R.string.abc_situation, "Edited meeting")
        ui.onNodeWithText(str(R.string.common_save)).performClick()
        ui.waitUntil(20_000) {
            ui.onAllNodesWithText("Edited meeting").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Edited meeting").performClick()
        entryField(R.string.abc_situation, "Unsaved change")
        ui.onNodeWithContentDescription(str(R.string.common_back)).performClick()
        ui.onNodeWithText(str(R.string.abc_discard_action)).performClick()
        ui.onNodeWithText("Edited meeting").performClick()
        ui.onNodeWithText(str(R.string.abc_delete)).performScrollTo().performClick()
        ui.onNodeWithText(str(R.string.common_delete)).performClick()
        waitFor(R.string.abc_empty)

        ui.onNodeWithText(str(R.string.assessment_settings)).performClick()
        ui.onNodeWithText("Legacy mood tools").assertDoesNotExist()
        ui.onNodeWithText(str(R.string.assessment_manage_tags)).performScrollTo().performClick()
        ui.onNodeWithContentDescription(str(R.string.common_back)).performClick()
        ui.onNodeWithText(str(R.string.assessment_today)).performClick()
        Log.i("AssessmentUiTest", "Created, edited, discarded and deleted an ABC entry")
    }

    private fun entryField(label: Int, value: String) {
        ui.onNode(hasText(str(label)) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
        ui.activityRule.scenario.onActivity { activity ->
            activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
    }

    private fun verifyScheduleDeletion() {
        ui.onNodeWithContentDescription(str(R.string.common_back)).performClick()
        ui.onNodeWithText(str(R.string.assessment_settings)).performClick()
        val schedule = hasText(str(R.string.assessment_schedule_fixed), substring = true)
        ui.waitUntil(20_000) { ui.onAllNodes(schedule).fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(schedule).performScrollTo().performClick()
        ui.onNodeWithText(str(R.string.assessment_delete_schedule)).performScrollTo().performClick()
        ui.onNodeWithText(str(R.string.common_delete)).performClick()
        ui.waitUntil(20_000) { ui.onAllNodes(schedule).fetchSemanticsNodes().isEmpty() }
        ui.onNodeWithText(str(R.string.assessment_today)).performClick()
        val promptPrefix = str(R.string.assessment_occurrence, "TIME", "STATUS").substringBefore("TIME")
        val prompt = hasText(promptPrefix, substring = true)
        ui.onNode(prompt).assertDoesNotExist()
    }

    private fun waitFor(id: Int) {
        val value = str(id)
        ui.waitUntil(20_000) { ui.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun str(id: Int, vararg args: Any) = ui.activity.getString(id, *args)
}

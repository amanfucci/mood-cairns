package com.lcdcode.moodcairns.questionnaire

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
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
        val pin = "827361"
        waitFor(R.string.set_pin_title)
        ui.onNode(hasText("PIN (", substring = true) and hasSetTextAction()).performTextInput(pin)
        ui.onNode(hasText(str(R.string.set_pin_confirm_label)) and hasSetTextAction()).performTextInput(pin)
        ui.runOnUiThread {
            ui.activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(ui.activity.window.decorView.windowToken, 0)
        }
        ui.onNodeWithText(str(R.string.set_pin_save)).performClick()
        waitFor(R.string.assessment_start)
        ui.onAllNodesWithText(str(R.string.assessment_start)).onLast().performClick()
        waitFor(R.string.assessment_enable)
        ui.onNodeWithText(str(R.string.assessment_enable)).performScrollTo().performClick()
        waitFor(R.string.assessment_start)
        ui.onAllNodesWithText(str(R.string.assessment_start)).onLast().performScrollTo().performClick()
        ui.waitUntil(20_000) { ui.onAllNodesWithText("Today my mood is changeable.").fetchSemanticsNodes().isNotEmpty() }

        val zero = hasText("0 · Not at all / Rarely") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        ui.onNode(zero).performScrollTo().assertIsNotSelected().performClick()
        ui.waitUntil(20_000) {
            ui.onAllNodes(zero and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        ui.activityRule.scenario.recreate()
        ui.onNode(zero).performScrollTo().assertIsSelected()
        ui.onNodeWithText(str(R.string.assessment_next)).performScrollTo().performClick()
        ui.onNodeWithText("Today I feel irritable.").assertExists()

        ui.runOnUiThread { ui.activity.lockManager.lockNow() }
        waitFor(R.string.lock_title)
        ui.activityRule.scenario.onActivity { activity ->
            activity.startActivity(Intent(activity, MainActivity::class.java).apply {
                action = PromptAlarmReceiver.ACTION_OPEN_ASSESSMENT
                data = Uri.fromParts("assessment", "c0ef5052-6277-4e31-b22f-20a9c8b3cb2e", null)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            })
        }
        ui.onNodeWithText(str(R.string.lock_title)).assertExists()
        ui.onNodeWithText("Today I feel irritable.").assertDoesNotExist()
        ui.onNodeWithText("Activation").assertDoesNotExist()
    }

    private fun waitFor(id: Int) {
        val value = str(id)
        ui.waitUntil(20_000) { ui.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun str(id: Int) = ui.activity.getString(id)
}

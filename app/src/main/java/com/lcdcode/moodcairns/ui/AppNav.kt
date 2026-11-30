package com.lcdcode.moodcairns.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lcdcode.moodcairns.ui.questionnaire.*
import com.lcdcode.moodcairns.ui.abc.AbcEditorScreen
import com.lcdcode.moodcairns.ui.abc.AbcJournalScreen
import com.lcdcode.moodcairns.ui.about.AboutScreen
import com.lcdcode.moodcairns.ui.about.LicensesScreen
import com.lcdcode.moodcairns.ui.backup.BackupScreen
import com.lcdcode.moodcairns.ui.journal.JournalHistoryScreen
import com.lcdcode.moodcairns.ui.journal.JournalScreen
import com.lcdcode.moodcairns.ui.journal.JournalViewModel
import com.lcdcode.moodcairns.ui.settings.ChangePinScreen
import com.lcdcode.moodcairns.ui.settings.SettingsScreen
import com.lcdcode.moodcairns.ui.tags.TagEditScreen
import com.lcdcode.moodcairns.ui.tags.TagListScreen
import java.time.LocalDate

data class AssessmentLink(val occurrenceId: String?)

object Routes {
    const val TODAY = "today"
    const val ABC = "abc_journal"
    const val ABC_EDITOR = "abc_editor"
    const val ASSESSMENT_HISTORY = "assessment_history"
    const val ANALYTICS = "assessment_analytics"
    const val ASSESSMENT_SETTINGS = "assessment_settings"
    const val LIBRARY = "assessment_library"
    const val SESSION = "session"
    const val OCCURRENCE = "occurrence"
    const val ASSESSMENT_MERGE = "assessment_merge"
    const val BACKUP = "backup"
    const val SETTINGS = "settings"
    const val CHANGE_PIN = "change_pin"
    const val TAGS = "tags"
    const val TAG_EDIT = "tag_edit"
    const val ABOUT = "about"
    const val LICENSES = "licenses"
    const val JOURNAL = "journal"
    const val JOURNAL_HISTORY = "journal_history"

    /** Today's page when [day] is null. */
    fun journal(day: LocalDate? = null) =
        "$JOURNAL?${JournalViewModel.ARG_DAY}=${day?.toString().orEmpty()}"
    fun tagEdit(id: Long? = null, categoryId: String? = null) =
        "$TAG_EDIT?tagId=${id ?: 0L}&category=${Uri.encode(categoryId.orEmpty())}"
}

@Composable
fun AppNav(
    modifier: Modifier = Modifier,
    assessmentLink: AssessmentLink? = null,
    onAssessmentLinkConsumed: () -> Unit = {},
) {
    // Start a new back stack after upgrading from builds with the retired destinations.
    val nav = key("assessment-navigation-v2") { rememberNavController() }

    LaunchedEffect(assessmentLink) {
        if (assessmentLink != null) {
            val route = assessmentLink.occurrenceId?.let { "${Routes.OCCURRENCE}/$it" } ?: Routes.LIBRARY
            nav.navigate(route) { launchSingleTop = true }
            onAssessmentLinkConsumed()
        }
    }

    val openTab: (AssessmentTab) -> Unit = { tab ->
        val route = when (tab) {
            AssessmentTab.TODAY -> Routes.TODAY
            AssessmentTab.HISTORY -> Routes.ASSESSMENT_HISTORY
            AssessmentTab.ANALYTICS -> Routes.ANALYTICS
            AssessmentTab.ABC -> Routes.ABC
            AssessmentTab.SETTINGS -> Routes.ASSESSMENT_SETTINGS
        }
        nav.navigate(route) {
            popUpTo(Routes.TODAY) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val library: () -> Unit = { nav.navigate(Routes.LIBRARY) { launchSingleTop = true } }
    val openSession: (String) -> Unit = { id ->
        nav.navigate("${Routes.SESSION}/$id") { launchSingleTop = true }
    }

    val openBackup: () -> Unit = { nav.navigate(Routes.BACKUP) { launchSingleTop = true } }

    NavHost(navController = nav, startDestination = Routes.TODAY, modifier = modifier) {
        composable(Routes.TODAY) { AssessmentToday(openTab, library, openSession, openBackup) }
        composable(Routes.ASSESSMENT_HISTORY) { AssessmentHistory(openTab, openSession) }
        composable(Routes.ANALYTICS) { AssessmentAnalytics(openTab) }
        composable(Routes.ABC) {
            AbcJournalScreen(openTab, openEditor = { id ->
                nav.navigate("${Routes.ABC_EDITOR}?abcId=${id.orEmpty()}") { launchSingleTop = true }
            })
        }
        composable(
            "${Routes.ABC_EDITOR}?abcId={abcId}",
            arguments = listOf(navArgument("abcId") { type = NavType.StringType; defaultValue = "" }),
        ) { AbcEditorScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.ASSESSMENT_SETTINGS) {
            AssessmentSettings(openTab, library,
                openBackup = openBackup,
                openTags = { nav.navigate(Routes.TAGS) },
                openJournal = { nav.navigate(Routes.journal()) },
                openJournalHistory = { nav.navigate(Routes.JOURNAL_HISTORY) },
                openAbout = { nav.navigate(Routes.ABOUT) },
                openPrivacy = { nav.navigate(Routes.SETTINGS) },
                openMerge = { nav.navigate(Routes.ASSESSMENT_MERGE) })
        }
        composable(Routes.LIBRARY) { AssessmentLibrary({ nav.popBackStack() }, openSession) }
        composable(Routes.ASSESSMENT_MERGE) { AssessmentMergeScreen(back = { nav.popBackStack() }) }
        composable("${Routes.SESSION}/{sessionId}",
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType })) {
            AssessmentDetailScreen({ nav.popBackStack() })
        }
        composable("${Routes.OCCURRENCE}/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            AssessmentToday(openTab, library, { id ->
                nav.navigate("${Routes.SESSION}/$id") {
                    popUpTo(entry.destination.id) { inclusive = true }
                    launchSingleTop = true
                }
            }, openBackup, occurrenceLink = entry.arguments?.getString("id"))
        }

        composable(
            route = "${Routes.JOURNAL}?${JournalViewModel.ARG_DAY}={${JournalViewModel.ARG_DAY}}",
            arguments = listOf(
                navArgument(JournalViewModel.ARG_DAY) {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) {
            JournalScreen(onBack = { nav.popBackStack() })
        }

        composable(Routes.JOURNAL_HISTORY) {
            JournalHistoryScreen(
                onBack = { nav.popBackStack() },
                onOpenDay = { nav.navigate(Routes.journal(it)) },
            )
        }

        composable(Routes.ABOUT) {
            AboutScreen(
                onBack = { nav.popBackStack() },
                onLicenses = { nav.navigate(Routes.LICENSES) },
            )
        }

        composable(Routes.LICENSES) {
            LicensesScreen(onBack = { nav.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onChangePin = { nav.navigate(Routes.CHANGE_PIN) },
            )
        }

        composable(Routes.CHANGE_PIN) {
            ChangePinScreen(onBack = { nav.popBackStack() })
        }

        composable(Routes.BACKUP) {
            BackupScreen(onBack = { nav.popBackStack() })
        }

        composable(Routes.TAGS) {
            TagListScreen(
                onBack = { nav.popBackStack() },
                onAdd = { categoryId -> nav.navigate(Routes.tagEdit(categoryId = categoryId)) },
                onEdit = { id -> nav.navigate(Routes.tagEdit(id)) },
            )
        }

        composable(
            route = "${Routes.TAG_EDIT}?tagId={tagId}&category={category}",
            arguments = listOf(
                navArgument("tagId") { type = NavType.LongType; defaultValue = 0L },
                navArgument("category") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            TagEditScreen(onBack = { nav.popBackStack() })
        }
    }
}

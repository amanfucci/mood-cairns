package com.lcdcode.moodcairns.ui.questionnaire

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lcdcode.moodcairns.R
import com.lcdcode.moodcairns.backup.AssessmentMerge
import com.lcdcode.moodcairns.backup.AssessmentMergeResult
import com.lcdcode.moodcairns.backup.MergeChoice
import com.lcdcode.moodcairns.security.LockManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class AssessmentMergeModel @Inject constructor(
    private val merger: AssessmentMerge,
    private val lockManager: LockManager,
) : ViewModel() {
    val result = MutableStateFlow<AssessmentMergeResult?>(null)
    val busy = MutableStateFlow(false)

    fun prepareFilePicker() = lockManager.suppressLockForFilePicker()

    fun submit(uri: Uri, passphrase: CharArray, choice: MergeChoice) {
        if (busy.value) {
            passphrase.fill('\u0000')
            return
        }
        busy.value = true
        viewModelScope.launch {
            try {
                result.value = withContext(Dispatchers.IO) { merger.import(uri, passphrase, choice) }
            } finally {
                passphrase.fill('\u0000')
                busy.value = false
            }
        }
    }
}

@Composable
fun AssessmentMergeScreen(back: () -> Unit, model: AssessmentMergeModel = hiltViewModel()) {
    var uri by remember { mutableStateOf<Uri?>(null) }
    var passphrase by remember { mutableStateOf("") }
    val result by model.result.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) {
            uri = it
            passphrase = ""
            model.result.value = null
        }
    }
    fun submit(choice: MergeChoice) {
        val document = uri ?: return
        model.submit(document, passphrase.toCharArray(), choice)
        passphrase = ""
    }
    AssessmentPage(R.string.assessment_merge, back) {
        Text(stringResource(R.string.assessment_merge_notice))
        Button(onClick = {
            model.prepareFilePicker()
            picker.launch(arrayOf("*/*"))
        }, enabled = !busy) {
            Text(stringResource(R.string.assessment_choose_backup))
        }
        val conflict = result == AssessmentMergeResult.Conflict
        if (uri != null && result != AssessmentMergeResult.Merged) {
            OutlinedTextField(passphrase, { passphrase = it }, enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text(stringResource(R.string.assessment_merge_secret)) })
            if (conflict) {
                Text(stringResource(R.string.assessment_merge_conflict))
                Button(enabled = passphrase.isNotEmpty() && !busy, onClick = { submit(MergeChoice.KeepLocal) }) {
                    Text(stringResource(R.string.assessment_merge_keep))
                }
                OutlinedButton(enabled = passphrase.isNotEmpty() && !busy, onClick = { submit(MergeChoice.UseBackup) }) {
                    Text(stringResource(R.string.assessment_merge_use))
                }
            } else {
                Button(enabled = passphrase.isNotEmpty() && !busy, onClick = { submit(MergeChoice.Ask) }) {
                    Text(stringResource(R.string.assessment_merge))
                }
            }
        }
        when (result) {
            AssessmentMergeResult.Merged -> Text(stringResource(R.string.assessment_merge_success))
            AssessmentMergeResult.Failure -> ActionError(true)
            AssessmentMergeResult.MissingTags -> Text(stringResource(R.string.assessment_merge_tags))
            else -> Unit
        }
    }
}

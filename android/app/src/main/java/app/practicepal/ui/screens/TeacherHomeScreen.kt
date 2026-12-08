package app.practicepal.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.ui.Screen
import app.practicepal.ui.SecondaryButton

/** Teacher mode home. Later phases add the classroom hub, quizzes and sync. */
@Composable
fun TeacherHomeScreen(
    lang: Lang,
    onLang: (Lang) -> Unit,
    onExit: () -> Unit,
    sections: @Composable () -> Unit = {},
) {
    Screen(stringResource(R.string.teacher_mode), lang, onLang) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            sections()
            SecondaryButton(stringResource(R.string.exit_teacher_mode), onExit)
        }
    }
}

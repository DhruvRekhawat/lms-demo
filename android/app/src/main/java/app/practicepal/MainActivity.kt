package app.practicepal

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.practicepal.session.Session
import app.practicepal.ui.PracticePalTheme
import app.practicepal.ui.PracticePalUi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a force-close, put the signed-in student back where they were.
        if (graph.sessions.session.value is Session.SignedOut) graph.sessions.restore()
        setContent {
            PracticePalTheme { PracticePalUi(graph) }
        }
    }

    /** Every touch counts as activity for the 2-minute idle sign-out. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) graph.sessions.touch()
        return super.dispatchTouchEvent(ev)
    }
}

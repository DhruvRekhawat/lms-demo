package app.practicepal.ui

import androidx.compose.runtime.mutableStateListOf

sealed interface Route {
    data object SharedDevice : Route
    data object ScanCard : Route
    data object TeacherPin : Route
    data object StudentHome : Route
    data object TeacherHome : Route
    data object Quiz : Route
    data class QuizDone(val timedOut: Boolean) : Route
    data object CreateQuiz : Route
    data object ScanHotspot : Route
    data object Practice : Route
    data object Progress : Route
}

/** A small back stack; screens are chosen by the top route. */
class Navigator(root: Route) {
    private val stack = mutableStateListOf(root)
    val current: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(route: Route) {
        if (current != route) stack.add(route)
    }

    fun back() {
        if (canGoBack) stack.removeAt(stack.lastIndex)
    }

    fun reset(root: Route, vararg then: Route) {
        stack.clear()
        stack.add(root)
        stack.addAll(then)
    }
}

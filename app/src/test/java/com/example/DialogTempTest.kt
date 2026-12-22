package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.*
import com.example.ui.screens.AddPlaylistDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class DialogTempTest {
    @get:Rule val rule = createComposeRule()
    private fun run(name: String, title: String = "Titre", content: @Composable () -> Unit) {
        var n = 0
        var result = "ok"
        try {
            rule.setContent { SideEffect { n++ }; content() }
            rule.onNodeWithText(title).assertExists()
        } catch (e: Throwable) { result = e.javaClass.simpleName }
        println("DIAG $name $result compositions=$n")
    }
    @Test fun a() = run("dialogue") { AlertDialog({}, {}, title = { Text("Titre") }, text = { OutlinedTextField("", {}) }) }
    @Test fun b() = run("champ-focus-sans-dialogue") { FocusField(); Text("Titre") }
    @Test fun c() = run("dialogue-focus") { AlertDialog({}, {}, title = { Text("Titre") }, text = { FocusField() }) }
    @Test fun d() = run("dialogue-scroll") { AlertDialog({}, {}, title = { Text("Titre") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { OutlinedTextField("", {}) } }) }
    @Test fun e() = run("mien", "Ajouter une playlist") { AddPlaylistDialog({}, { _, _, _, _, _, _ -> }) }
    @Composable private fun FocusField() {
        val r = remember { FocusRequester() }
        OutlinedTextField("", {}, modifier = Modifier.focusRequester(r))
        LaunchedEffect(Unit) { r.requestFocus() }
    }
}

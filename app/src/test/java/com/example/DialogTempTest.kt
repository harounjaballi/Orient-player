package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.espresso.IdlingPolicies
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DialogTempTest {
    @get:Rule val rule = createComposeRule()
    private fun run(field: Boolean) {
        IdlingPolicies.setMasterPolicyTimeout(8, TimeUnit.SECONDS)
        var compositions = 0
        rule.setContent {
            AlertDialog(onDismissRequest = {}, title = { Text("Titre") }, confirmButton = {}, text = {
                SideEffect { compositions++ }
                Column { if (field) OutlinedTextField("", {}, label = { Text("x") }) else Text("y") }
            })
        }
        try { rule.onNodeWithText("Titre").assertExists() } finally { println("DIAG field=$field compositions=$compositions") }
    }
    @Test fun avecChamp() = run(true)
    @Test fun sansChamp() = run(false)
}

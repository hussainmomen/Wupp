package com.wa.beastclient.ui.components

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession

/**
 * Gives every text field in [content] an input connection that answers the keyboard with the text
 * it currently holds, so a backspace can't take the space between two words along with the letter
 * the user meant to remove. See [FreshTextInputConnection] for what goes wrong without it.
 *
 * Applied once at the theme root, so it covers the chat composer, every other field in the app and
 * text fields inside dialogs and sheets, without touching any of them.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FreshTextInputFix(content: @Composable () -> Unit) {
    val interceptor = remember {
        object : PlatformTextInputInterceptor {
            override suspend fun interceptStartInputMethod(
                request: PlatformTextInputMethodRequest,
                nextHandler: PlatformTextInputSession
            ): Nothing {
                nextHandler.startInputMethod(object : PlatformTextInputMethodRequest {
                    override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                        return FreshTextInputConnection(request.createInputConnection(outAttributes))
                    }
                })
            }
        }
    }
    InterceptPlatformTextInput(interceptor = interceptor, content = content)
}

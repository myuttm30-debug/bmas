package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.example.auth.AuthSessionSummary
import com.example.ui.components.AccountSignInMethodsCard
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.SomitiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthScreenRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `auth screen displays continue with google only and hides username password phone otp`() {
        composeRule.setContent {
            SomitiTheme(darkTheme = false) {
                AuthScreen(
                    isDarkMode = false,
                    onToggleDarkMode = {},
                    onAuthSuccess = {},
                    enableSilentAutoSignIn = false
                )
            }
        }

        composeRule.onNodeWithTag("auth_login_title").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("auth_google_signin_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Continue with Google").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_google_apply_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Google দিয়ে আবেদন করুন").assertIsDisplayed()

        // Confirm Username/Password and Phone/OTP options are completely absent
        composeRule.onNodeWithTag("auth_username_input").assertDoesNotExist()
        composeRule.onNodeWithTag("auth_password_input").assertDoesNotExist()
        composeRule.onNodeWithText("Send OTP").assertDoesNotExist()
        composeRule.onNodeWithText("মোবাইল নম্বর *").assertDoesNotExist()
    }

    @Test
    fun `account sign in methods card displays google account session without password controls`() {
        composeRule.setContent {
            SomitiTheme(darkTheme = false) {
                AccountSignInMethodsCard(
                    sessionSummary = AuthSessionSummary(
                        uid = "uid-member-1",
                        email = "member@gmail.com",
                        displayName = "Rahim Member",
                        role = "MEMBER",
                        mustChangePassword = false
                    ),
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("account_sign_in_methods_card").assertIsDisplayed()
        composeRule.onNodeWithText("member@gmail.com").assertIsDisplayed()
        composeRule.onNodeWithText("Continue with Google সক্রিয়").assertIsDisplayed()
        composeRule.onNodeWithTag("change_pwd_submit_button").assertDoesNotExist()
    }
}

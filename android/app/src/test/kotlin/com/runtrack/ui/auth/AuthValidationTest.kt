package com.runtrack.ui.auth

import org.junit.Assert.*
import org.junit.Test

class AuthValidationTest {
    private val valid = SignupInput("demo_user", "test-pass", "test-pass", "runner@example.com", "175", "70.5")

    @Test fun blankLoginPromptsForBothFields() {
        assertEquals(mapOf("username" to "아이디를 입력해 주세요.", "password" to "비밀번호를 입력해 주세요."), AuthValidation.login(" ", " "))
    }

    @Test fun loginChecksRequiredInputBeforeCallingTheServer() {
        assertTrue(AuthValidation.login("demo_user", "sample").isEmpty())
        assertEquals("아이디는 공백 없이 입력해 주세요.", AuthValidation.login("demo user", "sample")["username"])
    }

    @Test fun emptySignupIdentifiesEveryMissingField() {
        assertEquals(setOf("username", "password", "confirmation", "email"), AuthValidation.signup(SignupInput("", "", "", "", "", "")).keys)
    }

    @Test fun heightAndWeightCanBeIndependentlyOmitted() {
        assertTrue(AuthValidation.signup(valid.copy(height = "", weight = " ")).isEmpty())
        assertTrue(AuthValidation.signup(valid.copy(height = "")).isEmpty())
        assertTrue(AuthValidation.signup(valid.copy(weight = "")).isEmpty())
    }

    @Test fun ageIsOptionalAndMustBeAWholeNumberInRange() {
        listOf("", " ", "0", "25", " 150 ").forEach {
            assertFalse(AuthValidation.signup(valid.copy(age = it)).containsKey("age"))
        }
        listOf("-1", "151", "25.5", "abc", "1e2").forEach {
            assertTrue(AuthValidation.signup(valid.copy(age = it)).containsKey("age"))
        }
    }

    @Test fun mismatchedConfirmationIsRejected() {
        assertEquals("비밀번호가 일치하지 않아요.", AuthValidation.signup(valid.copy(passwordConfirmation = "different"))["confirmation"])
        assertTrue(AuthValidation.signup(valid).isEmpty())
    }

    @Test fun passwordLengthIsCheckedBeforeTheConfirmation() {
        assertEquals("비밀번호는 8자 이상 입력해 주세요.", AuthValidation.signup(valid.copy(password = "short", passwordConfirmation = "short"))["password"])
    }

    @Test fun emailMustHaveAnAddressAndDomain() {
        listOf("runner@example.com", " user+run@example.co.kr ").forEach { assertFalse(AuthValidation.signup(valid.copy(email = it)).containsKey("email")) }
        listOf("", "runner", "@example.com", "user@", "user name@example.com").forEach { assertTrue(AuthValidation.signup(valid.copy(email = it)).containsKey("email")) }
    }
    @Test fun heightMustBeAWholeNumberOfCentimetres() {
        listOf("99", "251", "175.5", "abc", "-170", "1e2").forEach {
            assertTrue("Expected invalid height: $it", AuthValidation.signup(valid.copy(height = it)).containsKey("height"))
        }
        listOf("100", "175", " 250 ").forEach { assertFalse(AuthValidation.signup(valid.copy(height = it)).containsKey("height")) }
    }

    @Test fun weightRejectsNonNumbersNonFiniteNumbersAndZero() {
        listOf("NaN", "Infinity", "1e2", "70kg", "-1", "0", "0.0").forEach {
            assertTrue("Expected invalid weight: $it", AuthValidation.signup(valid.copy(weight = it)).containsKey("weight"))
        }
        listOf("70", "70.5", " 70.5 ").forEach { assertFalse(AuthValidation.signup(valid.copy(weight = it)).containsKey("weight")) }
    }

    @Test fun usernameCheckNeverClaimsAccountAvailability() {
        assertNull(AuthValidation.usernameError("demo_user"))
        assertEquals("아이디를 입력해 주세요.", AuthValidation.usernameError(""))
        assertNotNull(AuthValidation.usernameError("demo user"))
    }
}

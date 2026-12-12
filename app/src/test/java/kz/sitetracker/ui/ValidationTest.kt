package kz.sitetracker.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ValidationTest {

    @Test
    fun emailMustLookLikeAnEmail() {
        assertNull(validateEmail("ann@example.com"))
        assertNull(validateEmail("  ann@example.com  "))
        listOf("", "   ", "ann", "ann@", "@example.com", "ann@example", "a nn@example.com", "ann@@example.com").forEach {
            assertNotNull("'$it' should be rejected", validateEmail(it))
        }
    }

    @Test
    fun passwordNeedsEightCharactersAndConfirmationMustMatch() {
        assertNull(validatePassword("12345678"))
        assertEquals("At least 8 characters", validatePassword("1234567"))
        assertEquals("Password is required", validatePassword(""))
        assertNotNull(validatePassword("x".repeat(129)))
        assertNull(validatePasswordConfirmation("secret123", "secret123"))
        assertEquals("Passwords do not match", validatePasswordConfirmation("secret123", "secret124"))
        assertEquals("Repeat the password", validatePasswordConfirmation("secret123", ""))
    }

    @Test
    fun siteNameRules() {
        assertNull(validateSiteName("Central Tower"))
        assertEquals("Name is required", validateSiteName("   "))
        assertEquals("At least 3 characters", validateSiteName("ab"))
        assertNotNull(validateSiteName("x".repeat(MAX_SITE_NAME + 1)))
        assertNull(validateSiteName("x".repeat(MAX_SITE_NAME)))
    }

    @Test
    fun optionalSiteFieldsOnlyHaveALengthLimit() {
        assertNull(validateAddress(""))
        assertNull(validateCity(""))
        assertNotNull(validateAddress("x".repeat(MAX_ADDRESS + 1)))
        assertNotNull(validateCity("x".repeat(MAX_CITY + 1)))
    }

    @Test
    fun issueTitleAndDescription() {
        assertNull(validateIssueTitle("Cracked mast"))
        assertEquals("Title is required", validateIssueTitle(""))
        assertEquals("At least 3 characters", validateIssueTitle("ab"))
        assertNull(validateIssueDescription(""))
        assertNotNull(validateIssueDescription("x".repeat(MAX_ISSUE_DESCRIPTION + 1)))
    }

    @Test
    fun personName() {
        assertNull(validatePersonName("Ann"))
        assertEquals("Name is required", validatePersonName("  "))
        assertNotNull(validatePersonName("x".repeat(MAX_PERSON_NAME + 1)))
    }
}

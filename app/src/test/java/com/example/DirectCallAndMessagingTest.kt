package com.example

import com.example.data.DirectChatMessage
import com.example.data.DirectMessageThread
import com.example.data.SocietyConstants
import com.example.data.SocietySettings
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectCallAndMessagingTest {

    @Test
    fun sanitizeDialablePhone_handlesAsciiBengaliSpacesAndInvalidInputs() {
        assertEquals("+8801712345678", PhoneAndInputValidator.sanitizeDialablePhone("01712-345 678"))
        assertEquals("+8801712345678", PhoneAndInputValidator.sanitizeDialablePhone("+৮৮০১৭১২৩৪৫৬৭৮"))
        assertEquals("+8801811223344", PhoneAndInputValidator.sanitizeDialablePhone("০১৮১১-২২৩৩৪৪"))
        assertEquals("+442079460958", PhoneAndInputValidator.sanitizeDialablePhone("+44 20 7946 0958"))
        assertEquals("", PhoneAndInputValidator.sanitizeDialablePhone("12345"))
        assertEquals("", PhoneAndInputValidator.sanitizeDialablePhone("অবৈধ-নম্বর"))
        assertEquals("", PhoneAndInputValidator.sanitizeDialablePhone("   "))
    }

    @Test
    fun societySettingsAndDirectChatModels_haveExpectedDefaultsAndPrefs() {
        val settings = SocietySettings()
        assertTrue(settings.memberCallEnabled)
        assertTrue(settings.memberDirectChatEnabled)
        assertTrue(settings.adminContactHoursNote.isNotBlank())

        val disabledSettings = settings.copy(
            memberCallEnabled = false,
            memberDirectChatEnabled = false,
            adminContactHoursNote = "শুধুমাত্র জরুরি প্রয়োজনে"
        )
        assertFalse(disabledSettings.memberCallEnabled)
        assertFalse(disabledSettings.memberDirectChatEnabled)
        assertEquals("শুধুমাত্র জরুরি প্রয়োজনে", disabledSettings.adminContactHoursNote)

        assertTrue(SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS["directMessage"] == true)
        assertTrue(SocietyConstants.ADMIN_NOTIFICATION_PREF_LABELS.any { it.first == "directMessage" })

        val thread = DirectMessageThread(
            id = "mem_101",
            memberId = "mem_101",
            memberUserId = "uid_101",
            memberCode = "BMAS-101",
            memberName = "মোঃ করিম",
            memberPhone = "01711000111",
            unreadForAdmin = 2,
            unreadForMember = 0
        )
        assertEquals(2, thread.unreadForAdmin)
        assertEquals(0, thread.unreadForMember)

        val msg = DirectChatMessage(
            id = "DCM-100",
            messageCode = BengaliFormatters.generateDirectChatMessageCode(),
            threadId = "mem_101",
            memberId = "mem_101",
            memberUserId = "uid_101",
            senderRole = "MEMBER",
            text = "আসসালামু আলাইকুম",
            readByMember = true,
            readByAdmin = false
        )
        assertTrue(msg.messageCode.startsWith("DCM-"))
        assertTrue(msg.readByMember)
        assertFalse(msg.readByAdmin)
    }

    @Test
    fun formatters_supportDirectMessageCategories() {
        assertEquals("সরাসরি মেসেজ", BengaliFormatters.notificationCategoryLabel("DIRECT_MESSAGE"))
        assertEquals("সদস্য চ্যাট মেসেজ", BengaliFormatters.adminNotifCategoryLabel("DIRECT_MESSAGE"))
    }
}

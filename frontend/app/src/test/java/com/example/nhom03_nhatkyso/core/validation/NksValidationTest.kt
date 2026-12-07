package com.example.nhom03_nhatkyso.core.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NksValidationTest {
    @Test fun validatesEmailDotAtomsAndDomainLabels() {
        assertNull(NksValidation.email("  User+Diary@Sub.Example.vn  "))
        assertEquals("user+diary@sub.example.vn", NksValidation.emailKey(" User+Diary@Sub.Example.vn "))
        listOf("a..b@example.vn", ".a@example.vn", "a@-example.vn", "a@exa_mple.vn", "a@example")
            .forEach { assertNotNull(it, NksValidation.email(it)) }
    }

    @Test fun acceptsVietnameseNamesAndRejectsUnexpectedCharacters() {
        assertNull(NksValidation.fullName("Phan  Mạnh Tùng"))
        assertNull(NksValidation.fullName("Ame\u0301lie D’Anjou"))
        assertNull(NksValidation.displayName("Tùng-24T3"))
        assertNotNull(NksValidation.fullName("Tùng123"))
        assertNotNull(NksValidation.fullName("Tùng\nAnh"))
    }

    @Test fun allowsParagraphsButRejectsNewlinesInHeadingsAndControlCharacters() {
        assertNull(NksValidation.note("Dòng một\nDòng hai"))
        assertNotNull(NksValidation.title("Dòng một\nDòng hai"))
        assertNotNull(NksValidation.categoryName("Dòng một\tDòng hai"))
        assertNotNull(NksValidation.content("Nội dung\u0000 lỗi"))
    }

    @Test fun validatesOtpAndLocalPhotoUris() {
        assertNull(NksValidation.otp("012345"))
        assertNotNull(NksValidation.otp("١٢٣٤٥٦"))
        assertNotNull(NksValidation.otp("012345 "))
        assertNull(NksValidation.photoUri("content://media/external/images/media/1"))
        assertNull(NksValidation.photoUri("file:///data/user/0/moments/Anh%20chup.jpg"))
        assertNotNull(NksValidation.photoUri("https://example.vn/anh.jpg"))
    }
}

package com.example.nhom03_nhatkyso.core.validation

import com.example.nhom03_nhatkyso.domain.model.CategoryRules
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale

/** Quy tắc cho bản nâng cấp validation; không xác thực quyền tài khoản. */
object NksValidation {
    const val SHARE_GROUP_MAX = 40
    const val SHARE_COMMENT_MAX = 500
    const val TITLE_MAX = 120
    const val CONTENT_MAX = 20000
    const val NOTE_MAX = 2000
    const val PLACE_MAX = 200
    const val PHOTOS_MAX = 10
    private val emailLocal = Regex("[a-z0-9!#\$%&'*+/=?^_`{|}~-]+(?:\\.[a-z0-9!#\$%&'*+/=?^_`{|}~-]+)*")
    private val emailDomain = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
    private val sixDigits = Regex("[0-9]{6}")
    private val requestId = Regex("YC-[0-9]{4}-[0-9]{3,6}")
    private val forbiddenControls = Regex("[\\p{Cc}&&[^\\n\\r\\t]]")
    private val multilineSeparators = Regex("[\\p{Cc}\\p{Zl}\\p{Zp}]")
    private val fileUri = Regex("(?:content://[^/\\s]+/|file:///)[^\\p{Cc}\\s]+")
    private val hasLetter = Regex("\\p{L}")
    private val fullNamePattern = Regex("[\\p{L}\\p{M}]+(?:(?: +|[\\p{Pd}'’])[\\p{L}\\p{M}]+)*")
    private val displayNamePattern = Regex("[\\p{L}\\p{M}\\p{N}]+(?:[ \\p{Pd}_.’'][\\p{L}\\p{M}\\p{N}]+)*")
    val moods = setOf("Vui vẻ", "Bình yên", "Hào hứng", "Mệt mỏi", "Buồn", "Lo lắng")
    fun clean(value: String) = Normalizer.normalize(value.trim(), Normalizer.Form.NFC)
    fun emailKey(value: String) = value.trim().lowercase(Locale.ROOT)
    fun fullName(value: String): String? {
        val normalized = clean(value)
        return singleLine(value, "Họ tên", 80, true) ?:
            if (fullNamePattern.matches(normalized) && hasLetter.containsMatchIn(normalized)) null
            else "Họ tên chỉ gồm chữ cái, khoảng trắng, dấu gạch nối hoặc dấu nháy."
    }

    fun displayName(value: String, required: Boolean = false): String? {
        val normalized = clean(value)
        return singleLine(value, "Tên hiển thị", 80, required) ?:
            if (normalized.isEmpty() || displayNamePattern.matches(normalized)) null
            else "Tên hiển thị có thể dùng chữ, số, khoảng trắng, dấu chấm, gạch hoặc nháy."
    }

    fun categoryName(value: String) = singleLine(value, "Tên danh mục", CategoryRules.MAX_NAME, required = true)

    private fun singleLine(value: String, label: String, max: Int, required: Boolean) =
        text(value, label, max, required) ?: if (multilineSeparators.containsMatchIn(value))
            "$label chỉ được nhập trên một dòng." else null

    fun title(value: String) = singleLine(value, "Tiêu đề", TITLE_MAX, required = true)
    fun note(value: String) = text(value, "Ghi chú", NOTE_MAX)
    fun content(value: String) = text(value, "Nội dung", CONTENT_MAX)
    fun place(value: String) = text(value, "Địa điểm", PLACE_MAX)
    fun text(value: String, label: String, max: Int, required: Boolean = false): String? {
        val s = clean(value)
        return when {
            required && s.isBlank() -> "Vui lòng nhập ${label.lowercase(Locale.ROOT)}."
            s.length > max -> "$label tối đa $max ký tự."
            forbiddenControls.containsMatchIn(value) -> "$label chứa ký tự điều khiển không hợp lệ."
            else -> null
        }
    }
    fun shareGroup(value: String) = singleLine(value, "Tên nhóm", SHARE_GROUP_MAX, required = true)

    fun shareMessage(value: String, contribution: Boolean) = if (contribution)
        text(value, "Câu chuyện", NOTE_MAX, required = true)
    else text(value, "Bình luận", SHARE_COMMENT_MAX, required = true)

    fun email(value: String): String? {
        val s = emailKey(value)
        val parts = s.split('@')
        if (s.isEmpty()) return "Vui lòng nhập email."
        if (s.length > 254 || parts.size != 2) return "Email chưa đúng định dạng."
        val local = parts[0]
        val domain = parts[1]
        return if (local.length !in 1..64 || !emailLocal.matches(local) ||
            '.' !in domain || domain.split('.').any { !emailDomain.matches(it) })
            "Email chưa đúng định dạng, ví dụ ten@example.com." else null
    }
    // Đăng nhập không áp quy tắc tạo mới lên mật khẩu cũ. Không trim mật khẩu.
    fun loginPassword(value: String): String? = when {
        value.isEmpty() -> "Vui lòng nhập mật khẩu."
        value.length > 128 -> "Mật khẩu tối đa 128 ký tự."
        else -> null
    }
    fun newPassword(value: String, admin: Boolean = false): String? = when {
        value.isBlank() -> "Vui lòng nhập mật khẩu mới."
        value.length !in 12..128 -> "Mật khẩu cần từ 12 đến 128 ký tự."
        value.any(Char::isISOControl) -> "Mật khẩu không được chứa ký tự điều khiển."
        admin && !(value.any(Char::isUpperCase) && value.any(Char::isLowerCase) &&
                value.any(Char::isDigit) && value.any { !it.isLetterOrDigit() && !it.isWhitespace() }) ->
            "Mật khẩu admin cần chữ hoa, chữ thường, số và ký tự đặc biệt."
        else -> null
    }
    fun confirmation(password: String, repeated: String) =
        if (password == repeated) null else "Mật khẩu xác nhận chưa khớp."
    fun otp(value: String) = if (sixDigits.matches(value)) null else "Nhập đúng 6 chữ số OTP."
    fun pin(value: CharArray) = if (value.size == 6 && value.all { it in '0'..'9' }) null else "Mã PIN phải gồm 6 chữ số."
    fun mood(value: String?): String? = if (value.isNullOrBlank() || value in moods ||
        value in setOf("Vui", "Buồn bã")) null else "Cảm xúc không nằm trong danh sách."
    fun day(value: Long, now: Long = System.currentTimeMillis()): String? = when {
        value <= 0 -> "Ngày ghi nhật ký không hợp lệ."
        startOfDay(value) > startOfDay(now) -> "Không thể ghi nhật ký cho ngày trong tương lai."
        else -> null
    }
    fun dateRange(from: Long, to: Long): String? = when {
        from <= 0 || to <= 0 -> "Chọn đủ ngày bắt đầu và kết thúc."
        from > to -> "Ngày bắt đầu không được sau ngày kết thúc."
        else -> null
    }
    fun startOfDay(value: Long): Long = Calendar.getInstance().apply {
        timeInMillis = value
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    fun location(lat: Double?, lng: Double?, accuracy: Float?): String? = when {
        lat == null && lng == null && accuracy == null -> null
        lat == null || lng == null -> "Vị trí phải có cả vĩ độ và kinh độ."
        !lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0 -> "Tọa độ GPS không hợp lệ."
        accuracy != null && (!accuracy.isFinite() || accuracy < 0f) -> "Sai số GPS không hợp lệ."
        else -> null
    }
    fun photoUri(value: String): String? = when {
        value.isBlank() -> "Hãy chọn hoặc chụp một ảnh."
        value.length > 4096 -> "Đường dẫn ảnh quá dài."
        !fileUri.matches(value) -> "Nguồn ảnh chưa được hỗ trợ."
        else -> null
    }
    fun photos(values: List<String>): String? = when {
        values.size > PHOTOS_MAX -> "Tối đa $PHOTOS_MAX ảnh cho một nhật ký."
        values.distinct().size != values.size -> "Danh sách ảnh đang bị trùng."
        else -> values.firstNotNullOfOrNull(::photoUri)
    }
    fun lockReason(value: String) = text(value, "Lý do khóa", 300, true)
        ?: if (clean(value).length < 5) "Lý do khóa cần ít nhất 5 ký tự." else null
    fun requestCode(value: String) = if (requestId.matches(value.trim())) null
    else "Mã yêu cầu có dạng YC-2026-014."
    fun profile(fullName: String, displayName: String, bio: String) = errors(
        "fullName" to fullName(fullName),
        "displayName" to displayName(displayName),
        "bio" to text(bio, "Giới thiệu", 200)
    )
    fun errors(vararg items: Pair<String, String?>): Map<String, String> =
        items.mapNotNull { (key, message) -> message?.let { key to it } }.toMap()
    fun requireValid(vararg messages: String?) {
        val first = messages.firstOrNull { it != null }
        require(first == null) { first.orEmpty() }
    }
}
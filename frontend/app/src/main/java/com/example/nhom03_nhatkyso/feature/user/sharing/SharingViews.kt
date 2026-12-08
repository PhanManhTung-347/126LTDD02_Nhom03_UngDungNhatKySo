package com.example.nhom03_nhatkyso.feature.user.sharing

import com.example.nhom03_nhatkyso.core.ui.dp
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.LifecycleOwner
import com.example.nhom03_nhatkyso.core.validation.ImageValidation
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.validation.ValidationUi
import com.example.nhom03_nhatkyso.databinding.FragmentSharingBinding
import com.example.nhom03_nhatkyso.databinding.ViewSharingCardBinding
import com.example.nhom03_nhatkyso.databinding.ViewSharingFieldBinding
import com.example.nhom03_nhatkyso.domain.model.ShareGroupType
import com.example.nhom03_nhatkyso.domain.model.SharePermission
import com.example.nhom03_nhatkyso.domain.model.SharedMessage
import com.google.android.material.button.MaterialButton
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView

internal class SharingViews(
    private val binding: FragmentSharingBinding,
    private val inflater: LayoutInflater,
    private val viewOwner: LifecycleOwner
) {
    private val content = binding.shareContent
    private val context = content.context
    private val gap get() = context.resources.getDimensionPixelSize(R.dimen.nks_gap)
    private val radius get() = context.resources.getDimension(R.dimen.nks_radius_share_card)

    private fun dp(value: Int) = context.dp(value)
    private fun color(@ColorRes res: Int) = ContextCompat.getColor(context, res)
    private fun add(view: View, height: Int = LinearLayout.LayoutParams.WRAP_CONTENT) {
        content.addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, height).apply {
            bottomMargin = gap
        })
    }

    fun hero(title: String, subtitle: String = "") {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(color(R.color.nks_white)); cornerRadius = dp(24).toFloat()
                // White surface without a second nested outline.
            }
            elevation = 0f
            setPadding(dp(20), dp(24), dp(20), dp(24))
            addView(textView(title, R.style.TextAppearance_Nks_Heading, R.color.nks_navy).apply {
                textSize = 24f
                minimumHeight = dp(32)
                gravity = Gravity.CENTER_VERTICAL
            })
            if (subtitle.isNotBlank()) {
                addView(textView(subtitle, R.style.TextAppearance_Nks_Body, R.color.nks_secondary),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            }
        }
        add(panel)
    }

    fun comment(message: SharedMessage) =
        add(sharingMessageView(inflater, content, message))

    fun label(value: String) = add(textView(value, R.style.TextAppearance_Nks_Label, R.color.nks_ink))
    fun paragraph(value: String) = add(textView(value, R.style.TextAppearance_Nks_Body, R.color.nks_secondary))
    fun caption(value: String) = add(textView(value, R.style.TextAppearance_Nks_Caption, R.color.nks_secondary))
    fun body(value: String) = add(textView(value, R.style.TextAppearance_Nks_Body, R.color.nks_ink))

    fun card(
        title: String,
        subtitle: String,
        @ColorRes surface: Int = R.color.nks_white,
        type: ShareGroupType? = null,
        selected: Boolean? = null,
        @DrawableRes icon: Int? = null,
        onClick: (() -> Unit)? = null
    ) {
        val card = ViewSharingCardBinding.inflate(inflater, content, false)
        card.cardIcon.isVisible = icon != null
        icon?.let(card.cardIcon::setImageResource)
        card.title.text = title
        card.subtitle.text = subtitle
        card.subtitle.isVisible = subtitle.isNotBlank()
        card.root.radius = dp(24).toFloat()
        card.root.cardElevation = 0f
        card.root.minimumHeight = dp(84)
        card.root.strokeWidth = 0
        card.cardIcon.imageTintList = ColorStateList.valueOf(color(R.color.nks_accent))
        card.root.setCardBackgroundColor(color(type?.surface ?: surface))
        card.chevron.isVisible = onClick != null && selected != true
        if (type != null) {
            card.badge.isVisible = true
            card.badge.text = context.getString(type.initial)
            card.badge.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(type.badge))
            }
            card.badge.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        if (selected == true) {
            card.selectedMark.isVisible = true
            card.selectedMark.setText(R.string.share_check_mark)
            card.root.setStrokeColor(ColorStateList.valueOf(color(R.color.nks_accent)))
            card.root.strokeWidth = dp(2)
            card.root.contentDescription = context.getString(R.string.share_selection, "$title. $subtitle")
        }
        if (onClick != null) {
            card.root.isFocusable = true
            card.root.setOnClickListener { onClick() }
        }
        add(card.root)
    }

    fun field(
        label: String,
        hint: String,
        value: String,
        max: Int,
        multiline: Boolean = false,
        email: Boolean = false,
        validate: (String) -> String?,
        update: (String) -> Unit
    ): TextInputLayout {
        val field = ViewSharingFieldBinding.inflate(inflater, content, false)
        val labelView = textView(label, R.style.TextAppearance_Nks_Label, R.color.nks_ink)
        labelView.labelFor = field.shareInput.id
        add(labelView)
        field.shareInput.apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_TEXT or when {
                email -> InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                multiline -> InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                else -> InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            if (multiline) minimumHeight = dp(144)
            setText(value)
            doAfterTextChanged { update(it?.toString().orEmpty()) }
        }
        ValidationUi.watch(field.root, max, validate)
        add(field.root)
        return field.root
    }

    fun button(title: String, onClick: () -> Unit) {
        val button = inflater.inflate(R.layout.view_sharing_secondary_button, content, false) as MaterialButton
        button.text = title
        button.setOnClickListener { onClick() }
        add(button)
    }

    fun primary(title: String, onClick: () -> Unit) {
        binding.footer.isVisible = true
        com.example.nhom03_nhatkyso.core.ui.PolishUi(context).styleButton(binding.btnSharePrimary)
        binding.btnSharePrimary.text = title
        binding.btnSharePrimary.setOnClickListener { onClick() }
    }

    fun photo(uri: String) {
        val source = uri.toUri()
        if (source.scheme !in setOf("content", "file", "android.resource")) return
        val image = ShapeableImageView(context).apply {
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            shapeAppearanceModel = ShapeAppearanceModel.builder().setAllCornerSizes(radius).build()
            strokeColor = ColorStateList.valueOf(color(R.color.nks_line))
            contentDescription = context.getString(R.string.share_cover)
        }
        add(image, dp(176))
        ImageValidation.preview(viewOwner, image, uri)
    }

    private fun textView(value: String, appearance: Int, @ColorRes foreground: Int) =
        MaterialTextView(context).apply {
            text = value
            setTextAppearance(appearance)
            setTextColor(color(foreground))
            includeFontPadding = false
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context,
                if (appearance == R.style.TextAppearance_Nks_Heading || appearance == R.style.TextAppearance_Nks_Label)
                    R.font.inter_semibold else R.font.inter_regular)
            setLineSpacing(dp(4).toFloat(), 1f)
        }
}

internal val ShareGroupType.label: Int
    get() = when (this) {
        ShareGroupType.FAMILY -> R.string.share_group_family
        ShareGroupType.FRIENDS -> R.string.share_group_friends
        ShareGroupType.PARTNER -> R.string.share_group_partner
    }

private val ShareGroupType.initial: Int
    get() = when (this) {
        ShareGroupType.FAMILY -> R.string.share_family_initial
        ShareGroupType.FRIENDS -> R.string.share_friends_initial
        ShareGroupType.PARTNER -> R.string.share_partner_initial
    }

private val ShareGroupType.surface: Int
    get() = when (this) {
        ShareGroupType.FAMILY -> R.color.nks_soft
        ShareGroupType.FRIENDS -> R.color.share_friends_surface
        ShareGroupType.PARTNER -> R.color.share_partner_surface
    }

private val ShareGroupType.badge: Int
    get() = when (this) {
        ShareGroupType.FAMILY -> R.color.nks_accent
        ShareGroupType.FRIENDS -> R.color.nks_navy
        ShareGroupType.PARTNER -> R.color.share_partner_badge
    }

internal val SharePermission.label: Int
    get() = when (this) {
        SharePermission.VIEW -> R.string.share_view
        SharePermission.INTERACT -> R.string.share_interact
        SharePermission.WRITE_TOGETHER -> R.string.share_write
    }

internal val SharePermission.description: Int
    get() = when (this) {
        SharePermission.VIEW -> R.string.share_view_description
        SharePermission.INTERACT -> R.string.share_interact_description
        SharePermission.WRITE_TOGETHER -> R.string.share_write_description
    }

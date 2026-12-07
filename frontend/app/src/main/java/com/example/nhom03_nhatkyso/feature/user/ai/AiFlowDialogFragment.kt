package com.example.nhom03_nhatkyso.feature.user.ai

import android.content.DialogInterface
import android.content.res.ColorStateList
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.snackbar.Snackbar
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.nhom03_nhatkyso.R
import com.example.nhom03_nhatkyso.core.ui.appContainer
import com.example.nhom03_nhatkyso.databinding.DialogAiFlowBinding
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class AiFlowDialogFragment : DialogFragment() {
    private val vm: AiFlowViewModel by viewModels()
    private var binding: DialogAiFlowBinding? = null
    private var imageJob: Job? = null
    private var applied = false
    private var renderedStage: AiStage? = null
    private lateinit var ui: AiViews

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setStyle(STYLE_NORMAL, R.style.Theme_Nks_Ai_Dialog)
        applied = state?.getBoolean("applied") ?: false
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        return DialogAiFlowBinding.inflate(inflater, container, false).also { binding = it }.root
    }

    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view, state)
        ui = AiViews(requireContext())
        binding!!.btnBack.setOnClickListener { close() }
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        vm.state.observe(viewLifecycleOwner, ::render)
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.let { window ->
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = true; isAppearanceLightNavigationBars = true
            }
        }
        ViewCompat.requestApplyInsets(requireView())
        if (applied || vm.input.owner != (appContainer().session?.id ?: "local")) close()
    }

    private fun render(state: AiState) {
        val b = binding ?: return
        imageJob?.cancel()
        b.content.removeAllViews()
        b.btnPrimary.isEnabled = true
        b.tvToolbar.text = when (vm.input.mode) {
            "week" -> "Nhìn lại tuần của bạn"
            "moment" -> "Gợi ý cho khoảnh khắc"
            else -> "Hỗ trợ viết bằng AI"
        }
        when (state.stage) {
            AiStage.INTRO -> intro()
            AiStage.LOADING -> loading()
            AiStage.ERROR -> failure(state)
            AiStage.RESULT -> result(state)
        }
        add(ui.text(AiUiConfig.label, 12, R.color.nks_stats_purple))
        if (renderedStage != state.stage) {
            b.content.animate().cancel()
            b.content.alpha = .65f
            b.content.animate().alpha(1f).setDuration(160L).start()
        }
        renderedStage = state.stage
    }

    private fun add(view: View) { ui.append(binding!!.content, view) }
    private fun primary(text: String, action: () -> Unit) {
        binding!!.btnPrimary.text = text
        binding!!.btnPrimary.setOnClickListener { action() }
    }
    private fun block(title: String, text: String) = ui.card().apply {
        ui.append(this, ui.text(title, 14, bold = true))
        ui.append(this, ui.text(text), 12)
    }

    private fun intro() {
        val input = vm.input
        when (input.mode) {
            "week" -> {
                add(ui.hero(input.range, "Nhặt lại những\nđiều đáng nhớ", "Một góc nhìn nhẹ nhàng từ những gì bạn đã ghi."))
                add(block("Dữ liệu dùng cho lần này", "${input.counts}\n${input.moods}"))
                add(ui.note("Lần này gửi nội dung nhật ký, cảm xúc tự chọn và danh sách hoạt động hoàn thành trong tuần tới Gemini. Không gửi ảnh, tọa độ GPS hoặc nội dung khoảnh khắc."))
                previewData()
                primary("Tạo bản nhìn lại tuần") { requestGeneration(AiTask.WEEK) }
            }
            "moment" -> {
                add(ui.hero("MỘT BỨC ẢNH, MỘT CÂU CHUYỆN", "Tìm lời cho\nkhoảnh khắc này", "AI giúp bạn gợi ý tên và lời chú thích ngắn."))
                photo()
                add(block("Dữ liệu dùng cho lần này", "Ảnh đang chọn, tên và ghi chú:\n${input.title}\n${input.body.ifBlank { "(Chưa có ghi chú)" }}"))
                add(ui.note("Ảnh sẽ được thu nhỏ và tạo lại thành JPEG, loại bỏ metadata EXIF/GPS trước khi gửi cùng tên và ghi chú. Chi tiết nhìn thấy trong ảnh vẫn có thể tiết lộ thông tin riêng tư."))
                primary("Gợi ý chú thích") { requestGeneration(AiTask.CAPTION) }
            }
            else -> {
                add(ui.hero("DÀNH CHO NHẬT KÝ CỦA BẠN", "Một chút gợi ý,\nvẫn là câu chuyện của bạn", "Chọn cách AI giúp bạn diễn đạt điều muốn lưu lại."))
                add(block("Dữ liệu dùng cho lần này", "Chỉ dùng tiêu đề và nội dung nhật ký đang viết. Ảnh, tọa độ GPS và các nhật ký khác không được gửi."))
                previewData()
                add(ui.row("Chỉnh câu chữ", "Mạch lạc hơn, giữ nguyên sự kiện", R.drawable.ic_nks_edit) { requestGeneration(AiTask.POLISH) })
                add(ui.row("Gợi ý tiêu đề", "3 cách đặt tên cho một ngày", R.drawable.ic_nks_ai_book) { requestGeneration(AiTask.TITLES) })
                add(ui.row("Gợi ý để viết tiếp", "Một vài câu hỏi dành riêng cho bạn", R.drawable.ic_nks_ai_heart) { requestGeneration(AiTask.QUESTIONS) })
                add(ui.button("Tiếp tục tự viết") { close() })
                primary("Tạo bản nháp gợi ý") { requestGeneration(AiTask.DRAFT) }
            }
        }
        consentControl()
        add(ui.note("Gemini có thể tạo thông tin chưa chính xác. Hãy đọc lại kết quả trước khi đưa vào bản viết."))
    }

    private fun consentControl() {
        if (AiUiConfig.previewEnabled) {
            add(ui.note("Đang dùng dữ liệu minh họa cục bộ; không gửi nội dung tới Gemini."))
            return
        }
        add(ui.card(R.color.nks_soft, padding = 16).apply {
            ui.append(this, ui.text("Bạn quyết định nội dung được gửi", 14, bold = true))
            ui.append(this, ui.text(
                "Tính năng này cần Internet. Chỉ gửi dữ liệu được liệt kê ở trên khi bạn đồng ý và nhấn tạo gợi ý.",
                12, R.color.nks_secondary
            ), 8)
            ui.append(this, MaterialCheckBox(context).apply {
                text = "Tôi đồng ý gửi dữ liệu đã chọn tới Gemini để tạo gợi ý."
                textSize = 14f
                typeface = ResourcesCompat.getFont(context, R.font.inter_regular)
                setTextColor(ui.color(R.color.nks_ink))
                buttonTintList = ColorStateList.valueOf(ui.color(R.color.nks_stats_purple))
                minHeight = ui.dp(48)
                isChecked = vm.consented
                setOnCheckedChangeListener { _, checked -> vm.consent(checked) }
            }, 8)
        })
    }

    private fun requestGeneration(task: AiTask) {
        if (!vm.consented && !AiUiConfig.previewEnabled) {
            binding?.let { Snackbar.make(it.root, "Hãy xác nhận đồng ý gửi dữ liệu ở phần cuối màn hình.", Snackbar.LENGTH_LONG).show() }
            binding?.scroll?.post { binding?.scroll?.fullScroll(View.FOCUS_DOWN) }
            return
        }
        vm.generate(task)
    }

    private fun previewData() {
        val panel = block("Nội dung được chọn", "${vm.input.title}\n${vm.input.body}".trim())
        panel.visibility = View.GONE
        add(ui.button("Xem nội dung được chọn") {
            panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        add(panel)
    }

    private fun loading() {
        add(ui.hero("ĐANG TẠO GỢI Ý", "Đang sắp xếp\nnhững dòng của bạn", "Bạn có thể quay lại viết bất cứ lúc nào. Hủy ở đây không đảm bảo yêu cầu đã gửi sẽ được miễn phí."))
        add(ui.card().apply {
            ui.append(this, ui.text("Đang xử lý nội dung đã chọn…", 14, R.color.nks_stats_purple, true))
            listOf(0, 32, 12, 80).forEach { margin ->
                val bar = View(context).apply { background = ui.background(R.color.nks_mood_sad_soft, 6) }
                addView(bar, LinearLayout.LayoutParams(-1, ui.dp(12)).apply {
                    topMargin = ui.dp(16); marginEnd = ui.dp(margin)
                })
            }
            ui.append(this, LinearProgressIndicator(context).apply { isIndeterminate = true })
        })
        add(ui.note("Bản viết hiện tại vẫn được giữ. Kết quả chỉ được đưa vào form sau khi bạn xác nhận.", true))
        primary("Hủy và tiếp tục viết") { close() }
    }

    private fun failure(state: AiState) {
        add(ui.hero("CHƯA TẠO ĐƯỢC GỢI Ý", "Mình thử lại\nsau một chút nhé?", "Nội dung của bạn vẫn còn nguyên."))
        add(block("Thông báo", state.error))
        if (!vm.consented && !AiUiConfig.previewEnabled) consentControl()
        add(ui.button("Tiếp tục tự viết") { close() })
        primary("Thử lại") { requestGeneration(state.task) }
    }

    private fun result(state: AiState) {
        val result = state.suggestion
        when (state.task) {
            AiTask.TITLES -> {
                binding!!.tvToolbar.text = "Một tên gọi cho hôm nay"
                add(ui.hero("AI · GỢI Ý TIÊU ĐỀ", "Bạn thích cách\ngọi nào hơn?", "Chọn một tiêu đề. Nội dung nhật ký vẫn được giữ."))
                result.options.forEachIndexed { index, title ->
                    val selected = state.selected == index
                    add(ui.row(title, if (selected) "Đang chọn · dùng nút bên dưới để áp dụng" else "Nhấn để chọn tiêu đề này",
                        if (selected) R.drawable.ic_nks_ai_check else R.drawable.ic_nks_ai_book, selected) { vm.select(index) })
                }
                add(ui.note("Tiêu đề chỉ được điền vào form khi bạn nhấn Dùng tiêu đề đã chọn.", true))
                primary("Dùng tiêu đề đã chọn") { applyResult("title", result.options.getOrNull(state.selected).orEmpty(), "") }
            }
            AiTask.QUESTIONS -> {
                binding!!.tvToolbar.text = "Gợi ý để viết tiếp"
                add(ui.hero("MỘT KHOẢNG DỪNG NHỎ", "Bắt đầu từ điều\nbạn nhớ rõ nhất", "Không cần trả lời tất cả. Chọn câu hỏi khiến bạn muốn viết."))
                result.options.forEachIndexed { index, question ->
                    val icons = listOf(R.drawable.ic_nks_ai_heart, R.drawable.ic_nks_ai_book, R.drawable.ic_nks_ai_smile)
                    add(ui.row(question, "Chạm để thêm câu hỏi vào bản nháp", icons[index % icons.size]) {
                        applyResult("question", "", question)
                    })
                }
                add(ui.note("AI chỉ gợi mở câu chuyện. Bạn tự chọn cảm xúc và điều muốn chia sẻ.", true))
                primary("Trở về nhật ký") { close() }
            }
            AiTask.WEEK -> {
                binding!!.tvToolbar.text = "Tuần của bạn"
                add(ui.hero("AI · ${vm.input.range}", result.title, "Nhìn lại những điều đã làm, theo nhịp của riêng bạn."))
                add(block(vm.input.counts, vm.input.moods.ifBlank { "Chưa có cảm xúc được chọn." }))
                add(block("Những điều bạn đã dành thời gian", result.body))
                add(ui.note("Các số liệu trên lấy từ bản ghi của bạn. Phần diễn giải do Gemini tạo và cần được kiểm tra lại; không phải đánh giá tâm lý.", true))
                primary(vm.input.returnLabel) { close() }
            }
            AiTask.CAPTION -> {
                binding!!.tvToolbar.text = "Lời cho khoảnh khắc"
                photo()
                add(ui.card().apply {
                    ui.append(this, ui.text("AI · BẢN GỢI Ý", 12, R.color.nks_stats_purple))
                    ui.append(this, ui.text(result.title, 24, bold = true), 12)
                    ui.append(this, ui.text(result.body), 12)
                })
                add(ui.note("Gemini có thể hiểu nhầm chi tiết ảnh. Hãy kiểm tra lời chú thích; bạn tự bổ sung tên người hoặc địa điểm nếu muốn."))
                add(ui.button("Gợi ý cách viết khác") { requestGeneration(state.task) })
                primary("Dùng gợi ý này") { applyResult("both", result.title, result.body) }
            }
            else -> {
                binding!!.tvToolbar.text = "Bản nháp gợi ý"
                add(ui.hero("AI · CHƯA LƯU VÀO NHẬT KÝ", result.title, "Bạn có thể sửa lại sau khi đưa bản nháp vào ô viết."))
                add(ui.card().apply { ui.append(this, ui.text(result.body)) })
                add(ui.note("Đây là gợi ý của Gemini. Hãy kiểm tra sự kiện và giọng kể trước khi áp dụng. Bản gốc chỉ thay đổi sau khi bạn nhấn nút bên dưới."))
                add(ui.button("Tạo gợi ý khác") { requestGeneration(state.task) })
                primary("Dùng bản nháp này") {
                    applyResult(if (state.task == AiTask.POLISH) "body" else "both", result.title, result.body)
                }
            }
        }
    }

    private fun photo() {
        binding!!.btnPrimary.isEnabled = false
        val image = ShapeableImageView(requireContext()).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Ảnh khoảnh khắc được chọn"
            shapeAppearanceModel = shapeAppearanceModel.toBuilder().setAllCornerSizes(ui.dp(16).toFloat()).build()
            setBackgroundColor(ui.color(R.color.nks_ai_soft))
        }
        add(image)
        image.layoutParams = (image.layoutParams as LinearLayout.LayoutParams).apply { height = ui.dp(176) }
        val context = requireContext().applicationContext
        imageJob = viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = AiPhotoPreview.load(context, vm.input.photo)
            if (bitmap != null) {
                image.setImageBitmap(bitmap)
                binding?.btnPrimary?.isEnabled = true
            }
            else {
                image.contentDescription = "Không đọc được ảnh; hãy quay lại chọn ảnh khác"
                binding?.btnPrimary?.isEnabled = false
                add(ui.note("Không đọc được ảnh. Quay lại form và chọn lại ảnh trước khi tiếp tục."))
            }
        }
    }

    private fun applyResult(kind: String, title: String, body: String) {
        if (applied || parentFragmentManager.isStateSaved) return
        if (vm.input.owner != (appContainer().session?.id ?: "local")) { close(); return }
        applied = true
        parentFragmentManager.setFragmentResult(AiEntryPoints.RESULT_KEY, bundleOf(
            "owner" to vm.input.owner, "kind" to kind, "title" to title, "body" to body,
            "baseTitle" to vm.input.title, "baseBody" to vm.input.body, "photo" to vm.input.photo
        ))
        close()
    }

    private fun close() { vm.cancel(); dismiss() }
    override fun onCancel(dialog: DialogInterface) { vm.cancel(); super.onCancel(dialog) }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("applied", applied); super.onSaveInstanceState(outState)
    }
    override fun onDestroyView() {
        imageJob?.cancel(); binding?.content?.animate()?.cancel()
        binding = null; renderedStage = null; super.onDestroyView()
    }
}